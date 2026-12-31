package com.neodhizuku.more.ui.page.settings.terminal

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.twotone.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.ShizukuShell
import com.neodhizuku.more.dish.DishEngine
import com.neodhizuku.more.dish.DishPrefs
import com.neodhizuku.more.security.rememberAuthGate
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.component.NeoDropdownMenu
import com.neodhizuku.more.ui.component.NeoIconButton
import com.neodhizuku.more.ui.component.NeoOutlinedButton
import com.neodhizuku.more.ui.page.settings.SettingsRoute
import com.neodhizuku.more.ui.theme.exclude
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import com.neodhizuku.more.ui.widget.tvFocusBorder
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

private const val MAX_LOG_LINES = 400
private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

private fun stamp(): String = timeFormat.format(Date())

private fun trimLog(text: String): String {
    val lines = text.lines()
    return if (lines.size > MAX_LOG_LINES) lines.takeLast(MAX_LOG_LINES).joinToString("\n")
    else text
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TerminalPage(
    windowInsets: WindowInsets,
    navController: NavController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val authGate = rememberAuthGate()
    var input by remember { mutableStateOf("") }
    var log by remember { mutableStateOf("") }
    var running by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var hintExpanded by remember { mutableStateOf(true) }
    var settingsExpanded by remember { mutableStateOf(false) }
    var dangerous by remember { mutableStateOf(DishPrefs.dangerousEnabled) }
    var showLabel by remember { mutableStateOf(DishPrefs.showLabel) }
    var unlimited by remember { mutableStateOf(DishPrefs.unlimitedRequests) }

    val execute: () -> Unit = {
        val line = input.trim()
        if (line.isNotEmpty() && !running) {
            running = true
            input = ""
            log = trimLog(log + "<${stamp()}> common: $line\n")
            scope.launch(Dispatchers.IO) {
                val output = runCatching {
                    val tokens = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
                    if (tokens.firstOrNull()?.equals("dish", ignoreCase = true) == true) {
                        val reply = DishEngine.executeLocal(context, tokens.drop(1))
                        when (reply.kind) {
                            DishEngine.KIND_EXECUTED -> reply.out + reply.err
                            else -> reply.message + "\n"
                        }
                    } else {
                        val script = if (tokens.firstOrNull()?.equals("sh", ignoreCase = true) == true)
                            tokens.drop(1).joinToString(" ") else line
                        val result = ShizukuShell.exec(script)
                        buildString {
                            if (result.output.isNotBlank()) appendLine(result.output)
                            if (result.error.isNotBlank()) appendLine(result.error)
                        }
                    }
                }.getOrElse { "NOT DONE: ${it.message}\n" }
                withContext(Dispatchers.Main) {
                    log = trimLog(log + output.ifBlank { "<${stamp()}> common: (no output)\n" })
                    running = false
                }
            }
        }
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
                title = { Text(stringResource(R.string.terminal_title)) },
                actions = {
                    Box {
                        NeoIconButton(onClick = { menuExpanded = true }) {
                            Icon(
                                imageVector = Icons.TwoTone.MoreVert,
                                contentDescription = null
                            )
                        }
                        NeoDropdownMenu(
                            expanded = menuExpanded,
                            onDismissRequest = { menuExpanded = false }
                        ) {
                            NeoDropdownItem(
                                text = stringResource(R.string.terminal_export_menu),
                                onClick = {
                                    menuExpanded = false
                                    navController.navigate(SettingsRoute.Dish.route)
                                }
                            )
                        }
                    }
                }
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
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ExpandHeader(
                        title = stringResource(R.string.terminal_hint_header),
                        expanded = hintExpanded,
                        onToggle = { hintExpanded = !hintExpanded }
                    )
                    if (hintExpanded) {
                        Text(
                            text = stringResource(R.string.terminal_page_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            NeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { input = it },
                        singleLine = true,
                        enabled = !running,
                        label = { Text(stringResource(R.string.terminal_input_label)) },
                        modifier = Modifier.fillMaxWidth().tvTextFieldNavigation()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        NeoOutlinedButton(onClick = execute, enabled = !running) {
                            Text(stringResource(R.string.terminal_run))
                        }
                    }
                }
            }

            NeoCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    contentAlignment = Alignment.TopStart
                ) {
                    SelectionContainer {
                        Text(
                            text = log.ifEmpty { stringResource(R.string.terminal_log_empty) },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (log.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant
                            else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            NeoCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ExpandHeader(
                        title = stringResource(R.string.terminal_settings_header),
                        expanded = settingsExpanded,
                        onToggle = { settingsExpanded = !settingsExpanded }
                    )
                    if (settingsExpanded) {
                        DishSwitch(
                            label = stringResource(R.string.dish_dangerous_switch),
                            checked = dangerous,
                            onCheckedChange = { value ->
                                authGate.confirm {
                                    DishPrefs.dangerousEnabled = value
                                    dangerous = value
                                }
                            }
                        )
                        DishSwitch(
                            label = stringResource(R.string.dish_show_label_switch),
                            checked = showLabel,
                            onCheckedChange = {
                                DishPrefs.showLabel = it
                                showLabel = it
                            }
                        )
                        DishSwitch(
                            label = stringResource(R.string.dish_unlimited_queue_switch),
                            checked = unlimited,
                            onCheckedChange = {
                                DishPrefs.unlimitedRequests = it
                                unlimited = it
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExpandHeader(
    title: String,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusBorder()
            .clickable(onClick = onToggle),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Icon(
            imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
            else Icons.Filled.KeyboardArrowDown,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DishSwitch(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
