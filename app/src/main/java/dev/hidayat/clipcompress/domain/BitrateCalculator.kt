package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.BitratePlan
import java.util.Locale
import kotlin.math.pow

fun formatMbps(value: Double): String =
    String.format(Locale.US, "%.1fM", value)

fun parseManualBitrate(text: String): Double? {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    return normalized.toDoubleOrNull()
}

fun validateBitrateLimit(text: String): String? {
    val normalized = text.trim().replace(',', '.')
    if (normalized.isEmpty()) return null
    val value = normalized.toDoubleOrNull()
        ?: return "Enter a number in Mb/s, or leave blank for Auto."
    if (!value.isFinite() || value < 0.1 || value > 1000.0) {
        return "Bitrate limit must be between 0.1 and 1000 Mb/s."
    }
    return null
}

fun computeBitratePlan(
    width: Int,
    height: Int,
    fps: Double?,
    manualLimitMbps: Double?
): BitratePlan {
    val safeFps = fps?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
    val pixelRate = if (width > 0 && height > 0 && safeFps > 0.0) {
        width.toDouble() * height.toDouble() * safeFps
    } else {
        0.0
    }

    val autoTarget = if (pixelRate > 0.0) {
        12.0 * (pixelRate / (1920.0 * 1080.0 * 30.0)).pow(0.75)
    } else {
        12.0
    }.coerceIn(2.0, 120.0)

    val average: Double
    val maximum: Double
    val buffer: Double

    if (manualLimitMbps != null && manualLimitMbps > 0.0) {
        average = manualLimitMbps * 0.8
        maximum = manualLimitMbps
        buffer = manualLimitMbps * 2.0
    } else {
        average = autoTarget
        maximum = autoTarget * 1.25
        buffer = autoTarget * 2.5
    }

    return BitratePlan(
        averageMbps = average,
        maxMbps = maximum,
        bufferMbps = buffer,
        averageArg = formatMbps(average),
        maxArg = formatMbps(maximum),
        bufferArg = formatMbps(buffer)
    )
}
