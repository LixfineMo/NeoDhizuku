package com.neodhizuku.more.security

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import com.neodhizuku.more.R
import com.neodhizuku.more.data.settings.repo.AuthMode
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import org.koin.mp.KoinPlatform

/**
 * 敏感动作的「先问一次」闸门，与现有 BiometricModifyGate 互补：
 * 后者按操作步骤验证，这里按 [AuthMode] 的口径决定此刻要不要验证。
 * 锁屏存在但系统无法弹窗时一律拒绝，不静默放行。
 */
class AuthGate(private val context: Context) {
    private val settingsRepo: SettingsRepo get() = KoinPlatform.getKoin().get()

    val mode: AuthMode get() = AuthMode.of(settingsRepo.authMode)

    /** 此刻是否需要凭据验证。 */
    fun required(): Boolean = mode.onConfirm && DeviceAuth.canAuthenticate(context)

    /** 敏感操作：需要就验证，通过后才执行；无锁屏且未要求时直接放行。 */
    fun confirm(onGranted: () -> Unit) {
        if (mode.onConfirm && DeviceAuth.lockedButUnavailable(context)) {
            Toast.makeText(
                context,
                R.string.device_auth_unavailable,
                Toast.LENGTH_LONG
            ).show()
            return
        }
        if (!required()) {
            onGranted()
            return
        }
        confirmAlways(onGranted)
    }

    /** 不管模式如何都尝试验证（用于修改认证设置本身）。无锁屏时无需验证；有锁屏却弹不出来则拒绝。 */
    fun confirmAlways(onGranted: () -> Unit) {
        if (DeviceAuth.lockedButUnavailable(context)) {
            Toast.makeText(context, R.string.device_auth_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        if (!DeviceAuth.canAuthenticate(context)) {
            onGranted()
            return
        }
        val activity = context.findFragmentActivity() ?: run {
            Toast.makeText(context, R.string.device_auth_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        DeviceAuth.authenticate(activity) { ok -> if (ok) onGranted() }
    }

    /** 修改认证设置：先按当前策略验证，再写入新模式。 */
    fun changeMode(mode: AuthMode, onDone: () -> Unit = {}) {
        confirmAlways {
            settingsRepo.authMode = mode.name
            onDone()
        }
    }

    /** 打开应用时的校验结果：true 表示放行，false 表示应结束界面。 */
    fun checkEntry(onResult: (Boolean) -> Unit) {
        if (!mode.onEntry) {
            onResult(true)
            return
        }
        if (DeviceAuth.lockedButUnavailable(context)) {
            onResult(false)
            return
        }
        if (!DeviceAuth.canAuthenticate(context)) {
            onResult(true)
            return
        }
        val activity = context.findFragmentActivity() ?: run {
            onResult(false)
            return
        }
        DeviceAuth.authenticate(activity, onResult)
    }
}

@Composable
fun rememberAuthGate(): AuthGate {
    val context = LocalContext.current
    return remember(context) { AuthGate(context) }
}
