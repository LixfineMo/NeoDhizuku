package com.neodhizuku.more.ui.page.settings.app_management

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.twotone.Refresh
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.twotone.Block
import androidx.compose.material3.CardDefaults
import com.neodhizuku.more.dish.DishRegistry
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.component.NeoEntryIndicator
import com.neodhizuku.more.ui.widget.tvFocusBorder
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import com.neodhizuku.more.R
import com.neodhizuku.more.server.ClientApiVersion
import com.neodhizuku.more.ui.component.ClientApiBadge
import com.neodhizuku.more.ui.component.ClientApiVersionBadge
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.component.NeoDropdownMenu
import com.neodhizuku.more.ui.component.FullAccessBadge
import com.neodhizuku.more.ui.component.rememberBiometricModifyGate
import com.neodhizuku.more.ui.component.NeoTextButton
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.theme.AppIconCache
import com.neodhizuku.more.ui.theme.exclude
import com.neodhizuku.more.ui.theme.combine

import org.koin.androidx.compose.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppManagementPage(
    windowInsets: WindowInsets,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    onOpenDetail: (Int, String) -> Unit,
    viewModel: AppManagementViewModel = koinViewModel()
) {
    LaunchedEffect(Unit) {
        AppIconCache.markUsed()
        viewModel.collect()
    }
    var menuExpanded by remember { mutableStateOf(false) }
    var showDeleteAllConfirm by remember { mutableStateOf(false) }

    if (showDeleteAllConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteAllConfirm = false },
            text = { Text(stringResource(R.string.app_management_delete_all_records_confirm)) },
            confirmButton = {
                NeoTextButton(onClick = {
                    showDeleteAllConfirm = false
                    viewModel.deleteAllRecords()
                }, text = stringResource(R.string.confirm))
            },
            dismissButton = {
                NeoTextButton(onClick = { showDeleteAllConfirm = false }, text = stringResource(R.string.cancel))
            }
        )
    }

    Scaffold(
        modifier = Modifier
            .windowInsetsPadding(windowInsets.exclude(WindowInsetsSides.Bottom))
            .fillMaxSize(),
        // 外层 NavHost 已应用 Scaffold 的 padding（含系统 inset 与底栏高度），
        // 这里再处理一次 Bottom 会导致列表底部多出一块空白。
        contentWindowInsets = WindowInsets(0.dp),
        topBar = {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.home_app_management_title))
                },
                actions = {
                    NeoIconButton(onClick = { viewModel.collectRepo() }) {
                        Icon(
                            imageVector = Icons.TwoTone.Refresh,
                            contentDescription = stringResource(R.string.debug_info_refresh)
                        )
                    }
                    NeoIconButton(onClick = { menuExpanded = true }) {
                        Icon(
                            imageVector = Icons.Filled.MoreVert,
                            contentDescription = stringResource(R.string.app_management_more_options)
                        )
                    }
                    NeoDropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false }
                    ) {
                        NeoDropdownItem(
                            text = stringResource(R.string.app_management_show_declared),
                            selected = viewModel.state.showDeclared,
                            onClick = {
                                menuExpanded = false
                                viewModel.setShowDeclared(!viewModel.state.showDeclared)
                            }
                        )
                        NeoDropdownItem(
                            text = stringResource(R.string.app_management_delete_all_records),
                            onClick = {
                                menuExpanded = false
                                showDeleteAllConfirm = true
                            }
                        )
                    }
                }
            )
        }) {
        val pullToRefreshState = rememberPullToRefreshState()
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pullToRefresh(state = pullToRefreshState,
                    isRefreshing = viewModel.state.loading,
                    onRefresh = { viewModel.collectRepo() }
                )
        ) {
            if (viewModel.state.data.isEmpty()) Text(
                stringResource(R.string.home_app_management_dsp),
                modifier = Modifier
                    .padding(it.combine(PaddingValues(16.dp)))
                    .align(Alignment.Center)
            )
            // `it` 是 Scaffold 自己的内边距（顶栏高度），页面外面传进来的
            // contentPadding（底栏让位）必须叠上去，否则列表最后一项会压在底栏下。
            else ItemsWidget(
                viewModel = viewModel,
                contentPadding = it.combine(contentPadding),
                onOpenDetail = onOpenDetail
            )
            PullToRefreshDefaults.Indicator(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(it),
                state = pullToRefreshState,
                isRefreshing = viewModel.state.loading
            )
        }
    }
}

@Composable
private fun ItemsWidget(
    viewModel: AppManagementViewModel,
    contentPadding: PaddingValues,
    onOpenDetail: (Int, String) -> Unit
) {
    val modifyGate = rememberBiometricModifyGate()
    LazyColumn(
        contentPadding = PaddingValues(16.dp).combine(contentPadding),
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        items(viewModel.state.data, key = { it.applicationInfo.packageName }) {
            ItemWidget(
                data = it,
                onOpenDetail = onOpenDetail,
                onToggle = { enabled ->
                    modifyGate { viewModel.setEnabled(it.applicationInfo.uid, enabled) }
                }
            )
        }
    }
}

@Composable
private fun LazyItemScope.ItemWidget(
    data: AppManagementViewData,
    onOpenDetail: (Int, String) -> Unit,
    onToggle: (Boolean) -> Unit
) {
    val applicationInfo = data.applicationInfo
    val packageName = applicationInfo.packageName
    NeoCard(
        modifier = Modifier
            .animateItem()
            .fillMaxWidth(),
        onClick = { onOpenDetail(applicationInfo.uid, packageName) },
        colors = if (data.blocked) CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
        ) else CardDefaults.cardColors()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                val imageBitmap = AppIconCache.rememberImageBitmapState(applicationInfo)
                val label = DishRegistry.mark(
                    applicationInfo.uid,
                    applicationInfo.loadLabel(LocalContext.current.packageManager).toString()
                )
                val version = ClientApiVersion.ofPackage(packageName)

                Image(
                    bitmap = imageBitmap.value,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    contentDescription = null
                )

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            label,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Medium
                            ),
                            color = when {
                                data.blocked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                                !data.enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        // 药丸照常显示：完全体授权标识不随卡片改版移除。
                        if (data.fullAccess) FullAccessBadge()
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ClientApiVersionBadge(version = version)
                        ClientApiBadge(version = version)
                    }
                    Text(
                        packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (data.blocked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // 开关区域消费点击，避免快速开关时连带进入详细配置页。
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .tvFocusBorder(RoundedCornerShape(50))
                        .clickable(indication = null, interactionSource = null) { }
                ) {
                    Switch(
                        checked = data.enabled,
                        onCheckedChange = onToggle,
                        enabled = !data.blocked
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                NeoEntryIndicator()
            }

            // 屏蔽状态只做展示，实际操作移到详细配置页。
            if (data.blocked) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.TwoTone.Block,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        stringResource(R.string.app_blocked_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}
