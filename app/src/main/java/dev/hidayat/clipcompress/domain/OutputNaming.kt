package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.model.OutputNamePlan

fun baseNameWithoutExtension(displayName: String): String {
    val dotIndex = displayName.lastIndexOf('.')
    return if (dotIndex > 0) displayName.substring(0, dotIndex) else displayName
}

fun resolveOutputName(
    inputName: String,
    kind: MediaKind,
    inputInDestination: Boolean,
    existingNames: Set<String>
): OutputNamePlan {
    val extension = outputExtension(kind) ?: error("Unsupported media kind: $kind")
    val base = baseNameWithoutExtension(inputName)
    val primary = "$base.$extension"
    val candidate = if (inputInDestination && primary.equals(inputName, ignoreCase = true)) {
        "$base-converted.$extension"
    } else {
        primary
    }
    val exists = existingNames.any { it.equals(candidate, ignoreCase = true) }
    return OutputNamePlan(fileName = candidate, skippedExisting = exists)
}
