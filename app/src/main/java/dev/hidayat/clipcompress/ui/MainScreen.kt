package dev.hidayat.clipcompress.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.hidayat.clipcompress.batch.RunPhase

@Composable
fun ClipCompressRoot(viewModel: ClipCompressViewModel = viewModel()) {
    val reviewState by viewModel.reviewState.collectAsStateWithLifecycle()
    val batchState by viewModel.batchState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    val filesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.onFilesPicked(uris)
    }

    val folderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onFolderPicked(uri)
        }
    }

    val destinationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.onDestinationPicked(uri)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.startBatch()
    }

    val pickFiles: () -> Unit = {
        filesLauncher.launch(arrayOf("*/*"))
    }
    val pickFolder: () -> Unit = {
        folderLauncher.launch(null)
    }
    val pickDestination: () -> Unit = {
        destinationLauncher.launch(null)
    }
    val startBatch: () -> Unit = {
        val needsPermission = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        if (needsPermission) {
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.startBatch()
        }
    }

    when (batchState.phase) {
        RunPhase.IDLE -> {
            if (reviewState.entries.isEmpty()) {
                EmptyScreen(
                    selecting = reviewState.selecting,
                    message = reviewState.message,
                    onPickFiles = pickFiles,
                    onPickFolder = pickFolder
                )
            } else {
                ReviewScreen(
                    state = reviewState,
                    onPickFiles = pickFiles,
                    onPickFolder = pickFolder,
                    onPickDestination = pickDestination,
                    onToggleEntry = viewModel::toggleEntry,
                    onRemoveEntry = viewModel::removeEntry,
                    onUpdateSettings = viewModel::updateSettings,
                    onStart = startBatch
                )
            }
        }

        RunPhase.RUNNING, RunPhase.CANCELLING -> {
            BatchProgressScreen(
                state = batchState,
                onCancel = viewModel::cancelBatch,
                onOpen = { item -> openOutput(context, item) },
                onShare = { item -> shareOutput(context, item) }
            )
        }

        RunPhase.FINISHED, RunPhase.CANCELLED -> {
            BatchSummaryScreen(
                state = batchState,
                onNewBatch = viewModel::newBatch,
                onOpen = { item -> openOutput(context, item) },
                onShare = { item -> shareOutput(context, item) }
            )
        }
    }
}
