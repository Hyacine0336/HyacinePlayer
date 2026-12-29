package btm.m.auraplayer.auramix

import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuraMixModelsTest {
    private fun feature(duration: Long, head: Long = 0, tail: Long = 0, confidence: Double = 1.0) =
        AudioFeatures(duration, head, duration - tail, head, tail, -14.0, -1.0, confidence)

    private fun styled(rmsDb: Double, low: Double = .5, mid: Double = .4, high: Double = .1) =
        feature(240_000, tail = 2_000).copy(
            rmsDb = rmsDb,
            lowBandRatio = low,
            midBandRatio = mid,
            highBandRatio = high,
            onsetRate = .2,
        )

    @Test fun smartUsesContentBoundaries() {
        val plan = TransitionPlanner.plan(AuraMixMode.SMART, 1200, feature(120000, tail = 400), feature(180000, head = 250))
        assertTrue(plan.enabled)
        assertTrue(plan.overlapMs in 240..1200)
    }

    @Test fun unknownOrShortTracksCut() {
        assertEquals(TransitionStrategy.CUT, TransitionPlanner.plan(AuraMixMode.SMART, 1000, null, feature(20000)).strategy)
        assertEquals(TransitionStrategy.CUT, TransitionPlanner.plan(AuraMixMode.SMART, 1000, feature(1000), feature(20000)).strategy)
    }

    @Test fun traditionalKeepsRequestedDuration() {
        val plan = TransitionPlanner.plan(AuraMixMode.TRADITIONAL, 900, null, null)
        assertEquals(900, plan.overlapMs)
    }

    @Test fun customOverlapDurationsScalePlan() {
        // v91: user-selectable overlap window presets / custom range (3..12 s) reach the planner intact.
        assertEquals(4_000L, TransitionPlanner.plan(AuraMixMode.TRADITIONAL, 4_000, null, null).overlapMs)
        assertEquals(8_000L, TransitionPlanner.plan(AuraMixMode.TRADITIONAL, 8_000, null, null).overlapMs)
        val longPlan = TransitionPlanner.plan(AuraMixMode.SMART, 12_000, feature(240_000, tail = 2_000), feature(200_000, head = 1_500))
        assertTrue(longPlan.overlapMs in 240..12_000)
        assertEquals(12_000L, TransitionPlanner.plan(AuraMixMode.TRADITIONAL, 20_000, null, null).overlapMs)
    }

    @Test fun styleDistanceStaysFiniteWhenRmsDbIsUnknown() {
        // V3.9.8: 在线曲目的响度占位特征 rmsDb = NaN，后续并入风格特征后 hasStyleProfile 为 true。
        // 以前 NaN 会穿过 coerceIn 得到 styleDistance = NaN，主线程日志 roundToInt() 直接抛
        // IllegalArgumentException: Cannot round NaN value 崩溃。这里锁死“距离必须为有限值”。
        val cur = styled(rmsDb = Double.NaN)
        val next = styled(rmsDb = -12.0, low = .3, mid = .5, high = .2)
        val plan = TransitionPlanner.plan(AuraMixMode.SMART, 8_000, cur, next)
        assertTrue(plan.enabled)
        assertTrue("styleDistance must be finite: ${plan.styleDistance}", plan.styleDistance.isFinite())
        assertTrue(plan.styleDistance in 0.0..1.0)
        // 与 AuraMixManager.watch 日志相同的取整表达式不能再抛异常。
        val logged = (plan.styleDistance * 100).roundToInt() / 100.0
        assertEquals(plan.styleDistance, logged, 0.005)
        assertTrue(plan.styleDistance > 0.0)
    }

    @Test fun nanStyleRatiosAreNotTreatedAsStyleProfile() {
        val nanStyle = styled(rmsDb = -14.0, low = Double.NaN, mid = .5, high = .5)
        assertFalse(nanStyle.hasStyleProfile)
        val next = styled(rmsDb = -12.0, low = .3, mid = .5, high = .2)
        val plan = TransitionPlanner.plan(AuraMixMode.SMART, 8_000, nanStyle, next)
        assertTrue(plan.enabled)
        assertTrue(plan.styleDistance.isFinite())
        assertEquals(0.0, plan.styleDistance, 0.0)
    }

    @Test fun equalPowerEndpointsAreStable() {
        val start = CrossfadeCurve.gains(0.0)
        val end = CrossfadeCurve.gains(1.0)
        assertEquals(1.0, start.first, .0001)
        assertEquals(0.0, start.second, .0001)
        assertEquals(0.0, end.first, .0001)
        assertEquals(1.0, end.second, .0001)
    }
}
