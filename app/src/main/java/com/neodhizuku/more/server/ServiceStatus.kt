package com.neodhizuku.more.server

import android.os.SystemClock
import androidx.compose.runtime.getValue
import com.neodhizuku.more.NeoLog
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * 服务运行状态（首页右侧两张卡的数据源）。
 * 两个字段：
 * - `authorizedCount`：已授权且未拉黑的应用数量
 * - `startElapsedRealtime`：DaemonService 本次启动的 elapsedRealtime 基准。
 *   服务被杀掉重启后由 DaemonService.onCreate 重新写入，运行时间归零重算，
 *   不跨次累计。
 * 用 SystemClock.elapsedRealtime() 而非 System.currentTimeMillis()，
 * 避免用户改系统时间导致显示负数或跳变。
 */
data object ServiceStatus {

    var authorizedCount by mutableStateOf(0)
        private set

    /** < 0 表示服务当前未运行 */
    var startElapsedRealtime by mutableLongStateOf(-1L)
        private set

    fun markStarted() {
        startElapsedRealtime = SystemClock.elapsedRealtime()
        NeoLog.i(NeoLog.DAEMON) { "ServiceStatus: 已启动，计时归零" }
    }

    fun markStopped() {
        startElapsedRealtime = -1L
        NeoLog.i(NeoLog.DAEMON) { "ServiceStatus: 已停止" }
    }

    fun updateAuthorizedCount(count: Int) {
        authorizedCount = count
    }

    fun setDebugValues(count: Int? = null, startElapsed: Long? = null) {
        count?.let { authorizedCount = it }
        startElapsed?.let { startElapsedRealtime = it }
    }

    fun isRunning(): Boolean = startElapsedRealtime >= 0L

    fun uptimeMillis(): Long {
        val start = startElapsedRealtime
        if (start < 0) return -1L
        return SystemClock.elapsedRealtime() - start
    }

    fun formatUptime(millis: Long): String {
        if (millis < 0) return "00:00:00"
        val totalSeconds = millis / 1000
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return String.format("%02d:%02d:%02d", hours, minutes, seconds)
    }
}
