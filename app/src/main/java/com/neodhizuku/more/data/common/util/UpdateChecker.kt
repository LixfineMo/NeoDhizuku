package com.neodhizuku.more.data.common.util

import com.neodhizuku.more.BuildConfig
import com.neodhizuku.more.NeoLog

import org.json.JSONArray
import org.json.JSONObject

import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL

/**
 * 更新检测。
 * 清单里同时给出 **release / beta / alpha 三个通道**，每个通道一份完整的版本信息。
 * 这样没开"获取内测版"的用户也能正常拿到最新的 Release —— 单一版本的清单
 * 一旦仓库上挂的是 alpha，普通用户就永远被挡在门外。
 * 通道缺失时按下面的顺序退回：
 *   1. `channels` 对象里带 release / beta / alpha 三个键
 *   2. 顶层直接带 release / beta / alpha 三个键
 *   3. 兼容格式：顶层只有一个版本，靠 isAlpha / isBeta 标记判断属于哪个通道
 */
object UpdateLinks {

    /** 官方端口。四个域名共用。 */
    const val OFFICIAL_PORT: Int = 9000

    /** 官方服务器是明文 HTTP，需要配合"允许不安全的链接"。 */
    const val OFFICIAL_SCHEME: String = "http"

    /**
     * 官方服务器的候选域名。
     * 都是免费解析，随时可能挂掉，所以按顺序试，能连通的记下来下次直接用，
     * 全部不通才回到第一个 —— 这样换域名不用改代码，改这个列表就行。
     */
    val OFFICIAL_HOSTS: List<String> = listOf(
        "neodhizuku.dynv6.net",
        "neodhizuku.v6.navy",
        "neodhizuku.dns.army",
        "neodhizuku.v6.rocks"
    )

    /** 默认基址，取第一个候选域名。 */
    val OFFICIAL_BASE_DEFAULT: String =
        "$OFFICIAL_SCHEME://${OFFICIAL_HOSTS.first()}:$OFFICIAL_PORT"

    /**
     * 官方服务器的版本清单路径。
     * Build 信息也在同一个文件里（`build` 节点），与版本清单共用一个地址 ——
     * 客户端和服务端都只认这一个地址，改地址时不会漏改第二处。
     */
    const val OFFICIAL_VERSION_PATH: String = "/update.json"

    /** GitHub 仓库里的版本清单（保留兼容；当前优先走 [GITHUB_RELEASE_API]） */
    const val GITHUB_VERSION_JSON: String =
        "https://raw.githubusercontent.com/LixfineMo/NeoDhizuku/refs/heads/master/Update/verson.json"

    /** GitHub Releases API：与 KernelSU 同源，取最新 release 的 tag / assets / body */
    const val GITHUB_RELEASE_API: String =
        "https://api.github.com/repos/LixfineMo/NeoDhizuku/releases/latest"

    /** 清单里没有下载地址时退回仓库主页 */
    const val REPO_HOME: String = "https://github.com/LixfineMo/NeoDhizuku"

    /** GitHub 源出现在更新来源选择列表里 */
    const val GITHUB_ENABLED: Boolean = true
}

/** 更新拉取来源。 */
enum class UpdateSource(val key: String) {
    /** 自建服务器，明文 HTTP，需配合 [UpdateConfig.allowInsecure] */
    Official("official"),

    /** GitHub Releases API */
    GitHub("github"),

    /** 用户自己填的地址 */
    Custom("custom");

    companion object {
        fun of(key: String?): UpdateSource =
            entries.firstOrNull { it.key == key } ?: Official

        /** 界面上实际列出的来源，受 [UpdateLinks.GITHUB_ENABLED] 控制。 */
        val visible: List<UpdateSource>
            get() = entries.filter { it != GitHub || UpdateLinks.GITHUB_ENABLED }
    }
}

/** 一次检测用的全部配置。 */
data class UpdateConfig(
    val source: UpdateSource = UpdateSource.Official,
    val allowInsecure: Boolean = false,
    val customUrl: String = "",
    val officialBase: String = UpdateLinks.OFFICIAL_BASE_DEFAULT,
    /** 上次连通的官方域名；空表示还没探测过 */
    val officialHost: String = "",
    val timeoutMs: Int = DEFAULT_TIMEOUT_MS
) {
    companion object {
        const val DEFAULT_TIMEOUT_MS = 8_000
    }

    /** 按来源算出最终地址；版本清单与 Build 都走它。 */
    val versionJsonUrl: String
        get() = when (source) {
            UpdateSource.GitHub -> UpdateLinks.GITHUB_RELEASE_API
            UpdateSource.Custom -> UrlUtil.withDefaultPath(customUrl)
            UpdateSource.Official -> UrlUtil.withDefaultPath(officialBase)
        }
}

/** 地址处理。 */
object UrlUtil {

    fun hostOf(raw: String): String {
        val s = raw.trim()
        if (s.isBlank()) return ""
        val noScheme = if (s.contains("://")) s.substringAfter("://") else s
        val hostPart = noScheme.substringBefore('/')
        // [::1]:9000 这种 IPv6 带端口的写法要留着方括号里的内容
        return if (hostPart.startsWith("[")) {
            hostPart.substringAfter("[").substringBefore("]")
        } else {
            hostPart.substringBefore(':')
        }
    }

    fun baseOf(host: String, port: Int = UpdateLinks.OFFICIAL_PORT): String {
        val h = host.trim().trim('[', ']')
        if (h.isBlank()) return ""
        val wrapped = if (h.contains(':')) "[$h]" else h
        return "${UpdateLinks.OFFICIAL_SCHEME}://$wrapped:$port"
    }

    fun withDefaultPath(
        raw: String,
        path: String = UpdateLinks.OFFICIAL_VERSION_PATH
    ): String {
        var s = raw.trim()
        if (s.isBlank()) return ""
        if (!s.contains("://")) s = "${UpdateLinks.OFFICIAL_SCHEME}://$s"
        val noScheme = s.substringAfter("://")
        val tail = noScheme.substringAfter('/', "")
        if (tail.isEmpty()) return s.trimEnd('/') + path
        return s
    }

    fun absolute(url: String, base: String): String {
        val u = url.trim()
        if (u.isBlank()) return ""
        if (u.startsWith("http://", true) || u.startsWith("https://", true)) return u
        val b = base.trim().trimEnd('/')
        if (b.isBlank()) return u
        return if (u.startsWith("/")) b + u else "$b/$u"
    }
}

/** 官方服务器选点：记住上次连通的域名，不通了才重新试一遍。 */
object OfficialEndpoint {

    /** 进程内缓存，避免一次会话里反复探测。 */
    @Volatile
    private var cached: String = ""

    /** 探测超时，比清单读取短得多，只判断端口通不通。 */
    private const val PROBE_TIMEOUT_MS = 1_500

    fun remember(host: String) {
        if (host.isNotBlank()) cached = host.trim()
    }

    fun forget() {
        cached = ""
    }

    fun debugCachedHost(): String = cached

    fun setDebugCachedHost(host: String) {
        cached = host.trim()
    }

    fun probe(host: String, port: Int = UpdateLinks.OFFICIAL_PORT): Boolean {
        val h = host.trim().trim('[', ']')
        if (h.isBlank()) return false
        return runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(h, port), PROBE_TIMEOUT_MS)
                true
            }
        }.getOrDefault(false)
    }

    fun resolve(
        savedHost: String,
        port: Int = UpdateLinks.OFFICIAL_PORT,
        onPicked: (String) -> Unit = {}
    ): String {
        if (!UpdateEndpointConfig.effectiveAutoResolve()) {
            val fixed = UpdateEndpointConfig.effectiveHost()
            if (fixed.isNotBlank()) {
                cached = fixed
                onPicked(fixed)
                return fixed
            }
        }
        val order = ArrayList<String>(UpdateEndpointConfig.hosts().size + 2)
        if (cached.isNotBlank()) order.add(cached)
        if (savedHost.isNotBlank()) order.add(savedHost.trim())
        for (host in UpdateEndpointConfig.hosts()) order.add(host)

        val seen = HashSet<String>()
        for (host in order) {
            val h = host.trim()
            if (h.isBlank() || !seen.add(h.lowercase())) continue
            if (!probe(h, port)) {
                NeoLog.d(NeoLog.UI) { "更新：域名不通 $h" }
                continue
            }
            if (h != cached) {
                cached = h
                onPicked(h)
            }
            NeoLog.i(NeoLog.UI) { "更新：已选定官方域名 $h" }
            return h
        }
        NeoLog.w(NeoLog.UI) { "更新：所有官方域名都不通" }
        return UpdateEndpointConfig.effectiveHost()
            .ifBlank { UpdateLinks.OFFICIAL_HOSTS.first() }
    }
}

/** 发布通道。 */
enum class UpdateChannel(val key: String) {
    Release("release"),
    Beta("beta"),
    Alpha("alpha");

    companion object {
        fun of(key: String?): UpdateChannel? =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) }
    }
}

/** 单个通道的版本信息。 */
data class UpdateInfo(
    val version: String,
    val versionCode: Int,
    val apkUrl: String,
    val changelogUrl: String,
    val isAlpha: Boolean,
    val isBeta: Boolean,
    val isGrayRelease: Boolean,
    val channel: UpdateChannel = when {
        isAlpha -> UpdateChannel.Alpha
        isBeta -> UpdateChannel.Beta
        else -> UpdateChannel.Release
    },
    /** 构建日期，形如 20261010；用于 Build 通道比较，无则为 0 */
    val date: Int = 0,
    /** 清单里的"最新版本链接"，下载地址为空时退回它 */
    val latestUrl: String = "",
    /** GitHub Release 的 body 直接内联，不必再发一次网络请求 */
    val inlineChangelog: String = ""
) {
    /** 非正式版本：alpha、beta 与灰度都算。 */
    val isPreRelease: Boolean get() = isAlpha || isBeta || isGrayRelease

    /** 实际可用的下载地址。 */
    val downloadUrl: String get() = apkUrl.ifBlank { latestUrl }
}

/** 一次拉到的完整清单。 */
data class UpdateManifest(
    val channels: Map<UpdateChannel, UpdateInfo>,
    val latestUrl: String,
    /** GitHub Release 没有可信的 versionCode，按版本名比较 */
    val versionBased: Boolean = false
) {
    fun get(channel: UpdateChannel): UpdateInfo? = channels[channel]
}

/** 一次检测的结果。 */
sealed interface UpdateResult {

    /** 当前已是最新 */
    data object UpToDate : UpdateResult

    /** 有可用更新 */
    data class Available(val info: UpdateInfo, val changelog: String) : UpdateResult

    /** 存在更新但被灰度开关挡下了 */
    data class PreReleaseBlocked(val info: UpdateInfo) : UpdateResult

    /** 取不到清单或解析失败 */
    data class Failed(val reason: String?) : UpdateResult
}

/** Build 索引里的一条。 */
data class BuildEntry(
    val date: Int,
    val version: String,
    val versionCode: Int,
    val apkUrl: String
)

/** 拉取 Build 索引的结果。 */
sealed interface BuildResult {
    data class Found(val latest: BuildEntry, val total: Int) : BuildResult
    data class Failed(val reason: String?) : BuildResult
}

object UpdateChecker {

    fun fetch(
        config: UpdateConfig,
        onHostPicked: (String) -> Unit = {}
    ): UpdateManifest? = runCatching {
        val resolved = resolveOfficial(config, onHostPicked)
        if (resolved.source == UpdateSource.GitHub) {
            return fetchGitHubManifest(resolved)
        }
        val url = resolved.versionJsonUrl
        if (url.isBlank()) {
            NeoLog.w(NeoLog.UI) { "更新：清单地址为空" }
            return null
        }
        if (!isUrlAllowed(url, resolved.allowInsecure)) {
            NeoLog.w(NeoLog.UI) { "更新：已拒绝不安全的地址 $url" }
            return null
        }
        NeoLog.i(NeoLog.UI) { "更新：拉取清单 $url" }
        val text = getText(url, resolved.timeoutMs) ?: return null
        parseManifest(JSONObject(text), linkBaseOf(resolved))
    }.onFailure {
        NeoLog.w(NeoLog.UI) { "更新：读取版本清单失败：${it.message}" }
    }.getOrNull()

    /**
     * GitHub Releases：仿 KernelSU 的 checkNewVersion，直接读 /releases/latest。
     * tag_name 作版本名，assets 里的 apk 作下载地址，body 直接当更新日志，
     * 不依赖仓库里的版本清单文件，也不经过任何自建服务器。
     */
    private fun fetchGitHubManifest(config: UpdateConfig): UpdateManifest? {
        val url = config.versionJsonUrl
        if (!isUrlAllowed(url, config.allowInsecure)) return null
        NeoLog.i(NeoLog.UI) { "更新：拉取 GitHub Release $url" }
        val text = getText(url, config.timeoutMs) ?: return null
        val json = JSONObject(text)
        if (json.optBoolean("draft", false)) return null

        val tag = json.optString("tag_name").trim()
            .ifBlank { json.optString("name").trim() }
        val version = tag.removePrefix("v").removePrefix("V").ifBlank { tag }
        val htmlUrl = json.optString("html_url").trim()
        val body = json.optString("body").trim()
        val prerelease = json.optBoolean("prerelease", false)

        var apkUrl = ""
        var versionCode = 0
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            var bestCode = 0
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name").trim()
                if (!name.endsWith(".apk", ignoreCase = true)) continue
                val code = githubVersionCode(name, tag)
                if (code >= bestCode) {
                    bestCode = code
                    apkUrl = asset.optString("browser_download_url").trim()
                }
            }
            versionCode = bestCode
        }
        if (versionCode <= 0) versionCode = githubVersionCode(tag, tag)
        if (apkUrl.isBlank()) apkUrl = htmlUrl.ifBlank { UpdateLinks.REPO_HOME }

        val info = UpdateInfo(
            version = version,
            versionCode = versionCode,
            apkUrl = apkUrl,
            changelogUrl = "",
            isAlpha = false,
            isBeta = prerelease,
            isGrayRelease = false,
            channel = UpdateChannel.Release,
            date = 0,
            latestUrl = htmlUrl,
            inlineChangelog = body
        )
        return UpdateManifest(
            channels = linkedMapOf(UpdateChannel.Release to info),
            latestUrl = htmlUrl,
            versionBased = true
        )
    }

    /** 只认明确标注的 versionCode；语义版本 tag 交给版本名比较，不硬凑数字 */
    private fun githubVersionCode(name: String, tag: String): Int {
        val patterns = listOf(
            Regex("""[-_](\d+)\.apk$""", RegexOption.IGNORE_CASE),
            Regex("""(?:versionCode|code)[=_-]?(\d+)""", RegexOption.IGNORE_CASE),
            Regex("""[-_](\d+)[-_]""")
        )
        for (re in patterns) {
            val v = re.find(name)?.groupValues?.get(1)?.toIntOrNull()
            if (v != null && v > 0) return v
        }
        val explicit = Regex("""(?:versionCode|code)[=_-]?(\d+)""", RegexOption.IGNORE_CASE)
            .find(tag)?.groupValues?.get(1)?.toIntOrNull()
        return if (explicit != null && explicit > 0) explicit else 0
    }

    fun fetchChangelog(url: String, config: UpdateConfig): String {
        if (url.isBlank()) return ""
        if (!isUrlAllowed(url, config.allowInsecure)) return ""
        return runCatching { getText(url, config.timeoutMs).orEmpty() }
            .onFailure {
                NeoLog.w(NeoLog.UI) { "更新：读取更新日志失败：${it.message}" }
            }
            .getOrDefault("")
    }

    /**
     * 与本地版本比对。
     * 未开非正式版时只看 Release 通道；开了之后在三个通道里挑 versionCode 最大的那个。
     * @param currentCode 本地 versionCode
     * @param allowPreRelease 是否把非正式版本也算作可更新
     */
    fun compare(
        manifest: UpdateManifest?,
        currentCode: Int,
        allowPreRelease: Boolean,
        config: UpdateConfig = UpdateConfig()
    ): UpdateResult {
        if (manifest == null) return UpdateResult.Failed(null)

        val pool = if (allowPreRelease) {
            listOf(UpdateChannel.Release, UpdateChannel.Beta, UpdateChannel.Alpha)
        } else {
            listOf(UpdateChannel.Release)
        }

        fun newer(info: UpdateInfo): Boolean =
            isNewer(info, currentCode, manifest.versionBased)

        val candidates = pool.mapNotNull { manifest.get(it) }
            .filter { newer(it) }
        if (candidates.isEmpty()) {
            // 三个通道都没有比本地新的版本时，非正式通道的新版仍记录为被挡下
            val blocked = manifest.channels
                .filterKeys { it != UpdateChannel.Release }
                .values
                .filter { newer(it) }
                .maxByOrNull { it.versionCode }
            return if (blocked != null && !allowPreRelease) {
                UpdateResult.PreReleaseBlocked(blocked)
            } else {
                UpdateResult.UpToDate
            }
        }

        val best = candidates.maxBy { it.versionCode }
        if (best.isPreRelease && !allowPreRelease) {
            return UpdateResult.PreReleaseBlocked(best)
        }
        val changelog = best.inlineChangelog.ifBlank {
            fetchChangelog(best.changelogUrl, config)
        }
        return UpdateResult.Available(best, changelog)
    }

    /**
     * GitHub Release 的 tag 与本地 versionCode 未必同量纲（例如 tag 是 0.11.0，
     * 本地 code 是 26）。code 可信时按 code 比；不可信时再按版本名逐段比数字，
     * 这样 apk 文件名不带 code 也不会漏报更新。
     */
    private fun isNewer(info: UpdateInfo, currentCode: Int, versionBased: Boolean): Boolean {
        if (info.versionCode > currentCode) return true
        if (!versionBased) return false
        return compareVersionName(info.version, BuildConfig.VERSION_NAME) > 0
    }

    private fun compareVersionName(a: String, b: String): Int {
        fun parts(s: String): List<Int> =
            Regex("""\d+""").findAll(s).map { it.value.toIntOrNull() ?: 0 }.toList()
        val x = parts(a)
        val y = parts(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val l = x.getOrElse(i) { 0 }
            val r = y.getOrElse(i) { 0 }
            if (l != r) return l - r
        }
        return 0
    }

    fun fetchLatestBuild(
        config: UpdateConfig,
        onHostPicked: (String) -> Unit = {}
    ): BuildResult = runCatching {
        val resolved = resolveOfficial(config, onHostPicked)
        if (resolved.source == UpdateSource.GitHub) {
            return BuildResult.Failed("github")
        }
        val url = resolved.versionJsonUrl
        if (!isUrlAllowed(url, resolved.allowInsecure)) {
            NeoLog.w(NeoLog.UI) { "构建：已拒绝不安全的地址 $url" }
            return BuildResult.Failed("insecure")
        }
        NeoLog.i(NeoLog.UI) { "构建：拉取索引 $url" }
        val text = getText(url, resolved.timeoutMs) ?: return BuildResult.Failed(null)
        val base = linkBaseOf(resolved)
        val entries = parseBuilds(JSONObject(text)).map {
            it.copy(apkUrl = UrlUtil.absolute(it.apkUrl, base))
        }
        val latest = entries.maxByOrNull { it.date } ?: return BuildResult.Failed(null)
        BuildResult.Found(latest, entries.size)
    }.onFailure {
        NeoLog.w(NeoLog.UI) { "构建：读取索引失败：${it.message}" }
    }.getOrDefault(BuildResult.Failed(null))

    fun isUrlAllowed(url: String, allowInsecure: Boolean): Boolean {
        if (allowInsecure) return true
        return url.startsWith("https://", ignoreCase = true)
    }

    fun parseManifest(json: JSONObject, base: String = ""): UpdateManifest {
        val latestUrl = UrlUtil.absolute(
            json.optString("latest").trim()
                .ifBlank { json.optString("latestUrl").trim() },
            base
        )

        val channels = linkedMapOf<UpdateChannel, UpdateInfo>()

        // 写法一 / 二：channels 对象，或直接放在顶层
        val container = json.optJSONObject("channels") ?: json
        for (channel in UpdateChannel.entries) {
            val obj = container.optJSONObject(channel.key) ?: continue
            parseEntry(obj, latestUrl, base)?.let { channels[channel] = it }
        }

        // 写法三：兼容格式，顶层只有一个版本
        if (channels.isEmpty()) {
            parseEntry(json, latestUrl, base)?.let { channels[it.channel] = it }
        }

        return UpdateManifest(channels, latestUrl)
    }

    private fun resolveOfficial(
        config: UpdateConfig,
        onHostPicked: (String) -> Unit
    ): UpdateConfig {
        if (config.source != UpdateSource.Official) return config
        if (!UpdateEndpointConfig.effectiveAutoResolve()) {
            val fixed = UpdateEndpointConfig.effectiveHost()
            if (fixed.isNotBlank()) OfficialEndpoint.remember(fixed)
            return if (fixed.isNotBlank()) config.copy(officialBase = UrlUtil.baseOf(fixed))
            else config
        }
        val configured = UrlUtil.hostOf(config.officialBase)
        if (configured.isNotBlank() &&
            !UpdateEndpointConfig.hosts().any { it.equals(configured, ignoreCase = true) }
        ) {
            return config
        }
        val host = OfficialEndpoint.resolve(configured, onPicked = onHostPicked)
        return config.copy(officialBase = UrlUtil.baseOf(host))
    }

    private fun linkBaseOf(config: UpdateConfig): String = when (config.source) {
        UpdateSource.Official -> config.officialBase
        UpdateSource.Custom -> {
            val raw = UrlUtil.withDefaultPath(config.customUrl)
            val noScheme = raw.substringAfter("://")
            UrlUtil.baseOf(UrlUtil.hostOf(raw), portOf(noScheme))
        }

        UpdateSource.GitHub -> ""
    }

    private fun portOf(noScheme: String): Int {
        val hostPart = noScheme.substringBefore('/')
        val tail = if (hostPart.startsWith("[")) {
            hostPart.substringAfter(']').removePrefix(":")
        } else {
            hostPart.substringAfter(':', "")
        }
        return tail.toIntOrNull() ?: UpdateLinks.OFFICIAL_PORT
    }

    private fun parseEntry(json: JSONObject, latestUrl: String, base: String): UpdateInfo? {
        val hasAny = json.has("version") || json.has("versionCode") || json.has("apkUrl")
        if (!hasAny) return null

        val isAlpha = optFlag(json, "isAlpha")
        val isBeta = optFlag(json, "isBeta")
        val channelKey = json.optString("channel").trim()
        val channel = UpdateChannel.of(channelKey)
            ?: when {
                isAlpha -> UpdateChannel.Alpha
                isBeta -> UpdateChannel.Beta
                else -> UpdateChannel.Release
            }

        return UpdateInfo(
            version = json.optString("version").trim(),
            versionCode = optInt(json, "versionCode"),
            apkUrl = UrlUtil.absolute(
                json.optString("apkUrl").trim().ifBlank { json.optString("url").trim() },
                base
            ),
            changelogUrl = UrlUtil.absolute(
                json.optString("changelog").trim()
                    .ifBlank { json.optString("changelogUrl").trim() },
                base
            ),
            isAlpha = isAlpha,
            isBeta = isBeta,
            isGrayRelease = optFlag(json, "isGrayRelease"),
            channel = channel,
            date = optInt(json, "date"),
            latestUrl = UrlUtil.absolute(
                json.optString("latestUrl").trim(),
                base
            ).ifBlank { latestUrl }
        )
    }

    /**
     * 解析 Build 信息，三种写法都认：
     *   1. 顶层 `build` 对象（服务端现在用的写法）
     *   2. 顶层 `builds` 数组，取 date 最大的那条
     *   3. 都没有时退回 alpha 通道的 date —— 仅含通道信息的清单
     * 每项至少要有一个大于 0 的 date，否则无法比较先后，直接丢弃。
     */
    fun parseBuilds(json: JSONObject): List<BuildEntry> {
        val result = ArrayList<BuildEntry>()

        json.optJSONObject("build")?.let { obj ->
            val date = optInt(obj, "date")
            if (date > 0) result.add(buildEntry(obj, date))
        }

        val array: JSONArray? = json.optJSONArray("builds")
        if (array != null) {
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                val date = optInt(obj, "date")
                if (date <= 0) continue
                result.add(buildEntry(obj, date))
            }
        }

        if (result.isEmpty()) {
            val container = json.optJSONObject("channels") ?: json
            container.optJSONObject(UpdateChannel.Alpha.key)?.let { obj ->
                val date = optInt(obj, "date")
                if (date > 0) result.add(buildEntry(obj, date))
            }
        }

        return result
    }

    private fun buildEntry(obj: JSONObject, date: Int): BuildEntry = BuildEntry(
        date = date,
        version = obj.optString("version").trim(),
        versionCode = optInt(obj, "versionCode"),
        apkUrl = obj.optString("apkUrl").trim()
            .ifBlank { obj.optString("url").trim() }
    )

    private fun getText(url: String, timeoutMs: Int): String? {
        val connection = URL(url).openConnection() as HttpURLConnection
        return try {
            connection.requestMethod = "GET"
            connection.connectTimeout = timeoutMs
            connection.readTimeout = timeoutMs
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "*/*")
            if (connection.responseCode !in 200..299) {
                NeoLog.w(NeoLog.UI) { "更新：$url 返回 ${connection.responseCode}" }
                return null
            }
            connection.inputStream.bufferedReader().use(BufferedReader::readText)
        } finally {
            connection.disconnect()
        }
    }

    private fun optInt(json: JSONObject, key: String): Int {
        val value = json.opt(key) ?: return 0
        return when (value) {
            is Number -> value.toInt()
            is String -> value.trim().toIntOrNull() ?: 0
            else -> 0
        }
    }

    private fun optFlag(json: JSONObject, key: String): Boolean {
        val value = json.opt(key) ?: return false
        return when (value) {
            is Boolean -> value
            is Number -> value.toInt() != 0
            else -> value.toString().trim().equals("true", ignoreCase = true)
        }
    }
}
