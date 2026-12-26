package com.neodhizuku.more.ui.page.settings.layoutmodify

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.twotone.Adb
import androidx.compose.material.icons.twotone.Bolt
import androidx.compose.material.icons.twotone.Cancel
import androidx.compose.material.icons.twotone.Code
import androidx.compose.material.icons.twotone.DoNotDisturbOn
import androidx.compose.material.icons.twotone.RoomPreferences
import androidx.compose.material.icons.twotone.SentimentVerySatisfied
import androidx.compose.material.icons.twotone.Settings
import androidx.compose.material.icons.twotone.SwapHorizontalCircle
import androidx.compose.material.icons.twotone.Terminal
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import com.neodhizuku.more.R
import com.neodhizuku.more.ui.component.NeoAlertDialog as AlertDialog
import com.neodhizuku.more.ui.component.NeoCard
import com.neodhizuku.more.ui.page.settings.home.HomeCardEntry
import com.neodhizuku.more.ui.page.settings.home.HomeCardId
import com.neodhizuku.more.ui.page.settings.home.HomeCardSize
import com.neodhizuku.more.ui.page.settings.home.HomeLayoutStore
import com.neodhizuku.more.ui.theme.combine
import com.neodhizuku.more.ui.theme.exclude

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** 预览槽位：拖拽按这个统一步长吸附，卡片高度随大小档变化但对齐网格不变。 */
private val SLOT_HEIGHT = 104.dp

/** 预览卡按「内容等高 + 上下留白」呈现，与首页 height 自适应保持一致。 */
private fun previewHeight(size: HomeCardSize): Dp = when (size) {
    HomeCardSize.SMALL -> 64.dp
    HomeCardSize.STANDARD -> 80.dp
    HomeCardSize.LARGE -> 104.dp
}

private fun sizeLabelRes(size: HomeCardSize): Int = when (size) {
    HomeCardSize.SMALL -> R.string.layout_modify_size_small
    HomeCardSize.STANDARD -> R.string.layout_modify_size_standard
    HomeCardSize.LARGE -> R.string.layout_modify_size_large
}

private fun cardIcon(id: HomeCardId): ImageVector = when (id) {
    HomeCardId.UPDATE -> Icons.TwoTone.Bolt
    HomeCardId.STATE -> Icons.TwoTone.SentimentVerySatisfied
    HomeCardId.BADGES -> Icons.TwoTone.Code
    HomeCardId.SETTINGS -> Icons.TwoTone.Settings
    HomeCardId.APP_MANAGEMENT -> Icons.TwoTone.RoomPreferences
    HomeCardId.DISH -> Icons.TwoTone.Terminal
    HomeCardId.ADB_TCP -> Icons.TwoTone.Adb
    HomeCardId.DHIZUKU -> Icons.TwoTone.SwapHorizontalCircle
    HomeCardId.SHIZUKU -> Icons.TwoTone.Terminal
    HomeCardId.QUICK_ACTIVATE -> Icons.TwoTone.Bolt
    HomeCardId.ADB -> Icons.TwoTone.Adb
    HomeCardId.DEACTIVATE -> Icons.TwoTone.DoNotDisturbOn
}

/**
 * 布局修改：页面本身就是主页的缩略预览，卡片按首页顺序排列。
 * 长按拖动把手排序，松手吸附到槽位；拖拽只改内存，落盘放到松手后。
 * 卡片统一 fillMaxWidth + 固定间距；大小三档只改上下留白，
 * 首页高度按内部文字自适应，不设最小高度，自动对齐。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutModifyPage(
    windowInsets: WindowInsets,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val entries by HomeLayoutStore.snapshot().collectAsState()
    val scope = rememberCoroutineScope()
    val slotPx = with(LocalDensity.current) { SLOT_HEIGHT.toPx() }
    var showReset by remember { mutableStateOf(false) }

    fun async(action: () -> Unit) {
        scope.launch(Dispatchers.IO) { action() }
    }

    if (showReset) {
        AlertDialog(
            onDismissRequest = { showReset = false },
            title = { Text(stringResource(R.string.layout_modify_reset)) },
            text = { Text(stringResource(R.string.layout_modify_reset_confirm)) },
            confirmButton = {
                NeoTextButton(onClick = {
                    showReset = false
                    async { HomeLayoutStore.reset() }
                }, text = stringResource(R.string.confirm))
            },
            dismissButton = {
                NeoTextButton(onClick = { showReset = false }, text = stringResource(R.string.cancel))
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
                title = { Text(stringResource(R.string.layout_modify_title)) },
                actions = {
                    NeoIconButton(onClick = { async { HomeLayoutStore.showAll() } }) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = stringResource(R.string.layout_modify_restore_all)
                        )
                    }
                    NeoIconButton(onClick = { showReset = true }) {
                        Icon(
                            imageVector = Icons.Filled.RestartAlt,
                            contentDescription = stringResource(R.string.layout_modify_reset)
                        )
                    }
                }
            )
        }
    ) {
        LazyColumn(
            contentPadding = PaddingValues(16.dp).combine(contentPadding),
            modifier = Modifier
                .fillMaxSize()
                .padding(it),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            itemsIndexed(entries, key = { _, entry -> entry.id.key }) { index, entry ->
                PreviewCard(
                    entry = entry,
                    slotPx = slotPx,
                    canUp = index > 0,
                    canDown = index < entries.lastIndex,
                    onDragStep = { delta -> HomeLayoutStore.move(entry.id, delta, persist = false) },
                    onDragEnd = { async { HomeLayoutStore.persist() } },
                    onSize = { size -> async { HomeLayoutStore.setSize(entry.id, size) } },
                    onToggle = {
                        async { HomeLayoutStore.setEnabled(entry.id, !entry.enabled) }
                    },
                    onUp = { async { HomeLayoutStore.move(entry.id, -1) } },
                    onDown = { async { HomeLayoutStore.move(entry.id, 1) } }
                )
            }

            item("layout_footer") {
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun LazyItemScope.PreviewCard(
    entry: HomeCardEntry,
    slotPx: Float,
    canUp: Boolean,
    canDown: Boolean,
    onDragStep: (Int) -> Boolean,
    onDragEnd: () -> Unit,
    onSize: (HomeCardSize) -> Unit,
    onToggle: () -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var dragAccum by remember { mutableFloatStateOf(0f) }

    NeoCard(
        modifier = Modifier
            .fillMaxWidth()
            .height(previewHeight(entry.size))
            .animateItem()
            .alpha(if (entry.enabled) 1f else 0.45f)
            .pointerInput(entry.id.key) {
                detectDragGesturesAfterLongPress(
                    onDragStart = { dragAccum = 0f },
                    onDragEnd = {
                        dragAccum = 0f
                        onDragEnd()
                    },
                    onDragCancel = {
                        dragAccum = 0f
                        onDragEnd()
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragAccum += dragAmount.y
                        var guard = 0
                        while (dragAccum > slotPx / 2f && guard++ < 4) {
                            if (onDragStep(1)) dragAccum -= slotPx else {
                                dragAccum = 0f
                                break
                            }
                        }
                        while (dragAccum < -slotPx / 2f && guard++ < 4) {
                            if (onDragStep(-1)) dragAccum += slotPx else {
                                dragAccum = 0f
                                break
                            }
                        }
                    }
                )
            }
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Menu,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(22.dp)
            )
            Icon(
                imageVector = cardIcon(entry.id),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(entry.id.labelRes),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1
                )
                Text(
                    text = if (entry.enabled) {
                        stringResource(sizeLabelRes(entry.size))
                    } else {
                        stringResource(R.string.layout_modify_hidden)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Box {
                NeoTextButton(onClick = { menuExpanded = true }) {
                    Text(
                        text = stringResource(sizeLabelRes(entry.size)),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    for (size in HomeCardSize.entries) {
                        DropdownMenuItem(
                            text = { Text(stringResource(sizeLabelRes(size))) },
                            onClick = {
                                menuExpanded = false
                                if (entry.id.resizable) onSize(size)
                            },
                            enabled = entry.id.resizable
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.layout_modify_move_up)) },
                        onClick = {
                            menuExpanded = false
                            if (canUp) onUp()
                        },
                        enabled = canUp,
                        leadingIcon = {
                            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = null)
                        }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.layout_modify_move_down)) },
                        onClick = {
                            menuExpanded = false
                            if (canDown) onDown()
                        },
                        enabled = canDown,
                        leadingIcon = {
                            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null)
                        }
                    )
                }
            }

            NeoIconButton(onClick = onToggle) {
                Icon(
                    imageVector = if (entry.enabled) Icons.TwoTone.Cancel
                    else Icons.Outlined.CheckCircle,
                    contentDescription = stringResource(
                        if (entry.enabled) R.string.layout_modify_hide
                        else R.string.layout_modify_show
                    ),
                    tint = if (entry.enabled) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
