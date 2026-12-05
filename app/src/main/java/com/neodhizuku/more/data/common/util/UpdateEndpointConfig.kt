package com.neodhizuku.more.data.common.util

import android.content.Context
import android.os.Build
import com.neodhizuku.more.NeoDhizuku
import org.json.JSONObject
import java.io.File

/**
 * 官方源内置域名的配置。
 * 更新默认走 GitHub Releases，内置域名不再自动探测；只有显式开启
 * autoResolve 时才按候选列表选点。
 * 内存覆盖值供调试页「实时参数」即时改写，私有文件供「服务配置文件」长期保存。
 */
object UpdateEndpointConfig {

    const val FILE_NAME = "update_endpoint.json"
    const val DEFAULT_HOST = "neodhizuku.dynv6.net"

    private const val KEY_HOST = "built_in_host"
    private const val KEY_AUTO = "auto_resolve"

    @Volatile
    private var fileHost: String = DEFAULT_HOST

    @Volatile
    private var fileAutoResolve: Boolean = false

    @Volatile
    private var runtimeHost: String? = null

    @Volatile
    private var runtimeAutoResolve: Boolean? = null

    private fun target(context: Context): File {
        val base = if (NeoDhizuku.on(NeoDhizuku.FixDbDowngradeAndDeStorage)
            && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N
            && !context.isDeviceProtectedStorage
        ) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        return File(base.filesDir, FILE_NAME)
    }

    fun init(context: Context) = reload(context)

    fun reload(context: Context) {
        runCatching {
            val file = target(context)
            if (!file.exists()) {
                fileHost = DEFAULT_HOST
                fileAutoResolve = false
                return@runCatching
            }
            val root = JSONObject(file.readText())
            fileHost = root.optString(KEY_HOST, DEFAULT_HOST).ifBlank { DEFAULT_HOST }
            fileAutoResolve = root.optBoolean(KEY_AUTO, false)
        }.onFailure {
            fileHost = DEFAULT_HOST
            fileAutoResolve = false
        }
    }

    fun effectiveHost(): String = runtimeHost?.takeIf { it.isNotBlank() } ?: fileHost

    fun effectiveAutoResolve(): Boolean = runtimeAutoResolve ?: fileAutoResolve

    fun fileHost(): String = fileHost

    fun fileAutoResolve(): Boolean = fileAutoResolve

    fun runtimeHost(): String = runtimeHost.orEmpty()

    fun runtimeAutoResolve(): String = runtimeAutoResolve?.toString() ?: "auto"

    fun configPath(context: Context): String = target(context).absolutePath

    /** 自动解析开启时的候选顺序，配置域名优先。 */
    fun hosts(): List<String> {
        val h = effectiveHost()
        return if (h.isBlank()) {
            UpdateLinks.OFFICIAL_HOSTS
        } else {
            listOf(h) + UpdateLinks.OFFICIAL_HOSTS.filter { !it.equals(h, ignoreCase = true) }
        }
    }

    fun setRuntimeHost(raw: String) {
        runtimeHost = raw.trim()
    }

    fun setRuntimeAutoResolve(raw: String) {
        runtimeAutoResolve = when (raw.trim().lowercase()) {
            "true", "1", "on" -> true
            "false", "0", "off" -> false
            else -> null
        }
    }

    fun clearRuntime() {
        runtimeHost = null
        runtimeAutoResolve = null
    }

    fun setFileHost(context: Context, raw: String) {
        fileHost = raw.trim().ifBlank { DEFAULT_HOST }
        save(context)
    }

    fun setFileAutoResolve(context: Context, value: Boolean) {
        fileAutoResolve = value
        save(context)
    }

    private fun save(context: Context) {
        runCatching {
            val file = target(context)
            val root = JSONObject()
                .put(KEY_HOST, fileHost)
                .put(KEY_AUTO, fileAutoResolve)
            val parent = file.parentFile ?: return@runCatching
            if (!parent.exists()) parent.mkdirs()
            val tmp = File(parent, "$FILE_NAME.tmp")
            tmp.writeText(root.toString())
            if (!tmp.renameTo(file)) {
                file.writeText(root.toString())
                tmp.delete()
            }
            Unit
        }
    }
}
