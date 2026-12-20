package dev.hidayat.clipcompress.ui

import dev.hidayat.clipcompress.domain.EncoderDecision
import dev.hidayat.clipcompress.domain.buildAudioCommand
import dev.hidayat.clipcompress.domain.buildVideoCommand
import dev.hidayat.clipcompress.domain.outputExtension
import dev.hidayat.clipcompress.domain.resolveEncoderDecision
import dev.hidayat.clipcompress.domain.scaleForSettings
import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.EncoderKind
import dev.hidayat.clipcompress.model.EncoderMode
import dev.hidayat.clipcompress.model.HardwareCapabilities
import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.model.RateControlMode

data class EntryPreview(
    val command: String? = null,
    val details: String? = null,
    val warnings: List<String> = emptyList(),
    val error: String? = null
)

fun buildEntryPreview(
    entry: ReviewEntry,
    settings: BatchSettings,
    caps: HardwareCapabilities?
): EntryPreview {
    if (entry.error != null) {
        return EntryPreview(error = entry.error)
    }
    val extension = outputExtension(entry.info.kind) ?: return EntryPreview(error = "Unsupported media.")

    if (entry.info.kind == MediaKind.AUDIO) {
        val built = buildAudioCommand("<input>", "<output.$extension>")
        return EntryPreview(
            command = built.displayString(),
            details = "Audio to AAC 320 kb/s, 48 kHz, stereo, M4A"
        )
    }

    if (entry.info.kind != MediaKind.VIDEO) {
        return EntryPreview(error = "Unrecognised media.")
    }

    val qualityMode = settings.rateControlMode == RateControlMode.QUALITY
    val decision: EncoderDecision?
    if (caps == null) {
        decision = when (settings.encoderMode) {
            EncoderMode.SOFTWARE -> EncoderDecision(EncoderKind.LIBX264)
            EncoderMode.AUTO -> EncoderDecision(EncoderKind.LIBX264)
            EncoderMode.HARDWARE -> null
        }
    } else {
        decision = resolveEncoderDecision(
            mode = settings.encoderMode,
            hardwareUsable = caps.usable,
            qualityMode = qualityMode,
            hardwareCqSupported = caps.cqSupported
        )
    }

    if (decision == null) {
        return EntryPreview(error = "Checking hardware encoder capability, or hardware encoding is not usable.")
    }

    val cqSupported = caps?.cqSupported ?: false
    val qualityRange = caps?.qualityRange ?: 0..100

    val built = try {
        buildVideoCommand(
            inputUrl = "<input>",
            outputUrl = "<output.$extension>",
            info = entry.info,
            settings = settings,
            encoder = decision.encoder,
            hardwareCqSupported = cqSupported,
            hardwareQualityRange = qualityRange
        )
    } catch (t: Throwable) {
        return EntryPreview(error = t.message ?: "Invalid settings.")
    }

    val warningList = (decision.warnings + built.warnings).distinct().toMutableList()
    if (caps == null && settings.encoderMode != EncoderMode.SOFTWARE) {
        warningList += "Checking hardware encoder capability. Preview uses libx264."
    }

    val details = buildString {
        val scale = scaleForSettings(entry.info, settings)
        val src = "${entry.info.width}x${entry.info.height}"
        val dst = if (scale != null) "${scale.width}x${scale.height}" else "?"
        append("Video $src to $dst")
        append(if (scale?.needsScaling == true) " (scaled)" else " (no scaling)")
        append(", ${decision.encoder.ffmpegName}")
        built.bitratePlan?.let { plan ->
            if (qualityMode) {
                if (built.usedHardwareCq) {
                    append(", hardware CQ from quality ${settings.qualityValue}")
                } else {
                    append(", quality ${settings.qualityValue}, max ${plan.maxArg}, buffer ${plan.bufferArg}")
                }
            } else {
                append(", avg ${plan.averageArg}, peak ${plan.maxArg}, buffer ${plan.bufferArg}")
            }
        }
    }

    return EntryPreview(
        command = built.displayString(),
        details = details,
        warnings = warningList
    )
}
