package com.neodhizuku.more.ui.page.settings.biometric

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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.BiometricScope
import com.neodhizuku.more.ui.component.NeoAlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel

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
                            BiometricScope.WIPE to R.string.biometric_scope_wipe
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
