package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutputNamingTest {

    @Test
    fun videoUsesMp4AndAudioUsesM4a() {
        val video = resolveOutputName("clip.mov", MediaKind.VIDEO, false, emptySet())
        assertEquals("clip.mp4", video.fileName)
        assertFalse(video.skippedExisting)

        val audio = resolveOutputName("song.flac", MediaKind.AUDIO, false, emptySet())
        assertEquals("song.m4a", audio.fileName)
        assertFalse(audio.skippedExisting)
    }

    @Test
    fun samePathInDestinationUsesConvertedSuffix() {
        val result = resolveOutputName(
            inputName = "clip.mp4",
            kind = MediaKind.VIDEO,
            inputInDestination = true,
            existingNames = setOf("clip.mp4")
        )
        assertEquals("clip-converted.mp4", result.fileName)
        assertFalse(result.skippedExisting)
    }

    @Test
    fun existingConvertedFileIsSkipped() {
        val result = resolveOutputName(
            inputName = "clip.mp4",
            kind = MediaKind.VIDEO,
            inputInDestination = true,
            existingNames = setOf("clip.mp4", "clip-converted.mp4")
        )
        assertEquals("clip-converted.mp4", result.fileName)
        assertTrue(result.skippedExisting)
    }

    @Test
    fun differentContainerInDestinationUsesPrimaryName() {
        val result = resolveOutputName(
            inputName = "clip.mov",
            kind = MediaKind.VIDEO,
            inputInDestination = true,
            existingNames = setOf("clip.mov")
        )
        assertEquals("clip.mp4", result.fileName)
        assertFalse(result.skippedExisting)
    }

    @Test
    fun existingOutputIsSkippedCaseInsensitively() {
        val result = resolveOutputName(
            inputName = "clip.mov",
            kind = MediaKind.VIDEO,
            inputInDestination = false,
            existingNames = setOf("CLIP.MP4")
        )
        assertTrue(result.skippedExisting)
    }

    @Test
    fun baseNameHandlesDots() {
        assertEquals("foo.tar", baseNameWithoutExtension("foo.tar.gz"))
        assertEquals("clip", baseNameWithoutExtension("clip.mov"))
        assertEquals(".hidden", baseNameWithoutExtension(".hidden"))
    }
}
