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
import androidx.compose.material.icons.twotone.Add
import androidx.compose.material.icons.twotone.Delete
import androidx.compose.material.icons.twotone.Edit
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.server.AppConfigStore
import com.neodhizuku.more.server.AppTemplate
import com.neodhizuku.more.ui.component.NeoAlertDialog
import com.neodhizuku.more.ui.page.settings.SettingsRoute
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

/**
 * 全局模板管理，由共享服务页进入。内置模板只读，自定义模板可新建与删除；
 * 每个应用选用哪套仍在应用详情页决定。两套 UI 引擎共用 NeoCard / NeoAlertDialog。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TemplateManagePage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: TemplateManageViewModel = koinViewModel()
) {
    val templates = viewModel.templates
    var showAdd by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.reload() }

    val builtinNames = mapOf(
        AppConfigStore.FULL to stringResource(R.string.template_full),
        AppConfigStore.NORMAL to stringResource(R.string.template_normal),
        AppConfigStore.BASIC to stringResource(R.string.template_basic),
        AppConfigStore.NONE to stringResource(R.string.template_none)
    )

    fun label(t: AppTemplate): String =
        builtinNames[t.id] ?: t.name.orEmpty().ifEmpty { t.id }

    if (showAdd) {
        NeoAlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text(stringResource(R.string.app_detail_template_add)) },
            text = {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    label = { Text(stringResource(R.string.app_detail_template_name)) },
                    singleLine = true,
                    modifier = Modifier.tvTextFieldNavigation()
                )
            },
            confirmButton = {
                NeoTextButton(onClick = {
                    viewModel.add(newName)
                    showAdd = false
                }, text = stringResource(R.string.app_detail_template_add_ok))
            },
            dismissButton = {
                NeoTextButton(onClick = { showAdd = false }, text = stringResource(R.string.system_manage_cancel))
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
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                title = { Text(stringResource(R.string.app_config_template_title)) }
            )
        }
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(it),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("template_list") {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        templates.filter { it.builtIn }.forEach { tpl ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    label(tpl),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    stringResource(R.string.app_detail_template_builtin),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        templates.filterNot { it.builtIn }.forEach { tpl ->
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            val openEditor = {
                                navController.navigate(
                                    SettingsRoute.AppConfigTemplateEdit.route(tpl.id)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(onClick = openEditor)
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    label(tpl),
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                NeoIconButton(onClick = openEditor) {
                                    Icon(
                                        Icons.TwoTone.Edit,
                                        contentDescription = stringResource(
                                            R.string.template_edit_title
                                        )
                                    )
                                }
                                NeoIconButton(onClick = { viewModel.remove(tpl.id) }) {
                                    Icon(
                                        Icons.TwoTone.Delete,
                                        contentDescription = stringResource(
                                            R.string.app_detail_template_delete
                                        ),
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                        NeoTextButton(onClick = {
                            newName = ""
                            showAdd = true
                        }) {
                            Icon(Icons.TwoTone.Add, contentDescription = null)
                            Text(stringResource(R.string.app_detail_template_add))
                        }
                    }
                }
            }
        }
    }
}
