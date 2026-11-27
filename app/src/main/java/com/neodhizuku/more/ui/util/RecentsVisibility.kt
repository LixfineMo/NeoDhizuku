package com.neodhizuku.more.ui.util

import android.app.ActivityManager
import android.content.Context
import com.neodhizuku.more.NeoLog

/**
 * RecentsVisibility
 * (context, exclude)
 * 控制本应用任务是否出现在最近任务列表
 * manifest 属性在编译期固定，运行时改用 AppTask.setExcludeFromRecents（API 21+）
 */
object RecentsVisibility {

    fun apply(context: Context, exclude: Boolean) {
        val am = runCatching {
            context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        }.getOrNull()
        if (am == null) {
            NeoLog.w(NeoLog.THEME) { "recents: 取不到 ActivityManager" }
            return
        }

        val tasks = runCatching { am.appTasks }.getOrNull().orEmpty()
        if (tasks.isEmpty()) {
            NeoLog.d(NeoLog.THEME) { "recents: 无任务可设置（exclude=$exclude）" }
            return
        }

        var applied = 0
        tasks.forEach { task ->
            runCatching {
                task.setExcludeFromRecents(exclude)
                applied++
            }
        }
        NeoLog.d(NeoLog.THEME) { "recents: exclude=$exclude 生效 $applied/${tasks.size}" }
    }
}
