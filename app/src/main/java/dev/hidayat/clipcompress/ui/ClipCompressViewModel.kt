package dev.hidayat.clipcompress.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.hidayat.clipcompress.batch.BatchItem
import dev.hidayat.clipcompress.batch.BatchPlan
import dev.hidayat.clipcompress.batch.BatchRunState
import dev.hidayat.clipcompress.batch.BatchStateHolder
import dev.hidayat.clipcompress.batch.RunPhase
import dev.hidayat.clipcompress.data.EncoderCapabilities
import dev.hidayat.clipcompress.data.MediaProbe
import dev.hidayat.clipcompress.data.SafRepository
import dev.hidayat.clipcompress.domain.isSupportedMediaName
import dev.hidayat.clipcompress.domain.resolveOutputName
import dev.hidayat.clipcompress.domain.validateSettings
import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.EncoderMode
import dev.hidayat.clipcompress.model.HardwareCapabilities
import dev.hidayat.clipcompress.model.InputFile
import dev.hidayat.clipcompress.model.MediaInfo
import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.service.BatchCoordinator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ReviewEntry(
    val input: InputFile,
    val info: MediaInfo = MediaInfo(),
    val probing: Boolean = true,
    val enabled: Boolean = true,
    val outputName: String = "",
    val outputSkippedExisting: Boolean = false,
    val error: String? = null
)

data class ReviewUiState(
    val entries: List<ReviewEntry> = emptyList(),
    val selecting: Boolean = false,
    val destination: DestinationFolder? = null,
    val destinationExistingNames: Set<String> = emptySet(),
    val destinationChildDocIds: Set<String> = emptySet(),
    val settings: BatchSettings = BatchSettings(),
    val hardwareCaps: HardwareCapabilities? = null,
    val message: String? = null
) {
    val validationError: String?
        get() {
            validateSettings(settings)?.let { return it }
            val hasVideos = entries.any { entry ->
                entry.enabled && !entry.probing && entry.error == null && entry.info.kind == MediaKind.VIDEO
            }
            if (hasVideos && settings.encoderMode == EncoderMode.HARDWARE) {
                val caps = hardwareCaps
                if (caps != null && !caps.usable) {
                    return "Hardware encoding is not usable on this device. Choose Auto or Software."
                }
            }
            return null
        }

    val convertibleCount: Int
        get() = entries.count { it.enabled && !it.probing && it.error == null && it.info.kind != MediaKind.UNKNOWN }
}

class ClipCompressViewModel(application: Application) : AndroidViewModel(application) {

    private val _reviewState = MutableStateFlow(ReviewUiState())
    val reviewState: StateFlow<ReviewUiState> = _reviewState.asStateFlow()
    val batchState: StateFlow<BatchRunState> = BatchStateHolder.state

    private var selectionJob: Job? = null

    init {
        probeHardwareCapabilities()
    }

    private fun probeHardwareCapabilities() {
        if (_reviewState.value.hardwareCaps != null) return
        viewModelScope.launch {
            val caps = withContext(Dispatchers.IO) {
                val cqInfo = EncoderCapabilities.hardwareCqInfo()
                val usable = EncoderCapabilities.hardwareUsable()
                HardwareCapabilities(
                    usable = usable,
                    cqSupported = cqInfo.cqSupported,
                    qualityRange = cqInfo.qualityRange
                )
            }
            _reviewState.update { it.copy(hardwareCaps = caps) }
        }
    }

    fun onFilesPicked(uris: List<Uri>) {
        loadSelectedFiles(uris, startAfterProbe = false)
    }

    fun onSharedFiles(uris: List<Uri>): Boolean {
        if (isBatchActive()) return false
        loadSelectedFiles(uris, startAfterProbe = true)
        return true
    }

    fun isBatchActive(): Boolean {
        val phase = batchState.value.phase
        return phase == RunPhase.RUNNING || phase == RunPhase.CANCELLING
    }

    private fun deleteReviewCacheFiles() {
        _reviewState.value.entries.forEach { entry ->
            SafRepository.deleteCachedInput(entry.input)
        }
    }

    private fun loadSelectedFiles(uris: List<Uri>, startAfterProbe: Boolean) {
        if (uris.isEmpty()) return
        selectionJob?.cancel()
        deleteReviewCacheFiles()
        selectionJob = viewModelScope.launch {
            val context = getApplication<Application>()
            _reviewState.update { it.copy(selecting = true, message = null, entries = emptyList()) }

            val inputs = withContext(Dispatchers.IO) {
                uris.forEach { uri -> SafRepository.takeReadPermission(context, uri) }
                val described = uris.mapNotNull { uri -> SafRepository.describeInputUri(context, uri) }
                    .filter { input -> isSupportedMediaName(input.displayName) }
                    .distinctBy { input -> input.uri.toString() }
                if (startAfterProbe) {
                    described.mapNotNull { input -> SafRepository.cacheSharedInput(context, input) }
                } else {
                    described
                }
            }
            val dropped = uris.size - inputs.size

            val currentDestination = _reviewState.value.destination
            val destination = if (startAfterProbe) {
                SafRepository.defaultDestination()
            } else if (currentDestination == null || currentDestination.isAutoDelivery) {
                SafRepository.defaultDestination()
            } else {
                currentDestination
            }
            val entries = inputs.map { input -> ReviewEntry(input = input, probing = true) }

            _reviewState.update { state ->
                state.copy(
                    entries = entries,
                    selecting = entries.isNotEmpty(),
                    destination = destination,
                    destinationExistingNames = emptySet(),
                    destinationChildDocIds = emptySet(),
                    message = if (dropped > 0) {
                        "$dropped file(s) ignored because they are unreadable or their format is not supported."
                    } else if (inputs.isEmpty()) {
                        "No supported media files were selected."
                    } else {
                        null
                    }
                )
            }

            if (inputs.isEmpty()) {
                _reviewState.update { it.copy(selecting = false) }
                return@launch
            }

            refreshDestinationSnapshotAndRecompute()
            probeEntries(entries)
            if (startAfterProbe) {
                startBatch()
            }
        }
    }

    fun onFolderPicked(treeUri: Uri) {
        selectionJob?.cancel()
        deleteReviewCacheFiles()
        selectionJob = viewModelScope.launch {
            val context = getApplication<Application>()
            _reviewState.update { it.copy(selecting = true, message = null, entries = emptyList()) }
            SafRepository.takeTreePermission(context, treeUri)

            val (inputs, delivery) = withContext(Dispatchers.IO) {
                val files = SafRepository.listInputFilesFromTree(context, treeUri)
                val folder = SafRepository.ensureDeliveryFolder(context, treeUri)
                files to folder
            }
            val destination = delivery ?: SafRepository.defaultDestination()

            val entries = inputs.map { input -> ReviewEntry(input = input, probing = true) }
            _reviewState.update { state ->
                state.copy(
                    entries = entries,
                    selecting = entries.isNotEmpty(),
                    destination = destination,
                    destinationExistingNames = emptySet(),
                    destinationChildDocIds = emptySet(),
                    message = when {
                        inputs.isEmpty() -> "No supported media files found directly in this folder."
                        delivery == null && destination != null ->
                            "Could not create delivery inside the input folder. Using Download/Clip Compress."
                        delivery == null -> "Could not create the delivery folder. Choose an output folder."
                        else -> null
                    }
                )
            }

            if (inputs.isEmpty()) {
                _reviewState.update { it.copy(selecting = false) }
                return@launch
            }

            refreshDestinationSnapshotAndRecompute()
            probeEntries(entries)
        }
    }

    fun onDestinationPicked(treeUri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            SafRepository.takeTreePermission(context, treeUri)
            val folder = withContext(Dispatchers.IO) {
                SafRepository.folderFromTree(context, treeUri, isAutoDelivery = false)
            }
            if (folder == null) {
                _reviewState.update { it.copy(message = "Could not open that folder.") }
                return@launch
            }
            _reviewState.update { it.copy(destination = folder, message = null) }
            refreshDestinationSnapshotAndRecompute()
        }
    }

    private suspend fun refreshDestinationSnapshotAndRecompute() {
        val context = getApplication<Application>()
        val destination = _reviewState.value.destination
        if (destination != null) {
            val snapshot = withContext(Dispatchers.IO) {
                SafRepository.snapshotDestination(context, destination)
            }
            _reviewState.update {
                it.copy(
                    destinationExistingNames = snapshot.existingNames,
                    destinationChildDocIds = snapshot.childDocIds
                )
            }
        } else {
            _reviewState.update {
                it.copy(
                    destinationExistingNames = emptySet(),
                    destinationChildDocIds = emptySet()
                )
            }
        }
        recomputeOutputs()
    }

    private suspend fun probeEntries(initialEntries: List<ReviewEntry>) {
        val context = getApplication<Application>()
        for (entry in initialEntries) {
            val info = withContext(Dispatchers.IO) {
                MediaProbe.probe(context, entry.input)
            }
            val error = when {
                info.kind == MediaKind.UNKNOWN -> "Unrecognised media or unreadable file."
                info.kind == MediaKind.VIDEO && (info.width == null || info.height == null) ->
                    "Could not read video dimensions."
                else -> null
            }
            _reviewState.update { state ->
                val entries = state.entries.toMutableList()
                val index = entries.indexOfFirst { it.input.uri == entry.input.uri }
                if (index >= 0) {
                    val current = entries[index]
                    entries[index] = current.copy(
                        info = info,
                        probing = false,
                        enabled = error == null && current.enabled,
                        error = error
                    )
                    state.copy(entries = entries)
                } else {
                    state
                }
            }
        }
        _reviewState.update { it.copy(selecting = false) }
        recomputeOutputs()
    }

    private fun recomputeOutputs() {
        _reviewState.update { state ->
            val reserved = mutableSetOf<String>()
            val updated = state.entries.map { entry ->
                if (entry.probing || entry.error != null || entry.info.kind == MediaKind.UNKNOWN) {
                    entry.copy(outputName = "", outputSkippedExisting = false)
                } else {
                    val inputInDestination = entry.input.docId != null &&
                        entry.input.docId in state.destinationChildDocIds
                    val plan = resolveOutputName(
                        inputName = entry.input.displayName,
                        kind = entry.info.kind,
                        inputInDestination = inputInDestination,
                        existingNames = state.destinationExistingNames + reserved
                    )
                    if (entry.enabled && !plan.skippedExisting) {
                        reserved += plan.fileName
                    }
                    entry.copy(
                        outputName = plan.fileName,
                        outputSkippedExisting = plan.skippedExisting
                    )
                }
            }
            state.copy(entries = updated)
        }
    }

    fun toggleEntry(uri: Uri, enabled: Boolean) {
        _reviewState.update { state ->
            val entries = state.entries.map { entry ->
                if (entry.input.uri == uri && entry.error == null && !entry.probing) {
                    entry.copy(enabled = enabled)
                } else {
                    entry
                }
            }
            state.copy(entries = entries)
        }
        recomputeOutputs()
    }

    fun removeEntry(uri: Uri) {
        val removed = _reviewState.value.entries.filter { it.input.uri == uri }
        _reviewState.update { state ->
            state.copy(entries = state.entries.filterNot { it.input.uri == uri })
        }
        removed.forEach { entry -> SafRepository.deleteCachedInput(entry.input) }
        recomputeOutputs()
    }

    fun updateSettings(transform: (BatchSettings) -> BatchSettings) {
        _reviewState.update { state ->
            state.copy(settings = transform(state.settings), message = null)
        }
    }

    fun clearMessage() {
        _reviewState.update { it.copy(message = null) }
    }

    fun startBatch() {
        if (isBatchActive()) {
            _reviewState.update {
                it.copy(message = "A batch is already running. Wait for it to finish.")
            }
            return
        }
        val state = _reviewState.value
        val validation = validateSettings(state.settings)
        if (validation != null) {
            _reviewState.update { it.copy(message = validation) }
            return
        }
        val destination = state.destination
        if (destination == null) {
            _reviewState.update { it.copy(message = "Choose an output folder first.") }
            return
        }
        if (state.selecting || state.entries.any { it.probing }) {
            _reviewState.update { it.copy(message = "Wait until media files finish loading.") }
            return
        }
        val enabledEntries = state.entries.filter { entry ->
            entry.enabled && entry.error == null && entry.info.kind != MediaKind.UNKNOWN
        }
        if (enabledEntries.isEmpty()) {
            _reviewState.update { it.copy(message = "Select at least one convertible media file.") }
            return
        }
        val hasVideo = enabledEntries.any { it.info.kind == MediaKind.VIDEO }
        if (hasVideo && state.settings.encoderMode == EncoderMode.HARDWARE) {
            val caps = state.hardwareCaps
            if (caps != null && !caps.usable) {
                _reviewState.update {
                    it.copy(message = "Hardware encoding is not usable. Choose Auto or Software.")
                }
                return
            }
        }

        val items = enabledEntries.map { entry ->
            BatchItem(
                id = entry.input.uri.toString(),
                input = entry.input,
                info = entry.info,
                outputName = entry.outputName,
                skipExisting = entry.outputSkippedExisting,
                skipReason = if (entry.outputSkippedExisting) "Output already exists" else null
            )
        }
        val plan = BatchPlan(
            items = items,
            destination = destination,
            settings = state.settings
        )
        try {
            BatchCoordinator.start(getApplication(), plan)
            _reviewState.update { it.copy(message = null) }
        } catch (t: Throwable) {
            BatchStateHolder.reset()
            _reviewState.update {
                it.copy(message = t.message ?: "Could not start the compression service.")
            }
        }
    }

    fun cancelBatch() {
        BatchCoordinator.cancel(getApplication())
    }

    fun newBatch() {
        selectionJob?.cancel()
        deleteReviewCacheFiles()
        BatchStateHolder.reset()
        _reviewState.update { state ->
            state.copy(
                entries = emptyList(),
                selecting = false,
                destination = null,
                destinationExistingNames = emptySet(),
                destinationChildDocIds = emptySet(),
                message = null
            )
        }
    }
}
