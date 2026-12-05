package com.neodhizuku.more.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.fragment.app.FragmentActivity
import com.neodhizuku.more.data.common.util.BiometricAuth
import com.neodhizuku.more.data.common.util.BiometricOnceMode
import com.neodhizuku.more.data.common.util.BiometricScope
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import org.koin.compose.koinInject

/**
 * 修改应用权限前的验证闸门。
 * 生物保护总开关开启且「修改权限」在保护范围内时，先验证再执行动作。
 * 拿不到 FragmentActivity 或设备凭据不可用时直接执行，避免把用户锁在界面外。
 */
@Composable
fun rememberBiometricModifyGate(): (() -> Unit) -> Unit {
    val context = LocalContext.current
    val settingsRepo: SettingsRepo = koinInject()
    return remember(context, settingsRepo) {
        { action: () -> Unit ->
            val activity = context as? FragmentActivity
            val required = runCatching {
                if (!settingsRepo.isBiometricEnabled) false
                else BiometricOnceMode.of(settingsRepo.biometricOnceMode) ==
                    BiometricOnceMode.ALWAYS ||
                    BiometricScope.enabled(settingsRepo.biometricScopes, BiometricScope.MODIFY)
            }.getOrDefault(false)
            if (!required || activity == null || !BiometricAuth.canProtect(activity)) {
                action()
            } else {
                BiometricAuth.prompt(activity) { result ->
                    if (result == BiometricAuth.RESULT_AUTHENTICATED) action()
                }
            }
        }
    }
}
