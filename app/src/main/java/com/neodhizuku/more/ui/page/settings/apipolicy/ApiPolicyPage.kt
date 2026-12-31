package com.neodhizuku.more.ui.page.settings.apipolicy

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
import com.neodhizuku.more.ui.component.NeoCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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

import com.neodhizuku.more.R
import com.neodhizuku.more.server.DpmPolicyCatalog
import com.neodhizuku.more.ui.component.TransactionRuleSection
import com.neodhizuku.more.ui.component.transactionCodeLine
import com.neodhizuku.more.ui.theme.exclude
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApiPolicyPage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: ApiPolicyViewModel = koinViewModel()
) {
    LaunchedEffect(Unit) {
        viewModel.collect()
    }

    val context = LocalContext.current
    val apis = remember {
        DpmPolicyCatalog.Group.values().flatMap { g -> DpmPolicyCatalog.byGroup(g) }
    }
    var query by remember { mutableStateOf("") }
    val visibleApis = remember(apis, query, context) {
        val q = query.trim()
        if (q.isEmpty()) apis else apis.filter { def ->
            def.id.contains(q, ignoreCase = true) ||
                DpmPolicyCatalog.label(context, def.id).contains(q, ignoreCase = true) ||
                DpmPolicyCatalog.desc(context, def.id).contains(q, ignoreCase = true)
        }
    }
    val groupAt = remember(visibleApis) {
        val map = HashMap<Int, DpmPolicyCatalog.Group>()
        visibleApis.forEachIndexed { i, def ->
            if (i == 0 || visibleApis[i - 1].group != def.group) map[i] = def.group
        }
        map
    }
    var globalExpanded by remember { mutableStateOf(true) }
    val global = viewModel.state.global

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
                title = { Text(stringResource(R.string.api_policy_global_title)) }
            )
        }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("note") {
                Text(
                    stringResource(R.string.api_policy_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            item("global_card") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        NeoTextButton(onClick = { globalExpanded = !globalExpanded }) {
                            Text(
                                (if (globalExpanded) {
                                    stringResource(R.string.api_policy_collapse)
                                } else {
                                    stringResource(R.string.api_policy_expand)
                                }) + "  " +
                                    stringResource(R.string.api_policy_txn_count, visibleApis.size)
                            )
                        }
                        if (globalExpanded) {
                            OutlinedTextField(
                                value = query,
                                onValueChange = { query = it },
                                label = { Text(stringResource(R.string.api_policy_txn_search)) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp)
                                    .tvTextFieldNavigation(),
                                singleLine = true
                            )
                            if (visibleApis.isEmpty()) {
                                Text(
                                    stringResource(R.string.api_policy_txn_empty),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp)
                                )
                            }
                            visibleApis.forEachIndexed { index, def ->
                                val group = groupAt[index]
                                if (group != null) {
                                    Text(
                                        DpmPolicyCatalog.groupLabel(context, group),
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(
                                            start = 16.dp, end = 16.dp,
                                            top = if (index == 0) 0.dp else 12.dp,
                                            bottom = 4.dp
                                        )
                                    )
                                }
                                if (index > 0) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp)
                                    )
                                }
                                ApiCheckRow(
                                    label = DpmPolicyCatalog.label(context, def.id),
                                    desc = DpmPolicyCatalog.desc(context, def.id),
                                    codeLine = transactionCodeLine(def.id),
                                    checked = global[def.id] ?: def.defaultAllowed,
                                    explicit = global.containsKey(def.id),
                                    onCheckedChange = { viewModel.setGlobal(def.id, it) }
                                )
                            }
                        }
                    }
                }
            }

            item("txn_rules") {
                TransactionRuleSection(
                    rules = global,
                    onSet = { id, allowed -> viewModel.setGlobal(id, allowed) }
                )
            }
        }
    }
}

@Composable
private fun ApiCheckRow(
    label: String,
    desc: String,
    codeLine: String?,
    checked: Boolean,
    explicit: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            if (desc.isNotBlank()) {
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (codeLine != null) {
                Text(
                    codeLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (explicit) {
                Text(
                    stringResource(R.string.api_policy_explicit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
