package com.neodhizuku.more.ui.page.settings.system_management

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.neodhizuku.more.R
import com.neodhizuku.more.system.SCOPE_ONCE
import com.neodhizuku.more.system.SCOPE_PERMANENT
import com.neodhizuku.more.ui.component.NeoAlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine
import com.neodhizuku.more.ui.theme.exclude
import kotlinx.coroutines.delay
import org.koin.androidx.compose.koinViewModel
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val SERVICE_NAMES = listOf("package", "permissionmgr", "appops")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SystemAppManagementPage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: SystemAppManagementViewModel = koinViewModel()
) {
    val engine = LocalUiEngine.current
    val shape = if (engine == UiEngine.MIUIX) RoundedCornerShape(20.dp) else RoundedCornerShape(16.dp)
    val accent = if (engine == UiEngine.MIUIX) {
        MiuixTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary
    }
    val context = LocalContext.current
    var showClear by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
        while (true) {
            delay(2000)
            viewModel.refresh()
        }
    }

    if (showClear) {
        NeoAlertDialog(
            onDismissRequest = { showClear = false },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.clear()
                    showClear = false
                }) { Text(stringResource(R.string.system_manage_clear_confirm_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showClear = false }) {
                    Text(stringResource(R.string.system_manage_cancel))
                }
            },
            title = { Text(stringResource(R.string.system_manage_clear_confirm)) }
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
                        Icon(Icons.AutoMirrored.TwoTone.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(stringResource(R.string.system_manage_title)) },
                actions = {
                    TextButton(onClick = { showClear = true }) {
                        Text(stringResource(R.string.system_manage_clear))
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("state") {
                NeoCard(modifier = Modifier.fillMaxWidth(), shape = shape) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            viewModel.grants.size.toString(),
                            style = MaterialTheme.typography.headlineMedium,
                            color = accent
                        )
                        viewModel.stateText.lines().filter { it.isNotBlank() }.forEach {
                            Text(
                                it,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item("policy") {
                NeoCard(modifier = Modifier.fillMaxWidth(), shape = shape) {
                    Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                        PolicyRow(
                            label = stringResource(R.string.system_manage_query),
                            checked = viewModel.policy.querySpoof
                        ) {
                            viewModel.updatePolicy(viewModel.policy.copy(querySpoof = it))
                        }
                        PolicyRow(
                            label = stringResource(R.string.system_manage_exec),
                            checked = viewModel.policy.execRedirect
                        ) {
                            viewModel.updatePolicy(viewModel.policy.copy(execRedirect = it))
                        }
                        SERVICE_NAMES.forEach { name ->
                            PolicyRow(
                                label = name,
                                checked = viewModel.policy.services.split(",")
                                    .map { it.trim() }.contains(name)
                            ) { viewModel.toggleService(name, it) }
                        }
                    }
                }
            }

            item("tools") {
                NeoCard(modifier = Modifier.fillMaxWidth(), shape = shape) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            clip.setPrimaryClip(
                                ClipData.newPlainText("NeoDhizuku", viewModel.exportText())
                            )
                        }) { Text(stringResource(R.string.system_manage_export)) }
                        TextButton(onClick = {
                            val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                            val text = clip.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
                            val ok = viewModel.importText(text)
                            Toast.makeText(
                                context,
                                context.getString(
                                    if (ok) R.string.system_manage_import_ok
                                    else R.string.system_manage_import_failed
                                ),
                                Toast.LENGTH_SHORT
                            ).show()
                        }) { Text(stringResource(R.string.system_manage_import)) }
                        if (viewModel.selection.isNotEmpty()) {
                            TextButton(onClick = { viewModel.revokeSelected() }) {
                                Text(stringResource(R.string.system_manage_batch_revoke))
                            }
                        }
                    }
                }
            }

            item("search") {
                OutlinedTextField(
                    value = viewModel.search,
                    onValueChange = { viewModel.updateSearch(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.debug_search)) },
                    singleLine = true
                )
            }

            val shown = viewModel.grants.filter {
                viewModel.search.isEmpty() ||
                    it.pkg.contains(viewModel.search, true) ||
                    it.label.contains(viewModel.search, true)
            }
            items(shown, key = { "${it.pkg}:${it.op}" }) { grant ->
                NeoCard(modifier = Modifier.fillMaxWidth(), shape = shape) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(
                                checked = grant.pkg in viewModel.selection,
                                onCheckedChange = { viewModel.toggleSelection(grant.pkg) }
                            )
                            Text(
                                grant.label.ifEmpty { grant.pkg },
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Box(
                                modifier = Modifier
                                    .background(accent.copy(alpha = 0.16f), RoundedCornerShape(50))
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    grant.uid.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = accent
                                )
                            }
                        }
                        Text(
                            grant.pkg,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        val scopeText = when (grant.scope) {
                            SCOPE_ONCE -> stringResource(R.string.system_owner_once)
                            SCOPE_PERMANENT -> stringResource(R.string.system_owner_permanent)
                            else -> stringResource(R.string.system_owner_operation)
                        }
                        Text(
                            "$scopeText · ${grant.op}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (grant.admin.isNotEmpty()) {
                            Text(
                                grant.admin,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        PolicyRow(
                            label = stringResource(R.string.system_manage_query),
                            checked = grant.allowQuery
                        ) { viewModel.setAppFlags(grant.pkg, it, grant.allowExec) }
                        PolicyRow(
                            label = stringResource(R.string.system_manage_exec),
                            checked = grant.allowExec
                        ) { viewModel.setAppFlags(grant.pkg, grant.allowQuery, it) }
                        val appServices = if (grant.services == "*") {
                            viewModel.policy.services.split(",").map { it.trim() }
                        } else {
                            grant.services.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        }
                        SERVICE_NAMES.forEach { name ->
                            PolicyRow(label = name, checked = name in appServices) {
                                viewModel.toggleAppService(grant, name, it)
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(onClick = { viewModel.spoofOnly(grant.pkg) }) {
                                Text(stringResource(R.string.system_manage_spoof_only))
                            }
                            TextButton(onClick = { viewModel.revoke(grant.pkg) }) {
                                Text(stringResource(R.string.system_manage_revoke))
                            }
                        }
                    }
                }
            }

            item("events") {
                NeoCard(modifier = Modifier.fillMaxWidth(), shape = shape) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            stringResource(R.string.system_manage_events),
                            style = MaterialTheme.typography.titleSmall,
                            color = accent
                        )
                        val lines = viewModel.events.lines()
                            .filter { it.isNotBlank() }.takeLast(12).reversed()
                        if (lines.isEmpty()) {
                            Text(
                                stringResource(R.string.system_manage_no_events),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            lines.forEach {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PolicyRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = { onChange(it) })
    }
}
