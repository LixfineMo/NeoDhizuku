package com.neodhizuku.more.ui.page.settings.app_management

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import com.neodhizuku.more.ui.component.NeoEntryIndicator
import com.neodhizuku.more.ui.component.NeoButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.toast
import com.neodhizuku.more.server.AppConfigMode
import com.neodhizuku.more.server.AppConfigStore
import com.neodhizuku.more.server.AppTemplate
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.server.DpmPolicyCatalog
import com.neodhizuku.more.ui.component.FullAccessBadge
import com.neodhizuku.more.ui.component.TransactionRuleSection
import com.neodhizuku.more.ui.component.transactionCodeLine
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoDropdownMenu
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.component.rememberBiometricModifyGate
import com.neodhizuku.more.ui.page.settings.delegation.DelegationEntry
import com.neodhizuku.more.ui.page.settings.delegation.DelegationScopeDialog
import com.neodhizuku.more.ui.theme.AppIconCache
import com.neodhizuku.more.ui.theme.exclude
import com.neodhizuku.more.ui.widget.tvFocusBorder

import org.koin.androidx.compose.koinViewModel
import androidx.compose.material3.Checkbox

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppDetailPage(
    windowInsets: WindowInsets,
    navController: NavController,
    uid: Int,
    pkg: String,
    viewModel: AppDetailViewModel = koinViewModel()
) {
    LaunchedEffect(uid, pkg) { viewModel.load(uid, pkg) }
    val state = viewModel.state
    val context = LocalContext.current

    var modeMenu by remember { mutableStateOf(false) }
    var templateMenu by remember { mutableStateOf(false) }
    var showFullAccessHelp by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDelegationDialog by remember { mutableStateOf(false) }
    val modifyGate = rememberBiometricModifyGate()

    val modeLabels = listOf(
        stringResource(R.string.app_detail_mode_independent),
        stringResource(R.string.app_detail_mode_global),
        stringResource(R.string.app_detail_mode_template)
    )
    val currentModeIndex = when (state.mode) {
        AppConfigMode.INDEPENDENT -> 0
        AppConfigMode.FOLLOW_GLOBAL -> 1
        AppConfigMode.TEMPLATE -> 2
    }
    val builtinNames = mapOf(
        AppConfigStore.FULL to stringResource(R.string.template_full),
        AppConfigStore.NORMAL to stringResource(R.string.template_normal),
        AppConfigStore.BASIC to stringResource(R.string.template_basic),
        AppConfigStore.NONE to stringResource(R.string.template_none)
    )

    fun templateLabel(t: AppTemplate): String =
        builtinNames[t.id] ?: t.name.orEmpty().ifEmpty { t.id }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            text = { Text(stringResource(R.string.app_detail_delete_authorization_confirm)) },
            confirmButton = {
                NeoTextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteRecord()
                    navController.navigateUp()
                }, text = stringResource(R.string.confirm))
            },
            dismissButton = {
                NeoTextButton(onClick = { showDeleteConfirm = false }, text = stringResource(R.string.cancel))
            }
        )
    }

    if (showFullAccessHelp) {
        AlertDialog(
            onDismissRequest = { showFullAccessHelp = false },
            text = { Text(stringResource(R.string.app_detail_full_access_help)) },
            confirmButton = {
                NeoTextButton(onClick = { showFullAccessHelp = false }, text = stringResource(R.string.confirm))
            }
        )
    }

    if (showDelegationDialog) {
        DelegationScopeDialog(
            entry = DelegationEntry(
                pkg = state.pkg,
                label = state.label,
                scopes = state.delegationScopes
            ),
            onDismiss = { showDelegationDialog = false },
            onSave = {
                viewModel.saveDelegation(it)
                showDelegationDialog = false
            },
            onClear = {
                viewModel.clearDelegation()
                showDelegationDialog = false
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
                    NeoIconButton(onClick = { navController.navigateUp() }) {
                        Icon(Icons.AutoMirrored.TwoTone.ArrowBack, contentDescription = null)
                    }
                },
                title = { Text(stringResource(R.string.app_detail_title)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("header") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val info = state.appInfo
                    if (info != null) {
                        Image(
                            bitmap = AppIconCache.rememberImageBitmapState(info).value,
                            contentDescription = null,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        )
                    }
                    Text(
                        text = state.label,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold
                        ),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = state.pkg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            item("pills") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Pill(modeLabels[currentModeIndex])
                    if (state.mode == AppConfigMode.TEMPLATE) {
                        val tpl = AppConfigStore.template(state.templateId)
                        if (tpl != null) Pill(templateLabel(tpl))
                    }
                    if (state.fullAccess) FullAccessBadge()
                    Pill(state.uid.toString())
                }
            }

            item("allow") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchLine(
                        title = stringResource(R.string.allow_dhizuku_access),
                        desc = stringResource(R.string.app_detail_allow_desc),
                        checked = state.allowApi,
                        onChange = { modifyGate { viewModel.setAllowApi(it) } }
                    )
                }
            }

            item("full_access") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    SwitchLine(
                        title = stringResource(R.string.app_detail_full_access),
                        desc = stringResource(R.string.app_detail_full_access_desc),
                        checked = state.fullAccess,
                        onChange = { modifyGate { viewModel.setFullAccess(it) } },
                        onHelp = { showFullAccessHelp = true }
                    )
                }
            }

            item("block") {
                if (state.blocked) {
                    NeoOutlinedButton(
                        onClick = { modifyGate { viewModel.setBlocked(false) } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.unblock_app))
                    }
                } else {
                    NeoButton(
                        onClick = { modifyGate { viewModel.setBlocked(true) } },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.block_app))
                    }
                }
            }

            item("delegation") {
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    onClick = {
                        if (!DhizukuState.state.isOwner) {
                            context.toast(R.string.delegation_owner_required)
                        } else {
                            showDelegationDialog = true
                        }
                    }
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
                                stringResource(R.string.app_detail_delegation),
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (state.delegationScopes.isEmpty()) {
                                    stringResource(R.string.app_detail_delegation_empty)
                                } else {
                                    stringResource(
                                        R.string.app_detail_delegation_desc,
                                        state.delegationScopes.size
                                    )
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        NeoEntryIndicator()
                    }
                }
            }

            item("mode") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .tvFocusBorder()
                                    .clickable { modeMenu = true }
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    stringResource(R.string.app_detail_mode_section),
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text(
                                    modeLabels[currentModeIndex],
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            SelectionPopup(
                                expanded = modeMenu,
                                onDismiss = { modeMenu = false },
                                labels = modeLabels,
                                selected = currentModeIndex,
                                onSelect = { index ->
                                    val mode = when (index) {
                                        0 -> AppConfigMode.INDEPENDENT
                                        1 -> AppConfigMode.FOLLOW_GLOBAL
                                        else -> AppConfigMode.TEMPLATE
                                    }
                                    modifyGate {
                                        viewModel.setMode(mode)
                                        if (mode == AppConfigMode.TEMPLATE) templateMenu = true
                                    }
                                }
                            )
                        }
                        if (state.mode == AppConfigMode.TEMPLATE) {
                            HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                            val current = AppConfigStore.template(state.templateId)
                            Box(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusBorder()
                                        .clickable { templateMenu = true }
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        stringResource(R.string.app_detail_template_current),
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        current?.let { templateLabel(it) }
                                            ?: stringResource(R.string.app_detail_mode_template),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                SelectionPopup(
                                    expanded = templateMenu,
                                    onDismiss = { templateMenu = false },
                                    labels = state.templates.map { templateLabel(it) },
                                    selected = state.templates.indexOfFirst { it.id == state.templateId },
                                    onSelect = { index ->
                                        if (index >= 0 && index < state.templates.size) {
                                            modifyGate {
                                                viewModel.selectTemplate(state.templates[index].id)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }

            if (state.mode == AppConfigMode.INDEPENDENT) {
                item("independent_title") {
                    Text(
                        stringResource(R.string.app_detail_independent_section),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                val defs = DpmPolicyCatalog.ALL
                item("independent_list") {
                    NeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                            defs.forEachIndexed { index, def ->
                                if (index > 0) {
                                    HorizontalDivider(modifier = Modifier.padding(horizontal = 8.dp))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .tvFocusBorder(RoundedCornerShape(8.dp))
                                        .clickable {
                                            modifyGate {
                                                viewModel.setRule(
                                                    def.id,
                                                    !(state.rules[def.id] ?: def.defaultAllowed)
                                                )
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            DpmPolicyCatalog.label(context, def.id),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        transactionCodeLine(def.id)?.let {
                                            Text(
                                                it,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Checkbox(
                                        checked = state.rules[def.id] ?: def.defaultAllowed,
                                        onCheckedChange = null
                                    )
                                }
                            }
                        }
                    }
                }
                item("txn_rules") {
                    TransactionRuleSection(
                        rules = state.rules,
                        onSet = { id, allowed ->
                            modifyGate { viewModel.setRule(id, allowed) }
                        }
                    )
                }
            }

            item("delete_authorization") {
                NeoButton(
                    onClick = { showDeleteConfirm = true },
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer
                ) {
                    Text(
                        stringResource(R.string.app_detail_delete_authorization),
                        color = Color(0xFFE57373)
                    )
                }
            }

        }
    }


}

@Composable
private fun Pill(text: String) {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .background(
                MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                RoundedCornerShape(50)
            )
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
private fun SwitchLine(
    title: String,
    desc: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    onHelp: (() -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusBorder()
            .clickable { onChange(!checked) }
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (onHelp != null) {
                    Box(
                        modifier = Modifier
                            .padding(start = 6.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(
                                MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.18f)
                            )
                            .tvFocusBorder(RoundedCornerShape(50))
                            .clickable { onHelp() },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "?",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            Text(
                desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SelectionPopup(
    expanded: Boolean,
    onDismiss: () -> Unit,
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit
) {
    NeoDropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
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
