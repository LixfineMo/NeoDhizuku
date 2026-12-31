package com.neodhizuku.more.ui.widget

import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine

/**
 * 遥控器 / 键盘的焦点框、鼠标的悬停反馈共用一个交互源。
 * 必须放在 clickable / selectable / combinedClickable 之前，才能成为同一个目标。
 * 静态外观仍是完全透明：只有获得焦点或鼠标悬停时才画主色描边 / 淡底。
 */
@Composable
fun Modifier.tvFocusBorder(
    shape: RoundedCornerShape = RoundedCornerShape(16.dp),
    interactionSource: MutableInteractionSource? = null
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val source = interactionSource ?: remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val color = if (LocalUiEngine.current == UiEngine.MIUIX) {
        MiuixTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.primary
    }
    return this
        .onFocusChanged { focused = it.hasFocus }
        .hoverable(source)
        .drawBehind {
            if (hovered && !focused) {
                val r = shape.topStart.toPx(size, this)
                drawRoundRect(
                    color = color.copy(alpha = 0.09f),
                    cornerRadius = CornerRadius(r)
                )
            }
        }
        .then(if (focused) Modifier.border(2.5.dp, color, shape) else Modifier)
}

/**
 * 输入框会吃掉遥控器的方向键：光标在里面时上下键无法把焦点移出去。
 * 这里让上下键交给焦点管理器，左右键仍留给光标，返回键仍收键盘。
 */
@Composable
fun Modifier.tvTextFieldNavigation(): Modifier {
    val focusManager = LocalFocusManager.current
    return this.onPreviewKeyEvent { event ->
        if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
        when (event.key) {
            Key.DirectionDown -> focusManager.moveFocus(FocusDirection.Down)
            Key.DirectionUp -> focusManager.moveFocus(FocusDirection.Up)
            else -> false
        }
    }
}

/** 无触摸屏或 Leanback 设备：用遥控器操作，焦点框必须可见。 */
@Composable
fun rememberIsTv(): Boolean {
    val pm = LocalContext.current.packageManager
    return remember {
        pm.hasSystemFeature("android.software.leanback") ||
            !pm.hasSystemFeature("android.hardware.touchscreen")
    }
}
