package com.neodhizuku.more.ui.page.settings.experimental

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.twotone.Warning
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoCard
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.ui.page.settings.SettingsRoute
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExperimentalPage(
    windowInsets: WindowInsets,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    viewModel: ExperimentalViewModel = koinViewModel()
) {

    LaunchedEffect(Unit) {
        viewModel.collect()
    }

    // 开启任何一项之前都要确认
    viewModel.pendingEnable?.let { feature ->
        EnableWarningDialog(
            featureTitle = featureTitle(feature),
            onConfirm = { viewModel.confirmPending() },
            onDismiss = { viewModel.dismissPending() }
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
                title = {
                    Text(stringResource(R.string.experimental_title))
                }
            )
        }
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(it)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item("experimental_note") {
                NoteCard()
            }

            item("experimental_card") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        SwitchEntry(
                            title = stringResource(R.string.experimental_quick_activate_fix),
                            desc = stringResource(R.string.experimental_quick_activate_fix_desc),
                            checked = viewModel.state.quickActivateFix,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.QuickActivateFix, enabled
                                )
                            }
                        )
                        if (viewModel.state.quickActivateFix) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        navController.navigate(SettingsRoute.QuickActivate.route)
                                    }
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.quick_activate_entry_title),
                                    style = MaterialTheme.typography.bodyLarge
                                )
                                Text(
                                    text = stringResource(R.string.quick_activate_entry_dsp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchEntry(
                            title = stringResource(R.string.experimental_delegation_cleanup),
                            desc = stringResource(R.string.experimental_delegation_cleanup_desc),
                            checked = viewModel.state.delegationCleanup,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.DelegationCleanup, enabled
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchEntry(
                            title = stringResource(R.string.experimental_verbose_log),
                            desc = stringResource(R.string.experimental_verbose_log_desc),
                            checked = viewModel.state.verboseLog,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.VerboseLog, enabled
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchEntry(
                            title = stringResource(R.string.experimental_strict_whitelist),
                            desc = stringResource(R.string.experimental_strict_whitelist_desc),
                            checked = viewModel.state.strictWhitelist,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.StrictWhitelist, enabled
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchEntry(
                            title = stringResource(R.string.experimental_allow_unauthorized_once),
                            desc = stringResource(R.string.experimental_allow_unauthorized_once_desc),
                            checked = viewModel.state.allowUnauthorizedOnce,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.AllowUnauthorizedOnce, enabled
                                )
                            }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        SwitchEntry(
                            title = stringResource(R.string.experimental_transparent_permission_sheet),
                            desc = stringResource(R.string.experimental_transparent_permission_sheet_desc),
                            checked = viewModel.state.transparentPermissionSheet,
                            onCheckedChange = { enabled ->
                                viewModel.requestToggle(
                                    ExperimentalFeature.TransparentPermissionSheet, enabled
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun featureTitle(feature: ExperimentalFeature): String = stringResource(
    when (feature) {
        ExperimentalFeature.QuickActivateFix -> R.string.experimental_quick_activate_fix
        ExperimentalFeature.DelegationCleanup -> R.string.experimental_delegation_cleanup
        ExperimentalFeature.VerboseLog -> R.string.experimental_verbose_log
        ExperimentalFeature.StrictWhitelist -> R.string.experimental_strict_whitelist
        ExperimentalFeature.AllowUnauthorizedOnce ->
            R.string.experimental_allow_unauthorized_once
        ExperimentalFeature.TransparentPermissionSheet ->
            R.string.experimental_transparent_permission_sheet
    }
)

@Composable
private fun NoteCard() {
    NeoCard {
        Row(
            modifier = Modifier.padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = Icons.TwoTone.Warning,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = stringResource(R.string.experimental_note_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.experimental_note_dsp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SwitchEntry(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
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
            Text(
                desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun EnableWarningDialog(
    featureTitle: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(imageVector = Icons.TwoTone.Warning, contentDescription = null)
        },
        title = {
            Text(featureTitle)
        },
        text = {
            Text(stringResource(R.string.experimental_enable_warning))
        },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(stringResource(R.string.experimental_enable_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}
