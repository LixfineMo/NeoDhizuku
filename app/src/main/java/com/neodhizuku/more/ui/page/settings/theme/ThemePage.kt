package com.neodhizuku.more.ui.page.settings.theme

import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.twotone.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.twotone.CheckCircle
import androidx.compose.material.icons.twotone.Palette
import androidx.compose.material3.CardDefaults
import com.neodhizuku.more.ui.component.NeoCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import com.neodhizuku.more.ui.component.NeoIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import com.neodhizuku.more.ui.component.NeoTextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.R
import com.neodhizuku.more.data.common.util.BackgroundImageStore
import com.neodhizuku.more.ui.component.NeoDropdownItem
import com.neodhizuku.more.ui.component.NeoDropdownMenu
import com.neodhizuku.more.ui.theme.ThemeConfig
import com.neodhizuku.more.ui.theme.ThemeMode
import com.neodhizuku.more.ui.theme.ThemeSettings
import com.neodhizuku.more.ui.theme.UiEngine
import com.neodhizuku.more.ui.theme.UiEngineStore
import com.neodhizuku.more.ui.util.RecentsVisibility
import com.neodhizuku.more.ui.widget.tvFocusBorder
import androidx.compose.foundation.clickable

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePage(
    context: Context,
    navController: NavController,
    contentPadding: PaddingValues = PaddingValues(0.dp)
) {
    val settings by ThemeConfig.getThemeFlow(context)
        .collectAsState(initial = ThemeSettings())
    val uiEngine by UiEngineStore.engine.collectAsState()
    val miuix = uiEngine == UiEngine.MIUIX

    val monetSupported = ThemeConfig.isMonetSupported()
    // 平板药丸开关只在宽屏设备上出现，手机端不需要知道这个选项。
    val expanded = LocalConfiguration.current.screenWidthDp >= 600

    var modeExpanded by remember { mutableStateOf(false) }
    var engineExpanded by remember { mutableStateOf(false) }
    var showCrop by remember { mutableStateOf(false) }

    val scope = rememberCoroutineScope()
    val pickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch(Dispatchers.IO) {
            val ok = BackgroundImageStore.import(context, uri)
            ThemeConfig.setBackgroundImageSet(context, ok)
            if (!ok) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.theme_background_import_failed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                navigationIcon = {
                    NeoIconButton(onClick = {
                        NeoLog.d(NeoLog.NAV) { "ThemePage: navigateUp" }
                        navController.navigateUp()
                    }) {
                        Icon(
                            imageVector = Icons.AutoMirrored.TwoTone.ArrowBack,
                            contentDescription = null
                        )
                    }
                },
                title = { Text(stringResource(R.string.theme_title)) }
            )
        }) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // KSU 风格静态模拟预览：不交互，只随主题色 / 深浅色 / 引擎变化
            item("preview") {
                ThemePreview(miuix = miuix)
            }

            item("appearance_title") {
                Text(
                    stringResource(R.string.theme_appearance_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("appearance_card") {
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // 深浅色：标题固定「深浅色」，副标题显示当前选择
                        Box {
                            ThemeEntryHeader(
                                title = stringResource(R.string.theme_dark_light_title),
                                desc = stringResource(labelResOf(settings.themeMode)),
                                expanded = modeExpanded,
                                onClick = { modeExpanded = !modeExpanded }
                            )
                            if (miuix) {
                                // miuix：悬浮弹窗，条目不带灰色小字解释
                                NeoDropdownMenu(
                                    expanded = modeExpanded,
                                    onDismissRequest = { modeExpanded = false }
                                ) {
                                    ThemeMode.entries.forEach { mode ->
                                        NeoDropdownItem(
                                            text = stringResource(labelResOf(mode)),
                                            selected = mode == settings.themeMode,
                                            onClick = {
                                                ThemeConfig.setThemeMode(context, mode)
                                                modeExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        // M3：>=4 项用抽屉式圆点列表，不使用悬浮弹窗
                        if (!miuix) {
                            AnimatedVisibility(visible = modeExpanded) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    ThemeMode.entries.forEach { mode ->
                                        HorizontalDivider(
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                            color = MaterialTheme.colorScheme.outlineVariant
                                        )
                                        DotOption(
                                            label = stringResource(labelResOf(mode)),
                                            selected = mode == settings.themeMode,
                                            onClick = {
                                                ThemeConfig.setThemeMode(context, mode)
                                                modeExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        if (monetSupported) {
                            ThemeSwitch(
                                title = stringResource(R.string.theme_monet),
                                desc = stringResource(R.string.theme_monet_desc),
                                checked = settings.useMonet,
                                onChange = { ThemeConfig.setUseMonet(context, it) }
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.TwoTone.Palette,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    stringResource(
                                        R.string.theme_monet_unsupported,
                                        Build.VERSION.SDK_INT
                                    ),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        // 关闭动态取色（或系统不支持）时才给出内置取色板
                        val showPalette = !monetSupported || !settings.useMonet
                        if (showPalette) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            val scrollState = rememberScrollState()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(scrollState)
                                    .padding(horizontal = 16.dp, vertical = 16.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                ThemePalettes.forEach { (colorHex, labelRes) ->
                                    ThemeColorChip(
                                        color = Color(colorHex),
                                        label = stringResource(labelRes),
                                        selected = colorHex == settings.customColor,
                                        onClick = {
                                            ThemeConfig.setCustomColor(context, colorHex)
                                        }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )

                        // UI 引擎：miuix 用弹出式菜单，M3 用圆点卡片列表
                        Box {
                            ThemeEntryHeader(
                                title = stringResource(R.string.ui_engine_title),
                                desc = stringResource(
                                    if (miuix) R.string.ui_engine_miuix
                                    else R.string.ui_engine_original
                                ),
                                expanded = engineExpanded,
                                onClick = { engineExpanded = !engineExpanded },
                                showChevron = false
                            )
                            if (miuix) {
                                NeoDropdownMenu(
                                    expanded = engineExpanded,
                                    onDismissRequest = { engineExpanded = false }
                                ) {
                                    UiEngine.entries.forEach { engine ->
                                        NeoDropdownItem(
                                            text = stringResource(
                                                if (engine == UiEngine.MIUIX) R.string.ui_engine_miuix
                                                else R.string.ui_engine_original
                                            ),
                                            selected = engine == uiEngine,
                                            onClick = {
                                                UiEngineStore.set(context, engine)
                                                engineExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        if (!miuix) {
                            // M3：参考主题风格选择卡片，两项常显，不用悬浮弹窗
                            Column(modifier = Modifier.fillMaxWidth()) {
                                UiEngine.entries.forEach { engine ->
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    DotOption(
                                        label = stringResource(
                                            if (engine == UiEngine.MIUIX) R.string.theme_engine_miuix
                                            else R.string.theme_engine_m3
                                        ),
                                        desc = stringResource(
                                            if (engine == UiEngine.MIUIX) R.string.theme_engine_miuix_desc
                                            else R.string.theme_engine_m3_desc
                                        ),
                                        selected = engine == uiEngine,
                                        onClick = { UiEngineStore.set(context, engine) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        ThemeSwitch(
                            title = stringResource(R.string.theme_gaussian_blur),
                            desc = stringResource(R.string.theme_gaussian_blur_desc),
                            checked = settings.gaussianBlur,
                            onChange = { ThemeConfig.setGaussianBlur(context, it) }
                        )
                    }
                }
            }

            // 仅 miuix：按钮外观两项，第二项在第一项开启后划出
            if (miuix) {
                item("button_style_card") {
                    NeoCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            ThemeSwitch(
                                title = stringResource(R.string.theme_button_keep_border),
                                desc = stringResource(R.string.theme_button_keep_border_desc),
                                checked = settings.buttonKeepBorder,
                                onChange = { ThemeConfig.setButtonKeepBorder(context, it) }
                            )
                            AnimatedVisibility(visible = settings.buttonKeepBorder) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant
                                    )
                                    ThemeSwitch(
                                        title = stringResource(R.string.theme_button_follow_theme),
                                        desc = stringResource(R.string.theme_button_follow_theme_desc),
                                        checked = settings.buttonFollowThemeColor,
                                        onChange = {
                                            ThemeConfig.setButtonFollowThemeColor(context, it)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item("nav_title") {
                Text(
                    stringResource(R.string.theme_nav_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("nav_card") {
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        ThemeSwitch(
                            title = stringResource(R.string.theme_floating_nav_bar),
                            desc = stringResource(R.string.theme_floating_nav_bar_desc),
                            checked = settings.floatingNavBar,
                            onChange = { ThemeConfig.setFloatingNavBar(context, it) }
                        )
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        // 液态玻璃同属悬浮底栏板块：底栏关闭或 M3 引擎时永久灰色不可开启
                        val glassEnabled = settings.floatingNavBar && miuix
                        ThemeSwitch(
                            title = stringResource(R.string.theme_liquid_glass),
                            desc = if (glassEnabled) stringResource(R.string.theme_liquid_glass_desc)
                            else stringResource(R.string.theme_liquid_glass_disabled),
                            checked = settings.useLiquidGlass && glassEnabled,
                            enabled = glassEnabled,
                            onChange = { ThemeConfig.setUseLiquidGlass(context, it) }
                        )

                        // 仅宽屏可见：默认关闭，关闭时侧栏贴边、不画选中胶囊。
                        if (expanded) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            ThemeSwitch(
                                title = stringResource(R.string.theme_tablet_pill),
                                desc = stringResource(R.string.theme_tablet_pill_desc),
                                checked = settings.tabletShowPill,
                                onChange = { ThemeConfig.setTabletShowPill(context, it) }
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        ThemeSwitch(
                            title = stringResource(R.string.theme_hide_from_recents),
                            desc = stringResource(R.string.theme_hide_from_recents_desc),
                            checked = settings.hideFromRecents,
                            onChange = {
                                ThemeConfig.setHideFromRecents(context, it)
                                RecentsVisibility.apply(context, it)
                            }
                        )
                    }
                }
            }

            item("background_title") {
                Text(
                    stringResource(R.string.theme_background_section),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            item("background_card") {
                NeoCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NeoTextButton(onClick = { pickLauncher.launch("image/*") }, text = stringResource(R.string.theme_background_pick))
                            if (settings.backgroundImageSet) {
                                NeoTextButton(onClick = { showCrop = true }, text = stringResource(R.string.theme_background_adjust))
                            }
                            if (settings.backgroundImageSet) {
                                NeoTextButton(onClick = {
                                    BackgroundImageStore.clear(context)
                                    ThemeConfig.setBackgroundImageSet(context, false)
                                }, text = stringResource(R.string.theme_background_clear))
                            }
                        }

                        if (settings.backgroundImageSet) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    stringResource(R.string.theme_background_blur),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Slider(
                                    value = settings.backgroundBlur,
                                    onValueChange = { ThemeConfig.setBackgroundBlur(context, it) },
                                    valueRange = 0f..ThemeConfig.MAX_BACKGROUND_BLUR,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    stringResource(R.string.theme_background_dim),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Slider(
                                    value = settings.backgroundDim,
                                    onValueChange = { ThemeConfig.setBackgroundDim(context, it) },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Text(
                                    stringResource(R.string.theme_card_blur),
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Text(
                                    stringResource(R.string.theme_card_blur_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Slider(
                                    value = settings.cardBlur,
                                    onValueChange = { ThemeConfig.setCardBlur(context, it) },
                                    valueRange = 0f..ThemeConfig.MAX_CARD_BLUR,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }
        if (showCrop) {
            BackgroundCropDialog(
                initialScale = settings.backgroundScale,
                initialOffsetX = settings.backgroundOffsetX,
                initialOffsetY = settings.backgroundOffsetY,
                onDismiss = { showCrop = false }
            )
        }
    }
}

/** 模拟预览：不交互，只随主题色 / 深浅色 / 引擎变化。 */
@Composable
private fun ThemePreview(miuix: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surfaceContainerLow
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    val frameShape = RoundedCornerShape(if (miuix) 28.dp else 20.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = frameShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .width(190.dp)
                .clip(frameShape)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.bodySmall,
                    color = label
                )
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (miuix) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = primary.copy(alpha = 0.35f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f),
                                            RoundedCornerShape(6.dp)
                                        )
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(10.dp)
                                        .background(
                                            MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.55f),
                                            RoundedCornerShape(5.dp)
                                        )
                                )
                            }
                        }
                        repeat(2) { index ->
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp)
                                        .height(10.dp)
                                        .background(
                                            label.copy(alpha = if (index == 0) 0.16f else 0.10f),
                                            RoundedCornerShape(5.dp)
                                        )
                                )
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .background(
                                                primary.copy(alpha = 0.35f),
                                                RoundedCornerShape(8.dp)
                                            )
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(12.dp)
                                                .background(
                                                    label.copy(alpha = 0.16f),
                                                    RoundedCornerShape(6.dp)
                                                )
                                        )
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(12.dp)
                                                .background(
                                                    label.copy(alpha = 0.10f),
                                                    RoundedCornerShape(6.dp)
                                                )
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(60.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .background(label.copy(alpha = 0.10f), RoundedCornerShape(6.dp))
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(primary.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(8.dp)
                                        .background(label.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(if (miuix) 16.dp else 24.dp),
                    color = surface,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        repeat(4) { index ->
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .background(
                                        if (index == 0) primary else label.copy(alpha = 0.75f),
                                        if (miuix) RoundedCornerShape(3.dp) else CircleShape
                                    )
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 带标题与当前值的入口行；miuix 下不显示展开箭头（用悬浮弹窗）。 */
@Composable
private fun ThemeEntryHeader(
    title: String,
    desc: String,
    expanded: Boolean,
    onClick: () -> Unit,
    showChevron: Boolean = true
) {
    Surface(
        onClick = onClick,
        color = Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Text(
                    desc,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showChevron) {
                Icon(
                    imageVector = if (expanded) Icons.Filled.KeyboardArrowUp
                    else Icons.Filled.KeyboardArrowDown,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** M3 风格圆点卡片选项（参考主题风格选择卡片）。 */
@Composable
private fun DotOption(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    desc: String? = null
) {
    Surface(
        onClick = onClick,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        else Color.Transparent,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusBorder(RoundedCornerShape(16.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.titleMedium)
                if (desc != null) {
                    Text(
                        desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            RadioButton(selected = selected, onClick = null)
        }
    }
}

@Composable
private fun ThemeSwitch(
    title: String,
    desc: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .tvFocusBorder()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(16.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
            )
            Text(
                desc,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(
                    alpha = if (enabled) 1f else 0.5f
                )
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** 内置取色板：第一个是品牌紫。 */
private val ThemePalettes: List<Pair<Int, Int>> = listOf(
    0xFF6650A4.toInt() to R.string.theme_color_brand_purple,
    0xFFF27297.toInt() to R.string.theme_color_cherry_blossom,
    0xFF007AFF.toInt() to R.string.theme_color_default_blue,
    0xFF34C759.toInt() to R.string.theme_color_fresh_green,
    0xFFAF52DE.toInt() to R.string.theme_color_elegant_purple,
    0xFFFF9500.toInt() to R.string.theme_color_vibrant_orange,
    0xFF00BCD4.toInt() to R.string.theme_color_cyan,
    0xFF81C784.toInt() to R.string.theme_color_mint_green,
    0xFFF06292.toInt() to R.string.theme_color_pink,
    0xFFD81B60.toInt() to R.string.theme_color_deep_pink,
    0xFF64B5F6.toInt() to R.string.theme_color_ice_blue,
    0xFFE91E63.toInt() to R.string.theme_color_rose
)

@Composable
private fun ThemeColorChip(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.width(72.dp)
    ) {
        Surface(
            onClick = onClick,
            modifier = Modifier.size(46.dp),
            shape = CircleShape,
            color = color
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                if (selected) {
                    Icon(
                        imageVector = Icons.TwoTone.CheckCircle,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun labelResOf(mode: ThemeMode): Int = when (mode) {
    ThemeMode.SYSTEM -> R.string.theme_mode_system
    ThemeMode.LIGHT -> R.string.theme_mode_light
    ThemeMode.DARK -> R.string.theme_mode_dark
    ThemeMode.AMOLED -> R.string.theme_mode_amoled
}
