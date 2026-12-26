package com.neodhizuku.more.data.account

import android.content.Context
import android.os.Build
import android.os.IBinder
import android.os.ServiceManager
import androidx.core.content.edit
import com.neodhizuku.more.data.common.util.ShizukuShell
import rikka.shizuku.ShizukuBinderWrapper

/**
 * 账户与用户管理的数据来源。
 *
 * 用户列表走 shell 的 pm 命令（稳定、无需隐藏接口）；账户与认证器走
 * IAccountManager 的本地 Proxy，用 ShizukuBinderWrapper 把调用转到系统服务，
 * 与 DpmShellBridge 的转发是同一套机制。这样不需要给 hidden-api 子模块加 AIDL，
 * 也不改本项目的 API 版本。
 */
object ShizukuAccountService {

    private const val PREFS = "frozen_authenticators"

    // -------------------------------------------------------------- 用户

    suspend fun getUsers(): List<AccountUserEntity> {
        val out = ShizukuShell.exec("pm list users")
        if (!out.isSuccess) throw IllegalStateException(out.error.ifBlank { "pm list users failed" })
        val regex = Regex("""UserInfo\{(\d+):([^:}]*)""")
        return regex.findAll(out.output).map {
            AccountUserEntity(
                id = it.groupValues[1].toInt(),
                name = it.groupValues[2].ifBlank { null }
            )
        }.toList().sortedBy { it.id }
    }

    suspend fun removeUser(id: Int): Boolean =
        ShizukuShell.exec("pm remove-user $id").isSuccess

    // -------------------------------------------------------------- 账户与认证器

    /** 以 shell 身份拿到 IAccountManager 的本地 Proxy。 */
    private fun accountManager(): Any? {
        val raw = ServiceManager.getService(Context.ACCOUNT_SERVICE) ?: return null
        val stub = Class.forName("android.accounts.IAccountManager\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java)
            .invoke(null, ShizukuBinderWrapper(raw))
    }

    private fun invoke(target: Any, name: String, vararg args: Any?): Any? {
        val method = target.javaClass.methods.firstOrNull {
            it.name == name && it.parameterTypes.size == args.size
        } ?: throw NoSuchMethodException(name)
        return method.apply { isAccessible = true }.invoke(target, *args)
    }

    private fun field(obj: Any, name: String): String? = runCatching {
        obj.javaClass.getField(name).get(obj)?.toString()
    }.getOrNull()

    suspend fun getAuthenticators(userId: Int): List<AuthenticatorEntity> {
        val am = accountManager() ?: return emptyList()
        val arr = invoke(am, "getAuthenticatorTypes", userId) as? Array<*> ?: return emptyList()
        return arr.mapNotNull { item ->
            if (item == null) return@mapNotNull null
            val type = field(item, "type") ?: return@mapNotNull null
            val pkg = field(item, "packageName") ?: return@mapNotNull null
            AuthenticatorEntity(userId, type, pkg)
        }
    }

    suspend fun getAccounts(userId: Int): List<AccountEntryEntity> {
        val am = accountManager() ?: return emptyList()
        val arr = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            invoke(am, "getAccountsAsUser", null, userId, "com.android.shell")
        } else {
            invoke(am, "getAccountsAsUser", null, userId)
        } as? Array<*> ?: return emptyList()
        return arr.mapNotNull { item ->
            if (item == null) return@mapNotNull null
            val name = field(item, "name") ?: return@mapNotNull null
            val type = field(item, "type") ?: return@mapNotNull null
            AccountEntryEntity(userId, type, name)
        }
    }

    // -------------------------------------------------------------- 冻结认证器

    suspend fun setPackageEnabled(pkg: String, enabled: Boolean, userId: Int): Boolean {
        val cmd = if (enabled) {
            "pm enable --user $userId $pkg"
        } else {
            "pm disable-user --user $userId $pkg"
        }
        return ShizukuShell.exec(cmd).isSuccess
    }

    suspend fun isPackageEnabled(pkg: String, userId: Int): Boolean {
        val out = ShizukuShell.exec("pm list packages --user $userId -d")
        return if (out.isSuccess) !out.output.lines().any { it.trim() == "package:$pkg" }
        else true
    }

    /** 冻结过的包要自己记住：禁用后系统不再返回它的认证器。 */
    fun frozen(context: Context, userId: Int): Set<String> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return prefs.getStringSet("u$userId", emptySet())?.toSet() ?: emptySet()
    }

    fun rememberFrozen(context: Context, userId: Int, pkg: String, frozen: Boolean) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val set = prefs.getStringSet("u$userId", emptySet())?.toMutableSet() ?: mutableSetOf()
        if (frozen) set.add(pkg) else set.remove(pkg)
        prefs.edit { putStringSet("u$userId", set) }
    }
}
