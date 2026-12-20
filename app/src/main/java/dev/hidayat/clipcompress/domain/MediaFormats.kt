package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaKind
import java.util.Locale

private val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "avi", "mov", "mxf", "wmv", "flv", "webm", "ts", "m2ts",
    "mts", "mpg", "mpeg", "m4v", "3gp", "ogv", "vob", "rmvb", "rm", "asf",
    "divx", "dv", "f4v", "hevc", "h264", "h265"
)

private val AUDIO_EXTENSIONS = setOf(
    "mp3", "aac", "flac", "ogg", "m4a", "wma", "aiff", "aif", "opus", "wav",
    "ape", "alac", "mka", "ac3", "dts", "eac3", "amr", "au", "ra"
)

fun extensionOf(displayName: String): String =
    displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun isSupportedMediaName(displayName: String): Boolean {
    val extension = extensionOf(displayName)
    return extension in VIDEO_EXTENSIONS || extension in AUDIO_EXTENSIONS
}

fun outputExtension(kind: MediaKind): String? = when (kind) {
    MediaKind.VIDEO -> "mp4"
    MediaKind.AUDIO -> "m4a"
    MediaKind.UNKNOWN -> null
}

fun outputMimeType(kind: MediaKind): String? = when (kind) {
    MediaKind.VIDEO -> "video/mp4"
    MediaKind.AUDIO -> "audio/mp4"
    MediaKind.UNKNOWN -> null
}
