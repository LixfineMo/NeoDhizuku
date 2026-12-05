package com.neodhizuku.more.ui.page.settings.biometric

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope

import com.neodhizuku.more.data.common.util.BiometricAuth
import com.neodhizuku.more.data.common.util.BiometricOnceMode
import com.neodhizuku.more.data.common.util.BiometricScope
import com.neodhizuku.more.data.settings.repo.SettingsRepo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

data class BiometricState(
    val enabled: Boolean = false,
    val scopes: Set<String> = BiometricScope.ALL.toSet(),
    val onceMode: String = BiometricOnceMode.DEFAULT,
    val writeOnly: Boolean = true,
    val allowUnauthorizedOnce: Boolean = false,
    val unavailable: Boolean = false
)

/**
 * 生物保护配置。
 * 总开关与逐项操作分别落盘；启用前检查设备凭据是否可用，并弹出一次风险确认。
 */
class BiometricViewModel : ViewModel(), KoinComponent {

    private val settingsRepo by inject<SettingsRepo>()
    private val context by inject<Context>()

    var state by mutableStateOf(BiometricState())
        private set

    var showConsent by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.flowBiometricEnabled().collect { enabled ->
                state = state.copy(enabled = enabled)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.flowBiometricScopes().collect { raw ->
                state = state.copy(scopes = BiometricScope.parse(raw))
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.flowBiometricOnceMode().collect { raw ->
                state = state.copy(onceMode = BiometricOnceMode.of(raw))
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.flowBiometricOnceWriteOnly().collect { enabled ->
                state = state.copy(writeOnly = enabled)
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.flowExperimentalAllowUnauthorizedOnce().collect { enabled ->
                state = state.copy(allowUnauthorizedOnce = enabled)
            }
        }
    }

    fun requestEnable(checked: Boolean) {
        if (!checked) {
            setEnabled(false)
            return
        }
        if (!BiometricAuth.canProtect(context)) {
            state = state.copy(unavailable = true)
            return
        }
        showConsent = true
    }

    fun confirmEnable() {
        showConsent = false
        setEnabled(true)
    }

    fun dismissConsent() {
        showConsent = false
    }

    fun clearUnavailable() {
        state = state.copy(unavailable = false)
    }

    fun setScope(scope: String, enabled: Boolean) {
        val next = state.scopes.toMutableSet().apply {
            if (enabled) add(scope) else remove(scope)
        }
        state = state.copy(scopes = next)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.biometricScopes = BiometricScope.flatten(next)
        }
    }

    fun setWriteOnly(value: Boolean) {
        state = state.copy(writeOnly = value)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.isBiometricOnceWriteOnly = value
        }
    }

    fun setOnceMode(mode: String) {
        val value = BiometricOnceMode.of(mode)
        state = state.copy(onceMode = value)
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.biometricOnceMode = value
        }
    }

    private fun setEnabled(value: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            settingsRepo.isBiometricEnabled = value
        }
    }
}
