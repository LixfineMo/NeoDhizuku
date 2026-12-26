package com.neodhizuku.more.ui.activity

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import androidx.core.text.HtmlCompat
import androidx.fragment.app.FragmentActivity
import com.neodhizuku.more.NeoDhizuku
import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.BiometricAuth
import com.neodhizuku.more.data.common.util.BiometricScope
import com.neodhizuku.more.security.AuthGate
import com.neodhizuku.more.security.DeviceAuth
import com.neodhizuku.more.data.common.util.asFlow
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.ui.page.settings.SettingsPage
import com.neodhizuku.more.ui.theme.DhizukuTheme
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.ThemeConfig
import com.neodhizuku.more.ui.theme.UiEngineStore
import com.neodhizuku.more.ui.util.RecentsVisibility
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import androidx.core.net.toUri

class SettingsActivity : FragmentActivity(), KoinComponent {
    private val appPrefs by lazy {
        getSharedPreferences("app", MODE_PRIVATE)
    }

    private val agreementFlow by lazy {
        appPrefs.asFlow("agreement", false)
    }

    private lateinit var stringLauncher: ActivityResultLauncher<String>

    private val settingsRepo by inject<SettingsRepo>()

    private var unlocked by mutableStateOf(false)

    private var authenticating = false

    /** 电池优化弹窗只在首次（用户未曾处理过）时引导一次 */
    private val batteryPromptShownKey = "battery_optimization_prompted"

    // 语言必须在界面建立前套上，切换后才不用等下次冷启动。
    // 是唯一早于资源加载的时机。
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(
            com.neodhizuku.more.data.common.util.LocaleHelper.wrap(newBase)
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()

        // ActivityResultLauncher 必须在 Activity 进入 CREATED 前注册，
        // 放在 setContent 之后的话，部分 androidx 版本会直接抛 IllegalStateException。
        if (NeoDhizuku.on(NeoDhizuku.FixLauncherRegisterOrder)) {
            stringLauncher = registerForActivityResult(RequestPermission()) { _: Boolean -> }
        }

        super.onCreate(savedInstanceState)
        UiEngineStore.init(this)
        setContent {
            val engine by UiEngineStore.engine.collectAsState()
            // MiuixTheme 由 DhizukuTheme 在取到当前配色之后统一套，
            // 这里只提供引擎标记，避免两层主题互相覆盖。
            CompositionLocalProvider(LocalUiEngine provides engine) {
                AppRoot()
            }
        }

        if (!this::stringLauncher.isInitialized) {
            stringLauncher = registerForActivityResult(
                RequestPermission()
            ) { _: Boolean -> }
        }
        requestUnlock()
        requestPostNotificationPermission()
        requestIgnoreBatteryOptimization()
        RecentsVisibility.apply(this, ThemeConfig.getHideFromRecents(this))
    }

    private fun requestUnlock() {
        val gate = AuthGate(this)
        // 新的设备认证口径优先；没开启 Entry 时回落到原有「打开应用」生物开关。
        if (gate.mode.onEntry) {
            authenticating = true
            gate.checkEntry { ok ->
                authenticating = false
                if (ok) unlocked = true else finish()
            }
            return
        }
        val active = runCatching {
            settingsRepo.isBiometricEnabled &&
                BiometricScope.enabled(settingsRepo.biometricScopes, BiometricScope.OPEN)
        }.getOrDefault(false)
        if (!active) {
            unlocked = true
            return
        }
        // 有锁屏却弹不出验证时拒绝进入，不能因为「不可用」就放行。
        if (DeviceAuth.lockedButUnavailable(this)) {
            finish()
            return
        }
        if (!BiometricAuth.canProtect(this)) {
            unlocked = true
            return
        }
        authenticating = true
        BiometricAuth.prompt(this) { result ->
            authenticating = false
            if (result == BiometricAuth.RESULT_AUTHENTICATED) unlocked = true
            else finish()
        }
    }

    override fun onPause() {
        super.onPause()
        if (authenticating) return
        if (!unlocked) finish()
    }

    // 从多任务返回、或在设置里刚改过开关，都要重新套一次：
    // setExcludeFromRecents 只作用于当时存在的任务，新任务不继承。
    override fun onResume() {
        super.onResume()
        RecentsVisibility.apply(this, ThemeConfig.getHideFromRecents(this))
    }

    fun requestPostNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                stringLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    @SuppressLint("BatteryLife")
    fun requestIgnoreBatteryOptimization() {
        if (NeoDhizuku.on(NeoDhizuku.FixBatteryOptimizationPrompt)) {
            // 只引导一次；用户从系统设置里改回来后不反复打扰。
            if (appPrefs.getBoolean(batteryPromptShownKey, false)) return
            appPrefs.edit { putBoolean(batteryPromptShownKey, true) }
        }
        val powerManager = getSystemService(POWER_SERVICE) as PowerManager
        if (!powerManager.isIgnoringBatteryOptimizations(packageName)) {
            try {
                startActivity(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        ("package:$packageName").toUri()
                    )
                )
            } catch (_: ActivityNotFoundException) {
                // Some TV and embedded system images omit this optional settings activity.
                return
            }
        }
    }

    @Composable
    private fun AppRoot() {
        DhizukuTheme {
            Surface(modifier = Modifier.fillMaxSize()) {
                if (unlocked) {
                    AgreementDialog()
                    SettingsPage(windowInsets = WindowInsets.safeDrawing)
                }
            }
        }
    }

    @Composable
    private fun AgreementDialog() {
        val agreement by agreementFlow.collectAsState(false)
        if (agreement) return

        AlertDialog(onDismissRequest = { }, title = {
            Text(text = stringResource(id = R.string.agreement_title))
        }, text = {
            val textColor = AlertDialogDefaults.textContentColor.toArgb()
            AndroidView(factory = {
                TextView(it).apply {
                    setTextColor(textColor)
                    movementMethod = LinkMovementMethod.getInstance()
                    text = HtmlCompat.fromHtml(
                        context.getString(R.string.agreement_text),
                        HtmlCompat.FROM_HTML_MODE_COMPACT
                    )
                }
            })
        }, dismissButton = {
            NeoTextButton(onClick = {
                this@SettingsActivity.finish()
            }, text = stringResource(id = R.string.cancel))
        }, confirmButton = {
            NeoTextButton(onClick = {
                appPrefs.edit(true) {
                    putBoolean("agreement", true)
                }
            }, text = stringResource(id = R.string.agree_text))
        })
    }
}