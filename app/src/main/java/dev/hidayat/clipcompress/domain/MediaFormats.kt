package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaKind
import java.util.Locale

private val VIDEO_EXTENSIONS = setOf(
    "mp4", "mkv", "avi", "mov", "mxf", "wmv", "flv", "webm", "ts", "m2ts",
    "mts", "mpg", "mpeg", "m4v", "3gp", "ogv", "vob", "rmvb", "rm", "asf",
    "divx", "dv", "f4v", "hevc", "h264", "h265"
)

fun extensionOf(displayName: String): String =
    displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)

fun isSupportedMediaName(displayName: String): Boolean {
    val extension = extensionOf(displayName)
    return extension in VIDEO_EXTENSIONS
}

fun outputExtension(kind: MediaKind): String? = when (kind) {
    MediaKind.VIDEO -> "mp4"
    MediaKind.UNKNOWN -> null
}

fun outputMimeType(kind: MediaKind): String? = when (kind) {
    MediaKind.VIDEO -> "video/mp4"
    MediaKind.UNKNOWN -> null
}
