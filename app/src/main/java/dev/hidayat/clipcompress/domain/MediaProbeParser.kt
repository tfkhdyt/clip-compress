package dev.hidayat.clipcompress.domain

import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.roundToLong

object MediaProbeParser {

    fun parse(json: String, fallbackSizeBytes: Long? = null): MediaInfo {
        return try {
            val root = JSONObject(json)
            val streams = root.optJSONArray("streams") ?: JSONArray()
            val format = root.optJSONObject("format")

            var realVideo: JSONObject? = null
            var hasAudio = false
            for (index in 0 until streams.length()) {
                val stream = streams.optJSONObject(index) ?: continue
                when (stream.stringOrNull("codec_type")) {
                    "video" -> {
                        val attachedPicture = stream.optJSONObject("disposition")?.optInt("attached_pic", 0) == 1
                        if (!attachedPicture && realVideo == null) {
                            realVideo = stream
                        }
                    }
                    "audio" -> hasAudio = true
                }
            }

            val formatSize = format?.stringOrNull("size")?.toLongOrNull()?.takeIf { it > 0 }
            val sizeBytes = formatSize ?: fallbackSizeBytes

            if (realVideo != null) {
                val rawWidth = realVideo.optInt("width", 0).takeIf { it > 0 }
                val rawHeight = realVideo.optInt("height", 0).takeIf { it > 0 }
                val rotation = parseRotation(realVideo)
                val swap = rotation == 90 || rotation == 270
                val width = if (swap) rawHeight else rawWidth
                val height = if (swap) rawWidth else rawHeight

                val avgFps = parseFrameRate(realVideo.stringOrNull("avg_frame_rate"))
                val rFps = parseFrameRate(realVideo.stringOrNull("r_frame_rate"))
                val fps = avgFps ?: rFps

                val durationSeconds = format?.stringOrNull("duration")?.toDoubleOrNull()
                    ?: realVideo.stringOrNull("duration")?.toDoubleOrNull()
                val durationMs = durationSeconds
                    ?.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { (it * 1000.0).roundToLong() }

                return MediaInfo(
                    kind = MediaKind.VIDEO,
                    width = width,
                    height = height,
                    fps = fps,
                    durationMs = durationMs,
                    sizeBytes = sizeBytes,
                    hasAudio = hasAudio,
                    rotationDegrees = rotation
                )
            }

            if (hasAudio) {
                val durationSeconds = format?.stringOrNull("duration")?.toDoubleOrNull()
                val durationMs = durationSeconds
                    ?.takeIf { it.isFinite() && it > 0.0 }
                    ?.let { (it * 1000.0).roundToLong() }
                return MediaInfo(
                    kind = MediaKind.AUDIO,
                    durationMs = durationMs,
                    sizeBytes = sizeBytes,
                    hasAudio = true
                )
            }

            MediaInfo(kind = MediaKind.UNKNOWN, sizeBytes = sizeBytes)
        } catch (_: Throwable) {
            MediaInfo(kind = MediaKind.UNKNOWN, sizeBytes = fallbackSizeBytes)
        }
    }

    fun parseFrameRate(value: String?): Double? {
        val trimmed = value?.trim().orEmpty()
        if (trimmed.isEmpty()) return null
        val fps: Double = if (trimmed.contains('/')) {
            val parts = trimmed.split('/')
            if (parts.size != 2) return null
            val numerator = parts[0].trim().toDoubleOrNull() ?: return null
            val denominator = parts[1].trim().toDoubleOrNull() ?: return null
            if (denominator == 0.0) return null
            numerator / denominator
        } else {
            trimmed.toDoubleOrNull() ?: return null
        }
        return fps.takeIf { it.isFinite() && it > 0.0 && it <= 1000.0 }
    }

    private fun parseRotation(video: JSONObject): Int {
        var rotation = video.optJSONObject("tags")?.stringOrNull("rotate")?.toDoubleOrNull() ?: 0.0
        val sideData = video.optJSONArray("side_data_list")
        if (sideData != null) {
            for (index in 0 until sideData.length()) {
                val entry = sideData.optJSONObject(index) ?: continue
                val value = entry.optDouble("rotation", Double.NaN)
                if (!value.isNaN()) {
                    rotation = value
                }
            }
        }
        if (!rotation.isFinite()) return 0
        val normalized = ((rotation % 360.0) + 360.0) % 360.0
        return when {
            abs(normalized - 90.0) < 1.0 -> 90
            abs(normalized - 180.0) < 1.0 -> 180
            abs(normalized - 270.0) < 1.0 -> 270
            else -> 0
        }
    }
}

private fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).takeIf { it.isNotBlank() }
}
