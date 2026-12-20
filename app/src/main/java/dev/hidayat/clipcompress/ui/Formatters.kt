package dev.hidayat.clipcompress.ui

import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind
import java.util.Locale
import kotlin.math.roundToInt

fun formatBytes(bytes: Long?): String? {
    if (bytes == null || bytes <= 0L) return null
    val kb = 1024.0
    val mb = kb * 1024.0
    val gb = mb * 1024.0
    return when {
        bytes < kb -> "$bytes B"
        bytes < mb -> String.format(Locale.US, "%.1f KB", bytes / kb)
        bytes < gb -> String.format(Locale.US, "%.1f MB", bytes / mb)
        else -> String.format(Locale.US, "%.2f GB", bytes / gb)
    }
}

fun formatDuration(durationMs: Long?): String? {
    if (durationMs == null || durationMs <= 0L) return null
    val totalSeconds = durationMs / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, seconds)
    }
}

fun formatFps(fps: Double?): String? {
    if (fps == null || !fps.isFinite() || fps <= 0.0) return null
    val rounded = fps.roundToInt()
    return if (kotlin.math.abs(fps - rounded) < 0.05) {
        "$rounded fps"
    } else {
        String.format(Locale.US, "%.2f fps", fps)
    }
}

fun formatElapsed(milliseconds: Long): String {
    val safe = milliseconds.coerceAtLeast(0L)
    val totalSeconds = safe / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return when {
        hours > 0 -> String.format(Locale.US, "%dh %02dm", hours, minutes)
        minutes > 0 -> String.format(Locale.US, "%dm %02ds", minutes, seconds)
        else -> "${seconds}s"
    }
}

fun mediaSummary(info: MediaInfo): String {
    val parts = mutableListOf<String>()
    when (info.kind) {
        MediaKind.VIDEO -> {
            val width = info.width
            val height = info.height
            if (width != null && height != null) {
                parts += "Video ${width}x$height"
            } else {
                parts += "Video"
            }
            formatFps(info.fps)?.let { parts += it }
        }
        MediaKind.AUDIO -> parts += "Audio"
        MediaKind.UNKNOWN -> return "Unrecognised media"
    }
    formatDuration(info.durationMs)?.let { parts += it }
    formatBytes(info.sizeBytes)?.let { parts += it }
    return parts.joinToString(", ")
}
