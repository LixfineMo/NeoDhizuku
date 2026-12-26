package com.neodhizuku.more.ui.page.settings.debug

import com.neodhizuku.more.ui.widget.tvTextFieldNavigation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import com.neodhizuku.more.ui.component.NeoButton
import androidx.compose.material3.MaterialTheme
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.combine

import org.koin.androidx.compose.koinViewModel

@Composable
fun RuntimeParamPage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: RuntimeParamViewModel = koinViewModel()
) {
    val allGroups = remember(viewModel.revision) { RuntimeParamCatalog.groups() }
    val total = allGroups.sumOf { it.params.size }
    val query = viewModel.query.trim()
    val groups = allGroups.map { group ->
        group.copy(
            params = group.params.filter {
                query.isBlank() || it.name.contains(query, ignoreCase = true) ||
                    it.hint.contains(query, ignoreCase = true)
            }
        )
    }.filter { it.params.isNotEmpty() }
    val shown = groups.sumOf { it.params.size }
    val editing = viewModel.editing

    DebugScaffold(
        title = stringResource(R.string.debug_params_title),
        windowInsets = windowInsets,
        onBack = { navController.navigateUp() },
        actions = {
            NeoTextButton(onClick = { viewModel.refresh() }, text = stringResource(R.string.debug_info_refresh))
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp).combine(padding),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item("params_notice") {
                Text(
                    stringResource(R.string.debug_params_notice),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item("params_search") {
                OutlinedTextField(
                    value = viewModel.query,
                    onValueChange = { viewModel.updateQuery(it) },
                    modifier = Modifier.fillMaxWidth().tvTextFieldNavigation(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.debug_search)) }
                )
            }
            item("params_count") {
                Text(
                    stringResource(R.string.debug_params_count, shown, total),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (viewModel.message.isNotBlank()) {
                item("params_message") {
                    Text(
                        viewModel.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            item("params_ui_override") { UiOverrideCard { viewModel.refresh() } }
            if (groups.isEmpty()) {
                item("params_empty") {
                    Text(
                        stringResource(R.string.debug_params_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            groups.forEach { group ->
                item("group_${group.name}") {
                    Surface(
                        onClick = { viewModel.toggleGroup(group.name) },
                        color = Color.Transparent,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${group.name} (${group.params.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                if (group.name in viewModel.collapsed) "+" else "-",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (group.name !in viewModel.collapsed) {
                    items(group.params, key = { "${group.name}.${it.name}" }) { param ->
                        ParamCard(param) { viewModel.open(param) }
                    }
                }
            }
        }
    }

    if (editing != null) {
        DebugValueDialog(
            name = editing.name,
            value = runCatching { editing.read() }.getOrDefault(""),
            hint = editing.hint,
            onConfirm = { viewModel.confirm(it) },
            onDismiss = { viewModel.dismiss() }
        )
    }
}

@Composable
private fun UiOverrideCard(onChanged: () -> Unit) {
    val kinds = listOf("device_owner", "profile_owner", "device_admin")
    NeoCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text(
                stringResource(R.string.debug_params_ui_title),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    stringResource(R.string.debug_params_ui_force),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = DebugUiOverrides.forceActivatedDisplay,
                    onCheckedChange = {
                        DebugUiOverrides.applyForceActivatedDisplay(it)
                        onChanged()
                    }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                kinds.forEach { kind ->
                    val selected = DebugUiOverrides.forceActivationKind == kind
                    if (selected) {
                        NeoButton(
                            onClick = {
                                DebugUiOverrides.applyForceActivationKind(kind)
                                onChanged()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(kind, style = MaterialTheme.typography.labelSmall) }
                    } else {
                        NeoOutlinedButton(
                            onClick = {
                                DebugUiOverrides.applyForceActivationKind(kind)
                                onChanged()
                            },
                            modifier = Modifier.weight(1f)
                        ) { Text(kind, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            NeoTextButton(onClick = {
                DebugUiOverrides.reset()
                onChanged()
            }, text = stringResource(R.string.debug_params_ui_reset))
        }
    }
}

@Composable
private fun ParamCard(param: RuntimeParam, onClick: () -> Unit) {
    NeoCard(modifier = Modifier.fillMaxWidth()) {
        Surface(
            onClick = onClick,
            color = Color.Transparent,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(param.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        param.kind.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (param.hint.isNotBlank()) {
                        Text(
                            param.hint,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Text(
                    runCatching { param.read() }.getOrDefault("?").ifBlank { "\"\"" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }
    }
}
