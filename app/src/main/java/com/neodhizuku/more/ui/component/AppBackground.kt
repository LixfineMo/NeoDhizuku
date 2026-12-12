package com.neodhizuku.more.ui.component

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RenderEffect as PlatformRenderEffect
import android.graphics.Shader
import android.os.Build

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

import com.neodhizuku.more.data.common.util.BackgroundImageStore
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AppBackground(
    blurRadiusDp: Float,
    dimAmount: Float,
    modifier: Modifier = Modifier,
    /** 背景图显示缩放（1~3）。 */
    imageScale: Float = 1f,
    /** 背景图水平偏移，归一化到 -1~1。 */
    imageOffsetX: Float = 0f,
    /** 背景图垂直偏移，归一化到 -1~1。 */
    imageOffsetY: Float = 0f,
    /** 由调用方把整屏图片层登记进卡片采样源（Modifier.layerBackdrop）；四周遮罩在其后绘制。 */
    imageLayer: Modifier = Modifier,
    /** 无自定义背景图时铺的不透明底色，兼作玻璃采样源。 */
    fallbackColor: Color = Color.Transparent,
    /** 无自定义背景图时叠加的柔和光斑颜色，让模糊有可辨的色彩层次。 */
    fallbackAccent: Color = Color.Transparent,
    /** 模糊算法：true 用 RenderEffect 真高斯，false 用组件库的常规模糊。 */
    gaussianBlur: Boolean = false
) {
    val context = LocalContext.current

    val bitmap by produceState<Bitmap?>(initialValue = null, context) {
        value = withContext(Dispatchers.IO) {
            if (!BackgroundImageStore.exists(context)) null
            else BitmapFactory.decodeFile(BackgroundImageStore.file(context).absolutePath)
        }
    }

    val source = bitmap

    val density = LocalDensity.current
    val radiusPx = remember(blurRadiusDp, density) {
        with(density) { blurRadiusDp.coerceAtLeast(0f).dp.toPx() }
    }
    // 算法由开关决定；常规模糊需要组件库的 RuntimeShader，仅 Android 13+ 可用。
    val normalBackdrop = rememberLayerBackdrop { drawContent() }
    val normalBlur = !gaussianBlur && radiusPx > 0f &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    // 显示变换与整体模糊放在同一层：先缩放/平移再模糊。
    // 变换层不挂 layerBackdrop：graphicsLayer 的 scale/translation
    // 会让采样层的坐标基准跟着漂，卡片按窗口坐标取样就会与四周错位。
    val imageModifier = Modifier
        .fillMaxSize()
        .graphicsLayer {
            scaleX = imageScale
            scaleY = imageScale
            translationX = imageOffsetX * size.width * 0.5f
            translationY = imageOffsetY * size.height * 0.5f
            clip = true
            if (gaussianBlur && radiusPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                renderEffect = PlatformRenderEffect.createBlurEffect(
                    radiusPx,
                    radiusPx,
                    Shader.TileMode.CLAMP
                ).asComposeRenderEffect()
            }
        }

    // 采样源里也压一层中性黑：卡片与四周都从同一张偏暗的图取样，
    // 只是深浅差一点，浅色主题下不会再透出一块白。四周补剩下的差值，
    // 总暗化量与之前一致。
    val cardScrimAlpha = (dimAmount * 0.30f).coerceIn(0f, 0.16f)
    val outerScrimAlpha = (dimAmount * 0.55f).coerceIn(0f, 0.32f)
    val sampledImageModifier = imageModifier
        .then(
            if (cardScrimAlpha > 0f) Modifier.drawWithContent {
                drawContent()
                drawRect(Color.Black.copy(alpha = cardScrimAlpha))
            } else Modifier
        )

    // 没有自定义背景图时铺一层主题底色 + 两处柔和光斑，作为卡片与侧栏的采样源。
    // 纯色模糊看不出变化，光斑让模糊有可辨的色彩层次；这层只在开关打开时由调用方渲染。
    val syntheticModifier = Modifier
        .fillMaxSize()
        .drawBehind {
            drawRect(fallbackColor)
            val radius = size.maxDimension * 0.85f
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(fallbackAccent.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width * 0.22f, size.height * 0.16f),
                    radius = radius
                )
            )
            drawRect(
                brush = Brush.radialGradient(
                    colors = listOf(fallbackAccent.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(size.width * 0.86f, size.height * 0.78f),
                    radius = radius * 0.8f
                )
            )
        }
        .graphicsLayer {
            clip = true
            if (gaussianBlur && radiusPx > 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                renderEffect = PlatformRenderEffect.createBlurEffect(
                    radiusPx,
                    radiusPx,
                    Shader.TileMode.CLAMP
                ).asComposeRenderEffect()
            }
        }

    Box(modifier = modifier.fillMaxSize()) {
        // 采样源挂在这层「恒为整屏、无自身变换」的 Box 上：缩放 / 平移 / 模糊
        // 全部发生在它的子内容里，layer 的布局坐标始终等于窗口坐标。
        // 卡片 drawBackdrop 按自己的窗口位置取样，必然与四周连续；调整显示
        // 后也只是子内容变了，采样基准不动，不会再出现错位与矩形色块。
        val image = source
        Box(modifier = Modifier.fillMaxSize().then(imageLayer)) {
            // 源层保持清晰：高斯模糊直接作用在这一层的 graphicsLayer 上，
            // 常规模糊则把它登记成 backdrop，由上面的显示层取样。
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .then(if (normalBlur) Modifier.layerBackdrop(normalBackdrop) else Modifier)
            ) {
                if (image != null) {
                    Image(
                        bitmap = remember(image) { image.asImageBitmap() },
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = sampledImageModifier
                    )
                } else {
                    Box(modifier = syntheticModifier)
                }
            }
            if (normalBlur) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .drawBackdrop(
                            backdrop = normalBackdrop,
                            shape = { RectangleShape },
                            effects = {
                                blur(radiusPx, radiusPx)
                            },
                            onDrawSurface = {
                                drawRect(Color.Transparent)
                            }
                        )
                )
            }
        }
        // 四周用中性黑压暗，而不是主题背景色：浅色主题下那层是白的，
        // 会把整片背景洗成纯白，只剩卡片里透得出颜色。
        // 四周遮罩是采样源的兄弟节点，不进卡片采样，卡片自然比四周亮一点。
        val scrimAlpha = if (source != null) {
            (outerScrimAlpha - cardScrimAlpha).coerceAtLeast(0f)
        } else {
            0f
        }
        if (scrimAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = scrimAlpha))
            )
        }
    }
}
