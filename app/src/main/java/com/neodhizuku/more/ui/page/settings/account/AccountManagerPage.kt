package com.neodhizuku.more.ui.page.settings.account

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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import com.neodhizuku.more.data.account.AuthenticatorEntity
import com.neodhizuku.more.data.common.util.isShizukuPermissionGranted
import com.neodhizuku.more.data.account.ShizukuAccountService
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoIconButton
import com.neodhizuku.more.ui.component.NeoTextButton
import com.neodhizuku.more.ui.theme.exclude
import kotlinx.coroutines.launch

private data class AuthenticatorRow(
    val auth: AuthenticatorEntity,
    val accounts: Int,
    val frozen: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountManagerPage(
    windowInsets: WindowInsets,
    navController: NavController
) {
    val context = LocalContext.current
    val shizukuGranted = isShizukuPermissionGranted()
    val scope = rememberCoroutineScope()
    // 当前用户：应用 uid / 100000 是 Android 的用户号
    val userId = android.os.Process.myUid() / 100000
    var rows by remember { mutableStateOf(emptyList<AuthenticatorRow>()) }
    var loading by remember { mutableStateOf(false) }
    var cause by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<AuthenticatorRow?>(null) }

    fun load() {
        scope.launch {
            loading = true
            cause = ""
            val result = runCatching {
                val remembered = ShizukuAccountService.frozen(context, userId)
                val accounts = ShizukuAccountService.getAccounts(userId)
                val active = ShizukuAccountService.getAuthenticators(userId)
                val byPkg = active.associateBy { it.packageName }.toMutableMap()
                // 系统不再返回被禁用的认证器，用本地记录补回占位行。
                remembered.forEach { pkg ->
                    if (!byPkg.containsKey(pkg)) {
                        byPkg[pkg] = AuthenticatorEntity(userId, "", pkg)
                    }
                }
                byPkg.values.map { auth ->
                    AuthenticatorRow(
                        auth = auth,
                        accounts = accounts.count { it.type == auth.type },
                        frozen = remembered.contains(auth.packageName)
                    )
                }.sortedBy { it.auth.packageName }
            }
            rows = result.getOrDefault(emptyList())
            cause = result.exceptionOrNull()?.message.orEmpty()
            loading = false
        }
    }
    LaunchedEffect(Unit) { load() }

    pending?.let { row ->
        val thaw = row.frozen
        AlertDialog(
            onDismissRequest = { pending = null },
            title = {
                Text(
                    stringResource(
                        if (thaw) R.string.account_manager_unfreeze_title
                        else R.string.account_manager_freeze_title
                    )
                )
            },
            text = { Text(row.auth.packageName) },
            confirmButton = {
                NeoTextButton(
                    onClick = {
                        pending = null
                        scope.launch {
                            ShizukuAccountService.setPackageEnabled(
                                row.auth.packageName, thaw, userId
                            )
                            ShizukuAccountService.rememberFrozen(
                                context, userId, row.auth.packageName, !thaw
                            )
                            load()
                        }
                    },
                    text = stringResource(R.string.confirm)
                )
            },
            dismissButton = {
                NeoTextButton(onClick = { pending = null }, text = stringResource(R.string.cancel))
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
                title = { Text(stringResource(R.string.account_manager_title)) }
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
                    Text(
                        stringResource(R.string.account_manager_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                    if (!shizukuGranted) {
                        Text(
                            stringResource(R.string.account_requires_shizuku),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Text(
                        stringResource(R.string.account_manager_user, userId),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (cause.isNotBlank()) {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            cause,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                        NeoTextButton(onClick = { load() }, text = stringResource(R.string.retry))
                    }
                }
            }

            if (rows.isEmpty() && cause.isBlank() && !loading) {
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        stringResource(R.string.account_manager_empty),
                        modifier = Modifier.padding(16.dp),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            rows.forEach { row ->
                NeoCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                row.auth.packageName,
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                stringResource(R.string.account_manager_accounts, row.accounts),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (row.frozen) {
                                Text(
                                    stringResource(R.string.account_manager_frozen),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                        NeoTextButton(
                            onClick = { pending = row },
                            text = stringResource(
                                if (row.frozen) R.string.account_manager_unfreeze
                                else R.string.account_manager_freeze
                            )
                        )
                    }
                }
            }
        }
    }
}
