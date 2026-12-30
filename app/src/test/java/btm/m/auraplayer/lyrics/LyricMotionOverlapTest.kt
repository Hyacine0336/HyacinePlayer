package btm.m.auraplayer.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricMotionOverlapTest {
    private fun visualTop(y: Float, h: Float, scale: Float): Float = y + h * (1f - scale) * 0.5f
    private fun visualBottom(y: Float, h: Float, scale: Float): Float = y + h * (1f + scale) * 0.5f

    @Test
    fun enforceNonOverlappingRowY_resolvesCollisionsAndKeepsFocusAnchored() {
        val ys = floatArrayOf(10f, 60f, 95f, 130f, 160f)
        val heights = floatArrayOf(60f, 60f, 60f, 60f, 60f)
        val scales = floatArrayOf(1f, 1f, 1f, 1f, 1f)
        val focusIndex = 2
        val originalFocusY = ys[focusIndex]
        val minGapPx = 12f

        enforceNonOverlappingRowY(
            ys = ys,
            heights = heights,
            scales = scales,
            firstVisible = 0,
            lastVisible = ys.lastIndex,
            focusIndex = focusIndex,
            minGapPx = minGapPx,
        )

        assertEquals(originalFocusY, ys[focusIndex], 0.001f)
        for (i in 0 until ys.lastIndex) {
            val gap = visualTop(ys[i + 1], heights[i + 1], scales[i + 1]) -
                visualBottom(ys[i], heights[i], scales[i])
            assertTrue("Expected gap >= $minGapPx between row $i and ${i + 1}, got $gap", gap >= minGapPx - 0.001f)
        }
    }

    @Test
    fun enforceNonOverlappingRowY_accountsForScaledFocusRow() {
        val ys = floatArrayOf(140f, 180f, 220f)
        val heights = floatArrayOf(50f, 100f, 50f)
        val scales = floatArrayOf(0.97f, 1.08f, 0.97f)
        val focusIndex = 1
        val originalFocusY = ys[focusIndex]
        val minGapPx = 10f

        enforceNonOverlappingRowY(
            ys = ys,
            heights = heights,
            scales = scales,
            firstVisible = 0,
            lastVisible = 2,
            focusIndex = focusIndex,
            minGapPx = minGapPx,
        )

        assertEquals(originalFocusY, ys[focusIndex], 0.001f)
        val topGap = visualTop(ys[1], heights[1], scales[1]) - visualBottom(ys[0], heights[0], scales[0])
        val bottomGap = visualTop(ys[2], heights[2], scales[2]) - visualBottom(ys[1], heights[1], scales[1])
        assertTrue("Expected topGap >= $minGapPx, got $topGap", topGap >= minGapPx - 0.001f)
        assertTrue("Expected bottomGap >= $minGapPx, got $bottomGap", bottomGap >= minGapPx - 0.001f)
    }

    @Test
    fun rippleDelayIsTightenedAndCappedAt180Ms() {
        val count = 20
        val base = FloatArray(count) { it * 80f }
        val heights = FloatArray(count) { 50f }
        val aimAt = LongArray(count)
        val nextAim = FloatArray(count)
        val singing = LyricFocus()
        singing.reset()
        singing.layout(base, heights, 20f)

        val now = 1_000L
        LyricMotion.ripple(
            singing,
            base,
            heights,
            aimAt,
            nextAim,
            now,
            0f,
            0f,
            0f,
            5,
            1,
        )

        assertEquals(0L, aimAt[0] - now)
        assertEquals(26L, aimAt[1] - now)
        assertEquals(52L, aimAt[2] - now)
        for (i in 0 until count) {
            val delay = aimAt[i] - now
            assertTrue("Expected delay in 0..180 for row $i, got $delay", delay in 0L..180L)
        }
        assertEquals(180L, aimAt[count - 1] - now)
    }
}
