// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset
import btm.m.auraplayer.ui.navigation.NavigationMaterial

/**
 * 材质光学层：贴着完整组件外轮廓的白色内晕光，以及按住时跟随手指的白光。
 * 它画在组件内容之上，但强度很低，只负责把材质边缘和触摸位置点亮。
 */
@Composable
internal fun Modifier.materialOptics(
    shape: Shape,
    material: NavigationMaterial,
    dark: Boolean,
    innerGlow: Boolean = true,
    followLight: Boolean = true,
): Modifier {
    if ((!innerGlow || material.innerGlow <= 0) && (!followLight || material.followLight <= 0)) return this
    val touching = remember { mutableStateOf(false) }
    val touchPosition = remember { mutableStateOf(Offset.Zero) }
    val pointer = if (followLight && material.followLight > 0) {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                touching.value = true
                touchPosition.value = down.position
                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        touchPosition.value = change.position
                        if (!change.pressed) break
                    }
                } finally {
                    touching.value = false
                }
            }
        }
    } else {
        Modifier
    }
    val preset = LocalHyperOsMaterialPreset.current
    val glowProgress by animateFloatAsState(
        targetValue = if (touching.value) 1f else 0f,
        animationSpec = tween(durationMillis = if (touching.value) 90 else 200),
        label = "materialFollowLight",
    )
    val cachedPath = remember { Path() }
    return this.then(pointer).drawWithContent {
        drawContent()
        fillOutlinePath(shape, cachedPath)
        if (innerGlow) {
            drawMaterialInnerGlow(cachedPath, material.innerGlowScale(), dark, material.innerGlowRangeScale())
            if (preset == HyperOsMaterialPreset.HARMONY_OS) {
                drawHarmonyBevelSpecular(cachedPath, dark, material.highlight / 100f)
            }
        }
        if (followLight && glowProgress > 0.01f) {
            drawMaterialFollowLight(
                cachedPath,
                touchPosition.value,
                (material.followLight / 100f) * glowProgress,
                dark,
                harmonyPointLight = preset == HyperOsMaterialPreset.HARMONY_OS,
            )
        }
    }
}

/** Press feedback for the round material buttons: 1.1x scale with a soft spring. */
@Composable
internal fun Modifier.pressScale(
    pressedScale: Float = 1.1f,
    shadowElevation: Dp = 0.dp,
    shape: Shape = CircleShape,
): Modifier {
    val pressed = remember { mutableStateOf(false) }
    val progress by animateFloatAsState(
        targetValue = if (pressed.value) 1f else 0f,
        animationSpec = spring(stiffness = 700f, dampingRatio = .72f),
        label = "materialPressScale",
    )
    return this
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                pressed.value = true
                try {
                    waitForUpOrCancellation(PointerEventPass.Initial)
                } finally {
                    pressed.value = false
                }
            }
        }
        .graphicsLayer {
            val scale = 1f + (pressedScale - 1f) * progress
            scaleX = scale
            scaleY = scale
            if (shadowElevation > 0.dp) {
                this.shape = shape
                clip = false
                this.shadowElevation = shadowElevation.toPx() * progress
                ambientShadowColor = Color.Black
                spotShadowColor = Color.Black
            }
        }
}

internal fun DrawScope.fillOutlinePath(shape: Shape, out: Path): Path {
    val outline = shape.createOutline(size, layoutDirection, this)
    out.rewind()
    when (outline) {
        is Outline.Rectangle -> out.addRect(outline.rect)
        is Outline.Rounded -> out.addRoundRect(outline.roundRect)
        is Outline.Generic -> out.addPath(outline.path)
    }
    return out
}

internal fun DrawScope.outlinePath(shape: Shape): Path = fillOutlinePath(shape, Path())

/**
 * 白色内晕光：用多层由宽到窄的半透明描边叠出柔和渐变，只保留形状内侧。
 * 不依赖 BlurMaskFilter（硬件画布上可能被忽略而变成一圈硬白边）。
 */
internal fun DrawScope.drawMaterialInnerGlow(
    path: Path,
    scale: Float,
    dark: Boolean,
    rangeScale: Float = 1f,
) {
    if (scale <= 0f || rangeScale <= 0f) return
    // 1.0.50 recipe restored: soft stacked strokes plus a white rim that only
    // appears at the top of the range.
    val peak = ((if (dark) .22f else .24f) * scale * (1f + .55f * (scale - 1f) / 2f))
        .coerceIn(0f, 1f)
    if (peak <= .003f) return
    val baseDepth = (minOf(size.width, size.height) * .17f)
        .coerceIn(5.dp.toPx(), 11.dp.toPx())
    val maxDepth = minOf(size.width, size.height) * .45f
    val depth = (baseDepth * rangeScale).coerceIn(0f, maxDepth)
    if (depth <= .1f) return
    val steps = 24
    val weightSum = (steps * (steps + 1) / 2f)
    clipPath(path) {
        for (i in steps downTo 1) {
            val inner = depth * i / steps
            val alpha = peak * (steps - i + 1) / weightSum
            drawPath(
                path = path,
                color = Color.White.copy(alpha = alpha),
                style = Stroke(width = inner * 2f),
            )
        }
        val rim = (scale - 2f).coerceIn(0f, 1f)
        if (rim > 0f && depth > 0f) {
            drawPath(
                path = path,
                color = Color.White.copy(alpha = rim),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        }
    }
}

/**
 * HarmonyOS HDS 沉浸光感 2.5D 定向边缘高光：
 * - 顶部 22% 柔和漫射高光带，模拟物理斜角玻璃的顶光透入
 * - 四段垂直渐变细高光描边，突出上亮下收的 2.5D 厚度感，避免深色模式过曝白框
 */
internal fun DrawScope.drawHarmonyBevelSpecular(
    path: Path,
    dark: Boolean,
    highlightScale: Float,
) {
    if (highlightScale <= 0.01f || size.minDimension <= 1f) return
    val s = highlightScale.coerceIn(0f, 1.5f)
    val rimScale = s.coerceAtMost(1.2f)
    val strokeWidth = 1.dp.toPx()
    val washEndY = minOf(size.height * 0.22f, 12.dp.toPx())
    val topWash = Brush.verticalGradient(
        0f to Color.White.copy(alpha = ((if (dark) 0.06f else 0.18f) * s).coerceIn(0f, 1f)),
        1f to Color.Transparent,
        startY = 0f,
        endY = washEndY.coerceAtLeast(1f),
    )
    val rimBrush = Brush.verticalGradient(
        0.00f to Color.White.copy(alpha = ((if (dark) 0.28f else 0.62f) * rimScale).coerceIn(0f, 0.72f)),
        0.28f to Color.White.copy(alpha = ((if (dark) 0.10f else 0.28f) * rimScale).coerceIn(0f, 1f)),
        0.76f to Color.White.copy(alpha = ((if (dark) 0.04f else 0.14f) * rimScale).coerceIn(0f, 1f)),
        1.00f to Color.White.copy(alpha = ((if (dark) 0.12f else 0.34f) * rimScale).coerceIn(0f, 1f)),
        startY = 0f,
        endY = size.height,
    )
    clipPath(path) {
        drawRect(brush = topWash)
        drawPath(path = path, brush = rimBrush, style = Stroke(width = strokeWidth))
    }
}

/** 跟手光：手指附近的一团白光，裁在形状内。 */
internal fun DrawScope.drawMaterialFollowLight(
    path: Path,
    center: Offset,
    scale: Float,
    dark: Boolean,
    harmonyPointLight: Boolean = false,
) {
    if (scale <= 0f) return
    val peak = ((if (dark) .13f else .17f) * scale).coerceIn(0f, .34f)
    if (peak <= .003f) return
    val baseRadius = (minOf(size.width, size.height) * .7f)
        .coerceIn(28.dp.toPx(), 84.dp.toPx())
    val radius = if (harmonyPointLight) {
        (baseRadius * 1.35f).coerceAtMost(112.dp.toPx())
    } else {
        baseRadius
    }
    val brush = if (harmonyPointLight) {
        Brush.radialGradient(
            0f to Color.White.copy(alpha = peak),
            0.35f to Color.White.copy(alpha = peak * .48f),
            0.70f to Color.White.copy(alpha = peak * .14f),
            1f to Color.Transparent,
            center = center,
            radius = radius,
        )
    } else {
        Brush.radialGradient(
            colors = listOf(
                Color.White.copy(alpha = peak),
                Color.White.copy(alpha = peak * .32f),
                Color.Transparent,
            ),
            center = center,
            radius = radius,
        )
    }
    clipPath(path) {
        drawCircle(
            brush = brush,
            radius = radius,
            center = center,
        )
    }
}
