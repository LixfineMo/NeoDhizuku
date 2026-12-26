package com.neodhizuku.more.server

import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import java.util.concurrent.ConcurrentHashMap

/**
 * 客户端 API 版本登记表。
 * 客户端在 Dhizuku.init() 的 extras 里带上自己编译所用的 API 版本号，
 * 服务端 Provider 收到后按 uid / 包名登记。界面据此渲染：
 * - 读不到版本号（原版 Dhizuku-API）→ Legacy
 * - 读得到 → Modern，并显示 API 版本（API 1 / API 2）
 * 登记表落盘保存：客户端只在新建连接时上报一次，本进程重启后不会重新 init，
 * 纯内存表会让所有标签闪回 Legacy。任何身份判定，调用方身份一律以
 * Binder.getCallingUid() 为准。
 */
object ClientApiVersion {

    /** 未上报版本号（原版 Dhizuku-API）。 */
    const val LEGACY = 0

    /** 首版 NeoDhizuku API。 */
    const val V1 = 1

    private const val PREFS = "client_api_version"
    private const val UID_PREFIX = "uid:"
    private const val PKG_PREFIX = "pkg:"
    private const val UID_PKG_PREFIX = "uidpkg:"

    /** uid -> 版本号 */
    private val byUid = ConcurrentHashMap<Int, Int>()

    /** 包名 -> 版本号（供白名单等按包名查询的界面使用） */
    private val byPackage = ConcurrentHashMap<String, Int>()

    @Volatile
    private var prefs: SharedPreferences? = null

    /**
     * 由 Provider 尽早调用：装载已落盘的登记表。
     * Provider 是 directBootAware，未解锁时用设备保护存储。
     */
    fun init(context: Context) {
        if (prefs != null) return
        val app = context.applicationContext
        val store = runCatching {
            val storage = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                app.createDeviceProtectedStorageContext()
            } else {
                app
            }
            storage.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        }.getOrDefault(null) ?: return
        prefs = store
        val pm = app.packageManager
        store.all.forEach { (key, value) ->
            if (value !is Int) return@forEach
            when {
                key.startsWith(UID_PREFIX) -> {
                    val uid = key.removePrefix(UID_PREFIX).toIntOrNull() ?: return@forEach
                    val recorded = store.getString("$UID_PKG_PREFIX$uid", null)
                    val actual = runCatching { pm.getPackagesForUid(uid)?.toList() }.getOrNull()
                    if (recorded != null && actual != null && recorded !in actual) {
                        store.edit()
                            .remove(key)
                            .remove("$UID_PKG_PREFIX$uid")
                            .apply()
                        return@forEach
                    }
                    byUid[uid] = value
                }
                key.startsWith(PKG_PREFIX) ->
                    byPackage[key.removePrefix(PKG_PREFIX)] = value
            }
        }
    }

    /**
     * 登记一次上报。
     * @param uid 调用方 uid，由 Binder.getCallingUid() 取得，不取信自报
     * @param version 客户端上报的版本号；小于等于 0 视同未上报（Legacy）
     * @param packageNames 该 uid 对应的包名，可为空
     */
    fun report(uid: Int, version: Int, packageNames: Collection<String> = emptyList()) {
        val normalized = if (version > 0) version else LEGACY
        byUid[uid] = normalized
        val store = prefs
        val edit = store?.edit()
        edit?.putInt("$UID_PREFIX$uid", normalized)
        packageNames.forEach { pkg ->
            if (pkg.isEmpty()) return@forEach
            byPackage[pkg] = normalized
            edit?.putInt("$PKG_PREFIX$pkg", normalized)
        }
        packageNames.firstOrNull { it.isNotEmpty() }?.let { pkg ->
            edit?.putString("$UID_PKG_PREFIX$uid", pkg)
        }
        edit?.apply()
    }

    fun of(uid: Int): Int = byUid[uid] ?: LEGACY

    fun ofPackage(packageName: String): Int = byPackage[packageName] ?: LEGACY

    fun isModern(version: Int): Boolean = version > 0

    fun typeLabel(version: Int): String = if (isModern(version)) "Modern" else "Legacy"

    fun apiLabel(version: Int): String = if (isModern(version)) "API $version" else ""

    fun label(version: Int): String =
        if (isModern(version)) apiLabel(version) else typeLabel(version)
}
