package dev.hidayat.clipcompress.data

import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.ReturnCode

data class HardwareCqInfo(
    val cqSupported: Boolean,
    val qualityRange: IntRange
)

object EncoderCapabilities {

    @Volatile
    private var hardwareUsableCache: Boolean? = null
    private val probeLock = Any()

    fun hardwareUsable(): Boolean {
        hardwareUsableCache?.let { return it }
        synchronized(probeLock) {
            hardwareUsableCache?.let { return it }
            val usable = testHardwareEncoder()
            hardwareUsableCache = usable
            return usable
        }
    }

    fun hardwareCqInfo(): HardwareCqInfo {
        return try {
            val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
            val encoderInfo = codecList.codecInfos.firstOrNull { info ->
                info.isEncoder && info.supportedTypes.any { type ->
                    type.equals(MediaFormat.MIMETYPE_VIDEO_AVC, ignoreCase = true)
                }
            } ?: return HardwareCqInfo(cqSupported = false, qualityRange = 0..100)

            val capabilities = encoderInfo.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)
            val encoderCapabilities = capabilities.encoderCapabilities
            val cqSupported = encoderCapabilities?.isBitrateModeSupported(
                MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CQ
            ) ?: false
            val range = try {
                val qualityRange = encoderCapabilities?.qualityRange
                if (qualityRange != null && qualityRange.upper > qualityRange.lower) {
                    qualityRange.lower..qualityRange.upper
                } else {
                    0..100
                }
            } catch (_: Throwable) {
                0..100
            }
            HardwareCqInfo(cqSupported = cqSupported, qualityRange = range)
        } catch (_: Throwable) {
            HardwareCqInfo(cqSupported = false, qualityRange = 0..100)
        }
    }

    private fun testHardwareEncoder(): Boolean {
        val args = arrayOf(
            "-hide_banner", "-loglevel", "error",
            "-f", "lavfi",
            "-i", "color=black:s=256x256:d=1:r=30",
            "-c:v", "h264_mediacodec",
            "-bitrate_mode", "vbr",
            "-b:v", "2M",
            "-pix_fmt", "yuv420p",
            "-g", "60",
            "-f", "null",
            "-"
        )
        return try {
            val session = FFmpegKit.executeWithArguments(args)
            ReturnCode.isSuccess(session.returnCode)
        } catch (_: Throwable) {
            false
        }
    }
}
