package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaProbeParserTest {

    @Test
    fun parsesLandscapeVideoWithAudio() {
        val json = """
            {
              "streams": [
                {"codec_type": "video", "width": 1920, "height": 1080, "avg_frame_rate": "30000/1001"},
                {"codec_type": "audio"}
              ],
              "format": {"duration": "42.500000", "size": "25000000"}
            }
        """.trimIndent()
        val info = MediaProbeParser.parse(json)
        assertEquals(MediaKind.VIDEO, info.kind)
        assertEquals(1920, info.width)
        assertEquals(1080, info.height)
        assertEquals(29.97, info.fps!!, 0.01)
        assertEquals(42500L, info.durationMs)
        assertEquals(25_000_000L, info.sizeBytes)
        assertTrue(info.hasAudio)
    }

    @Test
    fun rotationSwapsDisplayDimensions() {
        val json = """
            {
              "streams": [
                {
                  "codec_type": "video",
                  "width": 1920,
                  "height": 1080,
                  "r_frame_rate": "30/1",
                  "side_data_list": [{"rotation": -90}]
                }
              ],
              "format": {"duration": "10.0"}
            }
        """.trimIndent()
        val info = MediaProbeParser.parse(json)
        assertEquals(MediaKind.VIDEO, info.kind)
        assertEquals(1080, info.width)
        assertEquals(1920, info.height)
        assertEquals(270, info.rotationDegrees)
        assertEquals(30.0, info.fps!!, 0.001)
    }

    @Test
    fun audioOnlyFileIsAudio() {
        val json = """
            {
              "streams": [{"codec_type": "audio"}],
              "format": {"duration": "185.2", "size": "4100000"}
            }
        """.trimIndent()
        val info = MediaProbeParser.parse(json)
        assertEquals(MediaKind.AUDIO, info.kind)
        assertNull(info.width)
        assertEquals(185200L, info.durationMs)
        assertTrue(info.hasAudio)
    }

    @Test
    fun attachedPictureDoesNotMakeAudioAFileVideo() {
        val json = """
            {
              "streams": [
                {"codec_type": "audio"},
                {"codec_type": "video", "disposition": {"attached_pic": 1}, "width": 600, "height": 600}
              ],
              "format": {"duration": "200.0"}
            }
        """.trimIndent()
        val info = MediaProbeParser.parse(json)
        assertEquals(MediaKind.AUDIO, info.kind)
    }

    @Test
    fun realVideoIsPickedBeforeAttachedPicture() {
        val json = """
            {
              "streams": [
                {"codec_type": "video", "disposition": {"attached_pic": 1}, "width": 600, "height": 600},
                {"codec_type": "video", "disposition": {"attached_pic": 0}, "width": 1280, "height": 720, "avg_frame_rate": "25/1"}
              ],
              "format": {"duration": "5.0"}
            }
        """.trimIndent()
        val info = MediaProbeParser.parse(json)
        assertEquals(MediaKind.VIDEO, info.kind)
        assertEquals(1280, info.width)
        assertEquals(720, info.height)
        assertFalse(info.hasAudio)
    }

    @Test
    fun unknownJsonReturnsUnknownWithFallbackSize() {
        val info = MediaProbeParser.parse("{\"streams\":[]}", 1234L)
        assertEquals(MediaKind.UNKNOWN, info.kind)
        assertEquals(1234L, info.sizeBytes)
    }

    @Test
    fun invalidJsonReturnsUnknown() {
        val info = MediaProbeParser.parse("not json", 99L)
        assertEquals(MediaKind.UNKNOWN, info.kind)
        assertEquals(99L, info.sizeBytes)
    }

    @Test
    fun frameRateParsingHandlesFractionsAndInvalidValues() {
        assertEquals(30.0, MediaProbeParser.parseFrameRate("30/1")!!, 0.001)
        assertEquals(29.97, MediaProbeParser.parseFrameRate("30000/1001")!!, 0.01)
        assertNull(MediaProbeParser.parseFrameRate("0/0"))
        assertNull(MediaProbeParser.parseFrameRate("abc"))
        assertNull(MediaProbeParser.parseFrameRate(""))
    }
}
