package com.neodhizuku.more.ui.page.settings.biometric

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.BiometricAuth
import com.neodhizuku.more.data.common.util.BiometricOnceMode
import com.neodhizuku.more.data.common.util.BiometricScope
import com.neodhizuku.more.ui.component.NeoAlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel
import top.yukonga.miuix.kmp.basic.ListPopupColumn
import top.yukonga.miuix.kmp.window.WindowListPopup

/**
 * 生物保护配置。总开关控制是否启用，逐项开关决定哪些操作需要验证。
 * 两套 UI 引擎共用 NeoCard 与 NeoAlertDialog。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BiometricPage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: BiometricViewModel = koinViewModel()
) {
    val state = viewModel.state
    val context = LocalContext.current
    val canProtect = remember(context) { BiometricAuth.canProtect(context) }

    if (viewModel.showConsent) {
        NeoAlertDialog(
            onDismissRequest = viewModel::dismissConsent,
            title = { Text(stringResource(R.string.biometric_protection)) },
            text = { Text(stringResource(R.string.biometric_consent_text)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmEnable) {
                    Text(stringResource(R.string.confirm))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissConsent) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (state.unavailable) {
        NeoAlertDialog(
            onDismissRequest = viewModel::clearUnavailable,
            title = { Text(stringResource(R.string.biometric_protection)) },
            text = { Text(stringResource(R.string.biometric_unavailable)) },
            confirmButton = {
                TextButton(onClick = viewModel::clearUnavailable) {
                    Text(stringResource(R.string.confirm))
                }
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .windowInsetsPadding(windowInsets.exclude(WindowInsetsSides.Bottom))
            .fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = { navController.navigateUp() }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                title = { Text(stringResource(R.string.biometric_protection)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("master") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    ScopeSwitch(
                        title = stringResource(R.string.biometric_protection),
                        desc = stringResource(R.string.biometric_protection_desc),
                        checked = state.enabled,
                        onChange = viewModel::requestEnable
                    )
                }
            }

            item("once") {
                var onceMenu by remember { mutableStateOf(false) }
                val onceLabels = listOf(
                    stringResource(R.string.biometric_once_disabled),
                    stringResource(R.string.biometric_once_unauthorized),
                    stringResource(R.string.biometric_once_always)
                )
                val selected = BiometricOnceMode.ALL.indexOf(state.onceMode)
                    .coerceAtLeast(0)
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onceMenu = true }
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.biometric_once_verify_title),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                if (state.onceMode == BiometricOnceMode.UNAUTHORIZED &&
                                    !state.allowUnauthorizedOnce
                                ) {
                                    Text(
                                        stringResource(R.string.biometric_once_requires_switch),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                onceLabels[selected],
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        OnceModePopup(
                            expanded = onceMenu,
                            onDismiss = { onceMenu = false },
                            labels = onceLabels,
                            selected = selected,
                            onSelect = { index ->
                                viewModel.setOnceMode(BiometricOnceMode.ALL[index])
                            }
                        )
                        AnimatedVisibility(
                            visible = state.onceMode != BiometricOnceMode.DISABLED
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                )
                                ScopeSwitch(
                                    title = stringResource(R.string.biometric_once_write_only),
                                    desc = "",
                                    checked = state.writeOnly,
                                    onChange = viewModel::setWriteOnly
                                )
                                if (!canProtect) {
                                    Text(
                                        text = stringResource(R.string.single_exec_no_credential),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(
                                            horizontal = 16.dp, vertical = 8.dp
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item("scopes_title") {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    stringResource(R.string.biometric_scopes_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("scopes") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val entries = listOf(
                            BiometricScope.OPEN to R.string.biometric_scope_open,
                            BiometricScope.GRANT to R.string.biometric_scope_grant,
                            BiometricScope.WIPE to R.string.biometric_scope_wipe,
                            BiometricScope.MODIFY to R.string.biometric_scope_modify
                        )
                        entries.forEachIndexed { index, (scope, label) ->
                            if (index > 0) {
                                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            }
                            ScopeSwitch(
                                title = stringResource(label),
                                desc = "",
                                checked = scope in state.scopes,
                                enabled = state.enabled,
                                onChange = { viewModel.setScope(scope, it) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScopeSwitch(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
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
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            enabled = enabled
        )
    }
}

@Composable
private fun OnceModePopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    if (LocalUiEngine.current == UiEngine.MIUIX) {
        WindowListPopup(show = expanded, onDismissRequest = onDismiss) {
            ListPopupColumn {
                labels.forEachIndexed { index, label ->
                    NeoDropdownItem(
                        text = label,
                        selected = index == selected,
                        onClick = {
                            onDismiss()
                            onSelect(index)
                        }
                    )
                }
            }
        }
        return
    }
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        labels.forEachIndexed { index, label ->
            DropdownMenuItem(
                text = {
                    Text(
                        label,
                        fontSize = 16.sp,
                        fontWeight = if (index == selected) FontWeight.Bold
                        else FontWeight.Normal
                    )
                },
                leadingIcon = if (index == selected) {
                    { Icon(Icons.TwoTone.Check, contentDescription = null) }
                } else null,
                onClick = {
                    onDismiss()
                    onSelect(index)
                }
            )
        }
    }
}
