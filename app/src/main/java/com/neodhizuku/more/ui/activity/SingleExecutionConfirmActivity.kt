package com.neodhizuku.more.ui.activity

import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.fragment.app.FragmentActivity
import com.google.accompanist.drawablepainter.rememberDrawablePainter
import com.neodhizuku.more.R
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.data.common.util.BiometricAuth
import com.neodhizuku.more.data.common.util.getPackageInfoForUid
import com.neodhizuku.more.data.common.util.signature
import com.neodhizuku.more.server.AlertNotifier
import com.neodhizuku.more.server.ClientApiVersion
import com.neodhizuku.more.server.SingleExecutionGrant
import com.neodhizuku.more.server.SingleExecutionStore
import com.neodhizuku.more.ui.component.ClientApiBadge
import com.neodhizuku.more.ui.theme.DhizukuTheme
import com.rosan.dhizuku.shared.DhizukuVariables
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import com.neodhizuku.more.ui.widget.rememberIsTv

/**
 * 未授权应用「单次执行」的确认页。
 * 验证通过后先写入临时授权，再回写放行结果，本次调用随即继续执行。
 */
class SingleExecutionConfirmActivity : FragmentActivity(), KoinComponent {
    private val settingsRepo by inject<SettingsRepo>()
    private var transparentSheet = false

    companion object {
        private const val TAG = "SingleExecution"

        const val UID_ERR = -1
        const val AUTO_DENY_SECONDS = 15
        const val AUTHENTICATION_GRACE_SECONDS = 5

        private const val SHEET_MAX_HEIGHT_FRACTION = 0.72f
        private const val SHEET_ENTER_MS = 280
        private const val DISMISS_DRAG_DP = 120
        private const val SCRIM_ALPHA = 0.32f
        private const val BOTTOM_BUTTON_MARGIN_DP = 24
        private const val KEY_UID = "neo_single_uid"
    }

    private val coroutineScope = CoroutineScope(Dispatchers.IO)
    private var uid by mutableIntStateOf(UID_ERR)
    private var needVerify by mutableStateOf(false)
    private var verifyUnavailable by mutableStateOf(false)
    private var timeLeft by mutableIntStateOf(AUTO_DENY_SECONDS)
    private var shouldShowDialog by mutableStateOf(true)
    private val decided = AtomicBoolean(false)
    private val processing = AtomicBoolean(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        transparentSheet = runCatching {
            settingsRepo.isExperimentalTransparentPermissionSheet
        }.getOrDefault(false)
        val savedUid = savedInstanceState?.getInt(KEY_UID, UID_ERR) ?: UID_ERR
        resolveUid(intent, savedUid)
        if (uid == UID_ERR || SingleExecutionStore.current(uid) == null) {
            finish()
            return
        }
        refreshVerifyState()

        setContent {
            DhizukuTheme {
                if (shouldShowDialog) {
                    LaunchedEffect(Unit) {
                        var left = AUTO_DENY_SECONDS
                        while (left > 0 && !decided.get() && !processing.get()) {
                            delay(1000)
                            left--
                            timeLeft = left
                        }
                        if (!decided.get() && !processing.get()) finishWithResult(false)
                    }
                }
                if (shouldShowDialog) {
                    if (!showDialog()) LaunchedEffect(Unit) { finishWithResult(false) }
                } else {
                    LaunchedEffect(Unit) { finish() }
                }
            }
        }
    }

    private fun resolveUid(intent: Intent?, savedUid: Int) {
        val fromIntent = intent?.getIntExtra(DhizukuVariables.PARAM_CLIENT_UID, UID_ERR)
            ?: UID_ERR
        val candidate = if (fromIntent != UID_ERR) fromIntent else savedUid
        if (candidate != UID_ERR && packageManager.getPackageInfoForUid(candidate) != null) {
            uid = candidate
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        resolveUid(intent, UID_ERR)
        refreshVerifyState()
    }

    /** 验证要求与设备能力一并刷新；缺凭据时按拒绝处理，不静默放行 */
    private fun refreshVerifyState() {
        needVerify = SingleExecutionStore.current(uid)?.needVerify == true
        verifyUnavailable = needVerify && !BiometricAuth.canProtect(this)
        Log.i(TAG, "verify state: uid=$uid need=$needVerify unavailable=$verifyUnavailable")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_UID, uid)
    }

    override fun onDestroy() {
        if (!isChangingConfigurations && uid != UID_ERR && !decided.get()) {
            SingleExecutionStore.resolve(uid, false)
        }
        AlertNotifier.cancelSingleExecution(this)
        super.onDestroy()
    }

    /** 结果只回写一次；进程内等待的服务端线程随即被唤醒 */
    private fun finishWithResult(granted: Boolean) {
        if (!decided.compareAndSet(false, true)) return
        if (uid != UID_ERR) SingleExecutionStore.resolve(uid, granted)
        runOnUiThread {
            shouldShowDialog = false
            finish()
        }
    }

    /**
     * 确认执行前的生物验证。调用方在 IO 线程等待；凭据缺失、取消、超时均按拒绝处理。
     * 单次执行拒绝不会把用户锁在界面外，因此无凭据时不予放行。
     */
    private fun awaitAuthentication(): Boolean {
        if (!BiometricAuth.canProtect(this)) {
            Log.w(TAG, "credential unavailable, execution denied")
            return false
        }
        val latch = CountDownLatch(1)
        val granted = AtomicBoolean(false)
        runOnUiThread {
            BiometricAuth.prompt(this) { result ->
                Log.i(TAG, "authentication result=$result")
                if (result == BiometricAuth.RESULT_AUTHENTICATED) granted.set(true)
                latch.countDown()
            }
        }
        val finished = latch.await(
            (AUTO_DENY_SECONDS + AUTHENTICATION_GRACE_SECONDS).toLong(),
            TimeUnit.SECONDS
        )
        if (!finished) Log.w(TAG, "authentication did not finish in time")
        return finished && granted.get()
    }

    @Composable
    private fun showDialog(): Boolean {
        val packageInfo = packageManager.getPackageInfoForUid(uid) ?: return false
        val packageName = packageInfo.packageName
        val applicationInfo = packageInfo.applicationInfo
        val icon = applicationInfo?.loadIcon(packageManager)
            ?: packageManager.defaultActivityIcon
        val label = applicationInfo?.loadLabel(packageManager) ?: packageName

        val progress by animateFloatAsState(
            targetValue = (timeLeft.toFloat() / AUTO_DENY_SECONDS).coerceIn(0f, 1f),
            animationSpec = tween(durationMillis = 1000, easing = LinearEasing),
            label = "single_countdown_progress"
        )

        val versionName = packageInfo.versionName ?: "-"
        val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
        val targetSdk = applicationInfo?.targetSdkVersion ?: -1
        val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()) }
        val installedText = remember(packageName) {
            dateFormat.format(Date(packageInfo.firstInstallTime))
        }
        val updatedText = remember(packageName) {
            dateFormat.format(Date(packageInfo.lastUpdateTime))
        }
        val signatureText = remember(packageName) {
            val raw = packageInfo.signature
            if (raw.isNullOrEmpty()) "-" else raw.take(16)
        }

        val sheetColors = permissionSheetColors(transparentSheet)
        val isTv = rememberIsTv()
        val safeFocus = remember { FocusRequester() }
        LaunchedEffect(isTv) {
            if (isTv) {
                delay(300)
                runCatching { safeFocus.requestFocus() }
            }
        }
        val gray = sheetColors.muted
        val handleColor = sheetColors.handle

        val density = LocalDensity.current
        var dragDp by remember { mutableStateOf(0f) }
        var settling by remember { mutableStateOf(false) }
        val settleAnim by animateFloatAsState(
            targetValue = if (settling) 0f else dragDp,
            animationSpec = tween(durationMillis = 220),
            label = "single_sheet_settle"
        )
        val offsetDp = if (settling) settleAnim else dragDp
        val dismissDistanceDp = DISMISS_DRAG_DP.toFloat()

        val screenHeightDp = LocalConfiguration.current.screenHeightDp
        var entered by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { entered = true }
        val enterOffsetDp by animateFloatAsState(
            targetValue = if (entered) 0f else screenHeightDp.toFloat(),
            animationSpec = tween(durationMillis = SHEET_ENTER_MS, easing = FastOutSlowInEasing),
            label = "single_sheet_enter"
        )
        val sheetOffsetDp = offsetDp + enterOffsetDp

        fun deny() {
            shouldShowDialog = false
            finishWithResult(false)
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { event ->
                    if (event.type == KeyEventType.KeyDown &&
                        (event.key == Key.Back || event.key == Key.Escape)
                    ) {
                        deny()
                        true
                    } else false
                }
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.scrim.copy(alpha = SCRIM_ALPHA))
                    .clickable { deny() }
            )

            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = (screenHeightDp * SHEET_MAX_HEIGHT_FRACTION).dp)
                    .offset(y = sheetOffsetDp.dp)
                    .draggable(
                        state = rememberDraggableState { delta ->
                            settling = false
                            dragDp = (dragDp + delta / density.density).coerceAtLeast(0f)
                        },
                        orientation = Orientation.Vertical,
                        onDragStopped = {
                            if (dragDp >= dismissDistanceDp) deny() else settling = true
                        }
                    )
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .background(sheetColors.sheet)
                    .padding(horizontal = 20.dp)
                    .navigationBarsPadding()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(handleColor)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Image(
                    painter = rememberDrawablePainter(drawable = icon),
                    contentDescription = null,
                    modifier = Modifier
                        .size(32.dp)
                        .align(Alignment.CenterHorizontally)
                )

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Spacer(modifier = Modifier.weight(1f))
                    Text(
                        text = label.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        textAlign = TextAlign.Center,
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterEnd,
                    ) {
                        ClientApiBadge(version = ClientApiVersion.of(uid))
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = packageName,
                    style = MaterialTheme.typography.bodySmall,
                    color = gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(16.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progress.coerceIn(0f, 1f))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = if (timeLeft > 0) {
                        stringResource(R.string.auto_deny_in_seconds, timeLeft)
                    } else {
                        stringResource(R.string.denying_access)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = gray,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(14.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(sheetColors.panel)
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    InfoRow(
                        label = stringResource(R.string.perm_info_version),
                        value = "$versionName ($versionCode)"
                    )
                    InfoRow(
                        label = stringResource(R.string.perm_info_target_sdk),
                        value = if (targetSdk > 0) targetSdk.toString() else "-"
                    )
                    InfoRow(
                        label = stringResource(R.string.perm_info_installed),
                        value = installedText
                    )
                    InfoRow(
                        label = stringResource(R.string.perm_info_updated),
                        value = updatedText
                    )
                    InfoRow(
                        label = stringResource(R.string.perm_info_signature),
                        value = signatureText
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (verifyUnavailable) {
                    Text(
                        text = stringResource(R.string.single_exec_no_credential),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                }

                PermissionButtons(
                    vertical = isTv,
                    sheetColors = sheetColors,
                    safeFocus = safeFocus,
                    agreeText = stringResource(R.string.single_exec_confirm),
                    refuseText = stringResource(R.string.single_exec_deny),
                    bottomMarginDp = BOTTOM_BUTTON_MARGIN_DP,
                    onAgree = {
                        if (processing.compareAndSet(false, true)) {
                            coroutineScope.launch {
                                val allowed = when {
                                    !needVerify -> true
                                    verifyUnavailable -> false
                                    else -> awaitAuthentication()
                                }
                                Log.i(TAG, "confirm result=$allowed uid=$uid")
                                if (allowed) {
                                    SingleExecutionGrant.grant(
                                        uid,
                                        packageManager.getPackageInfoForUid(uid)?.signature
                                    )
                                }
                                shouldShowDialog = false
                                finishWithResult(allowed)
                            }
                        }
                    },
                    onRefuse = { deny() }
                )
            }
        }
        return true
    }

    @Composable
    private fun InfoRow(label: String, value: String) {
        val gray = MaterialTheme.colorScheme.onSurfaceVariant
        Row(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = gray,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
    }
}
