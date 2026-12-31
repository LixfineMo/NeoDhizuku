package com.neodhizuku.more.server

import android.app.Activity
import android.app.Application
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import com.neodhizuku.more.NeoLog

/**
 * 设备所有者会长期后台驻留：界面退出后内存里的日志缓存没有机会释放。
 * 退到后台超过阈值就清一次内存日志，数据库里的持久化记录不受影响。
 */
object BackgroundLogCleaner {
    /** 后台驻留阈值 */
    private const val BACKGROUND_CLEAR_MS = 30 * 60 * 1000L

    private val handler = Handler(Looper.getMainLooper())
    private val clearTask = Runnable { clearMemoryLogs() }

    @Volatile
    private var started = 0

    @Volatile
    private var installed = false

    fun install(app: Application) {
        if (installed) return
        installed = true
        app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                if (started++ == 0) {
                    handler.removeCallbacks(clearTask)
                    NeoLog.d(NeoLog.BOOT) { "回到前台，取消后台日志清理" }
                }
            }

            override fun onActivityStopped(activity: Activity) {
                if (started > 0) started--
                if (started == 0) {
                    handler.removeCallbacks(clearTask)
                    handler.postDelayed(clearTask, BACKGROUND_CLEAR_MS)
                    NeoLog.d(NeoLog.BOOT) { "进入后台，安排日志内存清理" }
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun clearMemoryLogs() {
        NeoLog.clearMemory()
        AuditLogStore.clear()
        LogMemoryEpoch.requestClear()
        com.neodhizuku.more.ui.theme.AppIconCache.maybeClearIfStale()
        NeoLog.i(NeoLog.BOOT) { "后台驻留过久，已释放内存日志缓存" }
    }
}
