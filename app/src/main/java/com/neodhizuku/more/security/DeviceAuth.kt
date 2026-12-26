package com.neodhizuku.more.security

import android.app.KeyguardManager
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.fragment.app.FragmentActivity
import com.neodhizuku.more.data.common.util.BiometricAuth

/**
 * 系统级设备凭据校验。只向调用方回答「通过 / 未通过」，不保存任何凭据。
 * 与 [BiometricAuth] 的区别：锁屏存在但当前无法弹出验证时，这里明确视为不可验证，
 * 由 [AuthGate] 决定拒绝，绝不悄悄放行。
 */
object DeviceAuth {
    private const val TAG = "DeviceAuth"
    private const val AUTHENTICATORS = BIOMETRIC_WEAK or DEVICE_CREDENTIAL

    /** 设备设置了 PIN / 图案 / 密码（很多电视盒没有）。 */
    fun hasScreenLock(context: Context): Boolean =
        (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)
            ?.isDeviceSecure == true

    /** 此刻确实能弹出验证框。 */
    fun canAuthenticate(context: Context): Boolean = hasScreenLock(context) &&
        BiometricManager.from(context).canAuthenticate(AUTHENTICATORS) ==
        BiometricManager.BIOMETRIC_SUCCESS

    /** 有锁屏但系统现在无法询问：被要求验证的动作必须拒绝，不能跳过。 */
    fun lockedButUnavailable(context: Context): Boolean =
        hasScreenLock(context) && !canAuthenticate(context)

    /** 用现有弹窗通道校验，成功才回调 true。 */
    fun authenticate(activity: FragmentActivity, onResult: (Boolean) -> Unit) {
        var reported = false
        fun report(ok: Boolean) {
            if (reported) return
            reported = true
            onResult(ok)
        }
        if (!BiometricAuth.canProtect(activity)) {
            Log.w(TAG, "no credential available")
            report(false)
            return
        }
        try {
            BiometricAuth.prompt(activity) { result ->
                report(result == BiometricAuth.RESULT_AUTHENTICATED)
            }
        } catch (t: Throwable) {
            Log.w(TAG, "cannot show the authentication prompt", t)
            report(false)
        }
    }
}

/** 从 Compose 的 Context 里找出背后的 FragmentActivity。 */
tailrec fun Context.findFragmentActivity(): FragmentActivity? = when (this) {
    is FragmentActivity -> this
    is ContextWrapper -> baseContext.findFragmentActivity()
    else -> null
}
