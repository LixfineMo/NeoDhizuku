package com.neodhizuku.more.ui.component

import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import com.neodhizuku.more.ui.widget.tvFocusBorder
import com.neodhizuku.more.ui.theme.LocalUiEngine
import com.neodhizuku.more.ui.theme.UiEngine
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardDefaults as MiuixCardDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PressFeedbackType

/**
 * 卡片玻璃效果的背景采样源。
 * 只挂到 AppBackground 上，不包含任何页面内容；卡片从这里取像素后做局部模糊，
 * 因此不会把卡片自己的文字也一起糊掉。
 */
val LocalCardGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** 卡片背后的模糊半径（dp）。0 表示关闭局部模糊。 */
val LocalCardBlurDp = staticCompositionLocalOf { 0f }

val LocalCardSolidFallback = staticCompositionLocalOf { false }

/** 模糊算法：true 用 RenderEffect 真高斯，false 用组件库的常规模糊。 */
val LocalGaussianBlur = staticCompositionLocalOf { false }

@Composable
fun MiuixGlassLayer(
    backdrop: Backdrop,
    shape: Shape,
    radiusPx: Float,
    tint: Color = Color.Transparent,
    modifier: Modifier = Modifier
) {
    val gaussian = LocalGaussianBlur.current
    val gaussianEffect = remember(radiusPx, gaussian) {
        if (gaussian && radiusPx > 0f &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        ) {
            PlatformRenderEffect.createBlurEffect(
                radiusPx, radiusPx, Shader.TileMode.CLAMP
            ).asComposeRenderEffect()
        } else null
    }
    Box(
        modifier
            .then(
                if (gaussianEffect != null) Modifier.graphicsLayer {
                    renderEffect = gaussianEffect
                    clip = true
                } else Modifier
            )
            .drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                // 采样图经缩放/平移后，边缘 CLAMP 色带会被饱和度放大，故只用模糊。
                effects = {
                    if (gaussianEffect == null) blur(radiusPx, radiusPx)
                },
                onDrawSurface = {
                    drawRect(Color.Black.copy(alpha = 0.04f))
                    if (tint.alpha > 0f) drawRect(tint)
                }
            )
    )
}

@Composable
fun NeoCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    colors: CardColors = CardDefaults.elevatedCardColors(),
    onClick: (() -> Unit)? = null,
    enabled: Boolean = true,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val density = LocalDensity.current
    val backdrop = LocalCardGlassBackdrop.current
    val blurDp = LocalCardBlurDp.current
    val solidFallback = LocalCardSolidFallback.current
    val glassBackdrop = backdrop?.takeIf { blurDp > 0f && !solidFallback }
    val radiusPx = with(density) { blurDp.coerceAtLeast(0f).dp.toPx() }
    // 两套引擎共用同一份卡片采样层：miuix 引擎也要响应「卡片模糊」滑杆。
    val glassModifier = if (glassBackdrop != null) {
        Modifier.drawBackdrop(
            backdrop = glassBackdrop,
            shape = { shape },
            effects = {
                blur(radiusPx, radiusPx)
            },
            onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.04f)) }
        )
    } else {
        Modifier
    }

    // miuix 引擎用组件库自己的 Card：交互式卡片带按压下沉反馈，静态卡不加。
    if (LocalUiEngine.current == UiEngine.MIUIX) {
        // 卡片底色也交给组件库，危险色/自定义色才不会在 miuix 引擎下丢失。
        // 背景图模式下 MaterialTheme 的容器色是半透明的，这里补成不透明；
        // 玻璃层改画在内容最底层（见 MiuixGlassLayer），不受底色覆盖影响。
        val container = colors.containerColor
        val miuixColor = when {
            // 局部模糊生效时卡片本身必须透明，否则组件库底色会把模糊盖住。
            glassBackdrop != null -> Color.Transparent
            container == Color.Unspecified -> MiuixTheme.colorScheme.surface
            container.alpha < 1f -> container.copy(alpha = 1f)
            else -> container
        }
        val miuixColors = MiuixCardDefaults.defaultColors(color = miuixColor)
        // 避免「所有卡片换成 miuix」后首页那几张 20dp 圆角卡被压回 16dp。
        val cornerRadius = (shape as? RoundedCornerShape)?.let { s ->
            with(density) { s.topStart.toPx(Size.Zero, this).toDp() }
        } ?: 16.dp
        val cardPadding = PaddingValues(0.dp)
        val glassLayer = glassBackdrop
        val glassShape = shape
        val glassRadiusPx = radiusPx
        val wrapped: @Composable ColumnScope.() -> Unit = {
            CompositionLocalProvider(LocalContainedSurface provides true) {
                if (glassLayer != null) {
                    Box(Modifier.fillMaxWidth()) {
                        MiuixGlassLayer(
                            backdrop = glassLayer,
                            shape = glassShape,
                            radiusPx = glassRadiusPx,
                            modifier = Modifier.matchParentSize()
                        )
                        Column { content() }
                    }
                } else {
                    content()
                }
            }
        }
        if (onClick != null && enabled) {
            MiuixCard(
                modifier = modifier.tvFocusBorder(shape as? RoundedCornerShape ?: RoundedCornerShape(16.dp)),
                onClick = onClick,
                showIndication = true,
                pressFeedbackType = PressFeedbackType.Tilt,
                cornerRadius = cornerRadius,
                insideMargin = cardPadding,
                colors = miuixColors,
                content = wrapped
            )
        } else {
            MiuixCard(
                modifier = modifier.tvFocusBorder(shape as? RoundedCornerShape ?: RoundedCornerShape(16.dp)),
                cornerRadius = cornerRadius,
                insideMargin = cardPadding,
                colors = miuixColors,
                content = wrapped
            )
        }
        return
    }

    val glassActive = glassBackdrop != null

    val surface = MaterialTheme.colorScheme.surfaceContainer
    // 玻璃态下卡片自身必须完全透明：模糊结果由 drawBackdrop 绘制，
    // 再叠一层半透明 surface / elevation 会把中间盖白，只剩边缘看得出颜色。
    val cardElevation = CardDefaults.cardElevation(
        defaultElevation = if (glassActive) 0.dp else 1.dp
    )

    val cardColors = when {
        glassActive -> CardDefaults.elevatedCardColors(
            containerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent
        )
        solidFallback -> CardDefaults.elevatedCardColors(
            containerColor = solidTint(colors.containerColor, surface),
            disabledContainerColor = solidTint(colors.disabledContainerColor, surface)
        )
        else -> colors
    }

    // 与 miuix 分支同口径：卡片型入口在 M3 下也要有遥控器可见的焦点框。
    val cardModifier = modifier
        .then(glassModifier)
        .tvFocusBorder(shape as? RoundedCornerShape ?: RoundedCornerShape(16.dp))
    val wrapped: @Composable ColumnScope.() -> Unit = {
        CompositionLocalProvider(LocalContainedSurface provides true) {
            content()
        }
    }

    if (onClick == null) {
        ElevatedCard(
            modifier = cardModifier,
            shape = shape,
            colors = cardColors,
            elevation = cardElevation,
            content = wrapped
        )
    } else {
        ElevatedCard(
            onClick = onClick,
            modifier = cardModifier,
            enabled = enabled,
            shape = shape,
            colors = cardColors,
            elevation = cardElevation,
            interactionSource = interactionSource,
            content = wrapped
        )
    }
}

private fun solidTint(color: Color, fallback: Color): Color {
    val base = if (color == Color.Unspecified) fallback else color
    return base.copy(alpha = 0.92f)
}
