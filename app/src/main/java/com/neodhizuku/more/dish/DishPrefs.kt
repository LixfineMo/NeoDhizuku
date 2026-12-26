package com.neodhizuku.more.dish

import android.content.Context
import androidx.core.content.edit
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * dish 自己的少量开关。终端注册与授权状态仍走 AppRepo / SettingsRepo，
 * 这里只放控制台独有的几项，避免把无关字段塞进共享设置接口。
 */
object DishPrefs : KoinComponent {
    private const val FILE = "dish_prefs"
    private val context by inject<Context>()

    private val prefs by lazy {
        val deviceProtected = runCatching {
            context.createDeviceProtectedStorageContext()
        }.getOrDefault(context)
        runCatching { deviceProtected.getSharedPreferences(FILE, Context.MODE_PRIVATE) }
            .getOrDefault(context.getSharedPreferences(FILE, Context.MODE_PRIVATE))
    }

    /** 控制台总开关，默认开启，与「启用 Dhizuku」相互独立。 */
    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit { putBoolean("enabled", value) }

    /** 危险命令开关，默认开启（终端本来就是用来执行设备所有者命令的）。 */
    var dangerousEnabled: Boolean
        get() = prefs.getBoolean("dangerous_enabled", true)
        set(value) = prefs.edit { putBoolean("dangerous_enabled", value) }

    /** 取消命令队列上限，默认关闭。 */
    var unlimitedRequests: Boolean
        get() = prefs.getBoolean("unlimited_requests", false)
        set(value) = prefs.edit { putBoolean("unlimited_requests", value) }

    /** 应用管理页与授权弹窗里给终端名加 (dish) 标记，默认开启。 */
    var showLabel: Boolean
        get() = prefs.getBoolean("show_label", true)
        set(value) = prefs.edit { putBoolean("show_label", value) }
}
