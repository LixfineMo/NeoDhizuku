package com.neodhizuku.more.ui.page.settings.delegation

import android.content.Context

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.neodhizuku.more.ui.widget.tvFocusBorder
import androidx.compose.foundation.shape.RoundedCornerShape

import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.DelegationManager
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog

/** 作用域展示名，设置页与应用详情页共用。 */
fun scopeLabel(context: Context, scope: String): String = context.getString(
    when (scope) {
        android.app.admin.DevicePolicyManager.DELEGATION_APP_RESTRICTIONS ->
            R.string.delegation_scope_app_restrictions

        android.app.admin.DevicePolicyManager.DELEGATION_BLOCK_UNINSTALL ->
            R.string.delegation_scope_block_uninstall

        android.app.admin.DevicePolicyManager.DELEGATION_PERMISSION_GRANT ->
            R.string.delegation_scope_permission_granting

        android.app.admin.DevicePolicyManager.DELEGATION_PACKAGE_ACCESS ->
            R.string.delegation_scope_package_access

        android.app.admin.DevicePolicyManager.DELEGATION_ENABLE_SYSTEM_APP ->
            R.string.delegation_scope_enable_system_apps

        android.app.admin.DevicePolicyManager.DELEGATION_CERT_INSTALL ->
            R.string.delegation_scope_cert_install

        android.app.admin.DevicePolicyManager.DELEGATION_NETWORK_LOGGING ->
            R.string.delegation_scope_network_logging

        android.app.admin.DevicePolicyManager.DELEGATION_SECURITY_LOGGING ->
            R.string.delegation_scope_security_logging

        android.app.admin.DevicePolicyManager.DELEGATION_CERT_SELECTION ->
            R.string.delegation_scope_cert_selection

        android.app.admin.DevicePolicyManager.DELEGATION_INSTALL_EXISTING_PACKAGE ->
            R.string.delegation_scope_install_existing_package

        else -> R.string.delegation_scope_unknown
    }
)

@Composable
private fun scopeDesc(scope: String): String = stringResource(
    when (scope) {
        android.app.admin.DevicePolicyManager.DELEGATION_APP_RESTRICTIONS ->
            R.string.delegation_scope_app_restrictions_desc

        android.app.admin.DevicePolicyManager.DELEGATION_BLOCK_UNINSTALL ->
            R.string.delegation_scope_block_uninstall_desc

        android.app.admin.DevicePolicyManager.DELEGATION_PERMISSION_GRANT ->
            R.string.delegation_scope_permission_granting_desc

        android.app.admin.DevicePolicyManager.DELEGATION_PACKAGE_ACCESS ->
            R.string.delegation_scope_package_access_desc

        android.app.admin.DevicePolicyManager.DELEGATION_ENABLE_SYSTEM_APP ->
            R.string.delegation_scope_enable_system_apps_desc

        android.app.admin.DevicePolicyManager.DELEGATION_CERT_INSTALL ->
            R.string.delegation_scope_cert_install_desc

        android.app.admin.DevicePolicyManager.DELEGATION_NETWORK_LOGGING ->
            R.string.delegation_scope_network_logging_desc

        android.app.admin.DevicePolicyManager.DELEGATION_SECURITY_LOGGING ->
            R.string.delegation_scope_security_logging_desc

        android.app.admin.DevicePolicyManager.DELEGATION_CERT_SELECTION ->
            R.string.delegation_scope_cert_selection_desc

        android.app.admin.DevicePolicyManager.DELEGATION_INSTALL_EXISTING_PACKAGE ->
            R.string.delegation_scope_install_existing_package_desc

        else -> R.string.delegation_scope_unknown_desc
    }
)

/**
 * 权限委派作用域的多选配置弹窗。
 * 设置页的「委托管理」与应用详情页的「配置委托管理」共用同一份实现，
 * 读写的都是 [DelegationManager] 那份 DPM 委派数据。
 *
 * 作用域有 10+ 项，不限制高度会把确认 / 取消按钮顶出屏幕
 * （miuix 弹窗是普通 Column，没有 Material3 那层高度约束）。
 * 这里限高 + 自身滚动，保证按钮永远留在弹窗底部可见范围内。
 */
@Composable
fun DelegationScopeDialog(
    entry: DelegationEntry,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit,
    onClear: (() -> Unit)? = null
) {
    val supported = remember { DelegationManager.supportedScopes().map { it.id } }
    val context = LocalContext.current
    val hasExisting = entry.scopes.isNotEmpty()
    var selected by remember(entry.pkg) {
        mutableStateOf(entry.scopes.filter { it in supported }.toSet())
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entry.label) },
        text = {
            Column(
                modifier = Modifier
                    .heightIn(max = 320.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                if (!hasExisting) {
                    Text(
                        text = stringResource(R.string.delegation_grant_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                supported.forEach { scope ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .tvFocusBorder(RoundedCornerShape(8.dp))
                            .clickable {
                                selected = if (scope in selected) selected - scope else selected + scope
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = scope in selected,
                            onCheckedChange = null
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = scopeLabel(context, scope),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Text(
                                text = scopeDesc(scope),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                Text(
                    text = entry.pkg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            NeoTextButton(onClick = { onSave(selected) }, text = stringResource(R.string.delegation_save))
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (hasExisting) onClear?.let { clear ->
                    NeoTextButton(onClick = clear) {
                        Text(
                            stringResource(R.string.delegation_clear),
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
                NeoTextButton(onClick = onDismiss, text = stringResource(R.string.cancel))
            }
        }
    )
}
