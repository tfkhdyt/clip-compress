package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.BitratePlan
import dev.hidayat.clipcompress.model.EncoderKind
import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.model.RateControlMode
import dev.hidayat.clipcompress.model.ScaleResult
import kotlin.math.roundToInt

data class BuiltCommand(
    val args: List<String>,
    val outputWidth: Int? = null,
    val outputHeight: Int? = null,
    val bitratePlan: BitratePlan? = null,
    val warnings: List<String> = emptyList(),
    val usedHardwareCq: Boolean = false
) {
    fun displayString(): String = formatCommand(args)
}

fun buildVideoCommand(
    inputUrl: String,
    outputUrl: String,
    info: MediaInfo,
    settings: BatchSettings,
    encoder: EncoderKind,
    hardwareCqSupported: Boolean = false,
    hardwareQualityRange: IntRange = 0..100
): BuiltCommand {
    require(info.kind == MediaKind.VIDEO) { "Media info is not a video." }
    val sourceWidth = info.width ?: throw IllegalArgumentException("Video width is missing.")
    val sourceHeight = info.height ?: throw IllegalArgumentException("Video height is missing.")

    val customWidth = settings.customWidth.trim().toIntOrNull()?.takeIf { it > 0 } ?: sourceWidth
    val customHeight = settings.customHeight.trim().toIntOrNull()?.takeIf { it > 0 } ?: sourceHeight
    val scale = computeScale(
        srcWidth = sourceWidth,
        srcHeight = sourceHeight,
        preset = settings.resolutionPreset,
        customWidth = customWidth,
        customHeight = customHeight
    )
    if (scale.width <= 0 || scale.height <= 0) {
        throw IllegalArgumentException("Could not calculate an output resolution.")
    }

    val bitrateError = validateBitrateLimit(settings.bitrateLimitMbps)
    if (bitrateError != null) {
        throw IllegalArgumentException(bitrateError)
    }
    val manualLimit = parseManualBitrate(settings.bitrateLimitMbps)
    val bitratePlan = computeBitratePlan(
        width = scale.width,
        height = scale.height,
        fps = info.fps,
        manualLimitMbps = manualLimit
    )

    val warnings = mutableListOf<String>()
    val args = mutableListOf(
        "-hide_banner", "-loglevel", "error", "-stats", "-y",
        "-i", inputUrl
    )

    if (scale.needsScaling) {
        args += listOf("-vf", "scale=${scale.width}:${scale.height}:flags=lanczos")
    }

    var usedHardwareCq = false
    when (encoder) {
        EncoderKind.LIBX264 -> {
            args += listOf(
                "-c:v", "libx264",
                "-preset", settings.preset.x264Preset,
                "-pix_fmt", "yuv420p",
                "-profile:v", "high"
            )
            if (settings.rateControlMode == RateControlMode.QUALITY) {
                args += listOf(
                    "-crf", settings.qualityValue.coerceIn(0, 51).toString(),
                    "-maxrate", bitratePlan.maxArg,
                    "-bufsize", bitratePlan.bufferArg
                )
            } else {
                args += listOf(
                    "-b:v", bitratePlan.averageArg,
                    "-maxrate", bitratePlan.maxArg,
                    "-bufsize", bitratePlan.bufferArg
                )
            }
        }

        EncoderKind.HARDWARE -> {
            val fps = info.fps?.takeIf { it.isFinite() && it > 0.0 } ?: 30.0
            val gop = (fps * 2.0).roundToInt().coerceAtLeast(1)
            args += listOf(
                "-c:v", "h264_mediacodec",
                "-pix_fmt", "yuv420p",
                "-g", gop.toString()
            )
            if (settings.rateControlMode == RateControlMode.QUALITY && hardwareCqSupported) {
                val mappedQuality = mapQualityToHardware(settings.qualityValue, hardwareQualityRange)
                    .let { if (it <= 0 && hardwareQualityRange.last > 0) 1 else it }
                args += listOf(
                    "-bitrate_mode", "cq",
                    "-global_quality", mappedQuality.toString()
                )
                usedHardwareCq = true
            } else {
                if (settings.rateControlMode == RateControlMode.QUALITY) {
                    warnings += "Hardware CQ is not supported on this device. Using VBR instead."
                }
                args += listOf(
                    "-bitrate_mode", "vbr",
                    "-b:v", bitratePlan.averageArg
                )
            }
        }
    }

    args += listOf(
        "-c:a", "aac",
        "-b:a", "320k",
        "-ar", "48000",
        "-ac", "2",
        "-movflags", "+faststart",
        outputUrl
    )

    return BuiltCommand(
        args = args,
        outputWidth = scale.width,
        outputHeight = scale.height,
        bitratePlan = bitratePlan,
        warnings = warnings,
        usedHardwareCq = usedHardwareCq
    )
}

fun buildAudioCommand(inputUrl: String, outputUrl: String): BuiltCommand {
    val args = listOf(
        "-hide_banner", "-loglevel", "error", "-stats", "-y",
        "-i", inputUrl,
        "-vn",
        "-c:a", "aac",
        "-b:a", "320k",
        "-ar", "48000",
        "-ac", "2",
        outputUrl
    )
    return BuiltCommand(args = args)
}

fun scaleForSettings(info: MediaInfo, settings: BatchSettings): ScaleResult? {
    if (info.kind != MediaKind.VIDEO) return null
    val sourceWidth = info.width ?: return null
    val sourceHeight = info.height ?: return null
    val customWidth = settings.customWidth.trim().toIntOrNull()?.takeIf { it > 0 } ?: sourceWidth
    val customHeight = settings.customHeight.trim().toIntOrNull()?.takeIf { it > 0 } ?: sourceHeight
    return computeScale(
        srcWidth = sourceWidth,
        srcHeight = sourceHeight,
        preset = settings.resolutionPreset,
        customWidth = customWidth,
        customHeight = customHeight
    )
}

fun formatCommand(args: List<String>): String = buildString {
    append("ffmpeg")
    for (arg in args) {
        append(' ')
        append(shellQuote(arg))
    }
}

private fun shellQuote(argument: String): String {
    val safe = argument.isNotEmpty() && argument.all { char ->
        char.isLetterOrDigit() || char in "-_./:=+@%,"
    }
    if (safe) return argument
    return "'" + argument.replace("'", "'\\''") + "'"
}
