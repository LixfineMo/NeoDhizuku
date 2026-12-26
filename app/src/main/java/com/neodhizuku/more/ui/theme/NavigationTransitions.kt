package com.neodhizuku.more.ui.theme

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt

/**
 * 二级页面的进出场动画。
 *
 * Navigation Compose 会按预见式返回手势的进度逐帧定位 popEnter / popExit，
 * 因此这里只用可定位的 tween，不用 spring，也不加 delay。
 */
// 动画本身不依赖 AnimatedContentTransitionScope 的状态，存成无 receiver 的函数：
// 由 NavHost 的 transition lambda 提供作用域，避免绑定某个导航库版本的泛型签名。
data class NavMotion(
    val enter: () -> EnterTransition,
    val exit: () -> ExitTransition,
    val popEnter: () -> EnterTransition,
    val popExit: () -> ExitTransition,
)

fun navMotion(isLtr: Boolean): NavMotion {
    // 新页从右侧进入；RTL 下整条方向翻转
    val dir = if (isLtr) 1 else -1
    val fade = tween<Float>(durationMillis = 220, easing = FastOutSlowInEasing)
    val slide = tween<IntOffset>(durationMillis = 220, easing = FastOutSlowInEasing)
    return NavMotion(
        enter = {
            fadeIn(fade) + slideInHorizontally(slide) { (it / 6f * dir).roundToInt() }
        },
        exit = {
            fadeOut(fade) + slideOutHorizontally(slide) { (-it / 6f * dir).roundToInt() }
        },
        popEnter = {
            fadeIn(fade) + slideInHorizontally(slide) { (-it / 6f * dir).roundToInt() }
        },
        popExit = {
            fadeOut(fade) + slideOutHorizontally(slide) { (it / 6f * dir).roundToInt() }
        },
    )
}
