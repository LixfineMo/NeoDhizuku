package com.neodhizuku.more.server

import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * HookConfigStore
 * ()
 * 保存 Xposed 模块的开关、作用域、配置版本与报到表
 * 主进程持有；模块经 [HookConfigProvider] 跨进程读取，报到表不持久化
 */
object HookConfigStore {

    private const val PREF = "hook_config"

    const val AUTHORITY = "com.neodhizuku.more.hook.config"
    const val M_SCOPE = "scope"
    const val M_REGISTER = "register"
    const val M_HEARTBEAT = "heartbeat"

    private lateinit var app: Context
    private val version = AtomicLong(0)
    private val reports = ConcurrentHashMap<String, Report>()
    /** 模块最近一次与主进程通讯的时间（含被拒绝的 scope 查询）。 */
    private val lastContact = AtomicLong(0)

    data class Report(
        val pkg: String,
        val pid: Int,
        val uid: Int,
        val processName: String,
        val framework: String,
        val sdk: Int,
        val time: Long
    )

    private fun prefs() = app.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (::app.isInitialized) return
        app = context.applicationContext
        version.set(prefs().getLong("configVersion", 1).coerceAtLeast(1))
    }

    private fun bump() {
        val v = version.incrementAndGet()
        prefs().edit().putLong("configVersion", v).apply()
    }

    val configVersion: Long get() = version.get().coerceAtLeast(1)

    var enabled: Boolean
        get() = if (::app.isInitialized) prefs().getBoolean("enabled", false) else false
        set(value) {
            prefs().edit().putBoolean("enabled", value).apply()
            bump()
        }

    /** 留空表示跟随 LSPosed 里勾选的作用域。 */
    var scope: Set<String>
        get() = (if (::app.isInitialized) prefs().getStringSet("scope", emptySet()) else emptySet())
            ?.toSet() ?: emptySet()
        set(value) {
            prefs().edit().putStringSet("scope", value.toSet()).apply()
            bump()
        }

    fun flag(key: String, default: Boolean): Boolean =
        if (::app.isInitialized) prefs().getBoolean(key, default) else default

    fun setFlag(key: String, value: Boolean) {
        prefs().edit().putBoolean(key, value).apply()
        bump()
    }

    fun allowed(pkg: String): Boolean {
        if (!enabled) return false
        val s = scope
        return s.isEmpty() || pkg in s
    }

    fun buildConfig(pkg: String): Bundle {
        lastContact.set(System.currentTimeMillis())
        markLoaded()
        val b = Bundle()
        if (!allowed(pkg)) {
            b.putBoolean("enabled", false)
            b.putBoolean("empty", true)
            return b
        }
        b.putBoolean("enabled", true)
        b.putLong("configVersion", configVersion)
        b.putBoolean("hijackQuery", flag("hijackQuery", true))
        b.putBoolean("hijackCall", flag("hijackCall", true))
        b.putBoolean("forceOwnerTrue", flag("forceOwnerTrue", false))
        b.putBoolean("allowPackageInstaller", flag("allowPackageInstaller", true))
        b.putBoolean("allowHiddenOwnerMethods", flag("allowHiddenOwnerMethods", true))
        b.putBoolean("appendActiveAdmins", flag("appendActiveAdmins", true))
        b.putInt("heartbeatMs", 5000)
        b.putString("ownerPackage", app.packageName)
        b.putString(
            "ownerComponent",
            ComponentName(app, DhizukuDAReceiver::class.java).flattenToString()
        )
        return b
    }

    fun register(
        pkg: String, pid: Int, uid: Int, processName: String, framework: String, sdk: Int
    ): Boolean {
        // 报到也刷新接触时间
        lastContact.set(System.currentTimeMillis())
        markLoaded()
        if (!allowed(pkg)) return false
        reports["$pkg:$pid"] = Report(pkg, pid, uid, processName, framework, sdk, System.currentTimeMillis())
        return true
    }

    fun heartbeat(): Bundle = Bundle().apply { putLong("configVersion", configVersion) }

    fun touch(pkg: String, pid: Int) {
        lastContact.set(System.currentTimeMillis())
        val key = "$pkg:$pid"
        reports[key]?.let { reports[key] = it.copy(time = System.currentTimeMillis()) }
    }

    fun frameworkLabel(): String? {
        val now = System.currentTimeMillis()
        val alive = snapshot().filter { now - it.time < 60_000L }
        if (alive.isNotEmpty()) {
            return if (alive.any { it.framework.equals("LSPatch", ignoreCase = true) })
                "LSPatch" else "LSPosed"
        }
        return if (now - lastContact.get() < 60_000L) "LSPosed" else null
    }

    fun snapshot(): List<Report> = reports.values.sortedByDescending { it.time }

    /**
     * moduleDetected
     * ()
     * 判断模块是否已被 LSPosed / LSPatch 加载过
     * 依据持久化标记、近期报到/心跳与框架管理器安装状态，与总开关无关
     */
    fun moduleDetected(): Boolean =
        everLoaded() || frameworkLabel() != null || frameworkInstalled()

    private const val KEY_EVER_LOADED = "everLoaded"

    private fun markLoaded() {
        if (!::app.isInitialized) return
        if (!prefs().getBoolean(KEY_EVER_LOADED, false)) {
            prefs().edit().putBoolean(KEY_EVER_LOADED, true).apply()
        }
    }

    private fun everLoaded(): Boolean =
        ::app.isInitialized && prefs().getBoolean(KEY_EVER_LOADED, false)

    private fun frameworkInstalled(): Boolean {
        if (!::app.isInitialized) return false
        val pm = app.packageManager
        return listOf("org.lsposed.manager", "top.nkbe.npatch").any { pkg ->
            runCatching { pm.getApplicationInfo(pkg, 0); true }.getOrDefault(false)
        }
    }

    fun hookedCounts(): Pair<Int, Int> {
        val now = System.currentTimeMillis()
        val alive = snapshot().filter { now - it.time < 60_000L }
        return alive.map { it.pkg }.distinct().size to alive.size
    }

    fun reset() {
        prefs().edit().clear().apply()
        version.set(1)
        reports.clear()
        lastContact.set(0)
    }
}
