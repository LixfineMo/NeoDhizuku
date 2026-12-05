package com.owner.manager.owner

import android.accounts.Account
import android.accounts.AccountManager
import android.app.admin.DevicePolicyManager
import android.app.admin.IDevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.os.PersistableBundle
import com.rosan.dhizuku.api.Dhizuku
import org.lsposed.hiddenapibypass.HiddenApiBypass
import rikka.shizuku.ShizukuBinderWrapper
import rikka.shizuku.SystemServiceHelper

enum class AccountAction(val label: String, val needsArg: Boolean = false, val hint: String = "") {
    DELETE("删除账号"),
    REMOVE_ACCOUNT("请求移除账号"),
    RENAME("重命名账号", true, "新名称"),
    SET_PASSWORD("设置密码", true, "密码"),
    CLEAR_PASSWORD("清除密码"),
    GET_USER_DATA("读取用户数据", true, "键"),
    SET_USER_DATA("设置用户数据", true, "键=值"),
    PEEK_AUTH_TOKEN("读取令牌", true, "令牌类型"),
    SET_AUTH_TOKEN("设置令牌", true, "令牌类型=令牌"),
    INVALIDATE_AUTH_TOKEN("失效令牌", true, "令牌"),
    UPDATE_CREDENTIALS("更新凭据"),
    CONFIRM_CREDENTIALS("确认凭据"),
    EDIT_PROPERTIES("编辑认证设置"),
    ADD_ACCOUNT("添加账号", true, "账号类型"),
    ACCOUNT_AUTHENTICATED("标记已认证"),
    OPEN_ACCOUNT_SETTINGS("打开系统账号设置"),
    CLEAR_APP_DATA("清除应用数据"),
    FORCE_STOP("强制停止应用"),
    DISABLE_APP("停用应用"),
    ENABLE_APP("启用应用"),
    DUMP_ACCOUNTS("读取账号转储"),
    DISABLE_ACCOUNT_MANAGEMENT("禁用该类型账号管理", true, "账号类型"),
    ENABLE_ACCOUNT_MANAGEMENT("启用该类型账号管理", true, "账号类型"),
    ADD_USER_RESTRICTION("添加用户限制", true, "限制键"),
    CLEAR_USER_RESTRICTION("清除用户限制", true, "限制键"),
    HIDE_APP("隐藏应用"),
    UNHIDE_APP("取消隐藏应用"),
    BLOCK_UNINSTALL("阻止卸载"),
    UNBLOCK_UNINSTALL("允许卸载"),
    DISABLE_CAMERA("停用相机"),
    ENABLE_CAMERA("启用相机"),
    DISABLE_STATUS_BAR("停用状态栏"),
    ENABLE_STATUS_BAR("启用状态栏"),
    SET_AUTO_TIME("自动时间", true, "0/1"),
    SET_BACKUP_SERVICE("备份服务", true, "0/1"),
    SET_LOCK_TASK_PACKAGES("锁定任务应用", true, "包名,包名"),
    SET_PERMISSION_GRANT_STATE("权限授予状态", true, "权限=0/1/2"),
    TRANSFER_OWNERSHIP("转移所有权", true, "包名/接收器"),
    CLEAR_DEVICE_OWNER("清除设备所有者"),
    REMOVE_ACTIVE_ADMIN("移除活动管理员"),
}

object AccountActions {
    fun execute(context: Context, action: AccountAction, entry: AccountEntry, arg: String?): String {
        val account by lazy { Account(entry.name, entry.type) }
        val am = AccountManager.get(context)
        return runCatching {
            when (action) {
                AccountAction.DELETE -> am.removeAccountExplicitly(account).toString()
                AccountAction.REMOVE_ACCOUNT -> {
                    am.removeAccount(account, null, null, null).result?.size()?.toString() ?: "完成"
                }
                AccountAction.RENAME -> {
                    am.renameAccount(account, arg.orEmpty(), null, null)
                    "完成"
                }
                AccountAction.SET_PASSWORD -> {
                    am.setPassword(account, arg.orEmpty())
                    "完成"
                }
                AccountAction.CLEAR_PASSWORD -> {
                    am.clearPassword(account)
                    "完成"
                }
                AccountAction.GET_USER_DATA -> am.getUserData(account, arg.orEmpty()) ?: "空"
                AccountAction.SET_USER_DATA -> {
                    val parts = arg.orEmpty().split("=", limit = 2)
                    am.setUserData(account, parts[0], parts.getOrNull(1))
                    "完成"
                }
                AccountAction.PEEK_AUTH_TOKEN -> am.peekAuthToken(account, arg.orEmpty()) ?: "空"
                AccountAction.SET_AUTH_TOKEN -> {
                    val parts = arg.orEmpty().split("=", limit = 2)
                    am.setAuthToken(account, parts[0], parts.getOrElse(1) { "" })
                    "完成"
                }
                AccountAction.INVALIDATE_AUTH_TOKEN -> {
                    am.invalidateAuthToken(account.type, arg.orEmpty())
                    "完成"
                }
                AccountAction.UPDATE_CREDENTIALS -> {
                    am.updateCredentials(account, null, null, null, null, null)
                    "完成"
                }
                AccountAction.CONFIRM_CREDENTIALS -> {
                    am.confirmCredentials(account, null, null, null, null)
                    "完成"
                }
                AccountAction.EDIT_PROPERTIES -> {
                    am.editProperties(account.type, null, null, null)
                    "完成"
                }
                AccountAction.ADD_ACCOUNT -> {
                    am.addAccount(arg?.takeIf { it.isNotBlank() } ?: account.type, null, null, null, null, null, null)
                    "完成"
                }
                AccountAction.ACCOUNT_AUTHENTICATED -> {
                    val method = AccountManager::class.java.getMethod(
                        "accountAuthenticated", Account::class.java
                    )
                    method.invoke(am, account)?.toString() ?: "完成"
                }
                AccountAction.OPEN_ACCOUNT_SETTINGS ->
                    Shell.run(context, "am", "start", "-a", "android.settings.ACCOUNT_SYNC_SETTINGS") ?: "无权限"
                AccountAction.CLEAR_APP_DATA ->
                    Shell.run(context, "pm", "clear", entry.packageName) ?: "无权限"
                AccountAction.FORCE_STOP ->
                    Shell.run(context, "am", "force-stop", entry.packageName) ?: "无权限"
                AccountAction.DISABLE_APP ->
                    Shell.run(context, "pm", "disable-user", "--user", "0", entry.packageName) ?: "无权限"
                AccountAction.ENABLE_APP ->
                    Shell.run(context, "pm", "enable", entry.packageName) ?: "无权限"
                AccountAction.DUMP_ACCOUNTS ->
                    Shell.run(context, "dumpsys", "account")?.take(4000) ?: AccountManager.get(context).getAccounts().size.toString()
                AccountAction.DISABLE_ACCOUNT_MANAGEMENT -> policyCall(context, action, arg, true)
                AccountAction.ENABLE_ACCOUNT_MANAGEMENT -> policyCall(context, action, arg, false)
                AccountAction.ADD_USER_RESTRICTION -> policyCall(context, action, arg)
                AccountAction.CLEAR_USER_RESTRICTION -> policyCall(context, action, arg)
                AccountAction.HIDE_APP -> policyCall(context, action, null, true)
                AccountAction.UNHIDE_APP -> policyCall(context, action, null, false)
                AccountAction.BLOCK_UNINSTALL -> policyCall(context, action, null, true)
                AccountAction.UNBLOCK_UNINSTALL -> policyCall(context, action, null, false)
                AccountAction.DISABLE_CAMERA -> policyCall(context, action, null, true)
                AccountAction.ENABLE_CAMERA -> policyCall(context, action, null, false)
                AccountAction.DISABLE_STATUS_BAR -> policyCall(context, action, null, true)
                AccountAction.ENABLE_STATUS_BAR -> policyCall(context, action, null, false)
                AccountAction.SET_AUTO_TIME -> policyCall(context, action, arg)
                AccountAction.SET_BACKUP_SERVICE -> policyCall(context, action, arg)
                AccountAction.SET_LOCK_TASK_PACKAGES -> policyCall(context, action, arg)
                AccountAction.SET_PERMISSION_GRANT_STATE -> policyCall(context, action, arg)
                AccountAction.TRANSFER_OWNERSHIP -> policyCall(context, action, arg)
                AccountAction.CLEAR_DEVICE_OWNER -> policyCall(context, action, arg)
                AccountAction.REMOVE_ACTIVE_ADMIN -> policyCall(context, action, arg)
            }
        }.getOrElse { it.message ?: "失败" }
    }

    fun policyState(context: Context): List<Pair<String, String>> {
        val dpm = policy(context)
        val admin = admin(context)
        val rows = mutableListOf<Pair<String, String>>()
        rows += "设备所有者" to (Providers.ownerPackage(context)
            ?.takeIf { runCatching { dpm?.isDeviceOwnerApp(it) == true }.getOrDefault(false) } ?: "—")
        rows += "活动管理员" to (runCatching { dpm?.getActiveAdmins()?.size?.toString() }.getOrNull() ?: "—")
        rows += "账号管理禁用类型" to (runCatching {
            dpm?.getAccountTypesWithManagementDisabled()?.joinToString()?.ifBlank { "无" }
        }.getOrNull() ?: "—")
        listOf("no_modify_accounts", "no_add_account", "no_remove_account").forEach { key ->
            rows += key to (runCatching {
                admin?.let { dpm?.getUserRestrictions(it)?.getBoolean(key, false)?.toString() }
            }.getOrNull() ?: "—")
        }
        rows += "委托范围" to (runCatching {
            Dhizuku.getDelegatedScopes()?.joinToString()?.ifBlank { "无" }
        }.getOrNull() ?: "—")
        return rows
    }

    private fun policyCall(
        context: Context,
        action: AccountAction,
        arg: String?,
        flag: Boolean = false,
    ): String {
        val dpm = policy(context) ?: return "无设备所有者权限"
        val admin = admin(context) ?: return "无所有者组件"
        return when (action) {
            AccountAction.DISABLE_ACCOUNT_MANAGEMENT,
            AccountAction.ENABLE_ACCOUNT_MANAGEMENT -> {
                dpm.setAccountManagementDisabled(admin, arg.orEmpty(), flag)
                "完成"
            }
            AccountAction.ADD_USER_RESTRICTION -> {
                dpm.addUserRestriction(admin, arg.orEmpty())
                "完成"
            }
            AccountAction.CLEAR_USER_RESTRICTION -> {
                dpm.clearUserRestriction(admin, arg.orEmpty())
                "完成"
            }
            AccountAction.HIDE_APP, AccountAction.UNHIDE_APP -> {
                dpm.setApplicationHidden(admin, context.packageName, flag).toString()
            }
            AccountAction.BLOCK_UNINSTALL, AccountAction.UNBLOCK_UNINSTALL -> {
                dpm.setUninstallBlocked(admin, context.packageName, flag)
                "完成"
            }
            AccountAction.DISABLE_CAMERA, AccountAction.ENABLE_CAMERA -> {
                dpm.setCameraDisabled(admin, flag)
                "完成"
            }
            AccountAction.DISABLE_STATUS_BAR, AccountAction.ENABLE_STATUS_BAR -> {
                dpm.setStatusBarDisabled(admin, flag)
                "完成"
            }
            AccountAction.SET_AUTO_TIME -> {
                dpm.setAutoTimeEnabled(admin, arg?.trim() == "1")
                "完成"
            }
            AccountAction.SET_BACKUP_SERVICE -> {
                dpm.setBackupServiceEnabled(admin, arg?.trim() == "1")
                "完成"
            }
            AccountAction.SET_LOCK_TASK_PACKAGES -> {
                dpm.setLockTaskPackages(
                    admin,
                    arg.orEmpty().split(",").filter { it.isNotBlank() }.toTypedArray(),
                )
                "完成"
            }
            AccountAction.SET_PERMISSION_GRANT_STATE -> {
                val parts = arg.orEmpty().split("=", limit = 2)
                dpm.setPermissionGrantState(
                    admin, context.packageName, parts[0],
                    parts.getOrNull(1)?.toIntOrNull() ?: 0,
                ).toString()
            }
            AccountAction.TRANSFER_OWNERSHIP -> {
                val target = ComponentName.unflattenFromString(arg.orEmpty())
                    ?: return "组件格式错误"
                dpm.transferOwnership(admin, target, PersistableBundle.EMPTY)
                "完成"
            }
            AccountAction.CLEAR_DEVICE_OWNER -> {
                @Suppress("DEPRECATION")
                dpm.clearDeviceOwnerApp(context.packageName)
                "完成"
            }
            AccountAction.REMOVE_ACTIVE_ADMIN -> {
                dpm.removeActiveAdmin(admin)
                "完成"
            }
            else -> "—"
        }
    }

    private fun admin(context: Context): ComponentName? = runCatching {
        Dhizuku.getOwnerComponent()
    }.getOrElse {
        Providers.ownerPackage(context)?.let { ComponentName(it, "$it.server.DhizukuDAReceiver") }
    }

    private fun policy(context: Context): DevicePolicyManager? {
        val raw = SystemServiceHelper.getSystemService("device_policy") ?: return null
        val wrapped = when {
            Shell.dhizukuAvailable(context) -> Dhizuku.binderWrapper(raw)
            Shell.shizukuAvailable() -> ShizukuBinderWrapper(raw)
            else -> return null
        }
        HiddenApiBypass.addHiddenApiExemptions("L")
        val manager = context.getSystemService(DevicePolicyManager::class.java)
        val field = manager.javaClass.declaredFields.firstOrNull {
            it.type.name.contains("IDevicePolicyManager")
        } ?: return null
        field.isAccessible = true
        field.set(manager, IDevicePolicyManager.Stub.asInterface(wrapped))
        return manager
    }
}
