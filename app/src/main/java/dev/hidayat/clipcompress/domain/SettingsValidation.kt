package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.ResolutionPreset

fun validateSettings(settings: BatchSettings): String? {
    if (settings.resolutionPreset == ResolutionPreset.CUSTOM) {
        val width = settings.customWidth.trim().toIntOrNull()
        val height = settings.customHeight.trim().toIntOrNull()
        if (width == null || height == null || width <= 0 || height <= 0) {
            return "Enter a positive width and height for the custom resolution."
        }
        if (width % 2 != 0 || height % 2 != 0) {
            return "Custom width and height must be even numbers."
        }
        if (width > 8192 || height > 8192) {
            return "Custom width and height must be 8192 or less."
        }
    }

    validateBitrateLimit(settings.bitrateLimitMbps)?.let { return it }

    if (settings.qualityValue !in 0..51) {
        return "Quality value must be between 0 and 51."
    }
    if (settings.parallelJobs !in 1..2) {
        return "Parallel jobs must be 1 or 2."
    }
    return null
}
