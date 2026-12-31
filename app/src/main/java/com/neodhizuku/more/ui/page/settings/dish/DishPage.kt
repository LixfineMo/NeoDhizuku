package com.neodhizuku.more.ui.page.settings.dish

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.neodhizuku.more.R
import com.neodhizuku.more.dish.DishExporter
import com.neodhizuku.more.ui.component.NeoAlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoIconButton
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import com.neodhizuku.more.ui.component.NeoTextButton
import com.neodhizuku.more.ui.theme.exclude
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DishPage(
    windowInsets: WindowInsets,
    navController: NavController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportedPath by remember { mutableStateOf("") }
    var executablePath by remember { mutableStateOf("") }
    var lastDetail by remember { mutableStateOf("") }
    var showDirDialog by remember { mutableStateOf(false) }
    // stringResource 是 @Composable，不能放进 remember 的非组合 lambda
    val defaultDir = stringResource(R.string.dish_export_dir_default)
    var dirText by remember(defaultDir) { mutableStateOf(defaultDir) }

    // SAF 一步直出单文件：不再让用户选文件夹
    val createLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri == null) {
            DishExporter.note("exportToUri", "cancelled by user")
            lastDetail = DishExporter.lastResult
            return@rememberLauncherForActivityResult
        }
        scope.launch(Dispatchers.IO) {
            val result = runCatching { DishExporter.exportToUri(context, uri) }
            withContext(Dispatchers.Main) {
                lastDetail = DishExporter.lastResult
                if (result.isSuccess) {
                    exportedPath = uri.toString()
                    Toast.makeText(context, R.string.dish_export_done_title, Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, R.string.dish_export_failed, Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    if (showDirDialog) {
        NeoAlertDialog(
            onDismissRequest = { showDirDialog = false },
            title = { Text(stringResource(R.string.dish_export_no_saf)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.dish_export_dir_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = dirText,
                        onValueChange = { dirText = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().tvTextFieldNavigation()
                    )
                }
            },
            confirmButton = {
                NeoTextButton(
                    onClick = {
                        showDirDialog = false
                        scope.launch(Dispatchers.IO) {
                            val file = runCatching {
                                DishExporter.exportToDir(context, dirText)
                            }.getOrNull()
                            withContext(Dispatchers.Main) {
                                lastDetail = DishExporter.lastResult
                                if (file != null) {
                                    exportedPath = file.absolutePath
                                    Toast.makeText(context, file.absolutePath, Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, R.string.dish_export_failed, Toast.LENGTH_LONG).show()
                                }
                            }
                        }
                    },
                    text = stringResource(R.string.confirm)
                )
            },
            dismissButton = {
                NeoTextButton(
                    onClick = { showDirDialog = false },
                    text = stringResource(R.string.cancel)
                )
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
                title = { Text(stringResource(R.string.terminal_export_menu)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            NeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NeoOutlinedButton(
                        onClick = {
                            if (DishExporter.canCreateDocument(context)) {
                                createLauncher.launch(DishExporter.SCRIPT_NAME)
                            } else {
                                DishExporter.warn("export", "no ACTION_CREATE_DOCUMENT handler, falling back to directory dialog")
                                showDirDialog = true
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.dish_export))
                    }
                    NeoOutlinedButton(
                        onClick = {
                            scope.launch(Dispatchers.IO) {
                                val file = runCatching {
                                    DishExporter.exportExecutable(context)
                                }.getOrNull()
                                withContext(Dispatchers.Main) {
                                    lastDetail = DishExporter.lastResult
                                    if (file != null) {
                                        executablePath = file.absolutePath
                                        Toast.makeText(
                                            context, file.absolutePath, Toast.LENGTH_LONG
                                        ).show()
                                    } else {
                                        Toast.makeText(
                                            context, R.string.dish_export_failed, Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.dish_export_executable))
                    }
                    if (exportedPath.isNotBlank()) {
                        Text(
                            text = exportedPath,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (executablePath.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(
                                R.string.dish_export_executable_hint, executablePath
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (lastDetail.isNotBlank()) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Text(
                            text = stringResource(R.string.dish_export_last),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SelectionContainer {
                            Text(
                                text = lastDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (lastDetail.contains(" E ")) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            NeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = stringResource(R.string.dish_export_done_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = stringResource(R.string.dish_export_done_dsp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}
