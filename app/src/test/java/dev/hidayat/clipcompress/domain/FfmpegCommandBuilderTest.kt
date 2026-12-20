package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.EncoderKind
import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.model.Preset
import dev.hidayat.clipcompress.model.RateControlMode
import dev.hidayat.clipcompress.model.ResolutionPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCommandBuilderTest {

    private val video1080p = MediaInfo(
        kind = MediaKind.VIDEO,
        width = 1920,
        height = 1080,
        fps = 30.0,
        durationMs = 60_000L,
        hasAudio = true
    )

    private fun assertSequence(args: List<String>, sequence: List<String>) {
        var start = 0
        while (start <= args.size - sequence.size) {
            if (args.subList(start, start + sequence.size) == sequence) return
            start++
        }
        throw AssertionError("Missing sequence $sequence in $args")
    }

    @Test
    fun defaultSoftwareVbrCommandUsesScriptSettings() {
        val built = buildVideoCommand(
            inputUrl = "<in>",
            outputUrl = "<out>",
            info = video1080p,
            settings = BatchSettings(),
            encoder = EncoderKind.LIBX264
        )
        assertFalse(built.args.contains("-vf"))
        assertSequence(built.args, listOf("-c:v", "libx264"))
        assertSequence(built.args, listOf("-preset", "medium"))
        assertSequence(built.args, listOf("-pix_fmt", "yuv420p"))
        assertSequence(built.args, listOf("-profile:v", "high"))
        assertSequence(built.args, listOf("-b:v", "12.0M", "-maxrate", "15.0M", "-bufsize", "30.0M"))
        assertSequence(built.args, listOf("-c:a", "aac", "-b:a", "320k", "-ar", "48000", "-ac", "2"))
        assertSequence(built.args, listOf("-movflags", "+faststart"))
        assertEquals("<out>", built.args.last())
        assertEquals(1920, built.outputWidth)
        assertEquals(1080, built.outputHeight)
    }

    @Test
    fun scalingAddsScaleFilterAndUsesOutputResolutionForBitrate() {
        val info4k = video1080p.copy(width = 3840, height = 2160)
        val built = buildVideoCommand(
            inputUrl = "<in>",
            outputUrl = "<out>",
            info = info4k,
            settings = BatchSettings(resolutionPreset = ResolutionPreset.P1080),
            encoder = EncoderKind.LIBX264
        )
        assertSequence(built.args, listOf("-vf", "scale=1920:1080:flags=lanczos"))
        assertSequence(built.args, listOf("-b:v", "12.0M"))
        assertEquals(1920, built.outputWidth)
    }

    @Test
    fun presetsMapToX264Presets() {
        val slow = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(preset = Preset.SLOW), EncoderKind.LIBX264
        )
        assertSequence(slow.args, listOf("-preset", "slow"))

        val fast = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(preset = Preset.FAST), EncoderKind.LIBX264
        )
        assertSequence(fast.args, listOf("-preset", "fast"))

        val hp = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(preset = Preset.HP), EncoderKind.LIBX264
        )
        assertSequence(hp.args, listOf("-preset", "ultrafast"))
    }

    @Test
    fun manualBitrateLimitChangesTargetStrings() {
        val built = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(bitrateLimitMbps = "10"), EncoderKind.LIBX264
        )
        assertSequence(built.args, listOf("-b:v", "8.0M", "-maxrate", "10.0M", "-bufsize", "20.0M"))
    }

    @Test
    fun softwareQualityModeUsesCrfAndMaxRate() {
        val built = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(rateControlMode = RateControlMode.QUALITY, qualityValue = 18),
            EncoderKind.LIBX264
        )
        assertSequence(built.args, listOf("-crf", "18", "-maxrate", "15.0M", "-bufsize", "30.0M"))
        assertFalse(built.args.contains("-b:v"))
        assertFalse(built.usedHardwareCq)
    }

    @Test
    fun hardwareVbrCommandUsesMediaCodec() {
        val built = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(), EncoderKind.HARDWARE
        )
        assertSequence(built.args, listOf("-c:v", "h264_mediacodec"))
        assertSequence(built.args, listOf("-pix_fmt", "yuv420p"))
        assertSequence(built.args, listOf("-g", "60"))
        assertSequence(built.args, listOf("-bitrate_mode", "vbr", "-b:v", "12.0M"))
        assertFalse(built.args.contains("-maxrate"))
        assertTrue(built.warnings.isEmpty())
    }

    @Test
    fun hardwareCqUsesMappedQualityWhenSupported() {
        val built = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(rateControlMode = RateControlMode.QUALITY, qualityValue = 20),
            EncoderKind.HARDWARE,
            hardwareCqSupported = true,
            hardwareQualityRange = 0..100
        )
        assertSequence(built.args, listOf("-bitrate_mode", "cq", "-global_quality", "61"))
        assertTrue(built.usedHardwareCq)
        assertTrue(built.warnings.isEmpty())
    }

    @Test
    fun hardwareQualityFallsBackToVbrWhenCqUnsupported() {
        val built = buildVideoCommand(
            "<in>", "<out>", video1080p,
            BatchSettings(rateControlMode = RateControlMode.QUALITY, qualityValue = 20),
            EncoderKind.HARDWARE,
            hardwareCqSupported = false
        )
        assertSequence(built.args, listOf("-bitrate_mode", "vbr", "-b:v", "12.0M"))
        assertFalse(built.usedHardwareCq)
        assertTrue(built.warnings.isNotEmpty())
    }

    @Test
    fun portrait4kScalesToPortrait1080p() {
        val info = video1080p.copy(width = 2160, height = 3840)
        val built = buildVideoCommand(
            "<in>", "<out>", info,
            BatchSettings(resolutionPreset = ResolutionPreset.P1080), EncoderKind.LIBX264
        )
        assertSequence(built.args, listOf("-vf", "scale=1080:1920:flags=lanczos"))
        assertEquals(1080, built.outputWidth)
        assertEquals(1920, built.outputHeight)
    }

    @Test
    fun audioCommandConvertsToAacM4a() {
        val built = buildAudioCommand("<in>", "<out>")
        assertSequence(built.args, listOf("-vn"))
        assertSequence(built.args, listOf("-c:a", "aac", "-b:a", "320k", "-ar", "48000", "-ac", "2"))
        assertEquals("<out>", built.args.last())
    }

    @Test
    fun displayStringQuotesPlaceholders() {
        val built = buildAudioCommand("<input>", "<output>")
        assertNotNull(built.displayString())
        assertTrue(built.displayString().startsWith("ffmpeg "))
        assertTrue(built.displayString().contains("'<input>'"))
    }
}
