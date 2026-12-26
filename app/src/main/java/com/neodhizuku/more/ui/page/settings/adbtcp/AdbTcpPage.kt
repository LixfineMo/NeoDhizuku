package com.neodhizuku.more.ui.page.settings.adbtcp

import com.neodhizuku.more.ui.widget.tvTextFieldNavigation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import com.neodhizuku.more.ui.component.NeoButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.neodhizuku.more.data.common.util.AdbTcpLauncher
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.theme.exclude

import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdbTcpPage(
    windowInsets: WindowInsets,
    navController: NavController
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var env by remember { mutableStateOf<AdbTcpLauncher.Env?>(null) }
    var portText by remember { mutableStateOf(AdbTcpLauncher.port(context).toString()) }
    var running by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<AdbTcpLauncher.RunResult?>(null) }

    LaunchedEffect(Unit) { env = AdbTcpLauncher.env(context) }

    val port = portText.toIntOrNull()
    val valid = port != null && port in AdbTcpLauncher.MIN_PORT..AdbTcpLauncher.MAX_PORT
    LaunchedEffect(port) {
        if (port != null && valid) AdbTcpLauncher.setPort(context, port)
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
                title = { Text(stringResource(R.string.adb_tcp_title)) }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            NeoCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.adb_tcp_env),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        val readiness = env?.readiness
                        val status = when (readiness) {
                            AdbTcpLauncher.Readiness.EXECUTABLE ->
                                stringResource(R.string.adb_tcp_ready)
                            AdbTcpLauncher.Readiness.PROXY ->
                                stringResource(R.string.adb_tcp_ready_proxy)
                            AdbTcpLauncher.Readiness.UNAVAILABLE ->
                                stringResource(R.string.adb_tcp_unavailable)
                            else -> "-"
                        }
                        Text(
                            text = status,
                            style = MaterialTheme.typography.titleSmall,
                            color = when (readiness) {
                                AdbTcpLauncher.Readiness.EXECUTABLE,
                                AdbTcpLauncher.Readiness.PROXY ->
                                    MaterialTheme.colorScheme.primary
                                AdbTcpLauncher.Readiness.UNAVAILABLE ->
                                    MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        val snapshot = env
                        if (snapshot != null) {
                            Text(
                                text = if (snapshot.needBootstrap) {
                                    stringResource(R.string.adb_tcp_need_bootstrap)
                                } else {
                                    stringResource(R.string.adb_tcp_current_port) +
                                        ": ${snapshot.currentPort}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = portText,
                        onValueChange = { value ->
                            portText = value.filter { it.isDigit() }.take(5)
                        },
                        modifier = Modifier.fillMaxWidth().tvTextFieldNavigation(),
                        singleLine = true,
                        isError = !valid,
                        label = { Text(stringResource(R.string.adb_tcp_port)) }
                    )
                    if (!valid) {
                        Text(
                            text = stringResource(R.string.adb_tcp_port_invalid),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            if (running) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            NeoButton(
                onClick = {
                    val target = port ?: return@NeoButton
                    scope.launch {
                        running = true
                        result = null
                        val res = runCatching { AdbTcpLauncher.run(context, target) }
                            .getOrDefault(AdbTcpLauncher.RunResult(false, "launch failed"))
                        result = res
                        env = AdbTcpLauncher.env(context)
                        running = false
                    }
                },
                enabled = !running && valid && env?.executable == true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    stringResource(
                        if (running) R.string.adb_tcp_running else R.string.adb_tcp_run
                    )
                )
            }

            val snapshot = result
            if (snapshot != null) {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (snapshot.success) {
                                stringResource(R.string.adb_tcp_success, portText)
                            } else {
                                stringResource(R.string.adb_tcp_fail)
                            },
                            style = MaterialTheme.typography.titleSmall,
                            color = if (snapshot.success) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.error
                        )
                        if (snapshot.detail.isNotBlank()) {
                            Text(
                                text = stringResource(R.string.adb_tcp_detail),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = snapshot.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}
