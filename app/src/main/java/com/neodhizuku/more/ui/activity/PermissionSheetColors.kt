package com.neodhizuku.more.ui.activity

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 授权类弹窗的配色；底色与按钮都由主题色派生。 */
data class PermissionSheetColors(
    val sheet: Color,
    val panel: Color,
    val muted: Color,
    val handle: Color,
    val lightButton: Color,
    val onLightButton: Color,
    val deepButton: Color,
    val onDeepButton: Color
)

@Composable
fun permissionSheetColors(transparent: Boolean): PermissionSheetColors {
    val scheme = MaterialTheme.colorScheme
    val base = mix(scheme.surfaceContainerHigh, scheme.primaryContainer, 0.45f)
    val brightFirst = brightness(scheme.primaryContainer) >= brightness(scheme.primary)
    val darkBase = brightness(base) < 0.5f
    return PermissionSheetColors(
        sheet = if (transparent) base.copy(alpha = 0.62f) else base,
        panel = scheme.surfaceVariant.copy(alpha = 0.45f),
        muted = if (darkBase) Color(0xFFB5B5B5) else Color(0xFF6E6E6E),
        handle = if (darkBase) Color(0xFF8A8A8A) else Color(0xFFBDBDBD),
        lightButton = if (brightFirst) scheme.primaryContainer else scheme.primary,
        onLightButton = if (brightFirst) scheme.onPrimaryContainer else scheme.onPrimary,
        deepButton = if (brightFirst) scheme.primary else scheme.primaryContainer,
        onDeepButton = if (brightFirst) scheme.onPrimary else scheme.onPrimaryContainer
    )
}

private fun brightness(color: Color): Float =
    color.red * 0.299f + color.green * 0.587f + color.blue * 0.114f

private fun mix(a: Color, b: Color, fraction: Float): Color = a.copy(
    red = a.red + (b.red - a.red) * fraction,
    green = a.green + (b.green - a.green) * fraction,
    blue = a.blue + (b.blue - a.blue) * fraction,
    alpha = a.alpha + (b.alpha - a.alpha) * fraction
)
