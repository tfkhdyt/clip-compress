package dev.hidayat.clipcompress.batch

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import com.arthenica.ffmpegkit.FFmpegKit
import com.arthenica.ffmpegkit.FFmpegKitConfig
import com.arthenica.ffmpegkit.FFmpegSession
import com.arthenica.ffmpegkit.ReturnCode
import com.arthenica.ffmpegkit.Statistics
import dev.hidayat.clipcompress.data.EncoderCapabilities
import dev.hidayat.clipcompress.data.SafRepository
import dev.hidayat.clipcompress.domain.EncoderDecision
import dev.hidayat.clipcompress.domain.buildAudioCommand
import dev.hidayat.clipcompress.domain.buildVideoCommand
import dev.hidayat.clipcompress.domain.outputExtension
import dev.hidayat.clipcompress.domain.outputMimeType
import dev.hidayat.clipcompress.domain.resolveEncoderDecision
import dev.hidayat.clipcompress.domain.resolveOutputName
import dev.hidayat.clipcompress.model.BatchSettings
import dev.hidayat.clipcompress.model.BitratePlan
import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.EncoderMode
import dev.hidayat.clipcompress.model.HardwareCapabilities
import dev.hidayat.clipcompress.model.MediaKind
import dev.hidayat.clipcompress.model.RateControlMode
import java.io.File
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

object BatchRunner {

    suspend fun run(context: Context, plan: BatchPlan) {
        val appContext = context.applicationContext
        val destination = plan.destination
        val settings = plan.settings
        val startedAt = BatchStateHolder.state.value.startedAtMs ?: System.currentTimeMillis()

        try {
            withContext(Dispatchers.IO) {
                appContext.cacheDir.listFiles()
                    ?.filter { file -> file.name.startsWith("clipcompress_") }
                    ?.forEach { file -> file.delete() }
            }
            val snapshot = withContext(Dispatchers.IO) {
                SafRepository.snapshotDestination(appContext, destination)
            }
            val reservedNames = snapshot.existingNames.toMutableSet()
            val plannedItems = plan.items.map { sourceItem ->
                val inputInDestination = sourceItem.input.docId != null &&
                    sourceItem.input.docId in snapshot.childDocIds
                val namePlan = resolveOutputName(
                    inputName = sourceItem.input.displayName,
                    kind = sourceItem.info.kind,
                    inputInDestination = inputInDestination,
                    existingNames = reservedNames
                )
                if (!namePlan.skippedExisting) {
                    reservedNames += namePlan.fileName
                }
                sourceItem.copy(
                    outputName = namePlan.fileName,
                    skipExisting = namePlan.skippedExisting,
                    skipReason = if (namePlan.skippedExisting) "Output already exists" else null,
                    status = if (namePlan.skippedExisting) ItemStatus.SKIPPED else ItemStatus.PENDING,
                    progress = if (namePlan.skippedExisting) null else 0f,
                    message = if (namePlan.skippedExisting) "Skipped: output already exists" else null,
                    errorDetail = null,
                    warning = null
                )
            }

            withContext(NonCancellable) {
                BatchStateHolder.update { state ->
                    state.copy(
                        phase = RunPhase.RUNNING,
                        items = plannedItems,
                        destinationLabel = BatchStateHolder.destinationLabel(destination),
                        warnings = emptyList(),
                        startedAtMs = startedAt,
                        finishedAtMs = null
                    )
                }
            }

            val hasVideo = plannedItems.any { it.info.kind == MediaKind.VIDEO && !it.skipExisting }
            val cqInfo = withContext(Dispatchers.IO) { EncoderCapabilities.hardwareCqInfo() }
            val hardwareUsable = if (hasVideo && settings.encoderMode != EncoderMode.SOFTWARE) {
                withContext(Dispatchers.IO) { EncoderCapabilities.hardwareUsable() }
            } else {
                false
            }
            val qualityMode = settings.rateControlMode == RateControlMode.QUALITY
            val encoderDecision = if (hasVideo) {
                resolveEncoderDecision(
                    mode = settings.encoderMode,
                    hardwareUsable = hardwareUsable,
                    qualityMode = qualityMode,
                    hardwareCqSupported = cqInfo.cqSupported
                )
            } else {
                null
            }
            val hardwareCaps = HardwareCapabilities(
                usable = hardwareUsable,
                cqSupported = cqInfo.cqSupported,
                qualityRange = cqInfo.qualityRange
            )
            val batchWarnings = encoderDecision?.warnings.orEmpty()

            withContext(NonCancellable) {
                BatchStateHolder.update { state -> state.copy(warnings = batchWarnings) }
            }

            val parallelism = settings.parallelJobs.coerceIn(1, 2)
            coroutineScope {
                val semaphore = Semaphore(parallelism)
                plannedItems.forEachIndexed { index, item ->
                    if (item.skipExisting) return@forEachIndexed
                    launch {
                        semaphore.withPermit {
                            processItem(
                                context = appContext,
                                index = index,
                                item = item,
                                destination = destination,
                                settings = settings,
                                encoderDecision = encoderDecision,
                                hardwareCaps = hardwareCaps
                            )
                        }
                    }
                }
            }

            withContext(NonCancellable) {
                BatchStateHolder.update { state ->
                    state.copy(
                        phase = RunPhase.FINISHED,
                        finishedAtMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                BatchStateHolder.update { state ->
                    val updatedItems = state.items.map { item ->
                        when (item.status) {
                            ItemStatus.PENDING, ItemStatus.RUNNING -> item.copy(
                                status = ItemStatus.CANCELLED,
                                progress = null,
                                message = "Cancelled"
                            )
                            else -> item
                        }
                    }
                    state.copy(
                        phase = RunPhase.CANCELLED,
                        items = updatedItems,
                        finishedAtMs = System.currentTimeMillis()
                    )
                }
            }
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                BatchStateHolder.update { state ->
                    state.copy(
                        phase = RunPhase.FINISHED,
                        warnings = state.warnings + (t.message ?: "Batch failed unexpectedly."),
                        finishedAtMs = System.currentTimeMillis()
                    )
                }
            }
        } finally {
            plan.items.forEach { item ->
                SafRepository.deleteCachedInput(item.input)
            }
        }
    }

    private suspend fun processItem(
        context: Context,
        index: Int,
        item: BatchItem,
        destination: DestinationFolder,
        settings: BatchSettings,
        encoderDecision: EncoderDecision?,
        hardwareCaps: HardwareCapabilities
    ) {
        var tempFile: File? = null
        var createdDocument: Uri? = null
        var succeeded = false
        var lastProgressAt = 0L
        var lastProgressPermille = -1

        val progressCallback: (Statistics) -> Unit = { statistics ->
            val duration = item.info.durationMs?.takeIf { it > 0L }
            if (duration != null) {
                val progress = (statistics.time / duration.toDouble()).toFloat().coerceIn(0f, 0.99f)
                val permille = (progress * 1000f).toInt()
                val now = SystemClock.elapsedRealtime()
                if (now - lastProgressAt >= 250L || kotlin.math.abs(permille - lastProgressPermille) >= 10) {
                    lastProgressAt = now
                    lastProgressPermille = permille
                    BatchStateHolder.updateItem(index) { current ->
                        if (current.status == ItemStatus.RUNNING) current.copy(progress = progress) else current
                    }
                }
            }
        }

        try {
            if (item.info.kind == MediaKind.UNKNOWN) {
                BatchStateHolder.updateItem(index) {
                    it.copy(status = ItemStatus.FAILED, progress = null, message = "Unrecognised media")
                }
                return
            }

            BatchStateHolder.updateItem(index) {
                it.copy(
                    status = ItemStatus.RUNNING,
                    progress = 0f,
                    message = null,
                    errorDetail = null,
                    outputUri = null
                )
            }

            val inputUrl = withContext(Dispatchers.IO) {
                item.input.localPath
                    ?: FFmpegKitConfig.getSafParameterForRead(context, item.input.uri)
            }
            if (inputUrl.isBlank()) {
                throw IOException("Could not open input file.")
            }

            val extension = outputExtension(item.info.kind)
                ?: throw IOException("Unsupported media type.")

            val built: dev.hidayat.clipcompress.domain.BuiltCommand
            val workingFile = File(
                context.cacheDir,
                "clipcompress_${index}_${System.nanoTime()}.$extension"
            )
            tempFile = workingFile

            when (item.info.kind) {
                MediaKind.VIDEO -> {
                    if (encoderDecision == null) {
                        BatchStateHolder.updateItem(index) {
                            it.copy(
                                status = ItemStatus.FAILED,
                                progress = null,
                                message = "Hardware encoder is not usable on this device. Choose Auto or Software."
                            )
                        }
                        return
                    }
                    built = buildVideoCommand(
                        inputUrl = inputUrl,
                        outputUrl = workingFile.absolutePath,
                        info = item.info,
                        settings = settings,
                        encoder = encoderDecision.encoder,
                        hardwareCqSupported = hardwareCaps.cqSupported,
                        hardwareQualityRange = hardwareCaps.qualityRange
                    )
                    ensureCacheSpace(context, estimateVideoSize(built.bitratePlan, item.info.durationMs))
                }

                MediaKind.AUDIO -> {
                    built = buildAudioCommand(
                        inputUrl = inputUrl,
                        outputUrl = workingFile.absolutePath
                    )
                    ensureCacheSpace(context, estimateAudioSize(item.info.durationMs))
                }

                MediaKind.UNKNOWN -> return
            }

            if (built.warnings.isNotEmpty()) {
                BatchStateHolder.updateItem(index) {
                    it.copy(warning = built.warnings.joinToString(" "))
                }
            }

            coroutineContext.ensureActive()
            val outcome = executeFfmpeg(
                args = built.args,
                durationMs = item.info.durationMs,
                onProgress = progressCallback
            )
            if (!outcome.success) {
                BatchStateHolder.updateItem(index) {
                    it.copy(
                        status = if (outcome.cancelled) ItemStatus.CANCELLED else ItemStatus.FAILED,
                        progress = null,
                        message = if (outcome.cancelled) "Cancelled" else "FFmpeg failed",
                        errorDetail = outcome.error
                    )
                }
                return
            }

            coroutineContext.ensureActive()
            BatchStateHolder.updateItem(index) { current ->
                if (current.status == ItemStatus.RUNNING) {
                    current.copy(progress = 0.99f, message = "Saving to delivery folder...")
                } else {
                    current
                }
            }

            val mimeType = outputMimeType(item.info.kind)
                ?: throw IOException("Unsupported media type.")
            val outputDocument = SafRepository.createOutputDocument(
                context = context,
                folder = destination,
                displayName = item.outputName,
                mimeType = mimeType
            ) ?: throw IOException("Could not create output file in the delivery folder.")
            createdDocument = outputDocument

            copyToDocument(context, workingFile, outputDocument)
            SafRepository.finalizeOutputDocument(context, outputDocument)
            succeeded = true
            BatchStateHolder.updateItem(index) {
                it.copy(
                    status = ItemStatus.DONE,
                    progress = 1f,
                    message = "Done",
                    outputUri = outputDocument
                )
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                BatchStateHolder.updateItem(index) { current ->
                    if (current.status == ItemStatus.RUNNING || current.status == ItemStatus.PENDING) {
                        current.copy(status = ItemStatus.CANCELLED, progress = null, message = "Cancelled")
                    } else {
                        current
                    }
                }
            }
            throw cancelled
        } catch (t: Throwable) {
            withContext(NonCancellable) {
                BatchStateHolder.updateItem(index) {
                    it.copy(
                        status = ItemStatus.FAILED,
                        progress = null,
                        message = t.message ?: "Failed",
                        errorDetail = t.message
                    )
                }
            }
        } finally {
            val file = tempFile
            if (file != null) {
                withContext(NonCancellable) {
                    file.delete()
                }
            }
            if (!succeeded) {
                createdDocument?.let { uri ->
                    withContext(NonCancellable) {
                        SafRepository.deleteDocument(context, uri)
                    }
                }
            }
        }
    }

    private suspend fun copyToDocument(context: Context, source: File, target: Uri) {
        withContext(Dispatchers.IO) {
            val output = context.contentResolver.openOutputStream(target, "w")
                ?: throw IOException("Could not open the output file for writing.")
            output.use { out ->
                source.inputStream().use { input ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        out.write(buffer, 0, read)
                    }
                    out.flush()
                }
            }
        }
    }

    private fun ensureCacheSpace(context: Context, estimatedBytes: Long?) {
        if (estimatedBytes == null || estimatedBytes <= 0L) return
        val usable = context.cacheDir.usableSpace
        if (usable > 0L && usable < estimatedBytes) {
            throw IOException("Not enough temporary storage. Free some space and try again.")
        }
    }

    private fun estimateVideoSize(plan: BitratePlan?, durationMs: Long?): Long? {
        if (plan == null || durationMs == null || durationMs <= 0L) return null
        val bitsPerSecond = (plan.averageMbps + 0.32) * 1_000_000.0
        val bytes = bitsPerSecond / 8.0 * (durationMs / 1000.0)
        return (bytes * 1.15).toLong().coerceAtLeast(1L)
    }

    private fun estimateAudioSize(durationMs: Long?): Long? {
        if (durationMs == null || durationMs <= 0L) return null
        val bytes = 320_000.0 / 8.0 * (durationMs / 1000.0)
        return (bytes * 1.15).toLong().coerceAtLeast(1L)
    }

    private suspend fun executeFfmpeg(
        args: List<String>,
        durationMs: Long?,
        onProgress: (Statistics) -> Unit
    ): FfmpegOutcome {
        val completion = CompletableDeferred<FFmpegSession>()
        val outputBuffer = StringBuilder()
        val session = FFmpegKit.executeWithArgumentsAsync(
            args.toTypedArray(),
            { completed -> completion.complete(completed) },
            { log ->
                val line = log.message
                if (!line.isNullOrEmpty()) {
                    synchronized(outputBuffer) {
                        if (outputBuffer.length < 16000) {
                            outputBuffer.append(line).append('\n')
                        }
                    }
                }
            },
            { statistics ->
                if (statistics != null) {
                    onProgress(statistics)
                }
            }
        )

        return try {
            val completed = completion.await()
            val returnCode = completed.returnCode
            if (ReturnCode.isSuccess(returnCode)) {
                FfmpegOutcome(success = true, cancelled = false, error = null)
            } else {
                val cancelled = ReturnCode.isCancel(returnCode)
                val outputTail = synchronized(outputBuffer) {
                    outputBuffer.toString().trim().lines().takeLast(8).joinToString("\n")
                }.takeIf { it.isNotBlank() }
                val detail = when {
                    cancelled -> "Cancelled"
                    outputTail != null -> outputTail
                    else -> "FFmpeg exited with code ${returnCode?.value ?: "unknown"}"
                }
                FfmpegOutcome(success = false, cancelled = cancelled, error = detail)
            }
        } catch (cancelled: CancellationException) {
            FFmpegKit.cancel(session.sessionId)
            withContext(NonCancellable) {
                withTimeoutOrNull(5000L) { completion.await() }
            }
            throw cancelled
        }
    }

    private data class FfmpegOutcome(
        val success: Boolean,
        val cancelled: Boolean,
        val error: String?
    )
}
