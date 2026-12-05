package com.neodhizuku.more.data.common.util

import com.neodhizuku.more.BuildConfig
import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.settings.repo.SettingsRepo

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

import java.util.concurrent.atomic.AtomicBoolean

/**
 * 启动时的更新检查。
 * 每次打开应用都跑一次，来源、自定义地址、明文放行与超时都跟随用户在
 * "更新设置"里的选择；选 GitHub 就走 Releases API，选自定义就拉用户填的清单。
 * 官方源是明文 HTTP，读取版本清单时固定放行，不受"允许不安全的链接"开关影响。
 * 也不做 v4 / v6 能力判断 —— 官方源内置域名默认固定，是否逐个探测由调试配置决定。
 * 结果只是"提示"，不弹窗、不打断操作：有更新就在首页顶部挂一张卡片，
 * 没有就什么都不显示。进程内只查一次，页面反复重组不会重复请求。
 */
object StartupUpdateChecker {

    sealed interface State {

        /** 还没查，或查完没有可用更新 */
        data object Idle : State

        data object Checking : State

        data object UpToDate : State

        data class Available(
            val version: String,
            val versionCode: Int,
            val downloadUrl: String,
            val changelog: String
        ) : State

        data class Failed(val reason: String?) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)

    val state: StateFlow<State> get() = _state

    private val started = AtomicBoolean(false)

    fun isStarted(): Boolean = started.get()

    fun resetForDebug() {
        started.set(false)
        _state.value = State.Idle
    }

    fun forceState(state: State) {
        _state.value = state
    }

    fun setStartedForDebug(value: Boolean) {
        started.set(value)
    }

    /**
     * 启动一次检查；重复调用直接返回。
     * @param repo 用来读取来源、自定义地址、超时/灰度开关，以及回写本次连通的
     *             官方域名；拿不到也能跑，只是少了记忆与灰度判断。
     */
    fun checkOnce(repo: SettingsRepo?) {
        if (!started.compareAndSet(false, true)) return
        _state.value = State.Checking
        Thread({
            try {
                val config = userConfig(repo)
                NeoLog.i(NeoLog.UI) {
                    "启动检查：来源=${config.source.key} 拉取清单 ${config.versionJsonUrl}"
                }
                val manifest = UpdateChecker.fetch(config) { host ->
                    // 记下这次连通的域名，下次启动先用它，省一次探测
                    runCatching { repo?.debugOfficialBase = UrlUtil.baseOf(host) }
                }
                val allowPre = runCatching { repo?.isUpdateAllowPreRelease ?: false }
                    .getOrDefault(false)
                val result = UpdateChecker.compare(
                    manifest = manifest,
                    currentCode = BuildConfig.VERSION_CODE,
                    allowPreRelease = allowPre,
                    config = config
                )
                _state.value = when (result) {
                    is UpdateResult.Available -> State.Available(
                        version = result.info.version,
                        versionCode = result.info.versionCode,
                        downloadUrl = result.info.downloadUrl,
                        changelog = result.changelog
                    )

                    is UpdateResult.UpToDate -> State.UpToDate
                    is UpdateResult.PreReleaseBlocked -> State.UpToDate
                    is UpdateResult.Failed -> State.Failed(result.reason)
                }
                NeoLog.i(NeoLog.UI) {
                    "启动检查：${_state.value.javaClass.simpleName}"
                }
            } catch (t: Throwable) {
                NeoLog.w(NeoLog.UI) { "启动检查异常：${t.message}" }
                _state.value = State.Failed(t.message)
            }
        }, "startup-update").start()
    }

    /**
      * 依据更新设置构造配置。
     * 官方源额外保留上次探测到的域名，避免每次冷启动都等一轮探测；
     * 该来源是明文 HTTP，所以只对它固定放行，其余来源尊重 allowInsecure。
     */
    private fun userConfig(repo: SettingsRepo?): UpdateConfig {
        if (repo == null) return UpdateConfig(source = UpdateSource.Official, allowInsecure = true)
        return runCatching {
            val source = UpdateSource.of(repo.updateSource)
            val customUrl = repo.updateCustomUrl
            var base = ""
            val saved = UrlUtil.hostOf(repo.debugOfficialBase)
            if (UpdateLinks.OFFICIAL_HOSTS.any { it.equals(saved, ignoreCase = true) }) {
                base = UrlUtil.baseOf(saved)
            }
            val t = repo.debugTimeoutMs
            UpdateConfig(
                source = source,
                allowInsecure = if (source == UpdateSource.Official) true
                else repo.isUpdateAllowInsecure,
                customUrl = customUrl,
                officialBase = base.ifBlank {
                  UrlUtil.baseOf(UpdateEndpointConfig.effectiveHost())
              },
                officialHost = "",
                timeoutMs = if (t > 0) t else UpdateConfig.DEFAULT_TIMEOUT_MS
            )
        }.getOrDefault(UpdateConfig(source = UpdateSource.Official, allowInsecure = true))
    }
}
