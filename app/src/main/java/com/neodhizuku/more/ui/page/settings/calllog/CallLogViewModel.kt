package com.neodhizuku.more.ui.page.settings.calllog

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.NeoDhizuku
import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.settings.model.room.entity.AuditEntity
import com.neodhizuku.more.data.settings.model.room.entity.AuditIndex
import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity
import com.neodhizuku.more.data.settings.repo.LogRepo
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.server.LogMemoryEpoch

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.Calendar

/** 保留时长选项 */
enum class LogRetention(val millis: Long?) {
    DAYS_7(7 * 24 * 3600 * 1000L),
    DAYS_30(30 * 24 * 3600 * 1000L),
    DAYS_90(90 * 24 * 3600 * 1000L),
    FOREVER(null)
}

/** 一天的概要，只有日期与条数，不含日志内容。 */
data class DayMeta(val day: Long, val count: Int)

/** 单日最多读入内存的完整记录条数。 */
private const val DAY_LOAD_LIMIT = 400

data class CallLogState(
    /** 轻量索引，不含 detail / log_excerpt */
    val auditIndex: List<AuditIndex> = emptyList(),
    val runtimeTimestamps: List<Long> = emptyList(),
    /** 已展开并读入的完整记录，按 "pkg|day" / 日期存 */
    val loadedAuditDays: Map<String, List<AuditEntity>> = emptyMap(),
    val loadedRuntimeDays: Map<Long, List<RuntimeLogEntity>> = emptyMap(),
    val loadingDays: Set<String> = emptySet(),
    val loading: Boolean = true,
    /** 单日上限；0 表示调用记录日志已关闭，只影响 Audit 标签 */
    val appDailyLogLimit: Int = 1000
)

class CallLogViewModel : ViewModel(), KoinComponent {

    private val logRepo by inject<LogRepo>()
    private val settingsRepo by inject<SettingsRepo>()

    private val _state = MutableStateFlow(CallLogState())
    val state: StateFlow<CallLogState> = _state.asStateFlow()

    /** 页面反复进出时不再叠加订阅 */
    @Volatile
    private var collected = false

    /** 默认 30 天 */
    var retention: LogRetention = LogRetention.DAYS_30
        private set

    fun collect() {
        if (collected) return
        collected = true
        viewModelScope.launch(Dispatchers.IO) {
            _state.update { it.copy(loading = true) }
            launch {
                logRepo.flowAuditIndex().collect { list ->
                    _state.update { it.copy(auditIndex = list, loading = false) }
                }
            }
            launch {
                logRepo.flowRuntimeTimestamps().collect { list ->
                    _state.update { it.copy(runtimeTimestamps = list) }
                }
            }
            launch {
                settingsRepo.flowAppDailyLogLimit().collect { limit ->
                    _state.update { it.copy(appDailyLogLimit = limit) }
                }
            }
            launch {
                LogMemoryEpoch.flow.collect { epoch ->
                    if (epoch > 0) {
                        _state.update {
                            it.copy(
                                loadedAuditDays = emptyMap(),
                                loadedRuntimeDays = emptyMap(),
                                loadingDays = emptySet()
                            )
                        }
                    }
                }
            }
            trimAsync()
        }
    }

    /** 按应用汇总各天条数，只遍历轻量索引。 */
    fun auditDays(pkg: String): List<DayMeta> {
        val counts = LinkedHashMap<Long, Int>()
        _state.value.auditIndex.forEach { item ->
            if (item.packageName != pkg) return@forEach
            val day = dayStart(item.timestamp)
            counts[day] = (counts[day] ?: 0) + 1
        }
        return counts.map { DayMeta(it.key, it.value) }
    }

    fun runtimeDays(): List<DayMeta> {
        val counts = LinkedHashMap<Long, Int>()
        _state.value.runtimeTimestamps.forEach { ts ->
            val day = dayStart(ts)
            counts[day] = (counts[day] ?: 0) + 1
        }
        return counts.map { DayMeta(it.key, it.value) }
    }

    fun auditDayKey(pkg: String, day: Long): String = "$pkg|$day"

    fun runtimeDayKey(day: Long): String = "r|$day"

    /** 展开某应用的某一天时才读该天完整记录，全程在 IO 上执行。 */
    fun loadAuditDay(pkg: String, day: Long) {
        val key = auditDayKey(pkg, day)
        val s = _state.value
        if (s.loadedAuditDays.containsKey(key) || s.loadingDays.contains(key)) return
        _state.update { it.copy(loadingDays = it.loadingDays + key) }
        viewModelScope.launch(Dispatchers.IO) {
            val until = dayEnd(day)
            val list = runCatching {
                logRepo.auditDay(pkg, day, until, DAY_LOAD_LIMIT)
            }.onFailure {
                NeoLog.w(NeoLog.UI) { "load audit day failed: ${it.message}" }
            }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loadedAuditDays = it.loadedAuditDays + (key to list),
                    loadingDays = it.loadingDays - key
                )
            }
        }
    }

    /** 展开运行日志的某一天时才读该天完整记录。 */
    fun loadRuntimeDay(day: Long) {
        val key = runtimeDayKey(day)
        val s = _state.value
        if (s.loadedRuntimeDays.containsKey(day) || s.loadingDays.contains(key)) return
        _state.update { it.copy(loadingDays = it.loadingDays + key) }
        viewModelScope.launch(Dispatchers.IO) {
            val until = dayEnd(day)
            val list = runCatching {
                logRepo.runtimeDay(day, until, DAY_LOAD_LIMIT)
            }.onFailure {
                NeoLog.w(NeoLog.UI) { "load runtime day failed: ${it.message}" }
            }.getOrDefault(emptyList())
            _state.update {
                it.copy(
                    loadedRuntimeDays = it.loadedRuntimeDays + (day to list),
                    loadingDays = it.loadingDays - key
                )
            }
        }
    }

    /** 导出时一次性读全表，只在调用方触发，不常驻内存。 */
    suspend fun fullLogs(): Pair<List<AuditEntity>, List<RuntimeLogEntity>> =
        withContext(Dispatchers.IO) {
            runCatching { logRepo.allAudit() }.getOrDefault(emptyList()) to
                runCatching { logRepo.allRuntime() }.getOrDefault(emptyList())
        }

    private fun trimAsync() {
        viewModelScope.launch(Dispatchers.IO) { trim() }
    }

    private suspend fun trim() {
        if (!NeoDhizuku.on(NeoDhizuku.UseCallLogPersist)) return
        val millis = retention.millis ?: return
        runCatching { logRepo.trim(millis) }
            .onFailure { NeoLog.w(NeoLog.UI) { "log trim failed: ${it.message}" } }
    }

    fun applyRetention(value: LogRetention) {
        retention = value
        trimAsync()
    }

    fun clearAll() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                logRepo.clearAudit()
                logRepo.clearRuntimeLog()
            }
            _state.update {
                it.copy(
                    loadedAuditDays = emptyMap(),
                    loadedRuntimeDays = emptyMap(),
                    loadingDays = emptySet()
                )
            }
            NeoLog.i(NeoLog.UI) { "logs cleared" }
        }
    }

    private fun dayStart(timestamp: Long): Long = Calendar.getInstance().apply {
        timeInMillis = timestamp
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun dayEnd(day: Long): Long = Calendar.getInstance().apply {
        timeInMillis = day
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
}
