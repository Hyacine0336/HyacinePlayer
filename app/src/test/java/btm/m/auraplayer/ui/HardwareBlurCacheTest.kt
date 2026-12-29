// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test

class HardwareBlurCacheTest {

    @Before
    fun setUp() {
        HardwareBlurCache.clearForTest()
    }

    @Test
    fun belowThreshold_returnsNull() {
        assertEquals(0, HardwareBlurCache.quantize(0f))
        assertEquals(0, HardwareBlurCache.quantize(1.4f))
        assertNull(HardwareBlurCache.get(0.8f))
    }

    @Test
    fun quantizesAndReusesCachedInstances() {
        val a = HardwareBlurCache.get(5.6f)
        val b = HardwareBlurCache.get(6.4f)
        assertNotNull(a)
        assertSame(a, b)
        assertEquals(1, HardwareBlurCache.sizeForTest())
    }

    @Test
    fun capsRadiusAtMaxPx() {
        assertEquals(24, HardwareBlurCache.quantize(80f, maxPx = 24f))
        val capped1 = HardwareBlurCache.get(40f, maxPx = 24f)
        val capped2 = HardwareBlurCache.get(120f, maxPx = 24f)
        assertSame(capped1, capped2)
    }
}
