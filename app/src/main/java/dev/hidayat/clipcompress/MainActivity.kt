package dev.hidayat.clipcompress

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.core.content.ContextCompat
import dev.hidayat.clipcompress.ui.ClipCompressRoot
import dev.hidayat.clipcompress.ui.ClipCompressViewModel
import dev.hidayat.clipcompress.ui.theme.ClipCompressTheme

class MainActivity : ComponentActivity() {

    private val viewModel: ClipCompressViewModel by viewModels()
    private var pendingShareUris: List<Uri> = emptyList()

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        val uris = pendingShareUris
        pendingShareUris = emptyList()
        if (uris.isNotEmpty()) {
            submitSharedUris(uris)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleShareIntent(intent)
        } else {
            pendingShareUris = pendingShareUrisFrom(savedInstanceState)
        }
        setContent {
            ClipCompressTheme {
                ClipCompressRoot(viewModel = viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShareIntent(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (pendingShareUris.isNotEmpty()) {
            outState.putParcelableArrayList(KEY_PENDING_SHARE_URIS, ArrayList(pendingShareUris))
        }
    }

    private fun handleShareIntent(intent: Intent?) {
        val uris = sharedUris(intent)
        if (uris.isEmpty()) return
        if (viewModel.isBatchActive()) {
            showBatchActiveMessage()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            pendingShareUris = uris
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            submitSharedUris(uris)
        }
    }

    private fun submitSharedUris(uris: List<Uri>) {
        if (!viewModel.onSharedFiles(uris)) {
            showBatchActiveMessage()
        }
    }

    private fun showBatchActiveMessage() {
        Toast.makeText(
            this,
            "A batch is already running. Wait for it to finish.",
            Toast.LENGTH_LONG
        ).show()
    }

    @Suppress("DEPRECATION")
    private fun pendingShareUrisFrom(savedInstanceState: Bundle): List<Uri> {
        return savedInstanceState.getParcelableArrayList<Uri>(KEY_PENDING_SHARE_URIS).orEmpty()
    }
}

@Suppress("DEPRECATION")
private fun sharedUris(intent: Intent?): List<Uri> {
    if (intent == null) return emptyList()
    if (intent.action != Intent.ACTION_SEND && intent.action != Intent.ACTION_SEND_MULTIPLE) {
        return emptyList()
    }
    val result = LinkedHashSet<Uri>()

    fun addStream(value: Any?) {
        when (value) {
            is Uri -> result += value
            is Array<*> -> value.forEach { item -> if (item is Uri) result += item }
            is Iterable<*> -> value.forEach { item -> if (item is Uri) result += item }
        }
    }

    addStream(intent.extras?.get(Intent.EXTRA_STREAM))
    val clip = intent.clipData
    if (clip != null) {
        for (index in 0 until clip.itemCount) {
            clip.getItemAt(index).uri?.let { result += it }
        }
    }
    return result.toList()
}

private const val KEY_PENDING_SHARE_URIS = "pending_share_uris"
