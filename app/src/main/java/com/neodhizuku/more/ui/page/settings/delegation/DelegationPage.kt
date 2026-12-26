package com.neodhizuku.more.ui.page.settings.delegation

import com.neodhizuku.more.ui.widget.tvTextFieldNavigation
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
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.twotone.Warning
import com.neodhizuku.more.ui.component.NeoCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController


import com.neodhizuku.more.R
import com.neodhizuku.more.server.DhizukuState
import com.neodhizuku.more.ui.theme.exclude

import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DelegationPage(
    windowInsets: WindowInsets,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    viewModel: DelegationViewModel = koinViewModel()
) {
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.load()
    }

    val savedText = stringResource(R.string.delegation_saved)
    val clearedText = stringResource(R.string.delegation_cleared)
    val failedText = stringResource(R.string.delegation_failed)

    LaunchedEffect(viewModel.state.message) {
        val message = viewModel.state.message ?: return@LaunchedEffect
        snackbar.showSnackbar(
            when (message) {
                DelegationMessage.Saved -> savedText
                DelegationMessage.Cleared -> clearedText
                DelegationMessage.Failed -> failedText
            }
        )
        viewModel.consumeMessage()
    }

    viewModel.state.editing?.let { entry ->
        DelegationScopeDialog(
            entry = entry,
            onDismiss = { viewModel.edit(null) },
            onSave = { scopes -> viewModel.save(entry.pkg, scopes) },
            onClear = { viewModel.clear(entry) }
        )
    }

    Scaffold(
        modifier = Modifier
            .windowInsetsPadding(windowInsets.exclude(WindowInsetsSides.Bottom))
            .fillMaxSize(),
        contentWindowInsets = WindowInsets(0.dp),
        snackbarHost = { SnackbarHost(snackbar) },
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
                title = {
                    Text(stringResource(R.string.delegation_title))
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item("delegation_note") {
                NoteCard()
            }

            if (DhizukuState.state.isOwner) {
                item("delegation_search") {
                    SearchField(
                        value = viewModel.state.query,
                        onValueChange = { viewModel.setQuery(it) }
                    )
                }
            }

            if (!DhizukuState.state.isOwner) {
                item("delegation_owner_required") {
                    OwnerRequiredCard()
                }
            } else if (viewModel.state.loading) {
                item("delegation_loading") {
                    Text(
                        text = stringResource(R.string.delegation_loading),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                item("delegation_granted_title") {
                    SectionTitle(stringResource(R.string.delegation_section_granted))
                }

                if (viewModel.visibleGranted.isEmpty()) {
                    item("delegation_granted_empty") {
                        EmptyCard(stringResource(R.string.delegation_granted_empty))
                    }
                } else {
                    item("delegation_clear_all") {
                        ClearAllRow { viewModel.clearAll() }
                    }

                    items(viewModel.visibleGranted, key = { "granted_" + it.pkg }) { entry ->
                        DelegationRow(
                            entry = entry,
                            onClick = { viewModel.edit(entry) }
                        )
                    }
                }

                item("delegation_others_title") {
                    SectionTitle(stringResource(R.string.delegation_section_others))
                }

                if (viewModel.visibleOthers.isEmpty()) {
                    item("delegation_others_empty") {
                        EmptyCard(stringResource(R.string.delegation_others_empty))
                    }
                } else {
                    items(viewModel.visibleOthers, key = { "other_" + it.pkg }) { entry ->
                        DelegationRow(
                            entry = entry,
                            onClick = { viewModel.edit(entry) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().tvTextFieldNavigation(),
        singleLine = true,
        placeholder = {
            Text(
                stringResource(R.string.delegation_search_hint),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                NeoIconButton(onClick = { onValueChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = stringResource(R.string.cancel)
                    )
                }
            }
        }
    )
}

@Composable
private fun DelegationRow(
    entry: DelegationEntry,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    NeoCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = entry.label,
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = entry.pkg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (entry.scopes.isEmpty()) {
                Text(
                    text = stringResource(R.string.delegation_not_delegated),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = entry.scopes.joinToString { scope ->
                        scopeLabel(context, scope)
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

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
                    text = stringResource(R.string.delegation_note_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = stringResource(R.string.delegation_note_dsp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun OwnerRequiredCard() {
    NeoCard {
        Text(
            text = stringResource(R.string.delegation_owner_required),
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }
}

@Composable
private fun EmptyCard(text: String) {
    NeoCard {
        Text(
            text = text,
            modifier = Modifier.padding(16.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ClearAllRow(onClick: () -> Unit) {
    NeoCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.delegation_clear_all),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}
