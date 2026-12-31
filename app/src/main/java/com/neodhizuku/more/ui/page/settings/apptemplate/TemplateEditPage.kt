package com.neodhizuku.more.ui.page.settings.apptemplate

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.server.DpmPolicyCatalog
import com.neodhizuku.more.ui.component.TransactionRuleSection
import com.neodhizuku.more.ui.component.transactionCodeLine
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

/**
 * 自定义 APP 配置模板编辑：名称、三项总开关与逐项接口规则。
 * 内置模板只读，不进入本页；两套 UI 引擎共用 NeoCard。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateEditPage(
    windowInsets: WindowInsets,
    navController: NavController,
    templateId: String,
    viewModel: TemplateEditViewModel = koinViewModel()
) {
    val state = viewModel.state
    val context = LocalContext.current
    val defs = DpmPolicyCatalog.ALL

    LaunchedEffect(templateId) { viewModel.load(templateId) }
    LaunchedEffect(viewModel.saved) {
        if (viewModel.saved) navController.navigateUp()
    }
    LaunchedEffect(state.missing) {
        if (state.missing) navController.navigateUp()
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
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                title = { Text(stringResource(R.string.template_edit_title)) },
                actions = {
                    NeoTextButton(
                        onClick = { viewModel.save() },
                        enabled = state.loaded && !state.missing, text = stringResource(R.string.template_edit_save)
                    )
                }
            )
        }
    ) { padding ->
        if (!state.loaded) return@Scaffold
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("template_name") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = state.name,
                        onValueChange = viewModel::setName,
                        label = { Text(stringResource(R.string.app_detail_template_name)) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    )
                }
            }

            item("template_switches") {
                NeoCard(modifier = Modifier.fillMaxWidth().tvTextFieldNavigation()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        SwitchRow(
                            title = stringResource(R.string.allow_dhizuku_access),
                            checked = state.allowApi,
                            onChange = viewModel::setAllowApi
                        )
                        SwitchRow(
                            title = stringResource(R.string.app_detail_full_access),
                            checked = state.fullAccess,
                            onChange = viewModel::setFullAccess
                        )
                        SwitchRow(
                            title = stringResource(R.string.block_app),
                            checked = state.blocked,
                            onChange = viewModel::setBlocked
                        )
                    }
                }
            }

            item("template_rules_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        stringResource(R.string.template_edit_rules),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Row {
                        NeoTextButton(onClick = { viewModel.setAllRules(true) }, text = stringResource(R.string.template_edit_all_on))
                        NeoTextButton(onClick = { viewModel.setAllRules(false) }, text = stringResource(R.string.template_edit_all_off))
                    }
                }
            }

            item("template_rules") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(8.dp)
                    ) {
                        defs.forEachIndexed { index, def ->
                            if (index > 0) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 8.dp)
                                )
                            }
                            RuleRow(
                                title = DpmPolicyCatalog.label(context, def.id),
                                codeLine = transactionCodeLine(def.id),
                                checked = state.rules[def.id] ?: def.defaultAllowed,
                                onChange = { viewModel.setRule(def.id, it) }
                            )
                        }
                    }
                }
            }

            item("txn_rules") {
                TransactionRuleSection(
                    rules = state.rules,
                    onSet = { id, allowed -> viewModel.setRule(id, allowed) }
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(
    title: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium
        )
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun RuleRow(
    title: String,
    codeLine: String?,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium)
            if (codeLine != null) {
                Text(
                    codeLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Checkbox(checked = checked, onCheckedChange = onChange)
    }
}
