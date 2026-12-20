package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.ResolutionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResolutionCalculatorTest {

    @Test
    fun landscape4kScalesTo1080p() {
        val result = computeScale(3840, 2160, ResolutionPreset.P1080)
        assertEquals(1920, result.width)
        assertEquals(1080, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun portrait4kScalesToPortrait1080p() {
        val result = computeScale(2160, 3840, ResolutionPreset.P1080)
        assertEquals(1080, result.width)
        assertEquals(1920, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun portrait1080pDoesNotScale() {
        val result = computeScale(1080, 1920, ResolutionPreset.P1080)
        assertEquals(1080, result.width)
        assertEquals(1920, result.height)
        assertFalse(result.needsScaling)
    }

    @Test
    fun smallerVideoIsNotUpscaled() {
        val result = computeScale(640, 360, ResolutionPreset.P1080)
        assertEquals(640, result.width)
        assertEquals(360, result.height)
        assertFalse(result.needsScaling)
    }

    @Test
    fun sourceResolutionRoundsOddSizesToEven() {
        val result = computeScale(853, 481, ResolutionPreset.SOURCE)
        assertEquals(852, result.width)
        assertEquals(480, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun landscape4kScalesTo720p() {
        val result = computeScale(3840, 2160, ResolutionPreset.P720)
        assertEquals(1280, result.width)
        assertEquals(720, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun portrait4kScalesTo720p() {
        val result = computeScale(2160, 3840, ResolutionPreset.P720)
        assertEquals(720, result.width)
        assertEquals(1280, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun customResolutionActsAsBoundingBox() {
        val result = computeScale(1920, 1080, ResolutionPreset.CUSTOM, 1000, 1000)
        assertEquals(1000, result.width)
        assertEquals(562, result.height)
        assertTrue(result.needsScaling)
    }

    @Test
    fun customResolutionKeepsSmallSource() {
        val result = computeScale(640, 360, ResolutionPreset.CUSTOM, 1920, 1080)
        assertEquals(640, result.width)
        assertEquals(360, result.height)
        assertFalse(result.needsScaling)
    }

    @Test
    fun fourByThreeLandscapeKeepsSourceAt1080p() {
        val result = computeScale(1440, 1080, ResolutionPreset.P1080)
        assertEquals(1440, result.width)
        assertEquals(1080, result.height)
        assertFalse(result.needsScaling)
    }
}
