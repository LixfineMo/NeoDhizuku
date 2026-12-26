package com.neodhizuku.more.ui.page.settings.debug

import com.neodhizuku.more.ui.widget.tvTextFieldNavigation
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import com.neodhizuku.more.ui.component.NeoButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.UpdateSource
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.combine

import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebugUpdateConfigPage(
    windowInsets: WindowInsets,
    navController: NavController,
    viewModel: DebugViewModel = koinViewModel()
) {
    LaunchedEffect(Unit) { viewModel.collect() }

    DebugScaffold(
        title = stringResource(R.string.debug_update_config_title),
        windowInsets = windowInsets,
        onBack = { navController.navigateUp() }
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp).combine(padding),
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item("debug_source") {
                NeoCard {
                    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(
                            stringResource(R.string.update_settings_source),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            val sources = listOf(
                                UpdateSource.Official,
                                UpdateSource.GitHub,
                                UpdateSource.Custom
                            )
                            sources.forEach { source ->
                                val selected = viewModel.state.source == source
                                if (selected) {
                                    NeoButton(
                                        onClick = { viewModel.setSource(source) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text(sourceLabel(source)) }
                                } else {
                                    NeoOutlinedButton(
                                        onClick = { viewModel.setSource(source) },
                                        modifier = Modifier.weight(1f)
                                    ) { Text(sourceLabel(source)) }
                                }
                            }
                        }
                        SwitchEntry(
                            title = stringResource(R.string.update_settings_insecure),
                            desc = "",
                            checked = viewModel.state.allowInsecure,
                            onCheckedChange = { viewModel.setAllowInsecure(it) }
                        )
                    }
                }
            }

            item("debug_urls") {
                NeoCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Field(
                            label = stringResource(R.string.debug_official_base),
                            value = viewModel.draftOfficialBase,
                            onValueChange = { viewModel.editOfficialBase(it) }
                        )
                        Field(
                            label = stringResource(R.string.update_settings_custom_url),
                            value = viewModel.draftCustomUrl,
                            onValueChange = { viewModel.editCustomUrl(it) }
                        )
                        Field(
                            label = stringResource(R.string.debug_timeout),
                            value = viewModel.draftTimeout,
                            onValueChange = { viewModel.editTimeout(it) }
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            NeoButton(
                                onClick = { viewModel.save() },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(stringResource(R.string.debug_save))
                            }
                            NeoTextButton(
                                onClick = { viewModel.reset() },
                                modifier = Modifier.weight(1f), text = stringResource(R.string.debug_reset)
                            )
                        }
                        if (viewModel.message.isNotBlank()) {
                            Text(
                                viewModel.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }

            item("debug_build") {
                NeoCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            stringResource(R.string.debug_build_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            stringResource(R.string.debug_build_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        NeoButton(
                            onClick = { viewModel.fetchLatestBuild() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(R.string.debug_build_fetch))
                        }
                        Text(
                            text = buildResultText(viewModel.buildState),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        val found = viewModel.buildState as? BuildState.Found
                        if (found != null) {
                            CopyableLine("apkUrl", found.url.ifBlank { "-" })
                        }
                    }
                }
            }

            item("debug_current") {
                NeoCard {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            stringResource(R.string.debug_current_title),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        val cfg = viewModel.state.toConfig()
                        CopyableLine("source", cfg.source.key)
                        CopyableLine("versionJsonUrl", cfg.versionJsonUrl)
                        CopyableLine("officialBase", cfg.officialBase)
                        CopyableLine("officialHost", cfg.officialHost.ifBlank { "-" })
                        CopyableLine("customUrl", cfg.customUrl.ifBlank { "-" })
                        CopyableLine("timeoutMs", cfg.timeoutMs.toString())
                        CopyableLine("allowInsecure", cfg.allowInsecure.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun CopyableLine(label: String, value: String) {
    val context = LocalContext.current
    DebugInfoRow(label = label, value = value) { text ->
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager)
            ?.setPrimaryClip(ClipData.newPlainText("NeoDhizuku", text))
    }
}

@Composable
private fun sourceLabel(source: UpdateSource): String = stringResource(
    when (source) {
        UpdateSource.Official -> R.string.update_settings_source_official
        UpdateSource.GitHub -> R.string.update_settings_source_github
        UpdateSource.Custom -> R.string.update_settings_source_custom
    }
)

@Composable
private fun buildResultText(state: BuildState): String = when (state) {
    BuildState.Idle -> stringResource(R.string.debug_build_idle)
    BuildState.Loading -> stringResource(R.string.update_checking)
    is BuildState.Found -> stringResource(
        R.string.debug_build_found,
        state.date,
        state.version.ifBlank { "-" },
        state.total
    )

    is BuildState.Failed -> stringResource(
        R.string.debug_build_failed,
        state.reason ?: "-"
    )
}

@Composable
private fun Field(
    label: String,
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().tvTextFieldNavigation(),
        singleLine = true,
        label = { Text(label) }
    )
}

@Composable
private fun SwitchEntry(
    title: String,
    desc: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (desc.isNotBlank()) {
                Text(
                    desc,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
