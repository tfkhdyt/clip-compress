package dev.hidayat.clipcompress.batch

import android.net.Uri
import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.InputFile
import dev.hidayat.clipcompress.model.MediaInfo

enum class RunPhase {
    IDLE,
    RUNNING,
    CANCELLING,
    FINISHED,
    CANCELLED
}

enum class ItemStatus {
    PENDING,
    RUNNING,
    DONE,
    SKIPPED,
    FAILED,
    CANCELLED
}

data class BatchItem(
    val id: String,
    val input: InputFile,
    val info: MediaInfo,
    val outputName: String = "",
    val skipExisting: Boolean = false,
    val skipReason: String? = null,
    val status: ItemStatus = ItemStatus.PENDING,
    val progress: Float? = null,
    val message: String? = null,
    val errorDetail: String? = null,
    val warning: String? = null,
    val outputUri: Uri? = null
)

data class BatchPlan(
    val items: List<BatchItem>,
    val destination: DestinationFolder,
    val settings: BatchSettings
)

data class BatchRunState(
    val phase: RunPhase = RunPhase.IDLE,
    val items: List<BatchItem> = emptyList(),
    val destinationLabel: String = "",
    val warnings: List<String> = emptyList(),
    val startedAtMs: Long? = null,
    val finishedAtMs: Long? = null
)
