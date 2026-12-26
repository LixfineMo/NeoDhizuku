package com.neodhizuku.more.ui.page.settings.debug

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.BuildConfig
import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.UpdateEndpointConfig
import com.neodhizuku.more.data.settings.repo.SettingsRepo
import com.neodhizuku.more.dish.DishExporter
import com.neodhizuku.more.dish.DishPrefs
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.server.RequestPermissionToken
import com.neodhizuku.more.server.ServiceStatus
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.page.settings.SettingsRoute
import com.neodhizuku.more.ui.theme.ThemeConfig
import com.neodhizuku.more.ui.theme.UiEngineStore
import com.neodhizuku.more.ui.theme.combine

import org.koin.compose.koinInject

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun DebugPage(
    windowInsets: WindowInsets,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val context = LocalContext.current
    val settingsRepo = koinInject<SettingsRepo>()
    // 0 = 无弹窗，1 = 第一道确认，2 = 第二道确认
    var resetStep by remember { mutableStateOf(0) }
    var overviewRevision by remember { mutableStateOf(0) }
    var overview by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(overviewRevision) {
        overview = withContext(Dispatchers.IO) { buildOverview(context.applicationContext, settingsRepo) }
    }

    DebugScaffold(
        title = stringResource(R.string.debug_title),
        windowInsets = windowInsets,
        onBack = { navController.navigateUp() }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp).combine(padding).combine(contentPadding),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("debug_notice") {
                Text(
                    stringResource(R.string.debug_menu_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item("debug_admin_residue") {
                AdminResidueCard(navController)
            }
            item("debug_overview") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.debug_overview_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            NeoTextButton(onClick = { overviewRevision++ }, text = stringResource(R.string.debug_info_refresh))
                        }
                        overview.forEach { (label, value) ->
                            DebugInfoRow(label = label, value = value) { text ->
                                (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                                    ?.setPrimaryClip(ClipData.newPlainText("NeoDhizuku", text))
                            }
                        }
                    }
                }
            }
            item("debug_export_diag") {
                ExportDiagnoseCard()
            }
            item("debug_entry_update") {
                DebugMenuCard(
                    title = stringResource(R.string.debug_menu_update_config),
                    desc = stringResource(R.string.debug_menu_update_config_desc),
                    onClick = { navController.navigate(SettingsRoute.DebugUpdateConfig.route) }
                )
            }
            item("debug_entry_params") {
                DebugMenuCard(
                    title = stringResource(R.string.debug_menu_runtime_params),
                    desc = stringResource(R.string.debug_menu_runtime_params_desc),
                    onClick = { navController.navigate(SettingsRoute.DebugRuntimeParams.route) }
                )
            }
            item("debug_entry_info") {
                DebugMenuCard(
                    title = stringResource(R.string.debug_menu_runtime_info),
                    desc = stringResource(R.string.debug_menu_runtime_info_desc),
                    onClick = { navController.navigate(SettingsRoute.DebugRuntimeInfo.route) }
                )
            }
            item("debug_entry_files") {
                DebugMenuCard(
                    title = stringResource(R.string.debug_menu_service_files),
                    desc = stringResource(R.string.debug_menu_service_files_desc),
                    onClick = { navController.navigate(SettingsRoute.DebugServiceFiles.route) }
                )
            }
            item("debug_entry_reset") {
                DebugMenuCard(
                    title = stringResource(R.string.debug_menu_reset),
                    desc = stringResource(R.string.debug_menu_reset_desc),
                    danger = true,
                    onClick = { resetStep = 1 }
                )
            }
        }
    }

    if (resetStep == 1) {
        AlertDialog(
            onDismissRequest = { resetStep = 0 },
            title = { Text(stringResource(R.string.debug_reset_step1_title)) },
            text = { Text(stringResource(R.string.debug_reset_step1_text)) },
            confirmButton = {
                NeoTextButton(onClick = { resetStep = 2 }, text = stringResource(R.string.debug_reset_continue))
            },
            dismissButton = {
                NeoTextButton(onClick = { resetStep = 0 }, text = stringResource(R.string.cancel))
            }
        )
    }

    if (resetStep == 2) {
        AlertDialog(
            onDismissRequest = { resetStep = 0 },
            title = { Text(stringResource(R.string.debug_reset_step2_title)) },
            text = { Text(stringResource(R.string.debug_reset_step2_text)) },
            confirmButton = {
                NeoTextButton(onClick = {
                    resetStep = 0
                    AppResetter.reset(context.applicationContext)
                    val activity = context.findActivity()
                    if (activity != null) {
                        AppResetter.exit(activity)
                    } else {
                        // 拿不到 Activity 时数据仍已清空，交给系统回收进程
                        Runtime.getRuntime().exit(0)
                    }
                }, text = stringResource(R.string.debug_reset_final))
            },
            dismissButton = {
                NeoTextButton(onClick = { resetStep = 0 }, text = stringResource(R.string.cancel))
            }
        )
    }
}


/**
 * 设备身份状态卡：显示系统报告的三项身份，并提供强制清除入口。
 * 转移设备所有者后，部分机型会残留本应用的设备管理员记录，导致卸载受阻；
 * 此时 [DhizukuState.state] 三项可能全为 false，因此该卡无条件显示，
 * 清除动作不依赖状态检测。
 */
@Composable
private fun AdminResidueCard(navController: NavController) {
    val context = LocalContext.current
    var result by remember { mutableStateOf<String?>(null) }
    var confirmClear by remember { mutableStateOf(false) }
    val state = DhizukuState.state

    LaunchedEffect(Unit) { runCatching { DhizukuState.sync(context) } }

    NeoCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                stringResource(R.string.about_admin_residue_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                stringResource(R.string.about_admin_residue_dsp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                stringResource(
                    R.string.about_admin_residue_state,
                    state.isDeviceOwner.toString(),
                    state.isProfileOwner.toString(),
                    state.isDeviceAdmin.toString()
                ),
                style = MaterialTheme.typography.bodySmall
            )
            result?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
            NeoOutlinedButton(onClick = { confirmClear = true }) {
                Text(stringResource(R.string.about_admin_residue_clean))
            }
            NeoOutlinedButton(onClick = { navController.navigate(SettingsRoute.OwnerIdentity.route) }) {
                Text(stringResource(R.string.owner_identity_entry))
            }
        }
    }

    // 清除动作不看当前状态、直接调三个清理接口，属于不可逆操作，必须二次确认。
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text(stringResource(R.string.about_admin_residue_confirm_title)) },
            text = { Text(stringResource(R.string.about_admin_residue_confirm_desc)) },
            confirmButton = {
                NeoTextButton(onClick = {
                    confirmClear = false
                    val r = runCatching { DhizukuState.forceCleanup(context) }
                        .getOrDefault(emptyMap())
                    runCatching { DhizukuState.sync(context) }
                    result = if (r.isEmpty()) {
                        context.getString(R.string.about_admin_residue_failed)
                    } else {
                        r.entries.joinToString("  ") {
                            "${it.key}=${if (it.value) "ok" else "fail"}"
                        }
                    }
                }, text = stringResource(R.string.about_admin_residue_confirm_ok))
            },
            dismissButton = {
                NeoTextButton(onClick = { confirmClear = false }, text = stringResource(R.string.cancel))
            }
        )
    }
}

@Composable
private fun ExportDiagnoseCard() {
    val context = LocalContext.current
    var revision by remember { mutableStateOf(0) }
    val rows = remember(revision) { DishExporter.diagnose(context.applicationContext) }
    NeoCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.debug_export_diag_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                NeoTextButton(onClick = { revision++ }, text = stringResource(R.string.debug_info_refresh))
            }
            rows.forEach { row ->
                DebugInfoRow(label = row.substringBefore(": "), value = row.substringAfter(": ", row)) { text ->
                    (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
                        ?.setPrimaryClip(ClipData.newPlainText("NeoDhizuku", text))
                }
            }
            if (rows.none { it.contains(" E ") }) {
                Text(
                    stringResource(R.string.debug_export_diag_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun buildOverview(context: Context, settingsRepo: SettingsRepo): List<Pair<String, String>> {
    val state = DhizukuState.state
    val fileCount = runCatching { PrivateFileStore.list(context).size }.getOrDefault(0)
    return listOf(
        "versionName / versionCode" to "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
        "BUILD_TYPE / DEBUG / TEST_ONLY" to
            "${BuildConfig.BUILD_TYPE} / ${BuildConfig.DEBUG} / ${BuildConfig.TEST_ONLY}",
        "DhizukuState.state" to state.toString(),
        "DebugUiOverrides.displayState" to DebugUiOverrides.displayState().toString(),
        "ServiceStatus.isRunning / authorizedCount" to
            "${ServiceStatus.isRunning()} / ${ServiceStatus.authorizedCount}",
        "ServiceStatus.formatUptime" to ServiceStatus.formatUptime(ServiceStatus.uptimeMillis()),
        "RequestPermissionToken.size" to RequestPermissionToken.snapshot().size.toString(),
        "PrivateFileStore.list.size" to fileCount.toString(),
        "UpdateEndpoint.effectiveHost" to UpdateEndpointConfig.effectiveHost(),
        "UpdateEndpoint.autoResolve" to UpdateEndpointConfig.effectiveAutoResolve().toString(),
        "UpdateEndpoint.configPath" to UpdateEndpointConfig.configPath(context),
        "device / SDK / ABIs" to "${android.os.Build.BRAND} ${android.os.Build.MODEL} / ${android.os.Build.VERSION.SDK_INT} / ${android.os.Build.SUPPORTED_ABIS.joinToString(",")}",
        "UiEngine / ThemeMode" to "${UiEngineStore.engine.value} / ${ThemeConfig.getThemeMode(context)}",
        "ThemeConfig.monet / floatingNavBar / liquidGlass" to
            "${ThemeConfig.getUseMonet(context)} / ${ThemeConfig.getFloatingNavBar(context)} / ${ThemeConfig.getUseLiquidGlass(context)}",
        "ThemeConfig.buttonKeepBorder / followThemeColor" to
            "${ThemeConfig.getButtonKeepBorder(context)} / ${ThemeConfig.getButtonFollowThemeColor(context)}",
        "ThemeConfig.gaussianBlur / backgroundImageSet" to
            "${ThemeConfig.getGaussianBlur(context)} / ${ThemeConfig.getBackgroundImageSet(context)}",
        "SettingsRepo.appDailyLogLimit / authMode" to
            "${settingsRepo.appDailyLogLimit} / ${settingsRepo.authMode}",
        "DishPrefs.enabled / dangerous / unlimited / showLabel" to
            "${DishPrefs.enabled} / ${DishPrefs.dangerousEnabled} / ${DishPrefs.unlimitedRequests} / ${DishPrefs.showLabel}",
        "DishExporter.canCreateDocument" to DishExporter.canCreateDocument(context).toString(),
        "DishExporter.lastResult" to DishExporter.lastResult.ifBlank { "-" }
    )
}
