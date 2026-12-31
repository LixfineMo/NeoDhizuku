package com.neodhizuku.more.ui.component

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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

import com.neodhizuku.more.R
import com.neodhizuku.more.server.DpmApiCatalog
import com.neodhizuku.more.ui.widget.tvTextFieldNavigation

/**
 * 按 API 事务码逐项配置系统接口。
 * 候选取自运行时反射出的 IDevicePolicyManager$Stub 常量，覆盖方法名清单之外的项；
 * 规则键统一为 txn_<code>，由 enforceDpmPolicy 在方法名规则之外再判一次。
 */
@Composable
fun TransactionRuleSection(
    rules: Map<String, Boolean>,
    onSet: (String, Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val codes = remember { DpmApiCatalog.codeMap() }
    var expanded by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }

    val items = remember(codes, query) {
        val q = query.trim()
        codes.map { (code, name) ->
            Triple(code, name, DpmApiCatalog.readableName(null, name))
        }.filter { (code, name, readable) ->
            q.isEmpty() || code.toString().contains(q) ||
                name.contains(q, ignoreCase = true) ||
                readable.contains(q, ignoreCase = true)
        }
    }

    NeoCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            NeoTextButton(onClick = { expanded = !expanded }) {
                Text(
                    stringResource(R.string.api_policy_txn_section) + "  " +
                        stringResource(R.string.api_policy_txn_count, codes.size)
                )
            }
            if (!expanded) return@Column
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
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.api_policy_txn_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            items.forEachIndexed { index, (code, name, _) ->
                if (index > 0) {
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                val id = DpmApiCatalog.txnRuleId(code)
                val checked = rules[id] ?: true
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSet(id, !checked) }
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            DpmApiCatalog.readableName(context, name),
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Text(
                            "$name · " + stringResource(R.string.api_policy_txn_code, code),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Checkbox(checked = checked, onCheckedChange = { onSet(id, it) })
                }
            }
        }
    }
}

/** 方法名清单里每一项对应的事务码，供配置行对照显示。 */
@Composable
fun transactionCodeLine(name: String): String? {
    val code = DpmApiCatalog.codeOf(name) ?: return null
    return stringResource(R.string.api_policy_txn_code, code) + " · $name"
}
