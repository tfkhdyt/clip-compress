package dev.hidayat.clipcompress.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BitrateCalculatorTest {

    @Test
    fun autoAt1080p30MatchesScriptAnchor() {
        val plan = computeBitratePlan(1920, 1080, 30.0, null)
        assertEquals(12.0, plan.averageMbps, 0.001)
        assertEquals(15.0, plan.maxMbps, 0.001)
        assertEquals(30.0, plan.bufferMbps, 0.001)
        assertEquals("12.0M", plan.averageArg)
        assertEquals("15.0M", plan.maxArg)
        assertEquals("30.0M", plan.bufferArg)
    }

    @Test
    fun autoScalesWithPixelRate() {
        val plan = computeBitratePlan(3840, 2160, 30.0, null)
        assertEquals("33.9M", plan.averageArg)
        assertEquals("42.4M", plan.maxArg)
        assertEquals("84.9M", plan.bufferArg)

        val sixtyFps = computeBitratePlan(1920, 1080, 60.0, null)
        assertEquals("20.2M", sixtyFps.averageArg)
    }

    @Test
    fun autoIsClamped() {
        val low = computeBitratePlan(320, 240, 5.0, null)
        assertEquals(2.0, low.averageMbps, 0.001)
        assertEquals(2.5, low.maxMbps, 0.001)
        assertEquals(5.0, low.bufferMbps, 0.001)

        val high = computeBitratePlan(7680, 4320, 120.0, null)
        assertEquals(120.0, high.averageMbps, 0.001)
        assertEquals(150.0, high.maxMbps, 0.001)
        assertEquals(300.0, high.bufferMbps, 0.001)
    }

    @Test
    fun manualLimitOverridesPeakAndAverage() {
        val plan = computeBitratePlan(1920, 1080, 30.0, 10.0)
        assertEquals(8.0, plan.averageMbps, 0.001)
        assertEquals(10.0, plan.maxMbps, 0.001)
        assertEquals(20.0, plan.bufferMbps, 0.001)
        assertEquals("8.0M", plan.averageArg)
        assertEquals("10.0M", plan.maxArg)
        assertEquals("20.0M", plan.bufferArg)
    }

    @Test
    fun missingFrameRateFallsBackToAnchor() {
        val plan = computeBitratePlan(1920, 1080, null, null)
        assertEquals(12.0, plan.averageMbps, 0.001)
    }

    @Test
    fun bitrateValidation() {
        assertNull(validateBitrateLimit(""))
        assertNull(validateBitrateLimit("  "))
        assertNull(validateBitrateLimit("12"))
        assertNull(validateBitrateLimit("12,5"))
        assertNotNull(validateBitrateLimit("0"))
        assertNotNull(validateBitrateLimit("-1"))
        assertNotNull(validateBitrateLimit("1001"))
        assertNotNull(validateBitrateLimit("abc"))
        assertEquals(12.5, parseManualBitrate("12,5")!!, 0.001)
        assertNull(parseManualBitrate(""))
    }
}
