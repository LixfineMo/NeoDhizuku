package com.neodhizuku.more.data.common.util

import android.app.KeyguardManager
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import com.neodhizuku.more.R

/**
 * 需要生物验证的操作。
 * 存储为逗号分隔的字符串，新增操作只需在 [ALL] 里追加，旧值自动按并集解析。
 */
object BiometricScope {
    const val OPEN = "open"
    const val GRANT = "grant"
    const val WIPE = "wipe"
    const val MODIFY = "modify"

    val ALL = listOf(OPEN, GRANT, WIPE, MODIFY)

    const val DEFAULT = "$OPEN,$GRANT,$WIPE,$MODIFY"

    fun parse(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return ALL.toSet()
        return raw.split(',').map { it.trim() }.filter { it in ALL }.toSet()
    }

    fun flatten(scopes: Set<String>): String =
        ALL.filter { it in scopes }.joinToString(",")

    fun enabled(raw: String?, scope: String): Boolean = scope in parse(raw)
}

/**
 * 单次执行确认后的验证模式。
 * 「禁用」不验证；「未授权的应用」与「始终」在确认页要求生物验证，
 * 是否只覆盖写入操作由设置项 isBiometricOnceWriteOnly 决定。
 */
object BiometricOnceMode {
    const val DISABLED = "disabled"
    const val UNAUTHORIZED = "unauthorized"
    const val ALWAYS = "always"

    val ALL = listOf(DISABLED, UNAUTHORIZED, ALWAYS)

    const val DEFAULT = DISABLED

    fun of(raw: String?): String =
        ALL.firstOrNull { it.equals(raw, ignoreCase = true) } ?: DEFAULT
}

/**
 * 生物识别与设备凭据验证。
 * 验证不可用时返回 [RESULT_UNAVAILABLE]，由调用方按场景决定放行或拒绝。
 */
object BiometricAuth {
    private const val TAG = "BiometricAuth"

    const val RESULT_AUTHENTICATED = 0
    const val RESULT_DENIED = 1
    const val RESULT_UNAVAILABLE = 2

    fun hasCredential(context: Context): Boolean {
        val keyguard = context.getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        return keyguard.isDeviceSecure
    }

    fun hasBiometric(context: Context): Boolean =
        BiometricManager.from(context)
            .canAuthenticate(BIOMETRIC_STRONG or BIOMETRIC_WEAK) ==
            BiometricManager.BIOMETRIC_SUCCESS

    fun canProtect(context: Context): Boolean = hasCredential(context) || hasBiometric(context)

    fun prompt(
        activity: FragmentActivity,
        onResult: (Int) -> Unit
    ) {
        if (!canProtect(activity)) {
            onResult(RESULT_UNAVAILABLE)
            return
        }
        val prompt = BiometricPrompt(
            activity,
            ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(
                    result: BiometricPrompt.AuthenticationResult
                ) {
                    onResult(RESULT_AUTHENTICATED)
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    Log.w(TAG, "authentication error $errorCode: $errString")
                    onResult(classify(errorCode))
                }

                override fun onAuthenticationFailed() = Unit
            })
        runCatching { prompt.authenticate(buildInfo(activity)) }
            .onFailure {
                Log.e(TAG, "failed to start authentication", it)
                onResult(RESULT_UNAVAILABLE)
            }
    }

    private fun buildInfo(activity: FragmentActivity): BiometricPrompt.PromptInfo {
        val builder = BiometricPrompt.PromptInfo.Builder()
            .setTitle(activity.getString(R.string.biometric_title))
            .setSubtitle(activity.getString(R.string.biometric_subtitle))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            builder.setAllowedAuthenticators(
                BIOMETRIC_STRONG or BIOMETRIC_WEAK or DEVICE_CREDENTIAL
            )
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        return builder.build()
    }

    private fun classify(errorCode: Int): Int = when (errorCode) {
        BiometricPrompt.ERROR_LOCKOUT,
        BiometricPrompt.ERROR_USER_CANCELED,
        BiometricPrompt.ERROR_NEGATIVE_BUTTON,
        BiometricPrompt.ERROR_CANCELED,
        BiometricPrompt.ERROR_TIMEOUT -> RESULT_DENIED
        else -> RESULT_UNAVAILABLE
    }
}
