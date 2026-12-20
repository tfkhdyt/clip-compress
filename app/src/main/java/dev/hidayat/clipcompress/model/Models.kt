package dev.hidayat.clipcompress.model

import android.net.Uri

enum class MediaKind {
    VIDEO,
    AUDIO,
    UNKNOWN
}

enum class ResolutionPreset(
    val label: String,
    val longEdge: Int? = null,
    val shortEdge: Int? = null
) {
    SOURCE("Source"),
    P2160("2160p", 3840, 2160),
    P1080("1080p", 1920, 1080),
    P720("720p", 1280, 720),
    P480("480p", 854, 480),
    CUSTOM("Custom")
}

enum class EncoderMode(val label: String) {
    AUTO("Auto"),
    HARDWARE("Hardware"),
    SOFTWARE("Software")
}

enum class EncoderKind(val ffmpegName: String) {
    LIBX264("libx264"),
    HARDWARE("h264_mediacodec")
}

enum class Preset(val label: String, val x264Preset: String) {
    SLOW("Slow", "slow"),
    MEDIUM("Medium", "medium"),
    FAST("Fast", "fast"),
    HP("Hp", "ultrafast")
}

enum class RateControlMode(val label: String) {
    VBR("VBR"),
    QUALITY("Quality")
}

data class MediaInfo(
    val kind: MediaKind = MediaKind.UNKNOWN,
    val width: Int? = null,
    val height: Int? = null,
    val fps: Double? = null,
    val durationMs: Long? = null,
    val sizeBytes: Long? = null,
    val hasAudio: Boolean = false,
    val rotationDegrees: Int = 0
)

data class InputFile(
    val uri: Uri,
    val displayName: String,
    val docId: String? = null,
    val sizeBytes: Long? = null,
    val localPath: String? = null
)

sealed class DestinationFolder {
    abstract val displayName: String
    abstract val isAutoDelivery: Boolean

    data class Saf(
        val treeUri: Uri,
        val documentUri: Uri,
        val docId: String,
        override val displayName: String,
        override val isAutoDelivery: Boolean = false
    ) : DestinationFolder()

    data class MediaStore(
        val relativePath: String,
        override val displayName: String,
        override val isAutoDelivery: Boolean = true
    ) : DestinationFolder()
}

fun DestinationFolder.label(): String = when {
    this is DestinationFolder.Saf && isAutoDelivery -> "$displayName (default inside input folder)"
    isAutoDelivery -> "$displayName (default)"
    else -> displayName
}

data class BatchSettings(
    val resolutionPreset: ResolutionPreset = ResolutionPreset.P1080,
    val customWidth: String = "1920",
    val customHeight: String = "1080",
    val bitrateLimitMbps: String = "",
    val encoderMode: EncoderMode = EncoderMode.AUTO,
    val preset: Preset = Preset.MEDIUM,
    val rateControlMode: RateControlMode = RateControlMode.VBR,
    val qualityValue: Int = 20,
    val parallelJobs: Int = 1
)

data class OutputNamePlan(
    val fileName: String,
    val skippedExisting: Boolean
)

data class ScaleResult(
    val width: Int,
    val height: Int,
    val needsScaling: Boolean
)

data class BitratePlan(
    val averageMbps: Double,
    val maxMbps: Double,
    val bufferMbps: Double,
    val averageArg: String,
    val maxArg: String,
    val bufferArg: String
)

data class HardwareCapabilities(
    val usable: Boolean,
    val cqSupported: Boolean,
    val qualityRange: IntRange
)
