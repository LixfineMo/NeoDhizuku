package com.neodhizuku.more.ui.page.settings.app_management

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.NeoDhizuku
import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.common.util.DelegationManager
import com.neodhizuku.more.data.common.util.getPackageInfoForUid
import com.neodhizuku.more.data.common.util.signature
import com.neodhizuku.more.data.settings.model.room.entity.AppEntity
import com.neodhizuku.more.data.settings.repo.ApiPolicyRepo
import com.neodhizuku.more.data.settings.repo.AppRepo
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.server.AppConfigMode
import com.neodhizuku.more.server.AppConfigStore
import com.neodhizuku.more.server.AppProfile
import com.neodhizuku.more.server.AppTemplate
import com.neodhizuku.more.server.AuthorizationReset
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.server.DpmPolicyCatalog
import com.neodhizuku.more.server.FullAccessStore
import com.neodhizuku.more.server.PermissionCache
import com.neodhizuku.more.server.ServiceStatus

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import org.koin.core.component.inject

/**
 * 应用详细配置页的状态。
 */
data class AppDetailState(
    val uid: Int = -1,
    val pkg: String = "",
    val label: String = "",
    val appInfo: ApplicationInfo? = null,
    val allowApi: Boolean = false,
    val blocked: Boolean = false,
    val fullAccess: Boolean = false,
    val mode: AppConfigMode = AppConfigMode.FOLLOW_GLOBAL,
    val templateId: String = "",
    val rules: Map<String, Boolean> = emptyMap(),
    val global: Map<String, Boolean> = emptyMap(),
    val templates: List<AppTemplate> = emptyList(),
    /** 该应用当前持有的 DPM 委派范围，与设置页「委托管理」读写同一份数据 */
    val delegationScopes: List<String> = emptyList()
)

/**
 * 应用详细配置。
 * 允许使用 / 屏蔽 / 完全体授权直接落在原有 AppRepo 与 FullAccessStore；
 * 三种配置来源展开后写入 ApiPolicyRepo，服务端判定逻辑不用改。
 */
class AppDetailViewModel : ViewModel(), KoinComponent {
    val context by lazy { get<Context>() }
    private val packageManager: PackageManager by lazy { context.packageManager }
    private val appRepo by inject<AppRepo>()
    private val apiPolicy by inject<ApiPolicyRepo>()
    private val settingsRepo by inject<SettingsRepo>()

    var state by mutableStateOf(AppDetailState())
        private set

    fun load(uid: Int, pkg: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val info = runCatching {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(pkg, 0)
            }.getOrNull()
            val label = info?.loadLabel(packageManager)?.toString().orEmpty()
            var entity = appRepo.findByUID(uid)
            if (entity == null) {
                val signature = packageManager.getPackageInfoForUid(uid)?.signature.orEmpty()
                appRepo.insert(AppEntity(uid = uid, signature = signature, allowApi = false))
                entity = appRepo.findByUID(uid)
            }
            val profile = AppConfigStore.profile(pkg)
            val delegationScopes = readDelegation(pkg)
            val mode = profile.mode
            val templateId = profile.templateId
            val activeRules = when (mode) {
                AppConfigMode.INDEPENDENT -> profile.rules.ifEmpty {
                    apiPolicy.appSnapshot(pkg)
                }
                AppConfigMode.TEMPLATE -> AppConfigStore.template(templateId)?.rules.orEmpty()
                AppConfigMode.FOLLOW_GLOBAL -> emptyMap()
            }
            state = AppDetailState(
                uid = uid,
                pkg = pkg,
                label = label.ifEmpty { pkg },
                appInfo = info,
                allowApi = entity?.allowApi ?: false,
                blocked = entity?.blocked ?: false,
                fullAccess = FullAccessStore.isFullUid(uid),
                mode = mode,
                templateId = templateId,
                rules = activeRules,
                global = apiPolicy.globalSnapshot(),
                templates = AppConfigStore.templates(),
                delegationScopes = delegationScopes
            )
        }
    }

    /** 读取该应用当前持有的委派范围；只在所有者身份下有意义。 */
    private fun readDelegation(pkg: String): List<String> {
        if (!DhizukuState.state.isOwner || pkg.isEmpty()) return emptyList()
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                as? android.app.admin.DevicePolicyManager ?: return emptyList()
        return DelegationManager.readScopes(dpm, DhizukuState.admin, pkg)
    }

    /** 保存委派范围，写入后重新读一次系统值刷新界面。 */
    fun saveDelegation(scopes: Set<String>) {
        val pkg = state.pkg
        if (!DhizukuState.state.isOwner || pkg.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                    as? android.app.admin.DevicePolicyManager ?: return@launch
            val ok = DelegationManager.writeScopes(dpm, DhizukuState.admin, pkg, scopes)
            NeoLog.i(NeoLog.UI) { "应用详情委派：$pkg -> ${scopes.joinToString()} 结果=$ok" }
            state = state.copy(delegationScopes = readDelegation(pkg))
        }
    }

    /** 清空委派，还原行为与设置页保持一致。 */
    fun clearDelegation() {
        val pkg = state.pkg
        if (!DhizukuState.state.isOwner || pkg.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE)
                    as? android.app.admin.DevicePolicyManager ?: return@launch
            DelegationManager.clear(
                context = context,
                dpm = dpm,
                admin = DhizukuState.admin,
                pkg = pkg,
                restore = settingsRepo.isExperimentalDelegationCleanup
            )
            NeoLog.i(NeoLog.UI) { "应用详情委派：清除 $pkg" }
            state = state.copy(delegationScopes = readDelegation(pkg))
        }
    }

    fun deleteRecord() {
        val uid = state.uid
        if (uid < 0) return
        viewModelScope.launch(Dispatchers.IO) {
            val entity = appRepo.findByUID(uid) ?: return@launch
            val packages = runCatching {
                packageManager.getPackagesForUid(uid)?.toList().orEmpty()
            }.getOrDefault(emptyList())
            AuthorizationReset.revoke(appRepo, apiPolicy, entity, packages)
            state = state.copy(
                allowApi = false,
                blocked = false,
                fullAccess = false,
                mode = AppConfigMode.FOLLOW_GLOBAL,
                templateId = "",
                rules = emptyMap(),
                delegationScopes = emptyList()
            )
            refreshCounts(uid)
        }
    }

    fun setAllowApi(value: Boolean) {
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            writeEntity(uid) { it.copy(allowApi = value) }
            state = state.copy(allowApi = value)
            refreshCounts(uid)
        }
    }

    fun setBlocked(value: Boolean) {
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            writeEntity(uid) { entity ->
                entity.copy(
                    blocked = value,
                    allowApi = if (value) false else entity.allowApi
                )
            }
            state = state.copy(
                blocked = value,
                allowApi = if (value) false else state.allowApi
            )
            refreshCounts(uid)
        }
    }

    fun setFullAccess(value: Boolean) {
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            val signature = packageManager.getPackageInfoForUid(uid)?.signature.orEmpty()
            if (value) {
                writeEntity(uid) { it.copy(allowApi = true, blocked = false) }
                FullAccessStore.grant(uid, signature)
                state = state.copy(allowApi = true, blocked = false)
            } else {
                FullAccessStore.revoke(uid)
            }
            state = state.copy(fullAccess = value)
            refreshCounts(uid)
        }
    }

    fun setMode(mode: AppConfigMode) {
        val pkg = state.pkg
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            val rules = when (mode) {
                AppConfigMode.FOLLOW_GLOBAL -> {
                    apiPolicy.clearAppAll(pkg)
                    emptyMap()
                }
                AppConfigMode.INDEPENDENT -> {
                    val base = state.rules.ifEmpty {
                        apiPolicy.appSnapshot(pkg).ifEmpty {
                            DpmPolicyCatalog.ALL.associate { def ->
                                def.id to (state.global[def.id] ?: def.defaultAllowed)
                            }
                        }
                    }
                    apiPolicy.setAppAll(pkg, base)
                    base
                }
                AppConfigMode.TEMPLATE -> {
                    val tpl = AppConfigStore.template(state.templateId)
                    if (tpl == null) {
                        apiPolicy.clearAppAll(pkg)
                        emptyMap()
                    } else {
                        apiPolicy.setAppAll(pkg, tpl.rules)
                        tpl.rules
                    }
                }
            }
            AppConfigStore.saveProfile(
                AppProfile(pkg, uid, mode, state.templateId, rules)
            )
            state = state.copy(mode = mode, rules = rules)
        }
    }

    fun selectTemplate(id: String) {
        val pkg = state.pkg
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            val tpl = AppConfigStore.template(id) ?: return@launch
            apiPolicy.setAppAll(pkg, tpl.rules)
            writeEntity(uid) { it.copy(allowApi = tpl.allowApi, blocked = tpl.blocked) }
            val signature = packageManager.getPackageInfoForUid(uid)?.signature.orEmpty()
            if (tpl.fullAccess) {
                FullAccessStore.grant(uid, signature)
            } else {
                FullAccessStore.revoke(uid)
            }
            AppConfigStore.saveProfile(
                AppProfile(pkg, uid, AppConfigMode.TEMPLATE, id, tpl.rules)
            )
            state = state.copy(
                mode = AppConfigMode.TEMPLATE,
                templateId = id,
                rules = tpl.rules,
                allowApi = tpl.allowApi,
                blocked = tpl.blocked,
                fullAccess = tpl.fullAccess
            )
            refreshCounts(uid)
        }
    }

    fun setRule(apiId: String, allowed: Boolean) {
        if (state.mode != AppConfigMode.INDEPENDENT) return
        val pkg = state.pkg
        val uid = state.uid
        viewModelScope.launch(Dispatchers.IO) {
            val next = state.rules.toMutableMap().apply { put(apiId, allowed) }
            apiPolicy.setAppAll(pkg, next)
            AppConfigStore.saveProfile(
                AppProfile(pkg, uid, AppConfigMode.INDEPENDENT, "", next)
            )
            state = state.copy(rules = next)
        }
    }

    fun addTemplate(name: String) {
        val seed = AppTemplate(
            id = "", name = null, builtIn = false,
            fullAccess = state.fullAccess,
            allowApi = state.allowApi,
            blocked = state.blocked,
            rules = state.rules.ifEmpty {
                DpmPolicyCatalog.ALL.associate { def ->
                    def.id to (state.global[def.id] ?: def.defaultAllowed)
                }
            }
        )
        AppConfigStore.addTemplate(name, seed)
        state = state.copy(templates = AppConfigStore.templates())
    }

    fun removeTemplate(id: String) {
        val pkg = state.pkg
        viewModelScope.launch(Dispatchers.IO) {
            AppConfigStore.removeTemplate(id)
            if (state.mode == AppConfigMode.TEMPLATE && state.templateId == id) {
                apiPolicy.clearAppAll(pkg)
                AppConfigStore.saveProfile(
                    AppProfile(pkg, state.uid, AppConfigMode.FOLLOW_GLOBAL, "")
                )
                state = state.copy(
                    mode = AppConfigMode.FOLLOW_GLOBAL,
                    templateId = "",
                    rules = emptyMap()
                )
            }
            state = state.copy(templates = AppConfigStore.templates())
        }
    }

    private suspend fun writeEntity(uid: Int, transform: (AppEntity) -> AppEntity) {
        val signature = packageManager.getPackageInfoForUid(uid)?.signature.orEmpty()
        val entity = appRepo.findByUID(uid)
        if (entity == null) {
            appRepo.insert(
                transform(AppEntity(uid = uid, signature = signature, allowApi = false))
            )
        } else {
            appRepo.update(transform(entity.copy(signature = signature)))
        }
    }

    private suspend fun refreshCounts(uid: Int) {
        runCatching { PermissionCache.refreshOne(uid) }
        if (NeoDhizuku.on(NeoDhizuku.UseHomeStatusCard)) {
            runCatching {
                ServiceStatus.updateAuthorizedCount(
                    appRepo.all().count { it.allowApi && !it.blocked }
                )
            }
        }
    }
}
