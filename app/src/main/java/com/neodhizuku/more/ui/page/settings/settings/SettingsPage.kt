package com.neodhizuku.more.ui.page.settings.settings

import com.neodhizuku.more.ui.widget.tvTextFieldNavigation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.plus
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.ArrowDropDown
import com.neodhizuku.more.ui.component.NeoEntryIndicator
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoDropdownMenu
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.component.NeoCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.LocaleHelper
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.ui.page.settings.debug.DebugUiOverrides
import com.neodhizuku.more.server.ServiceStatus
import com.neodhizuku.more.ui.page.settings.SettingsRoute
import com.neodhizuku.more.ui.theme.exclude
import com.neodhizuku.more.ui.theme.combine

import org.koin.androidx.compose.koinViewModel
import androidx.compose.material3.Switch
import androidx.compose.runtime.collectAsState
import androidx.compose.foundation.clickable
import com.neodhizuku.more.ui.theme.ThemeConfig
import com.neodhizuku.more.ui.theme.ThemeSettings
import com.neodhizuku.more.ui.widget.tvFocusBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPage(
    windowInsets: WindowInsets,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    /** 底部四页之间用翻页切换，其余路由交给 NavController */
    onSelectTab: (String) -> Unit = { route ->
        runCatching { navController.navigate(route) }
    },
    viewModel: SettingsViewModel = koinViewModel()
) {
    // 设备管理员也算已激活，管理分区（软件管理 / 黑名单 / 授权）同样可用
    val isOwner = DebugUiOverrides.displayState().isActive

    LaunchedEffect(Unit) {
        viewModel.collect()
    }

    val context = LocalContext.current
    val themeSettings by remember(context) { ThemeConfig.getThemeFlow(context) }
        .collectAsState(initial = ThemeSettings())

    var showLogLimitDialog by remember { mutableStateOf(false) }
    if (showLogLimitDialog) {
        LogLimitDialog(
            current = viewModel.state.appDailyLogLimit,
            onDismiss = { showLogLimitDialog = false },
            onSave = {
                viewModel.setAppDailyLogLimit(it)
                showLogLimitDialog = false
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .windowInsetsPadding(windowInsets.exclude(WindowInsetsSides.Bottom))
            .fillMaxSize(),
        // 外层 NavHost 已应用 Scaffold 的 padding（含系统 inset 与底栏高度），
        // 这里再处理一次 Bottom 会导致列表底部多出一块空白。
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    NeoIconButton(onClick = {
                        navController.navigateUp()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                title = {
                    Text(stringResource(R.string.settings))
                }
            )
        }) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp).combine(contentPadding),
            modifier = Modifier
                .fillMaxSize()
                .padding(it),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            // 管理分区只在已激活时显示，未激活时没有可管理的内容
            if (isOwner) item("manage_title") {
                Text(
                    stringResource(R.string.settings_manage_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (isOwner) item("manage_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.home_app_management_title),
                            desc = stringResource(
                                R.string.settings_manage_apps_desc,
                                ServiceStatus.authorizedCount
                            ),
                            onClick = {
                                onSelectTab(SettingsRoute.AppManagement.route)
                            }
                        )
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.app_tab_blocked),
                            desc = stringResource(R.string.settings_manage_blocklist_desc),
                            onClick = {
                                navController.navigate(SettingsRoute.Blocklist.route)
                            }
                        )
                    }
                }
            }

            // 安全：入口形式，具体项在安全页内
            item("security_title") {
                Text(
                    stringResource(R.string.settings_security_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("security_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.security_title),
                            desc = stringResource(R.string.settings_security_desc),
                            onClick = {
                                navController.navigate(SettingsRoute.Security.route)
                            }
                        )
                        // DAX 化 Xposed 模块：服务板块常驻入口。
                        // 未激活时页内显示「未检测到框架」。
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.hook_config_entry_title),
                            desc = stringResource(R.string.hook_config_entry_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> hook_config" }
                                navController.navigate(SettingsRoute.HookConfig.route)
                            }
                        )
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.delegation_title),
                            desc = stringResource(R.string.delegation_entry_dsp),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> delegation" }
                                navController.navigate(SettingsRoute.Delegation.route)
                            }
                        )
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.device_auth_title),
                            desc = stringResource(R.string.settings_biometric_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> device_auth" }
                                navController.navigate(SettingsRoute.DeviceAuth.route)
                            }
                        )
                    }
                }
            }

            // 账户与用户：经 Shizuku 执行，两个入口并列
            if (isOwner) item("account_title") {
                Text(
                    stringResource(R.string.account_section_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (isOwner) item("account_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.account_manager_title),
                            desc = stringResource(R.string.account_manager_entry_dsp),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> account_manager" }
                                navController.navigate(SettingsRoute.AccountManager.route)
                            }
                        )
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.user_manager_title),
                            desc = stringResource(R.string.user_manager_entry_dsp),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> user_manager" }
                                navController.navigate(SettingsRoute.UserManager.route)
                            }
                        )
                    }
                }
            }

            // 调用记录常驻：未激活也能查看运行日志
            item("logs_title") {
                Text(
                    stringResource(R.string.nav_call_log),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("logs_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.nav_call_log),
                            desc = stringResource(R.string.settings_manage_calllog_desc),
                            onClick = {
                                onSelectTab(SettingsRoute.CallLog.route)
                            }
                        )
                    }
                }
            }

            item("log_limit_card") {
                NeoCard {
                    ManageEntry(
                        title = stringResource(R.string.settings_app_daily_log_limit),
                        desc = when {
                            viewModel.state.appDailyLogLimit == 0 ->
                                stringResource(R.string.call_log_disabled)
                            viewModel.state.appDailyLogLimit < 0 ->
                                stringResource(R.string.settings_app_daily_log_limit_unlimited)
                            else -> stringResource(
                                R.string.settings_app_daily_log_limit_value,
                                viewModel.state.appDailyLogLimit
                            )
                        },
                        onClick = { showLogLimitDialog = true }
                    )
                }
            }

            // 外观分区（主题页入口）
            item("appearance_title") {
                Text(
                    stringResource(R.string.settings_appearance_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("appearance_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.theme_title),
                            desc = stringResource(R.string.settings_theme_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> theme" }
                                navController.navigate(SettingsRoute.Theme.route)
                            }
                        )
                        androidx.compose.material3.HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        ManageEntry(
                            title = stringResource(R.string.layout_modify_title),
                            desc = stringResource(R.string.settings_layout_modify_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> layout_modify" }
                                navController.navigate(SettingsRoute.LayoutModify.route)
                            }
                        )
                        androidx.compose.material3.HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .tvFocusBorder()
                                .clickable { ThemeConfig.setTvAssist(context, !themeSettings.tvAssist) }
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.tv_assist_title),
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    stringResource(R.string.tv_assist_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = themeSettings.tvAssist,
                                onCheckedChange = null
                            )
                        }
                    }
                }
            }

            // 灰度功能分区：实验性开关，放在软件上方
            item("gray_title") {
                Text(
                    stringResource(R.string.settings_gray_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("gray_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ManageEntry(
                            title = stringResource(R.string.experimental_title),
                            desc = stringResource(R.string.settings_experimental_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> experimental" }
                                navController.navigate(SettingsRoute.Experimental.route)
                            }
                        )
                    }
                }
            }

            // 软件分区：语言与关于，未激活时同样可用
            item("software_title") {
                Text(
                    stringResource(R.string.settings_software_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("software_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        LanguageEntry()
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.update_settings_title),
                            desc = stringResource(R.string.settings_update_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> update_settings" }
                                navController.navigate(SettingsRoute.UpdateSettings.route)
                            }
                        )
                        HorizontalDividerSafe()
                        ManageEntry(
                            title = stringResource(R.string.about_title),
                            desc = stringResource(R.string.settings_about_desc),
                            onClick = {
                                NeoLog.d(NeoLog.NAV) { "settings -> about" }
                                navController.navigate(SettingsRoute.About.route)
                            }
                        )
                    }
                }
            }
        }
    }
}

/** 应用单日最高日志上限：-1 不限，其余为非负整数，默认 1000。 */
@Composable
private fun LogLimitDialog(
    current: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var text by remember(current) { mutableStateOf(current.toString()) }
    val value = text.toIntOrNull()
    val valid = value != null && value >= -1

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.settings_app_daily_log_limit)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { input ->
                        // 只允许负号 + 数字，且负号只能出现在开头
                        val cleaned = StringBuilder()
                        for (c in input) {
                            if (c.isDigit()) cleaned.append(c)
                            else if (c == '-' && cleaned.isEmpty()) cleaned.append(c)
                        }
                        text = cleaned.toString().take(9)
                    },
                    modifier = Modifier.fillMaxWidth().tvTextFieldNavigation(),
                    singleLine = true,
                    isError = !valid
                )
                Text(
                    text = stringResource(R.string.settings_app_daily_log_limit_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (!valid) {
                    Text(
                        text = stringResource(R.string.settings_app_daily_log_limit_invalid),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            NeoTextButton(
                onClick = { if (valid) onSave(value) },
                enabled = valid, text = stringResource(R.string.confirm)
            )
        },
        dismissButton = {
            NeoTextButton(onClick = onDismiss, text = stringResource(R.string.cancel))
        }
    )
}

@Composable
private fun HorizontalDividerSafe() {
    androidx.compose.material3.HorizontalDivider(
        modifier = Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant
    )
}

@Composable
private fun ManageEntry(
    title: String,
    desc: String = "",
    onClick: () -> Unit
) {
    // 不用 Modifier.clickable（该符号在部分 Compose foundation 版本下解析不到），
    // 改用 material3 的 Surface(onClick=...)，material3 在本模块已大量使用。
    androidx.compose.material3.Surface(
        onClick = onClick,
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (desc.isNotBlank()) {
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            NeoEntryIndicator()
        }
    }
}

@Composable
private fun LanguageEntry() {
    val context = LocalContext.current
    var expanded by remember { mutableStateOf(false) }

    val currentTag = remember { LocaleHelper.current(context) }
    var selectedTag by remember { mutableStateOf(currentTag) }

    val displayName = LocaleHelper.languages
        .firstOrNull { it.tag == selectedTag }
        ?.displayName
        ?: stringResource(R.string.settings_language_system)

    Surface(
        onClick = { expanded = true },
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(R.string.settings_language_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Box {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Icon(
                        Icons.TwoTone.ArrowDropDown,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                }

                NeoDropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false }
                ) {
                    LocaleHelper.languages.forEach { language ->
                        NeoDropdownItem(
                            text = language.displayName,
                            selected = language.tag == selectedTag,
                            badge = if (language.complete) null
                                else stringResource(R.string.settings_language_partial),
                            onClick = {
                                expanded = false
                                if (language.tag != selectedTag) {
                                    selectedTag = language.tag
                                    LocaleHelper.save(context, language.tag)
                                    // 重建才能让新语言立即生效
                                    LocaleHelper.findActivity(context)?.recreate()
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}
