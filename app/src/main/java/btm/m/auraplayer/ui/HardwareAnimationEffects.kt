// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.roundToInt

/**
 * 硬件加速过渡模糊缓存：
 * - 将动态模糊半径按 2px 步进量化，避免动画每帧创建新的 BlurEffect 对象触发 Vulkan/Skia 管线频繁重建；
 * - 小于 1.5px 时直接返回 null（静止态 0 额外渲染开销）；
 * - 封顶 maxPx，避免超大卷积核拖垮 GPU。
 */
internal object HardwareBlurCache {
    private const val MIN_BLUR_PX = 1.5f
    private const val STEP_PX = 2
    private const val DEFAULT_MAX_PX = 36f
    private val cache = HashMap<Int, BlurEffect>(24)

    fun quantize(radiusPx: Float, maxPx: Float = DEFAULT_MAX_PX): Int {
        if (!radiusPx.isFinite() || radiusPx < MIN_BLUR_PX) return 0
        val clamped = radiusPx.coerceAtMost(maxPx.coerceAtLeast(MIN_BLUR_PX))
        return ((clamped / STEP_PX).roundToInt() * STEP_PX).coerceAtLeast(STEP_PX)
    }

    fun get(radiusPx: Float, maxPx: Float = DEFAULT_MAX_PX): BlurEffect? {
        val bucket = quantize(radiusPx, maxPx)
        if (bucket == 0) return null
        return synchronized(cache) {
            cache.getOrPut(bucket) {
                val r = bucket.toFloat()
                BlurEffect(r, r, TileMode.Clamp)
            }
        }
    }

    internal fun clearForTest() {
        synchronized(cache) { cache.clear() }
    }

    internal fun sizeForTest(): Int = synchronized(cache) { cache.size }
}

/**
 * 在硬件 graphicsLayer 绘制阶段按量化半径应用模糊：
 * 全程不触发 Compose 子树重组与重新布局，静止态自动置 null 零开销。
 */
internal fun Modifier.hardwareTransitionBlur(
    enabled: Boolean = true,
    maxBlurDp: Float = 10f,
    radiusDp: () -> Float,
): Modifier = if (!enabled) {
    this
} else {
    graphicsLayer {
        val r = radiusDp()
        renderEffect = if (r > 0.4f) {
            val capped = r.coerceAtMost(maxBlurDp)
            HardwareBlurCache.get(capped * density, maxBlurDp * density)
        } else {
            null
        }
    }
}
