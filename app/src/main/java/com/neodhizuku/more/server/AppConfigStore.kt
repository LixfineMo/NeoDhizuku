package com.neodhizuku.more.server

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import java.io.File

/**
 * 每套 APP 配置的来源方式。
 * INDEPENDENT 用该应用自己的接口表；FOLLOW_GLOBAL 清掉独立配置跟随全局；
 * TEMPLATE 用内置或自定义模板展开后的接口表。
 */
enum class AppConfigMode {
    INDEPENDENT,
    FOLLOW_GLOBAL,
    TEMPLATE;

    companion object {
        fun parse(raw: String?): AppConfigMode =
            entries.firstOrNull { it.name == raw } ?: FOLLOW_GLOBAL
    }
}

/**
 * 一套 APP 配置模板。内置模板 fixedId 为 full/normal/basic/none，
 * name 为 null 时由界面按 fixedId 取本地化名称；自定义模板 name 非空。
 */
data class AppTemplate(
    val id: String,
    val name: String?,
    val builtIn: Boolean,
    val fullAccess: Boolean,
    val allowApi: Boolean,
    val blocked: Boolean,
    val rules: Map<String, Boolean>
)

/**
 * 单个应用的配置来源记录。
 * rules 仅在 INDEPENDENT 下使用；templateId 仅在 TEMPLATE 下使用。
 */
data class AppProfile(
    val pkg: String,
    val uid: Int,
    val mode: AppConfigMode,
    val templateId: String,
    val rules: Map<String, Boolean> = emptyMap()
)

/**
 * APP 配置模板存储。
 * 内置四套模板不落盘，用户自建模板与每应用模式写在私有目录
 * app_config_templates.json；与 ApiPolicyRepo 的独立接口表是「来源」关系：
 * 切换来源时由 ViewModel 展开写入 ApiPolicyRepo，服务端只读取展开后的规则。
 */
object AppConfigStore : KoinComponent {

    private const val FILE_NAME = "app_config_templates.json"
    private const val KEY_VERSION = "version"
    private const val KEY_TEMPLATES = "templates"
    private const val KEY_PROFILES = "profiles"
    private const val KEY_ID = "id"
    private const val KEY_NAME = "name"
    private const val KEY_FULL = "fullAccess"
    private const val KEY_ALLOW = "allowApi"
    private const val KEY_BLOCKED = "blocked"
    private const val KEY_RULES = "rules"
    private const val KEY_PKG = "pkg"
    private const val KEY_UID = "uid"
    private const val KEY_MODE = "mode"
    private const val KEY_TEMPLATE_ID = "templateId"

    const val FULL = "full"
    const val NORMAL = "normal"
    const val BASIC = "basic"
    const val NONE = "none"

    private val lock = Any()
    private val storageContext: Context by lazy { get<Context>() }
    private val file: File by lazy { File(storageContext.filesDir, FILE_NAME) }

    @Volatile private var customTemplates: List<AppTemplate> = emptyList()
    @Volatile private var profiles: Map<String, AppProfile> = emptyMap()
    @Volatile private var loaded = false

    fun builtIns(): List<AppTemplate> {
        val all = DpmPolicyCatalog.ALL
        return listOf(
            AppTemplate(FULL, null, true, true, true, false,
                all.associate { it.id to true }),
            AppTemplate(NORMAL, null, true, false, true, false,
                all.associate { it.id to it.defaultAllowed }),
            AppTemplate(BASIC, null, true, false, true, false,
                all.associate { it.id to basicAllowed(it) }),
            AppTemplate(NONE, null, true, false, false, true,
                all.associate { it.id to false })
        )
    }

    private fun basicAllowed(def: DpmPolicyCatalog.DpmDef): Boolean {
        if (def.dangerous) return false
        val id = def.id
        return id == "lockNow" || id.startsWith("get") ||
            id.startsWith("is") || id.startsWith("has")
    }

    fun templates(): List<AppTemplate> = synchronized(lock) {
        ensureLoaded()
        builtIns() + customTemplates
    }

    fun template(id: String): AppTemplate? = templates().firstOrNull { it.id == id }

    fun customTemplatesOnly(): List<AppTemplate> = synchronized(lock) {
        ensureLoaded()
        customTemplates.toList()
    }

    fun addTemplate(name: String, seed: AppTemplate): AppTemplate = synchronized(lock) {
        ensureLoaded()
        val base = name.trim().ifEmpty { "Template ${customTemplates.size + 1}" }
        var finalName = base
        var n = 2
        while (customTemplates.any { it.name == finalName }) {
            finalName = "$base ($n)"
            n++
        }
        val created = AppTemplate(
            id = "t_${System.currentTimeMillis()}_${(Math.random() * 10000).toInt()}",
            name = finalName,
            builtIn = false,
            fullAccess = seed.fullAccess,
            allowApi = seed.allowApi,
            blocked = seed.blocked,
            rules = seed.rules.toMap()
        )
        customTemplates = customTemplates + created
        persist()
        created
    }

    /**
     * 更新自定义模板内容，返回引用该模板的包名。
     * 内置模板不可修改；已展开到接口表的规则由调用方按返回包名同步。
     */
    fun updateTemplate(
        id: String,
        name: String,
        fullAccess: Boolean,
        allowApi: Boolean,
        blocked: Boolean,
        rules: Map<String, Boolean>
    ): List<String> = synchronized(lock) {
        ensureLoaded()
        if (builtIns().any { it.id == id }) return@synchronized emptyList()
        val index = customTemplates.indexOfFirst { it.id == id }
        if (index < 0) return@synchronized emptyList()
        val old = customTemplates[index]
        val trimmed = name.trim().ifEmpty { old.name.orEmpty() }
        var finalName = trimmed
        var suffix = 2
        while (customTemplates.any { it.id != id && it.name == finalName }) {
            finalName = "$trimmed ($suffix)"
            suffix++
        }
        customTemplates = customTemplates.toMutableList().apply {
            set(
                index, old.copy(
                    name = finalName,
                    fullAccess = fullAccess,
                    allowApi = allowApi,
                    blocked = blocked,
                    rules = rules.toMap()
                )
            )
        }
        persist()
        profiles.values
            .filter { it.mode == AppConfigMode.TEMPLATE && it.templateId == id }
            .map { it.pkg }
    }

    /** 返回因删除而回落为「跟随全局」的包名，调用方据此清掉已展开的规则。 */
    fun removeTemplate(id: String): List<String> = synchronized(lock) {
        ensureLoaded()
        if (builtIns().any { it.id == id }) return@synchronized emptyList()
        customTemplates = customTemplates.filterNot { it.id == id }
        val affected = mutableListOf<String>()
        profiles = profiles.mapValues { (_, p) ->
            if (p.mode == AppConfigMode.TEMPLATE && p.templateId == id) {
                affected.add(p.pkg)
                p.copy(mode = AppConfigMode.FOLLOW_GLOBAL, templateId = "")
            } else p
        }
        persist()
        affected
    }

    fun profile(pkg: String): AppProfile = synchronized(lock) {
        ensureLoaded()
        profiles[pkg] ?: AppProfile(pkg, -1, AppConfigMode.FOLLOW_GLOBAL, "")
    }

    fun saveProfile(value: AppProfile) = synchronized(lock) {
        ensureLoaded()
        profiles = profiles + (value.pkg to value)
        persist()
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        val text = runCatching { file.readText() }.getOrNull() ?: return
        runCatching {
            val root = JSONObject(text)
            val t = ArrayList<AppTemplate>()
            root.optJSONArray(KEY_TEMPLATES)?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString(KEY_ID)
                    if (id.isEmpty() || id in listOf(FULL, NORMAL, BASIC, NONE)) continue
                    t.add(
                        AppTemplate(
                            id = id,
                            name = o.optString(KEY_NAME),
                            builtIn = false,
                            fullAccess = o.optBoolean(KEY_FULL),
                            allowApi = o.optBoolean(KEY_ALLOW, true),
                            blocked = o.optBoolean(KEY_BLOCKED),
                            rules = readRules(o.optJSONObject(KEY_RULES))
                        )
                    )
                }
            }
            val p = HashMap<String, AppProfile>()
            root.optJSONArray(KEY_PROFILES)?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val pkg = o.optString(KEY_PKG)
                    if (pkg.isEmpty()) continue
                    p[pkg] = AppProfile(
                        pkg = pkg,
                        uid = o.optInt(KEY_UID, -1),
                        mode = AppConfigMode.parse(o.optString(KEY_MODE)),
                        templateId = o.optString(KEY_TEMPLATE_ID),
                        rules = readRules(o.optJSONObject(KEY_RULES))
                    )
                }
            }
            customTemplates = t
            profiles = p
        }
    }

    private fun readRules(o: JSONObject?): Map<String, Boolean> {
        if (o == null) return emptyMap()
        val out = LinkedHashMap<String, Boolean>()
        val keys = o.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            out[k] = o.optBoolean(k, false)
        }
        return out
    }

    private fun persist() {
        runCatching {
            val root = JSONObject()
            root.put(KEY_VERSION, 1)
            val t = JSONArray()
            customTemplates.forEach { item ->
                val o = JSONObject()
                o.put(KEY_ID, item.id)
                o.put(KEY_NAME, item.name)
                o.put(KEY_FULL, item.fullAccess)
                o.put(KEY_ALLOW, item.allowApi)
                o.put(KEY_BLOCKED, item.blocked)
                o.put(KEY_RULES, JSONObject().apply {
                    item.rules.forEach { (k, v) -> put(k, v) }
                })
                t.put(o)
            }
            root.put(KEY_TEMPLATES, t)
            val p = JSONArray()
            profiles.values.forEach { item ->
                val o = JSONObject()
                o.put(KEY_PKG, item.pkg)
                o.put(KEY_UID, item.uid)
                o.put(KEY_MODE, item.mode.name)
                o.put(KEY_TEMPLATE_ID, item.templateId)
                o.put(KEY_RULES, JSONObject().apply {
                    item.rules.forEach { (k, v) -> put(k, v) }
                })
                p.put(o)
            }
            root.put(KEY_PROFILES, p)
            val parent = file.parentFile ?: return
            val tmp = File(parent, "$FILE_NAME.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
        }
    }
}
