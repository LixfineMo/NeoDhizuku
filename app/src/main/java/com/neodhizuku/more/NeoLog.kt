package com.neodhizuku.more

import android.util.Log

import com.neodhizuku.more.data.settings.model.room.DhizukuRoom
import com.neodhizuku.more.data.settings.model.room.entity.RuntimeLogEntity
import com.neodhizuku.more.data.settings.repo.SettingsRepo

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

import org.koin.core.component.KoinComponent
import org.koin.core.component.get

import java.util.ArrayDeque
import java.util.Calendar

object NeoLog : KoinComponent {

    private const val TAG = "NeoDhizuku"

    /** 分类子标签 */
    const val NAV = "Nav"
    const val THEME = "Theme"
    const val PERM = "Perm"
    const val HOME = "Home"
    const val APPS = "Apps"
    const val DAEMON = "Daemon"
    const val SERVER = "Server"
    const val ACTIVATE = "Activate"
    const val UI = "UI"
    const val BOOT = "Boot"

    /** 内存环形缓冲容量；开启内存占用优化后压到 64 行 */
    @Volatile
    private var bufferSize = 300

    /** 落库批量阈值 */
    private const val FLUSH_THRESHOLD = 64

    /** 落库间隔 */
    private const val FLUSH_INTERVAL_MS = 5_000L

    data class Line(
        val level: String,
        val sub: String,
        val message: String,
        val timestamp: Long = System.currentTimeMillis()
    )

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bufferMutex = Mutex()
    private val pendingMutex = Mutex()

    /** 环形缓冲：最新的在末尾 */
    private val buffer = ArrayDeque<Line>(bufferSize)

    /** 待落库队列 */
    private val pending = ArrayDeque<RuntimeLogEntity>()

    private val room: DhizukuRoom?
        get() = runCatching { get<DhizukuRoom>() }.getOrNull()

    private val settingsRepo: SettingsRepo?
        get() = runCatching { get<SettingsRepo>() }.getOrNull()

    private fun enabled(): Boolean = NeoDhizuku.on(NeoDhizuku.DebugLog)

    /**
     * 是否记录全部运行日志。
     * 由「实验性功能 → 完整运行日志」控制，默认关闭。
     * 关闭时只保留权限调用、权限变更与激活相关的日志，
     * 其余分类（导航、主题、界面、守护、首页、软件）一律不输出也不落库。
     */
    @Volatile
    private var verboseLog = false

    /** 精简模式下保留的分类 */
    private val essentialSubs = setOf(PERM, ACTIVATE, SERVER)

    /** SERVER 分类里属于权限调用或高风险操作的关键字 */
    private val serverEssentialKeys = listOf(
        "remote_transact", "provider", "check", "wipe", "擦除",
        "转移", "委派", "授权", "拒绝", "允许"
    )

    private fun onVerboseChanged(value: Boolean) {
        verboseLog = value
        Log.i(TAG, "[Log] 运行日志模式=${if (value) "完整" else "精简"}")
    }

    @JvmStatic
    fun bindVerboseLog() {
        val repo = runCatching { get<SettingsRepo>() }.getOrNull()
        if (repo == null) {
            Log.w(TAG, "[Log] 设置库不可用，运行日志保持精简模式")
            return
        }
        onVerboseChanged(runCatching { repo.isExperimentalVerboseLog }.getOrDefault(false))
        ioScope.launch {
            runCatching {
                repo.flowExperimentalVerboseLog().collect { onVerboseChanged(it) }
            }.onFailure {
                Log.w(TAG, "[Log] 订阅完整运行日志开关失败：${it.message}")
            }
        }
    }

    private fun keepClass(sub: String): Boolean = verboseLog || sub in essentialSubs

    private fun keepContent(sub: String, text: String): Boolean {
        if (verboseLog) return true
        if (sub != SERVER) return true
        return serverEssentialKeys.any { text.contains(it) }
    }

    @JvmStatic
    fun v(sub: String, msg: () -> String) {
        if (enabled() && keepClass(sub)) {
            val text = msg()
            if (!keepContent(sub, text)) return
            Log.v(TAG, "[$sub] $text")
            onLine("V", sub, text)
        }
    }

    @JvmStatic
    fun d(sub: String, msg: () -> String) {
        if (enabled() && keepClass(sub)) {
            val text = msg()
            if (!keepContent(sub, text)) return
            Log.d(TAG, "[$sub] $text")
            onLine("D", sub, text)
        }
    }

    @JvmStatic
    fun i(sub: String, msg: () -> String) {
        if (enabled() && keepClass(sub)) {
            val text = msg()
            if (!keepContent(sub, text)) return
            Log.i(TAG, "[$sub] $text")
            onLine("I", sub, text)
        }
    }

    @JvmStatic
    fun w(sub: String, msg: () -> String) {
        if (enabled() && keepClass(sub)) {
            val text = msg()
            if (!keepContent(sub, text)) return
            Log.w(TAG, "[$sub] $text")
            onLine("W", sub, text)
        }
    }

    @JvmStatic
    fun e(sub: String, msg: () -> String, tr: Throwable? = null) {
        if (!enabled() || !keepClass(sub)) return
        val base = msg()
        if (!keepContent(sub, base)) return
        val text = if (tr != null) {
            Log.e(TAG, "[$sub] $base", tr)
            "$base | ${tr.javaClass.simpleName}: ${tr.message}"
        } else {
            Log.e(TAG, "[$sub] $base")
            base
        }
        onLine("E", sub, text)
    }

    private fun onLine(level: String, sub: String, message: String) {
        val line = Line(level, sub, message)
        val shouldPersist = NeoDhizuku.on(NeoDhizuku.UseRuntimeLogPersist) &&
            (verboseLog || level == "I" || level == "W" || level == "E")
        ioScope.launch {
            bufferMutex.withLock {
                buffer.addLast(line)
                while (buffer.size > bufferSize) buffer.removeFirst()
            }
            if (!shouldPersist) return@launch
            val reached = pendingMutex.withLock {
                pending.addLast(
                    RuntimeLogEntity(
                        level = level,
                        sub = sub,
                        message = message,
                        timestamp = line.timestamp
                    )
                )
                while (pending.size > bufferSize * 4) pending.removeFirst()
                pending.size >= FLUSH_THRESHOLD
            }
            if (reached) flushAsync()
        }
    }

    /** 开启内存占用优化时缩小内存缓冲，并立刻裁一次。 */
    @JvmStatic
    fun setCompact(enabled: Boolean) {
        bufferSize = if (enabled) 64 else 300
        ioScope.launch {
            bufferMutex.withLock {
                while (buffer.size > bufferSize) buffer.removeFirst()
            }
        }
    }

    /** 后台驻留过久时释放内存缓冲与待落库队列；已落库的数据不动。 */
    @JvmStatic
    fun clearMemory() {
        ioScope.launch {
            bufferMutex.withLock { buffer.clear() }
            pendingMutex.withLock { pending.clear() }
        }
    }

    suspend fun snapshot(limit: Int = 20): List<Line> = bufferMutex.withLock {
        buffer.toList().asReversed().take(limit)
    }

    suspend fun flush() {
        if (!NeoDhizuku.on(NeoDhizuku.UseRuntimeLogPersist)) return
        val batch: List<RuntimeLogEntity> = pendingMutex.withLock {
            val items = pending.toList()
            pending.clear()
            items
        }
        if (batch.isEmpty()) return
        runCatching {
            val dao = room?.runtimeLogDao ?: return
            // 单日上限对运行日志同样生效：按「当天全局」计数（无应用维度），
            // 达到上限先删最旧再写新批次，永远保留最近 limit 条。
            // 0 只关闭调用记录日志功能，运行日志仍照常落库，便于排查未激活问题。
            val limit = settingsRepo?.appDailyLogLimit ?: 0
            if (limit > 0) {
                val from = Calendar.getInstance().apply {
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val count = dao.countSince(from)
                val overflow = count + batch.size - limit
                if (overflow > 0) dao.deleteOldestSince(from, overflow)
            }
            dao.insertAll(batch)
        }.onFailure { Log.w(TAG, "[Boot] runtime log flush failed: ${it.message}") }
    }

    @JvmStatic
    fun flushAsync() {
        ioScope.launch {
            try {
                flush()
            } catch (t: Throwable) {
                Log.w(TAG, "[Boot] flush error: ${t.message}")
            }
        }
    }

    @JvmStatic
    fun startFlushLoop() {
        if (!NeoDhizuku.on(NeoDhizuku.UseRuntimeLogPersist)) return
        ioScope.launch {
            while (isActive) {
                delay(FLUSH_INTERVAL_MS)
                flushAsync()
            }
        }
    }

    @JvmStatic
    fun dumpSwitches() {
        if (!enabled()) return
        i(BOOT) { "开关状态：${NeoDhizuku.describe()}" }
    }
}
