package com.neodhizuku.more.ui.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine
import com.neodhizuku.more.ui.widget.tvFocusBorder
import top.yukonga.miuix.kmp.basic.Button as MiuixButton
import top.yukonga.miuix.kmp.basic.ButtonDefaults as MiuixButtonDefaults
import top.yukonga.miuix.kmp.basic.IconButton as MiuixIconButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 卡片 / 弹窗内容作用域。其中的按钮一律不做底色填充，
 * 两种引擎都用透明形态，避免按钮和窗体色糊在一起或冒出一块亮色。
 */
val LocalContainedSurface = compositionLocalOf { false }

/**
 * 主题页里的按钮外观（仅 miuix 引擎下有意义）：
 * 默认 [keepBorder] / [followThemeColor] 都为 false，背景与边框全部透明，只剩文字。
 * [keepBorder] 只作用于卡片/弹窗内按钮；[followThemeColor] 开启后所有按钮都用主题色底。
 */
data class ButtonStyle(
    val keepBorder: Boolean = false,
    val followThemeColor: Boolean = false
)

val LocalButtonStyle = compositionLocalOf { ButtonStyle() }

/** 当前按钮的背景：跟随主题色时为引擎主色，否则完全透明。 */
@Composable
private fun buttonBackground(): Color =
    if (!LocalButtonStyle.current.followThemeColor) Color.Transparent
    else if (LocalUiEngine.current == UiEngine.MIUIX) MiuixTheme.colorScheme.primary
    else MaterialTheme.colorScheme.primary

/** 当前按钮的前景：填充主题色时用 onPrimary，其余用引擎 primary。 */
@Composable
private fun buttonContentColor(): Color {
    val style = LocalButtonStyle.current
    val miuix = LocalUiEngine.current == UiEngine.MIUIX
    return if (style.followThemeColor) {
        if (miuix) MiuixTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onPrimary
    } else if (miuix) MiuixTheme.colorScheme.primary else MaterialTheme.colorScheme.primary
}

/** 是否画描边：只在「保留边框」开启、且作用于卡片/弹窗内按钮时。 */
@Composable
private fun buttonOutlined(contained: Boolean): Boolean =
    contained && LocalButtonStyle.current.keepBorder && !LocalButtonStyle.current.followThemeColor

@Composable
private fun containedSurface(): Boolean =
    LocalContainedSurface.current || LocalDialogContainerColor.current != null

/**
 * 不依赖组件库的透明按钮。
 * 组件库的 Button 即便传入透明 colors，内部仍会绘制容器色，
 * 所以卡片 / 弹窗内的非填充按钮一律自己排版，只保留点击反馈与可选描边。
 */
@Composable
private fun FlatButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    outlined: Boolean = false,
    backgroundColor: Color = Color.Transparent,
    cornerRadius: Dp = 16.dp,
    contentColor: Color,
    content: @Composable RowScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    val borderColor = if (outlined) {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    } else {
        Color.Transparent
    }
    val interactionSource = remember { MutableInteractionSource() }
    val resolvedContentColor = if (enabled) contentColor else contentColor.copy(alpha = 0.38f)
    CompositionLocalProvider(LocalContentColor provides resolvedContentColor) {
        Row(
            modifier = modifier
                .tvFocusBorder()
                .clip(shape)
                .background(backgroundColor, shape)
                .then(
                    if (outlined) Modifier.border(1.dp, borderColor, shape)
                    else Modifier
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    enabled = enabled,
                    onClick = onClick
                )
                .padding(PaddingValues(horizontal = 16.dp, vertical = 12.dp)),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/** 主要操作按钮：ORIGINAL 用 Material3 Button，MIUIX 用 miuix Button。 */
@Composable
fun NeoButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color? = null,
    contentColor: Color? = null,
    cornerRadius: Dp? = null,
    content: @Composable RowScope.() -> Unit
) {
    val contained = containedSurface()
    val miuix = LocalUiEngine.current == UiEngine.MIUIX
    if (contained || LocalButtonStyle.current.followThemeColor) {
        FlatButton(
            onClick = onClick,
            modifier = modifier.tvFocusBorder(),
            enabled = enabled,
            outlined = buttonOutlined(contained),
            backgroundColor = buttonBackground(),
            cornerRadius = cornerRadius ?: 16.dp,
            contentColor = contentColor ?: buttonContentColor(),
            content = content
        )
        return
    }
    if (!miuix) {
        val colors = if (containerColor != null) {
            ButtonDefaults.buttonColors(
                containerColor = containerColor,
                contentColor = contentColor ?: MaterialTheme.colorScheme.onPrimary
            )
        } else {
            ButtonDefaults.buttonColors()
        }
        if (cornerRadius != null) {
            Button(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                colors = colors,
                shape = RoundedCornerShape(cornerRadius)
            ) {
                content()
            }
        } else {
            Button(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                colors = colors
            ) {
                content()
            }
        }
        return
    }

    val colors = if (containerColor != null) {
        MiuixButtonDefaults.buttonColors(color = containerColor)
    } else {
        MiuixButtonDefaults.buttonColorsPrimary()
    }
    CompositionLocalProvider(
        LocalContentColor provides (contentColor ?: MiuixTheme.colorScheme.onPrimary)
    ) {
        if (cornerRadius != null) {
            MiuixButton(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                cornerRadius = cornerRadius,
                colors = colors
            ) {
                content()
            }
        } else {
            MiuixButton(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                colors = colors
            ) {
                content()
            }
        }
    }
}

/** 次要操作按钮：两种引擎都不填充，靠淡描边标出可点区域。 */
@Composable
fun NeoOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    cornerRadius: Dp? = null,
    content: @Composable RowScope.() -> Unit
) {
    FlatButton(
        onClick = onClick,
        modifier = modifier.tvFocusBorder(),
        enabled = enabled,
        outlined = buttonOutlined(containedSurface()),
        backgroundColor = buttonBackground(),
        cornerRadius = cornerRadius ?: 16.dp,
        contentColor = buttonContentColor(),
        content = content
    )
}

/**
 * 文本按钮。纯文本用法传 [text]，MIUIX 走 miuix TextButton；
 * 带图标或自定义样式的内容走透明自绘按钮，两种引擎都不填充。
 */
@Composable
fun NeoTextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentColor: Color? = null,
    text: String? = null,
    content: @Composable RowScope.() -> Unit = {}
) {
    val style = LocalButtonStyle.current
    val body: @Composable RowScope.() -> Unit =
        if (text != null) { { Text(text) } } else content
    if (LocalUiEngine.current != UiEngine.MIUIX) {
        if (style.followThemeColor) {
            FlatButton(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                backgroundColor = buttonBackground(),
                contentColor = contentColor ?: buttonContentColor(),
                content = body
            )
        } else {
            TextButton(
                onClick = onClick,
                modifier = modifier.tvFocusBorder(),
                enabled = enabled,
                colors = if (contentColor != null) {
                    ButtonDefaults.textButtonColors(contentColor = contentColor)
                } else {
                    ButtonDefaults.textButtonColors()
                }
            ) {
                if (text != null) Text(text) else content()
            }
        }
        return
    }

    FlatButton(
        onClick = onClick,
        modifier = modifier.tvFocusBorder(),
        enabled = enabled,
        outlined = buttonOutlined(containedSurface()),
        backgroundColor = buttonBackground(),
        contentColor = contentColor ?: buttonContentColor(),
        content = body
    )
}

/** 图标按钮：ORIGINAL 用 Material3 IconButton，MIUIX 用 miuix IconButton。 */
@Composable
fun NeoIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    if (LocalUiEngine.current != UiEngine.MIUIX) {
        IconButton(
            onClick = onClick,
            modifier = modifier.tvFocusBorder(),
            enabled = enabled,
            content = content
        )
        return
    }
    MiuixIconButton(
        onClick = onClick,
        modifier = modifier.tvFocusBorder(),
        enabled = enabled,
        content = content
    )
}
