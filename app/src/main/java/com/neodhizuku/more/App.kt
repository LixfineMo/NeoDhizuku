package com.neodhizuku.more

import android.app.Application
import android.util.Log

import com.google.android.material.color.DynamicColors

import com.neodhizuku.more.di.init.appModules
import com.neodhizuku.more.data.common.util.StartupUpdateChecker
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.server.ManagerIntegrity
import com.neodhizuku.more.system.SystemBridge

import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.context.startKoin
import org.koin.dsl.module

import rikka.sui.Sui

class App : Application(), KoinComponent {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger()
            androidContext(this@App)
            modules(appModules)
            modules(module { single { this@App } })
        }
        syncNeoDhizukuSwitches()
        com.neodhizuku.more.data.common.util.UpdateEndpointConfig.init(this)
        // 「完整运行日志」开关先挂上，否则日志会一直走精简模式
        NeoLog.bindVerboseLog()
        NeoLog.dumpSwitches()
        NeoLog.startFlushLoop()
        // 免删模式标记先落内存，供内部状态判断使用
        com.neodhizuku.more.data.common.util.DpDirectActivation.refreshTemporary(this)
        Thread {
            runCatching {
                kotlinx.coroutines.runBlocking(kotlinx.coroutines.Dispatchers.IO) {
                    com.neodhizuku.more.data.common.util.DpDirectActivation
                        .restoreStuckUserSetupComplete(this@App)
                }
            }
        }.apply { isDaemon = true }.start()
        SystemBridge.init(this)
        DhizukuState.sync(this)
        // 设备所有者会长期留在后台，界面退出后由它负责释放内存日志缓存。
        com.neodhizuku.more.server.BackgroundLogCleaner.install(this)
        runCatching {
            val compact = get<SettingsRepo>().isExperimentalMemoryOptimize
            com.neodhizuku.more.ui.theme.AppIconCache.setMemoryOptimize(compact)
            NeoLog.setCompact(compact)
            com.neodhizuku.more.server.AuditLogStore.setCompact(compact)
        }
        if (BuildConfig.TEST_ONLY) {
            NeoLog.i(NeoLog.BOOT) {
                "testOnly 包：覆盖安装请用 adb install -r -t <apk>，应用内点 APK 无法安装"
            }
        }
        NeoLog.i(NeoLog.BOOT) {
            "能力等级=${DhizukuState.state.level} " +
                "isOwner=${DhizukuState.state.isOwner} " +
                "isActive=${DhizukuState.state.isActive} " +
                "免删标记=${com.neodhizuku.more.data.common.util.DpDirectActivation.isTemporaryCached()}"
        }
        Sui.init(packageName)
        // 每次启动按所选来源查询一次更新，失败不影响使用。
        // 「启动时检查更新」关掉时整段跳过，且不会占用进程内那一次检查机会。
        runCatching {
            val repo = get<SettingsRepo>()
            if (repo.isStartupUpdateCheck) {
                StartupUpdateChecker.checkOnce(repo)
            } else {
                NeoLog.i(NeoLog.UI) { "启动检查：已在更新设置中关闭" }
            }
        }.onFailure {
            NeoLog.w(NeoLog.UI) { "启动更新检查未能启动：${it.message}" }
        }
        DynamicColors.applyToActivitiesIfAvailable(this)
        exemptHiddenApiIfNeeded()
        ManagerIntegrity.verifyOnStartup(this)
    }

    private fun exemptHiddenApiIfNeeded() {
        if (!NeoDhizuku.on(NeoDhizuku.FixReflectionDpm)) return
        runCatching {
            com.neodhizuku.more.server.HiddenApiExempt.once()
        }.onFailure {
            Log.w("Dhizuku", "hidden api exemption failed", it)
        }
    }

    /**
     * 把总开关与分项开关同步到 server_api（Variables）与 client api（DhizukuVariables）。
     * app 可能编译/运行在两种模式下：
     *      "Unresolved reference" 编译失败。反射在字段缺失时静默跳过。
     */
    private fun syncNeoDhizukuSwitches() {
        val values = mapOf(
            "UseNeoDhizuku" to NeoDhizuku.UseNeoDhizuku,
            "FixUserServiceBindArgs" to NeoDhizuku.FixUserServiceBindArgs,
            "FixUserServiceLifecycle" to NeoDhizuku.FixUserServiceLifecycle,
            "FixApiVersionName" to NeoDhizuku.FixApiVersionName,
            "HardenProviderAuth" to NeoDhizuku.HardenProviderAuth,
            "HardenRemoteProcessAudit" to NeoDhizuku.HardenRemoteProcessAudit,
            "HardenPermissionEntry" to NeoDhizuku.HardenPermissionEntry
        )
        applySwitches("com.rosan.dhizuku.server_api.Variables", values)
        // client api 侧目前只有 HardenPermissionEntry 与 UseNeoDhizuku 两个开关
        applySwitches(
            "com.rosan.dhizuku.shared.DhizukuVariables",
            mapOf(
                "UseNeoDhizuku" to NeoDhizuku.UseNeoDhizuku,
                "HardenPermissionEntry" to NeoDhizuku.HardenPermissionEntry
            )
        )
    }

    private fun applySwitches(className: String, values: Map<String, Boolean>) {
        val clazz = runCatching { Class.forName(className) }.getOrNull() ?: return
        values.forEach { (name, value) ->
            runCatching {
                val field = clazz.getDeclaredField(name)
                field.isAccessible = true
                // 只写 boolean 静态字段，避免误改同名常量
                if (field.type == java.lang.Boolean.TYPE) field.setBoolean(null, value)
            }
        }
    }
}
