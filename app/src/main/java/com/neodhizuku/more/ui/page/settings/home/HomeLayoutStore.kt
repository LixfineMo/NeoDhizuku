package com.neodhizuku.more.ui.page.settings.home

import android.content.Context
import com.neodhizuku.more.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.io.File

/** 首页可编排的卡片。labelRes 用于布局编辑页显示名称。 */
enum class HomeCardId(val key: String, val labelRes: Int, val resizable: Boolean = true) {
    UPDATE("update", R.string.layout_card_update, false),
    STATE("state", R.string.layout_card_state, false),
    BADGES("badges", R.string.layout_card_badges, false),
    SETTINGS("settings", R.string.settings),
    APP_MANAGEMENT("app_management", R.string.home_app_management_title),
    DISH("dish", R.string.layout_card_dish),
    ADB_TCP("adb_tcp", R.string.layout_card_adb_tcp),
    DHIZUKU("dhizuku", R.string.home_dhizuku_title),
    SHIZUKU("shizuku", R.string.home_shizuku_title),
    QUICK_ACTIVATE("quick_activate", R.string.quick_activate_entry_title),
    ADB("adb", R.string.home_adb_title),
    DEACTIVATE("deactivate", R.string.home_deactivate_title);

    companion object {
        fun of(key: String?): HomeCardId? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

/**
 * 三档大小只改上下留白，不设最小高度：卡片高度按内部文字实际行数自适应，
 * 文字少就不会凭空撑高，文字多也不会裁切。横向尺寸始终不变。
 * STANDARD 的 16dp 与原卡片默认内边距一致，即默认观感零变化。
 */
enum class HomeCardSize(val key: String, val verticalPaddingDp: Int) {
    SMALL("small", 8),
    STANDARD("standard", 16),
    LARGE("large", 28);

    companion object {
        fun of(key: String?): HomeCardSize =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: STANDARD
    }
}

/** 一条布局记录：列表顺序即首页顺序。 */
data class HomeCardEntry(
    val id: HomeCardId,
    val enabled: Boolean = true,
    val size: HomeCardSize = HomeCardSize.STANDARD
)

/**
 * 首页布局存储，写在私有目录 home_layout.json，原子替换。
 * 改动先更新内存 StateFlow，松手再落盘；未知 id 忽略，未记录的卡片补到末尾。
 */
object HomeLayoutStore : KoinComponent {

    private const val FILE_NAME = "home_layout.json"

    private val lock = Any()
    private val storageContext: Context by lazy { get<Context>() }
    private val file: File by lazy { File(storageContext.filesDir, FILE_NAME) }

    private val _flow = MutableStateFlow(defaults())
    @Volatile private var loaded = false

    fun defaults(): List<HomeCardEntry> = HomeCardId.entries.map { HomeCardEntry(it) }

    /** 首帧前同步读盘一次，避免默认布局闪一下再跳成用户布局。 */
    fun snapshot(): StateFlow<List<HomeCardEntry>> {
        ensureLoaded()
        return _flow
    }

    fun entries(): List<HomeCardEntry> {
        ensureLoaded()
        return _flow.value
    }

    fun persist() {
        ensureLoaded()
        synchronized(lock) { write(_flow.value) }
    }

    fun setEnabled(id: HomeCardId, enabled: Boolean, persist: Boolean = true) =
        update(persist) { list ->
            list.map { if (it.id == id) it.copy(enabled = enabled) else it }
        }

    fun setSize(id: HomeCardId, size: HomeCardSize, persist: Boolean = true) =
        update(persist) { list ->
            list.map { if (it.id == id && it.id.resizable) it.copy(size = size) else it }
        }

    /** 与相邻项交换；越界返回 false。 */
    fun move(id: HomeCardId, delta: Int, persist: Boolean = true): Boolean =
        synchronized(lock) {
            ensureLoaded()
            val list = _flow.value.toMutableList()
            val from = list.indexOfFirst { it.id == id }
            val to = from + delta
            if (from < 0 || to < 0 || to >= list.size) return@synchronized false
            val tmp = list[from]
            list[from] = list[to]
            list[to] = tmp
            _flow.value = list
            if (persist) write(list)
            true
        }

    fun showAll() = update(true) { list -> list.map { it.copy(enabled = true) } }

    fun reset() = update(true) { defaults() }

    private fun update(persist: Boolean, transform: (List<HomeCardEntry>) -> List<HomeCardEntry>) {
        val next = synchronized(lock) {
            ensureLoaded()
            val n = transform(_flow.value)
            _flow.value = n
            n
        }
        if (persist) synchronized(lock) { write(next) }
    }

    private fun ensureLoaded() {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            _flow.value = read()
            loaded = true
        }
    }

    private fun read(): List<HomeCardEntry> = runCatching {
        if (!file.exists()) return defaults()
        val arr = JSONObject(file.readText()).optJSONArray("cards") ?: return defaults()
        val parsed = ArrayList<HomeCardEntry>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = HomeCardId.of(obj.optString("id")) ?: continue
            parsed.add(
                HomeCardEntry(
                    id = id,
                    enabled = obj.optBoolean("enabled", true),
                    size = HomeCardSize.of(obj.optString("size"))
                )
            )
        }
        val distinct = parsed.distinctBy { it.id }.toMutableList()
        val known = distinct.map { it.id }.toHashSet()
        val order = HomeCardId.entries
        for (id in order) {
            if (id in known) continue
            // 新增卡片插到「默认顺序里排在它后面、且用户已保存的第一张卡」之前，
            // 既不打乱自定义顺序，也不会一律掉到列表末尾。
            val next = distinct.indexOfFirst { order.indexOf(it.id) > order.indexOf(id) }
            if (next >= 0) distinct.add(next, HomeCardEntry(id))
            else distinct.add(HomeCardEntry(id))
        }
        distinct
    }.getOrDefault(defaults())

    private fun write(list: List<HomeCardEntry>) {
        val arr = JSONArray()
        for (entry in list) {
            arr.put(
                JSONObject()
                    .put("id", entry.id.key)
                    .put("enabled", entry.enabled)
                    .put("size", entry.size.key)
            )
        }
        val text = JSONObject().put("cards", arr).toString()
        val tmp = File(file.parentFile, "$FILE_NAME.tmp")
        tmp.writeText(text)
        runCatching { file.delete() }
        if (!tmp.renameTo(file)) {
            file.writeText(text)
            tmp.delete()
        }
    }
}
