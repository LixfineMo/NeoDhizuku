package com.neodhizuku.more.data.common.util

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.server.DhizukuState
import com.rosan.dhizuku.api.Dhizuku
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.TimeUnit

/**
 * 用所有者权限开启本机 ADB TCP 端口。
 * 只处理端口属性写入、adbd 重启与端口探测，不含回连握手与常驻服务启动。
 */
object AdbTcpLauncher {

    const val MIN_PORT = 1
    const val MAX_PORT = 65535
    const val DEFAULT_PORT = 5555

    private const val PREFS = "adb_tcp"
    private const val KEY_PORT = "port"
    private const val PROP_PORT = "service.adb.tcp.port"
    private const val PROP_PERSIST_PORT = "persist.adb.tcp.port"
    private const val PROBE_ATTEMPTS = 10
    private const val PROBE_INTERVAL_MS = 500L
    private const val EXEC_TIMEOUT_SECONDS = 15L

    /** 本机命令的备用执行通道。 */
    enum class Channel { DHIZUKU, NONE }

    /** 环境准备状态。 */
    enum class Readiness { EXECUTABLE, PROXY, UNAVAILABLE }

    data class Env(
        val isDeviceOwner: Boolean,
        val isProfileOwner: Boolean,
        val sdk: Int,
        val adbEnabled: String,
        val currentPort: Int,
        val persistPort: Int,
        val canReadProp: Boolean,
        val canWriteProp: Boolean,
        val channel: Channel,
        /** 其他所有者的 Dhizuku-server 已授权本应用代理执行。 */
        val proxyOwner: Boolean = false
    ) {
        val isOwner: Boolean get() = isDeviceOwner || isProfileOwner
        /** 属性未预设时，需要一次引导写入端口值。 */
        val needBootstrap: Boolean get() = currentPort <= 0
        val readiness: Readiness
            get() = when {
                !isOwner && proxyOwner -> Readiness.PROXY
                isOwner && (currentPort > 0 || canWriteProp || channel != Channel.NONE) ->
                    Readiness.EXECUTABLE
                else -> Readiness.UNAVAILABLE
            }
        val executable: Boolean get() = readiness != Readiness.UNAVAILABLE
    }

    /** detail 逐行记录每一步结果，供界面直接展示。 */
    data class RunResult(val success: Boolean, val detail: String)

    fun port(context: Context): Int {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_PORT, DEFAULT_PORT)
        return if (saved in MIN_PORT..MAX_PORT) saved else DEFAULT_PORT
    }

    fun setPort(context: Context, value: Int) {
        if (value !in MIN_PORT..MAX_PORT) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit {
            putInt(KEY_PORT, value)
        }
    }

    private fun getProp(key: String): String = runCatching {
        Class.forName("android.os.SystemProperties")
            .getDeclaredMethod("get", String::class.java)
            .invoke(null, key) as? String ?: ""
    }.getOrDefault("")

    private fun setProp(key: String, value: String) {
        Class.forName("android.os.SystemProperties")
            .getDeclaredMethod("set", String::class.java, String::class.java)
            .invoke(null, key, value)
    }

    private fun intProp(key: String): Int = getProp(key).trim().toIntOrNull() ?: -1

    private fun detectChannel(context: Context): Channel =
        if (runCatching { Dhizuku.init(context) }.getOrDefault(false)) {
            Channel.DHIZUKU
        } else {
            Channel.NONE
        }

    /** 当前所有者不是本应用，但它的 Dhizuku-server 已把执行权限代理过来。 */
    suspend fun hasProxyOwner(context: Context): Boolean = withContext(Dispatchers.IO) {
        detectProxyOwner(context.applicationContext)
    }

    private fun detectProxyOwner(context: Context): Boolean = runCatching {
        val owner = Dhizuku.getOwnerComponent(context) ?: return false
        owner.packageName != context.packageName && Dhizuku.init(context)
    }.getOrDefault(false)

    private fun drainAsync(stream: InputStream) {
        Thread {
            runCatching { stream.bufferedReader().use { it.readText() } }
        }.apply { isDaemon = true }.start()
    }

    /** 备用执行通道：其他所有者的 Dhizuku-server 代理。 */
    private suspend fun execElevated(context: Context, script: String): Boolean =
        withContext(Dispatchers.IO) {
            when (detectChannel(context)) {
                Channel.DHIZUKU -> if (!runCatching { Dhizuku.init(context) }.getOrDefault(false)) {
                    false
                } else {
                    runCatching {
                        val process = Dhizuku.newProcess(arrayOf("sh", "-c", script), null, null)
                        drainAsync(process.inputStream)
                        drainAsync(process.errorStream)
                        val done = process.waitFor(EXEC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                        if (!done) runCatching { process.destroy() }
                        done && runCatching { process.exitValue() }.getOrDefault(-1) == 0
                    }.getOrDefault(false)
                }

                Channel.NONE -> false
            }
        }

    private suspend fun probePort(port: Int): Boolean {
        repeat(PROBE_ATTEMPTS) { index ->
            val ok = runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress("127.0.0.1", port), 250)
                }
                true
            }.getOrDefault(false)
            if (ok) return true
            if (index < PROBE_ATTEMPTS - 1) delay(PROBE_INTERVAL_MS)
        }
        return false
    }

    /**
     * 读取环境信息。写属性探测只把当前值原样写回，不改变生效端口。
     */
    suspend fun env(context: Context): Env = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val state = DhizukuState.state
        val current = intProp(PROP_PORT)
        val persist = intProp(PROP_PERSIST_PORT)
        val canRead = runCatching {
            Class.forName("android.os.SystemProperties")
                .getDeclaredMethod("get", String::class.java)
            true
        }.getOrDefault(false)
        val canWrite = canRead && runCatching {
            val setter = Class.forName("android.os.SystemProperties")
                .getDeclaredMethod("set", String::class.java, String::class.java)
            if (current > 0) setter.invoke(null, PROP_PORT, current.toString())
            true
        }.getOrDefault(false)
        val adbEnabled = runCatching {
            Settings.Global.getString(app.contentResolver, Settings.Global.ADB_ENABLED)
        }.getOrDefault(null) ?: "-"
        Env(
            isDeviceOwner = state.isDeviceOwner,
            isProfileOwner = state.isProfileOwner,
            sdk = Build.VERSION.SDK_INT,
            adbEnabled = adbEnabled,
            currentPort = current,
            persistPort = persist,
            canReadProp = canRead,
            canWriteProp = canWrite,
            channel = detectChannel(app),
            proxyOwner = detectProxyOwner(app)
        )
    }

    suspend fun run(context: Context, port: Int): RunResult {
        if (port !in MIN_PORT..MAX_PORT) return RunResult(false, "invalid port")
        return withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val log = mutableListOf<String>()
            val state = DhizukuState.state
            val proxy = !state.isOwner &&
                detectProxyOwner(app) && detectChannel(app) == Channel.DHIZUKU
            if (!state.isOwner && !proxy) {
                log += "owner=false"
                NeoLog.w(NeoLog.ACTIVATE) { "ADB-TCP: 当前不是所有者身份" }
                return@withContext RunResult(false, log.joinToString("\n"))
            }

            val dpm = if (state.isOwner) {
                app.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
            } else null
            val admin = DhizukuState.admin

            suspend fun putGlobal(key: String, value: String): Boolean {
                val ok = if (dpm != null) {
                    runCatching {
                        dpm.setGlobalSetting(admin, key, value)
                        true
                    }.getOrDefault(false)
                } else {
                    execElevated(app, "settings put global $key $value")
                }
                log += "setGlobal $key=$value -> $ok"
                return ok
            }

            val current = intProp(PROP_PORT)
            log += "getprop $PROP_PORT=${if (current > 0) current else "unset"}"

            val propReady = if (current == port) {
                log += "port preset -> true"
                true
            } else if (runCatching {
                    setProp(PROP_PORT, port.toString())
                    true
                }.getOrDefault(false)) {
                log += "setprop $PROP_PORT=$port -> true"
                true
            } else {
                val ok = execElevated(app, "setprop $PROP_PORT $port")
                log += "setprop via fallback channel -> $ok"
                ok
            }
            if (!propReady) {
                log += "bootstrap required: port property unset and no write channel"
                log += "connect USB once or use proxy execution"
                NeoLog.w(NeoLog.ACTIVATE) { "ADB-TCP: 端口属性为空且无写入通道" }
                return@withContext RunResult(false, log.joinToString("\n"))
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                putGlobal("adb_wifi_enabled", "1")
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                putGlobal("adb_allowed_connection_time", Int.MAX_VALUE.toString())
            }

            val restarted = if (dpm != null) {
                val off = putGlobal(Settings.Global.ADB_ENABLED, "0")
                delay(250L)
                val on = putGlobal(Settings.Global.ADB_ENABLED, "1")
                off && on
            } else {
                val ok = execElevated(
                    app,
                    "settings put global ${Settings.Global.ADB_ENABLED} 0; " +
                        "settings put global ${Settings.Global.ADB_ENABLED} 1"
                )
                log += "adb_enabled 0->1 via proxy -> $ok"
                ok
            }
            log += "request adbd restart via adb_enabled 0->1 -> $restarted"

            val live = probePort(port)
            log += "probe 127.0.0.1:$port -> $live"
            if (!live) {
                log += "adbd is not listening on $port (property set, daemon not restarted)"
            }
            log += "getprop $PROP_PORT=${intProp(PROP_PORT)}"
            NeoLog.i(NeoLog.ACTIVATE) {
                "ADB-TCP: port=$port live=$live restarted=$restarted detail=${log.joinToString(" | ")}"
            }
            RunResult(live, log.joinToString("\n"))
        }
    }
}
