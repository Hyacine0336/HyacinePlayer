// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlin.math.min

/** Distance and velocity are expressed in dp so dismissal feels the same across densities. */
internal object PlayerDismissGesture {
    fun shouldDismiss(distance: Float, velocity: Float, height: Float): Boolean =
        distance >= min(112f, height * .16f) || (distance >= 16f && velocity >= 1000f)
}

/**
 * 竖屏全屏播放器三页横向滑动手势：
 * 播放列表（-1f）| 封面（0f）| 歌词（+1f）。
 * 在 PointerEventPass.Initial 观察横向滑动，避免 AndroidView(PlayerLyricView) 或队列行吞掉手势；
 * 仅在明确横向滑动且不在忽略区（如进度条、横屏模式）时接管并取消子组件手势。
 */
@Composable
internal fun Modifier.playerHorizontalPageGesture(
    enabled: Boolean,
    currentPageOffset: () -> Float,
    shouldIgnoreDown: (Offset) -> Boolean = { false },
    onStart: () -> Unit,
    onUpdate: (Float) -> Unit,
    onEnd: (targetPage: Int, velocityPage: Float) -> Unit,
): Modifier {
    val pageOffsetState by rememberUpdatedState(currentPageOffset)
    val ignoreDownState by rememberUpdatedState(shouldIgnoreDown)
    val startState by rememberUpdatedState(onStart)
    val updateState by rememberUpdatedState(onUpdate)
    val endState by rememberUpdatedState(onEnd)
    return if (!enabled) this else pointerInput(enabled) {
        val touchSlop = viewConfiguration.touchSlop
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (ignoreDownState(down.position)) return@awaitEachGesture
            var lockedHorizontal = false
            var rejectedVertical = false
            val startOffset = pageOffsetState().coerceIn(-1f, 1f)
            val widthPx = size.width.toFloat().coerceAtLeast(1f)
            val velocityTracker = VelocityTracker()
            velocityTracker.addPosition(down.uptimeMillis, down.position)
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) break
                    val totalDx = change.position.x - down.position.x
                    val totalDy = change.position.y - down.position.y
                    velocityTracker.addPosition(change.uptimeMillis, change.position)
                    if (!lockedHorizontal && !rejectedVertical) {
                        if (kotlin.math.abs(totalDy) > touchSlop && kotlin.math.abs(totalDy) >= kotlin.math.abs(totalDx)) {
                            rejectedVertical = true
                        } else if (kotlin.math.abs(totalDx) > touchSlop && kotlin.math.abs(totalDx) > kotlin.math.abs(totalDy) * 1.25f) {
                            lockedHorizontal = true
                            startState()
                        }
                    }
                    if (lockedHorizontal) {
                        change.consume()
                        // 右滑（totalDx > 0）前往左侧播放列表（-1f）；左滑（totalDx < 0）前往右侧歌词（+1f）。
                        updateState((startOffset - totalDx / widthPx).coerceIn(-1f, 1f))
                    }
                }
            } finally {
                if (lockedHorizontal) {
                    val vxPx = velocityTracker.calculateVelocity().x
                    val velocityPage = -vxPx / widthPx
                    val nowOffset = pageOffsetState().coerceIn(-1f, 1f)
                    val anchor = startOffset.let { kotlin.math.round(it).toInt().coerceIn(-1, 1) }
                    val delta = nowOffset - anchor
                    val target = when {
                        velocityPage > 1.25f || delta > 0.22f -> (anchor + 1).coerceAtMost(1)
                        velocityPage < -1.25f || delta < -0.22f -> (anchor - 1).coerceAtLeast(-1)
                        else -> anchor
                    }
                    endState(target, velocityPage)
                }
            }
        }
    }
}

@Composable
internal fun Modifier.playerDismissGesture(
    enabled: Boolean,
    // In lyrics mode, the body belongs to the native lyric scroller.
    headerOnly: Boolean,
    headerBottom: Float,
    onStart: () -> Unit,
    onDelta: (Float) -> Unit,
    onRelease: (Float) -> Unit,
    onCancel: () -> Unit,
): Modifier {
    val startCallback by rememberUpdatedState(onStart)
    val deltaCallback by rememberUpdatedState(onDelta)
    val releaseCallback by rememberUpdatedState(onRelease)
    val cancelCallback by rememberUpdatedState(onCancel)
    return pointerInput(enabled, headerOnly, headerBottom) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            if (headerOnly && down.position.y > headerBottom) return@awaitEachGesture
            var firstDelta = 0f
            val start = awaitVerticalTouchSlopOrCancellation(down.id) { change, overSlop ->
                if (overSlop > 0f) {
                    firstDelta = overSlop
                    change.consume()
                }
            } ?: return@awaitEachGesture
            val velocity = VelocityTracker()
            var trackedY = start.position.y - down.position.y
            velocity.addPosition(down.uptimeMillis, Offset.Zero)
            velocity.addPosition(start.uptimeMillis, Offset(0f, trackedY))
            var completed = false
            startCallback()
            try {
                deltaCallback(firstDelta)
                val released = verticalDrag(start.id) { change ->
                    val delta = change.position.y - change.previousPosition.y
                    trackedY += delta
                    velocity.addPosition(change.uptimeMillis, Offset(0f, trackedY))
                    deltaCallback(delta)
                    change.consume()
                }
                velocity.addPosition(android.os.SystemClock.uptimeMillis(), Offset(0f, trackedY))
                completed = true
                if (released) releaseCallback(velocity.calculateVelocity().y) else cancelCallback()
            } finally {
                if (!completed) cancelCallback()
            }
        }
    }
}
