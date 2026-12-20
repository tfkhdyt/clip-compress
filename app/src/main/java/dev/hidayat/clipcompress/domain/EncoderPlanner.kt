package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.EncoderKind
import dev.hidayat.clipcompress.model.EncoderMode
import kotlin.math.roundToInt

data class EncoderDecision(
    val encoder: EncoderKind,
    val warnings: List<String> = emptyList()
)

fun resolveEncoderDecision(
    mode: EncoderMode,
    hardwareUsable: Boolean,
    qualityMode: Boolean,
    hardwareCqSupported: Boolean
): EncoderDecision? {
    return when (mode) {
        EncoderMode.SOFTWARE -> EncoderDecision(EncoderKind.LIBX264)
        EncoderMode.HARDWARE -> {
            if (!hardwareUsable) {
                null
            } else {
                hardwareDecision(qualityMode, hardwareCqSupported)
            }
        }
        EncoderMode.AUTO -> {
            if (hardwareUsable) {
                hardwareDecision(qualityMode, hardwareCqSupported)
            } else {
                EncoderDecision(
                    encoder = EncoderKind.LIBX264,
                    warnings = listOf("Hardware encoder is not usable on this device. Using libx264.")
                )
            }
        }
    }
}

private fun hardwareDecision(
    qualityMode: Boolean,
    hardwareCqSupported: Boolean
): EncoderDecision {
    val warnings = if (qualityMode && !hardwareCqSupported) {
        listOf("Hardware CQ is not supported on this device. Using VBR instead.")
    } else {
        emptyList()
    }
    return EncoderDecision(
        encoder = EncoderKind.HARDWARE,
        warnings = warnings
    )
}

fun mapQualityToHardware(qualityValue: Int, range: IntRange): Int {
    val quality = qualityValue.coerceIn(0, 51)
    val lower = range.first
    val upper = range.last
    if (upper <= lower) return lower
    val fraction = (51 - quality) / 51.0
    return (lower + (upper - lower) * fraction).roundToInt().coerceIn(lower, upper)
}
