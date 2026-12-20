package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.EncoderKind
import dev.hidayat.clipcompress.model.EncoderMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EncoderPlannerTest {

    @Test
    fun softwareModeUsesLibx264() {
        val decision = resolveEncoderDecision(EncoderMode.SOFTWARE, true, true, true)
        assertEquals(EncoderKind.LIBX264, decision?.encoder)
        assertTrue(decision?.warnings.isNullOrEmpty())
    }

    @Test
    fun autoFallsBackToSoftwareWhenHardwareFails() {
        val decision = resolveEncoderDecision(EncoderMode.AUTO, false, false, false)
        assertNotNull(decision)
        assertEquals(EncoderKind.LIBX264, decision?.encoder)
        assertTrue(decision?.warnings?.isNotEmpty() == true)
    }

    @Test
    fun autoUsesHardwareWhenUsable() {
        val decision = resolveEncoderDecision(EncoderMode.AUTO, true, false, false)
        assertEquals(EncoderKind.HARDWARE, decision?.encoder)
        assertTrue(decision?.warnings.isNullOrEmpty())
    }

    @Test
    fun forcedHardwareFailsWhenUnusable() {
        assertNull(resolveEncoderDecision(EncoderMode.HARDWARE, false, false, false))
    }

    @Test
    fun hardwareQualityFallsBackToVbrWhenCqUnsupported() {
        val decision = resolveEncoderDecision(EncoderMode.AUTO, true, true, false)
        assertEquals(EncoderKind.HARDWARE, decision?.encoder)
        assertTrue(decision?.warnings?.isNotEmpty() == true)
    }

    @Test
    fun hardwareQualityHasNoWarningWhenCqSupported() {
        val decision = resolveEncoderDecision(EncoderMode.HARDWARE, true, true, true)
        assertEquals(EncoderKind.HARDWARE, decision?.encoder)
        assertTrue(decision?.warnings.isNullOrEmpty())
    }

    @Test
    fun qualityValueMapsInReverseToHardwareRange() {
        assertEquals(100, mapQualityToHardware(0, 0..100))
        assertEquals(61, mapQualityToHardware(20, 0..100))
        assertEquals(0, mapQualityToHardware(51, 0..100))
    }
}
