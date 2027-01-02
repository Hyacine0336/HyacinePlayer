// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.VerticalDivider
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * HyacinePlayer 统一双主题平板双栏底座（HyperOS MiuiX 平行视窗 × Material 3 Adaptive）。
 *
 * - HyperOS 模式：遵循 MiuiX 无硬边框色阶 + VerticalDivider + Folme 物理弹簧。
 * - Material 3 模式：遵循 M3 surfaceContainer 层级 + 柔和圆角面板 + M3 Expressive 空间弹簧。
 */
@Composable
internal fun HyacineSplitScaffold(
    masterWidth: Dp = 336.dp,
    topPadding: Dp = 0.dp,
    bottomPadding: Dp = 0.dp,
    startMargin: Dp = if (LocalRailContentInset.current > 0.dp) 16.dp else LocalAuraLayout.current.pageMargin,
    endMargin: Dp = LocalAuraLayout.current.pageMargin,
    canvasColor: Color? = null,
    detailTitle: String? = null,
    canNavigateBack: Boolean = false,
    onNavigateBack: () -> Unit = {},
    detailHeaderExtra: (@Composable () -> Unit)? = null,
    detailSurfaceOverride: Color? = null,
    modifier: Modifier = Modifier,
    masterPane: @Composable () -> Unit,
    detailPane: @Composable () -> Unit,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val expressive = if (isMaterial) rememberActiveExpressiveScheme() else null
    val dark = if (expressive != null) expressive.dark else MiuixTheme.colorScheme.surface.luminance() < 0.5f

    val resolvedCanvas = canvasColor ?: when {
        expressive != null -> expressive.surfaceContainer
        dark -> Color.Black
        else -> Color(0xFFF2F2F7)
    }
    val resolvedDetailSurface = detailSurfaceOverride ?: when {
        expressive != null -> if (dark) expressive.surfaceContainerLow else expressive.surfaceContainerLowest
        dark -> Color(0xFF1C1C1E)
        else -> Color.White
    }
    val dividerColor = if (expressive != null) {
        expressive.outlineVariant.copy(alpha = 0.25f)
    } else {
        MiuixTheme.colorScheme.dividerLine
    }
    val headerInk = if (expressive != null) expressive.onSurface else MiuixTheme.colorScheme.onSurface
    val detailCorner = if (isMaterial) 24.dp else 26.dp
    val detailShape = RoundedCornerShape(detailCorner)

    // 双栏协同错峰入场动画
    val masterProgress = remember { Animatable(0f) }
    val detailProgress = remember { Animatable(0f) }
    LaunchedEffect(isMaterial) {
        val spec = AuraMotion.splitEnterSpring<Float>(isMaterial)
        launch { masterProgress.animateTo(1f, spec) }
        launch {
            delay(35L)
            detailProgress.animateTo(1f, spec)
        }
    }

    Row(
        modifier = modifier
            .fillMaxSize()
            .background(resolvedCanvas)
            .padding(
                start = startMargin,
                end = endMargin,
                top = topPadding,
                bottom = bottomPadding,
            ),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .width(masterWidth)
                .fillMaxHeight()
                .graphicsLayer {
                    val p = masterProgress.value
                    alpha = p.coerceIn(0f, 1f)
                    translationX = -12.dp.toPx() * (1f - p)
                },
        ) {
            masterPane()
        }

        // MiuiX 柔和中缝：留白呼吸 + 极淡竖分割线（无硬边框）
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight(),
            contentAlignment = Alignment.Center,
        ) {
            if (!isMaterial) {
                VerticalDivider(
                    modifier = Modifier
                        .fillMaxHeight()
                        .padding(vertical = 24.dp),
                    color = dividerColor.copy(alpha = 0.45f),
                )
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .graphicsLayer {
                    val p = detailProgress.value
                    alpha = p.coerceIn(0f, 1f)
                    translationX = 20.dp.toPx() * (1f - p)
                }
                .clip(detailShape)
                .background(resolvedDetailSurface, detailShape),
        ) {
            if (detailTitle != null || canNavigateBack || detailHeaderExtra != null) {
                Column(Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = if (canNavigateBack) 10.dp else 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (canNavigateBack) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .clickable(onClick = onNavigateBack),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                                    contentDescription = tr("back", "返回"),
                                    modifier = Modifier.size(20.dp),
                                    colorFilter = ColorFilter.tint(headerInk),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                        }
                        if (detailTitle != null) {
                            AnimatedContent(
                                targetState = detailTitle,
                                transitionSpec = {
                                    fadeIn(AuraMotion.quickFade(180)) togetherWith fadeOut(AuraMotion.quickFadeOut(120))
                                },
                                modifier = Modifier.weight(1f),
                                label = "hyacineSplitHeaderTitle",
                            ) { title ->
                                Text(
                                    text = title,
                                    color = headerInk,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Spacer(Modifier.weight(1f))
                        }
                        detailHeaderExtra?.invoke()
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(0.5.dp)
                            .background(dividerColor),
                    )
                }
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                detailPane()
            }
        }
    }
}

/**
 * 双栏左主栏条目选中态包装器（双主题自适应 + 物理按压缩放 + 柔和胶囊底色过渡）。
 */
@Composable
internal fun HyacineSplitSelectItem(
    selected: Boolean,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val expressive = if (isMaterial) rememberActiveExpressiveScheme() else null
    val dark = if (expressive != null) expressive.dark else MiuixTheme.colorScheme.surface.luminance() < 0.5f

    val targetBg = when {
        !selected || !enabled -> Color.Transparent
        expressive != null -> expressive.secondaryContainer.copy(alpha = if (dark) 0.72f else 0.85f)
        else -> MiuixTheme.colorScheme.primary.copy(alpha = if (dark) 0.18f else 0.12f)
    }
    val bgColor by animateColorAsState(
        targetValue = targetBg,
        animationSpec = AuraMotion.splitSelectSpring(isMaterial),
        label = "hyacineSplitSelectBg",
    )
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = AuraMotion.press(),
        label = "hyacineSplitSelectScale",
    )
    val shape = RoundedCornerShape(if (isMaterial) 18.dp else 16.dp)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        pressed = event.changes.any { it.pressed }
                    }
                }
            }
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clip(shape)
            .background(bgColor, shape),
    ) {
        content()
    }
}

/**
 * 双栏右副栏内容切换动画容器：
 * - [isPush] == null：同级切换（轻位移 + 淡入淡出）
 * - [isPush] == true/false：子页压栈/出栈（左右平行视窗滑动）
 */
@Composable
internal fun <T> HyacineSplitDetailTransition(
    targetState: T,
    isPush: Boolean? = null,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    AnimatedContent(
        targetState = targetState,
        modifier = modifier,
        transitionSpec = {
            when (isPush) {
                true -> (slideInHorizontally(AuraMotion.splitPushSpring(isMaterial)) { (it * 0.28f).toInt() } +
                    fadeIn(AuraMotion.quickFade(200))) togetherWith
                    (slideOutHorizontally(AuraMotion.splitPushSpring(isMaterial)) { -(it * 0.12f).toInt() } +
                        fadeOut(AuraMotion.quickFadeOut(130)))
                false -> (slideInHorizontally(AuraMotion.splitPushSpring(isMaterial)) { -(it * 0.16f).toInt() } +
                    fadeIn(AuraMotion.quickFade(200))) togetherWith
                    (slideOutHorizontally(AuraMotion.splitPushSpring(isMaterial)) { (it * 0.28f).toInt() } +
                        fadeOut(AuraMotion.quickFadeOut(130)))
                null -> (slideInVertically(AuraMotion.splitSwapSpring(isMaterial)) { (it * 0.04f).toInt() } +
                    fadeIn(AuraMotion.quickFade(180))) togetherWith
                    (slideOutVertically(AuraMotion.splitSwapSpring(isMaterial)) { -(it * 0.02f).toInt() } +
                        fadeOut(AuraMotion.quickFadeOut(120)))
            }
        },
        label = "hyacineSplitDetailTransition",
    ) { state ->
        content(state)
    }
}
