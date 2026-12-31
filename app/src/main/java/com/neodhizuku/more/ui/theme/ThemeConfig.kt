package com.neodhizuku.more.ui.theme

import android.content.Context
import android.os.Build

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue

import com.neodhizuku.more.NeoDhizuku
import com.neodhizuku.more.NeoLog
import com.neodhizuku.more.data.common.util.asFlow

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * 主题配置。
 * 存储独立于业务配置的 `theme_settings`。
 * 动态取色直接用 Material3 的 `dynamicColorScheme`（Android 12+ 系统原生支持），
 */
enum class ThemeMode(val value: Int) {
    /** 跟随系统 */
    SYSTEM(0),

    /** 强制浅色 */
    LIGHT(1),

    /** 强制深色 */
    DARK(2),

    /** 深色 + 纯黑背景（AMOLED） */
    AMOLED(3);

    companion object {
        fun fromValue(value: Int): ThemeMode =
            entries.firstOrNull { it.value == value } ?: SYSTEM
    }

    val isDark: Boolean get() = this == DARK || this == AMOLED
    val isAmoled: Boolean get() = this == AMOLED

    /** 是否强制（非跟随系统） */
    val isForced: Boolean get() = this != SYSTEM
}

data class ThemeSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** 动态取色（Android 12+） */
    val useMonet: Boolean = true,
    /** 悬浮底栏；关闭后底栏贴边，液态玻璃也随之不可用 */
    val floatingNavBar: Boolean = true,
    /** 液态玻璃底部选择栏 */
    val useLiquidGlass: Boolean = true,
    /** miuix 下卡片/弹窗内按钮保留边框，默认关（完全透明） */
    val buttonKeepBorder: Boolean = false,
    /** miuix 下按钮背景色跟随主题色，默认关；开启后所有按钮都是主题色 */
    val buttonFollowThemeColor: Boolean = false,
    /** 管理器页面不出现在多任务（最近任务）列表 */
    val hideFromRecents: Boolean = false,
    /** 预见式返回手势：按 UI 引擎使用对应的跟手动画，默认关闭 */
    val predictiveBack: Boolean = false,
    /** 关闭动态取色时使用的种子色（ARGB） */
    val customColor: Int = DEFAULT_CUSTOM_COLOR,
    /** 是否已设置自定义背景图 */
    val backgroundImageSet: Boolean = false,
    /** 背景图模糊半径（dp） */
    val backgroundBlur: Float = DEFAULT_BACKGROUND_BLUR,
    /** 背景图暗化程度（0~1） */
    val backgroundDim: Float = DEFAULT_BACKGROUND_DIM,
    /** 卡片背后的磨砂玻璃模糊半径（dp） */
    val cardBlur: Float = DEFAULT_CARD_BLUR,
    /** 模糊算法选择；关闭走常规模糊，开启走真高斯 */
    val gaussianBlur: Boolean = DEFAULT_GAUSSIAN_BLUR,
    /** 平板（宽屏）下是否仍显示选中胶囊药丸；默认关闭，导航栏贴边 */
    val tabletShowPill: Boolean = false,
    /** 背景图显示缩放（1~3） */
    val backgroundScale: Float = DEFAULT_BACKGROUND_SCALE,
    /** 背景图水平偏移，归一化到 -1~1 */
    val backgroundOffsetX: Float = 0f,
    /** 背景图垂直偏移，归一化到 -1~1 */
    val backgroundOffsetY: Float = 0f,
    /** TV 辅助：无触屏设备上用方向键选中页签，默认关闭 */
    val tvAssist: Boolean = false
)

const val DEFAULT_CUSTOM_COLOR = 0xFF6650A4.toInt()

/** 背景图默认模糊半径与暗化程度。 */
const val DEFAULT_BACKGROUND_BLUR = 24f
const val DEFAULT_BACKGROUND_DIM = 0.35f

/** 卡片模糊默认半径与上限（dp）。 */
const val DEFAULT_CARD_BLUR = 18f

/** 高斯模糊默认值：默认关闭，使用常规模糊。 */
const val DEFAULT_GAUSSIAN_BLUR = false

/** 背景图显示变换的默认与边界。 */
const val DEFAULT_BACKGROUND_SCALE = 1f
const val MIN_BACKGROUND_SCALE = 1f
const val MAX_BACKGROUND_SCALE = 3f

object ThemeConfig {

    /** 背景图模糊半径上限（dp） */
    const val MAX_BACKGROUND_BLUR = 60f

    /** 卡片模糊上限（dp） */
    const val MAX_CARD_BLUR = 48f

    private const val PREFS_NAME = "theme_settings"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_USE_MONET = "use_monet"
    private const val KEY_USE_LIQUID_GLASS = "use_liquid_glass"
    private const val KEY_FLOATING_NAV_BAR = "floating_nav_bar"
    private const val KEY_BUTTON_KEEP_BORDER = "button_keep_border"
    private const val KEY_BUTTON_FOLLOW_THEME_COLOR = "button_follow_theme_color"
    private const val KEY_HIDE_FROM_RECENTS = "hide_from_recents"
    private const val KEY_PREDICTIVE_BACK = "predictive_back"
    private const val KEY_CUSTOM_COLOR = "custom_color"
    private const val KEY_BACKGROUND_IMAGE_SET = "background_image_set"
    private const val KEY_BACKGROUND_BLUR = "background_blur"
    private const val KEY_BACKGROUND_DIM = "background_dim"
    private const val KEY_CARD_BLUR = "card_blur"
    private const val KEY_GAUSSIAN_BLUR = "gaussian_blur"
    private const val KEY_TABLET_SHOW_PILL = "tablet_show_pill"
    private const val KEY_BACKGROUND_SCALE = "background_scale"
    private const val KEY_BACKGROUND_OFFSET_X = "background_offset_x"
    private const val KEY_BACKGROUND_OFFSET_Y = "background_offset_y"
    private const val KEY_TV_ASSIST = "tv_assist"
    private const val KEY_TV_ASSIST_PROMPT_SHOWN = "tv_assist_prompt_shown"

    fun isMonetSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getThemeMode(context: Context): ThemeMode =
        ThemeMode.fromValue(prefs(context).getInt(KEY_THEME_MODE, ThemeMode.SYSTEM.value))

    fun getUseMonet(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USE_MONET, true)

    fun getFloatingNavBar(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FLOATING_NAV_BAR, true)

    fun getButtonKeepBorder(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BUTTON_KEEP_BORDER, false)

    fun getButtonFollowThemeColor(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BUTTON_FOLLOW_THEME_COLOR, false)

    fun getUseLiquidGlass(context: Context): Boolean =
        prefs(context).getBoolean(KEY_USE_LIQUID_GLASS, true)

    fun getHideFromRecents(context: Context): Boolean =
        prefs(context).getBoolean(KEY_HIDE_FROM_RECENTS, false)

    fun getCustomColor(context: Context): Int =
        prefs(context).getInt(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM_COLOR)

    fun getBackgroundImageSet(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BACKGROUND_IMAGE_SET, false)

    fun getBackgroundBlur(context: Context): Float =
        prefs(context).getFloat(KEY_BACKGROUND_BLUR, DEFAULT_BACKGROUND_BLUR)

    fun getBackgroundDim(context: Context): Float =
        prefs(context).getFloat(KEY_BACKGROUND_DIM, DEFAULT_BACKGROUND_DIM)

    fun getCardBlur(context: Context): Float =
        prefs(context).getFloat(KEY_CARD_BLUR, DEFAULT_CARD_BLUR)

    fun getGaussianBlur(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GAUSSIAN_BLUR, DEFAULT_GAUSSIAN_BLUR)

    fun getTabletShowPill(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TABLET_SHOW_PILL, false)

    fun getTvAssist(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TV_ASSIST, false)

    fun setTvAssist(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "tvAssist -> $enabled" }
        prefs(context).edit().putBoolean(KEY_TV_ASSIST, enabled).apply()
    }

    fun isTvAssistPromptShown(context: Context): Boolean =
        prefs(context).getBoolean(KEY_TV_ASSIST_PROMPT_SHOWN, false)

    fun setTvAssistPromptShown(context: Context) {
        prefs(context).edit().putBoolean(KEY_TV_ASSIST_PROMPT_SHOWN, true).apply()
    }

    fun setTabletShowPill(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "tabletShowPill -> $enabled" }
        prefs(context).edit().putBoolean(KEY_TABLET_SHOW_PILL, enabled).apply()
    }

    fun setThemeMode(context: Context, mode: ThemeMode) {
        NeoLog.d(NeoLog.THEME) { "setThemeMode -> $mode (value=${mode.value})" }
        prefs(context).edit().putInt(KEY_THEME_MODE, mode.value).apply()
    }

    fun setUseMonet(context: Context, enabled: Boolean) {
        if (enabled && !isMonetSupported()) {
            NeoLog.w(NeoLog.THEME) { "Monet 不支持（SDK ${Build.VERSION.SDK_INT} < 31），忽略开启请求" }
            return
        }
        NeoLog.d(NeoLog.THEME) { "setUseMonet -> $enabled" }
        prefs(context).edit().putBoolean(KEY_USE_MONET, enabled).apply()
    }

    fun setFloatingNavBar(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "floatingNavBar -> $enabled" }
        prefs(context).edit().putBoolean(KEY_FLOATING_NAV_BAR, enabled).apply()
    }

    fun setButtonKeepBorder(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "buttonKeepBorder -> $enabled" }
        prefs(context).edit().putBoolean(KEY_BUTTON_KEEP_BORDER, enabled).apply()
        if (!enabled) setButtonFollowThemeColor(context, false)
    }

    fun setButtonFollowThemeColor(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "buttonFollowThemeColor -> $enabled" }
        prefs(context).edit().putBoolean(KEY_BUTTON_FOLLOW_THEME_COLOR, enabled).apply()
    }

    fun setUseLiquidGlass(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "setUseLiquidGlass -> $enabled" }
        prefs(context).edit().putBoolean(KEY_USE_LIQUID_GLASS, enabled).apply()
    }

    fun setHideFromRecents(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "setHideFromRecents -> $enabled" }
        prefs(context).edit().putBoolean(KEY_HIDE_FROM_RECENTS, enabled).apply()
    }

    fun getPredictiveBack(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PREDICTIVE_BACK, false)

    fun setPredictiveBack(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "predictiveBack -> $enabled" }
        prefs(context).edit().putBoolean(KEY_PREDICTIVE_BACK, enabled).apply()
    }

    fun setCustomColor(context: Context, color: Int) {
        NeoLog.d(NeoLog.THEME) { "setCustomColor -> #${Integer.toHexString(color)}" }
        prefs(context).edit().putInt(KEY_CUSTOM_COLOR, color).apply()
    }

    fun setBackgroundImageSet(context: Context, exists: Boolean) {
        NeoLog.d(NeoLog.THEME) { "backgroundImageSet -> $exists" }
        prefs(context).edit().putBoolean(KEY_BACKGROUND_IMAGE_SET, exists).apply()
    }

    fun setBackgroundBlur(context: Context, radius: Float) {
        val value = radius.coerceIn(0f, MAX_BACKGROUND_BLUR)
        prefs(context).edit().putFloat(KEY_BACKGROUND_BLUR, value).apply()
    }

    fun setBackgroundDim(context: Context, amount: Float) {
        val value = amount.coerceIn(0f, 1f)
        prefs(context).edit().putFloat(KEY_BACKGROUND_DIM, value).apply()
    }

    fun setCardBlur(context: Context, radius: Float) {
        val value = radius.coerceIn(0f, MAX_CARD_BLUR)
        prefs(context).edit().putFloat(KEY_CARD_BLUR, value).apply()
    }

    fun setGaussianBlur(context: Context, enabled: Boolean) {
        NeoLog.d(NeoLog.THEME) { "gaussianBlur -> $enabled" }
        prefs(context).edit().putBoolean(KEY_GAUSSIAN_BLUR, enabled).apply()
    }

    fun getBackgroundScale(context: Context): Float =
        prefs(context).getFloat(KEY_BACKGROUND_SCALE, DEFAULT_BACKGROUND_SCALE)

    fun getBackgroundOffsetX(context: Context): Float =
        prefs(context).getFloat(KEY_BACKGROUND_OFFSET_X, 0f)

    fun getBackgroundOffsetY(context: Context): Float =
        prefs(context).getFloat(KEY_BACKGROUND_OFFSET_Y, 0f)

    fun setBackgroundTransform(
        context: Context,
        scale: Float,
        offsetX: Float,
        offsetY: Float
    ) {
        prefs(context).edit()
            .putFloat(KEY_BACKGROUND_SCALE, scale.coerceIn(MIN_BACKGROUND_SCALE, MAX_BACKGROUND_SCALE))
            .putFloat(KEY_BACKGROUND_OFFSET_X, offsetX.coerceIn(-1f, 1f))
            .putFloat(KEY_BACKGROUND_OFFSET_Y, offsetY.coerceIn(-1f, 1f))
            .apply()
    }

    fun getThemeFlow(context: Context): Flow<ThemeSettings> {
        val p = prefs(context)
        val modeFlow = p.asFlow(KEY_THEME_MODE, ThemeMode.SYSTEM.value)
        val monetFlow = p.asFlow(KEY_USE_MONET, true)
        val glassFlow = p.asFlow(KEY_USE_LIQUID_GLASS, true)
        val colorFlow = p.asFlow(KEY_CUSTOM_COLOR, DEFAULT_CUSTOM_COLOR)
        val base = combine(modeFlow, monetFlow, glassFlow, colorFlow) { modeValue, monet, glass, color ->
            ThemeSettings(
                themeMode = ThemeMode.fromValue(modeValue),
                useMonet = monet,
                useLiquidGlass = glass,
                customColor = color
            )
        }

        val bgSetFlow = p.asFlow(KEY_BACKGROUND_IMAGE_SET, false)
        val blurFlow = p.asFlow(KEY_BACKGROUND_BLUR, DEFAULT_BACKGROUND_BLUR)
        val dimFlow = p.asFlow(KEY_BACKGROUND_DIM, DEFAULT_BACKGROUND_DIM)
        val hideFlow = p.asFlow(KEY_HIDE_FROM_RECENTS, false)
        val predictiveFlow = p.asFlow(KEY_PREDICTIVE_BACK, false)
        val tvAssistFlow = p.asFlow(KEY_TV_ASSIST, false)
        val extrasFlow = combine(hideFlow, predictiveFlow, tvAssistFlow) { hide, predictive, tv ->
            Triple(hide, predictive, tv)
        }

        val cardFlow = p.asFlow(KEY_CARD_BLUR, DEFAULT_CARD_BLUR)
        val gaussianFlow = p.asFlow(KEY_GAUSSIAN_BLUR, DEFAULT_GAUSSIAN_BLUR)
        val cardAndGaussianFlow = combine(cardFlow, gaussianFlow) { card, gaussian ->
            card to gaussian
        }
        val pillFlow = p.asFlow(KEY_TABLET_SHOW_PILL, false)
        val floatingFlow = p.asFlow(KEY_FLOATING_NAV_BAR, true)
        val keepBorderFlow = p.asFlow(KEY_BUTTON_KEEP_BORDER, false)
        val followThemeFlow = p.asFlow(KEY_BUTTON_FOLLOW_THEME_COLOR, false)
        val buttonFlow = combine(
            combine(keepBorderFlow, followThemeFlow) { a, b -> a to b },
            floatingFlow
        ) { pair, floating -> Triple(pair.first, pair.second, floating) }
        val scaleFlow = p.asFlow(KEY_BACKGROUND_SCALE, DEFAULT_BACKGROUND_SCALE)
        val offsetXFlow = p.asFlow(KEY_BACKGROUND_OFFSET_X, 0f)
        val offsetYFlow = p.asFlow(KEY_BACKGROUND_OFFSET_Y, 0f)
        val transformFlow = combine(scaleFlow, offsetXFlow, offsetYFlow) { sc, x, y ->
            Triple(sc, x, y)
        }
        return combine(
            combine(base, bgSetFlow, blurFlow, dimFlow, extrasFlow) { s, imageSet, blur, dim, extras ->
                s.copy(
                    backgroundImageSet = imageSet,
                    backgroundBlur = blur,
                    backgroundDim = dim,
                    hideFromRecents = extras.first,
                    predictiveBack = extras.second,
                    tvAssist = extras.third
                )
            },
            cardAndGaussianFlow,
            pillFlow,
            transformFlow,
            buttonFlow
        ) { settings, cardAndGaussian, tabletShowPill, transform, button ->
            val final = settings.copy(
                cardBlur = cardAndGaussian.first,
                tabletShowPill = tabletShowPill,
                gaussianBlur = cardAndGaussian.second,
                backgroundScale = transform.first,
                backgroundOffsetX = transform.second,
                backgroundOffsetY = transform.third,
                floatingNavBar = button.third,
                buttonKeepBorder = button.first,
                buttonFollowThemeColor = button.second
            )
            NeoLog.v(NeoLog.THEME) { "themeFlow emit -> $final" }
            final
        }
    }
}

@Composable
fun shouldUseDarkTheme(settings: ThemeSettings, systemDark: Boolean = isSystemInDarkTheme()): Boolean =
    when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        else -> settings.themeMode.isDark
    }
