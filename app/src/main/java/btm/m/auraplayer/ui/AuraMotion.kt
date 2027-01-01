// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import top.yukonga.miuix.kmp.anim.folmeSpring

/**
 * 集中动效参数表（融合 MiuiX Folme 物理规范与 Material 3 Expressive 规范）。
 *
 * 使用物理弹簧驱动位移与缩放（带轻盈阻尼和速度承接），配合强调减速/加速曲线驱动透明度，
 * 避免固定时长 linear/tween 带来的机械感。
 */
internal object AuraMotion {
    /** 强调减速曲线：入场淡入与状态显现，初段利落、尾段丝滑收拢。 */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)

    /** 强调加速曲线：退场淡出，干脆不拖沓。 */
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    /** 面板 / 侧栏内容的进出手感：轻微回弹，适合容器尺寸与滑入动画。 */
    fun <T> standard(): SpringSpec<T> = spring(dampingRatio = StandardDamping, stiffness = StandardStiffness)

    /** 拖拽松手后的归位弹簧：比 standard 更硬一点，回中更快。 */
    fun <T> settle(): SpringSpec<T> = spring(dampingRatio = SettleDamping, stiffness = SettleStiffness)

    /** 拖拽跟手回弹：更弹、更快，用于跟手拖到一半松开的复位。 */
    fun <T> snappy(): SpringSpec<T> = spring(dampingRatio = SnappyDamping, stiffness = SnappyStiffness)

    /** 底部面板 / 弹出条的入场弹簧。 */
    fun <T> sheet(): SpringSpec<T> = spring(dampingRatio = SheetDamping, stiffness = SheetStiffness)

    /** 主标签切换弹簧：顺滑灵动、不过冲抖动。 */
    fun <T> tabSlideSpring(): SpringSpec<T> = spring(dampingRatio = TabSlideDamping, stiffness = TabSlideStiffness)

    /** 子页面压栈/返回弹簧：有轻柔缓冲与跟手弹性。 */
    fun <T> pageSlideSpring(): SpringSpec<T> = spring(dampingRatio = PageSlideDamping, stiffness = PageSlideStiffness)

    /** 微交互缩放/弹出弹簧。 */
    fun <T> scalePopSpring(): SpringSpec<T> = spring(dampingRatio = ScalePopDamping, stiffness = ScalePopStiffness)

    /** 按压回弹弹簧。 */
    fun <T> press(): SpringSpec<T> = spring(dampingRatio = PressDamping, stiffness = PressStiffness)

    /** 通用短补间淡入：默认 220ms，使用强调减速曲线。 */
    fun <T> quickFade(durationMs: Int = QuickFadeMs): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = EmphasizedDecelerate)

    /** 退场淡出补间：默认 150ms，使用强调加速曲线。 */
    fun <T> quickFadeOut(durationMs: Int = QuickFadeOutMs): TweenSpec<T> =
        tween(durationMillis = durationMs, easing = EmphasizedAccelerate)

    const val StandardDamping = 0.88f
    const val StandardStiffness = 300f
    const val SettleDamping = 0.90f
    const val SettleStiffness = 360f
    const val SnappyDamping = 0.88f
    const val SnappyStiffness = 400f
    const val SheetDamping = 0.90f
    const val SheetStiffness = 340f
    const val TabSlideDamping = 0.90f
    const val TabSlideStiffness = 360f
    const val PageSlideDamping = 0.92f
    const val PageSlideStiffness = 300f
    const val ScalePopDamping = 0.92f
    const val ScalePopStiffness = 290f
    const val PressDamping = 0.86f
    const val PressStiffness = 480f
    const val QuickFadeMs = 220
    const val QuickFadeOutMs = 150

    /** 一镜展开/收起/预测返回弹簧规格（柔和微阻尼，避免过冲猛弹）。 */
    const val SeamlessVisibilityThreshold = 0.0005f
    const val SeamlessCloseVisibilityThreshold = 0.012f
    const val SeamlessRecoverVisibilityThreshold = .0005f
    const val SeamlessOpenDamping = 0.92f
    const val SeamlessOpenStiffness = 280f
    const val SeamlessCloseDamping = 0.94f
    const val SeamlessCloseStiffness = 380f
    const val SeamlessRecoverDamping = 0.92f
    const val SeamlessRecoverStiffness = 300f

    fun seamlessOpen(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessOpenDamping,
        stiffness = (SeamlessOpenStiffness * speed * speed).coerceIn(90f, 1600f),
        visibilityThreshold = SeamlessVisibilityThreshold,
    )

    fun seamlessClose(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessCloseDamping,
        stiffness = (SeamlessCloseStiffness * speed * speed).coerceIn(100f, 1800f),
        visibilityThreshold = SeamlessCloseVisibilityThreshold,
    )

    fun seamlessRecover(speed: Float): SpringSpec<Float> = spring(
        dampingRatio = SeamlessRecoverDamping,
        stiffness = (SeamlessRecoverStiffness * speed * speed).coerceIn(100f, 1800f),
        visibilityThreshold = SeamlessRecoverVisibilityThreshold,
    )

    /** 双栏协同入场弹簧：HyperOS 走 MiuiX Folme，Material 走 M3 Expressive 空间弹簧。 */
    fun <T> splitEnterSpring(material: Boolean): SpringSpec<T> =
        if (material) m3ExpressiveSpatialSpring() else folmeSpring(damping = 0.90f, response = 0.36f)

    /** 双栏右栏同级切换弹簧。 */
    fun <T> splitSwapSpring(material: Boolean): SpringSpec<T> =
        if (material) m3ExpressiveSpatialSpring() else folmeSpring(damping = 0.92f, response = 0.32f)

    /** 双栏左栏选中指示器/底色过渡弹簧。 */
    fun <T> splitSelectSpring(material: Boolean): SpringSpec<T> =
        if (material) m3ExpressiveEffectsSpring() else folmeSpring(damping = 0.92f, response = 0.28f)

    /** 双栏右栏内部子页压栈/出栈弹簧。 */
    fun <T> splitPushSpring(material: Boolean): SpringSpec<T> =
        if (material) m3ExpressiveSpatialSpring() else folmeSpring(damping = 0.92f, response = 0.34f)
}