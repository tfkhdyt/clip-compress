package dev.hidayat.clipcompress.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaFormatsTest {

    @Test
    fun videoExtensionsAreSupported() {
        assertTrue(isSupportedMediaName("clip.mp4"))
        assertTrue(isSupportedMediaName("CLIP.MOV"))
        assertTrue(isSupportedMediaName("clip.mkv"))
    }

    @Test
    fun audioOnlyExtensionsAreNotSupported() {
        assertFalse(isSupportedMediaName("song.mp3"))
        assertFalse(isSupportedMediaName("song.flac"))
        assertFalse(isSupportedMediaName("song.m4a"))
        assertFalse(isSupportedMediaName("song.wav"))
    }
}
