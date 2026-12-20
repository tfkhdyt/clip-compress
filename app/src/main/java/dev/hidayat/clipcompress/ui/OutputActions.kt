package dev.hidayat.clipcompress.ui

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.widget.Toast
import dev.hidayat.clipcompress.batch.BatchItem
import dev.hidayat.clipcompress.domain.outputMimeType

fun openOutput(context: Context, item: BatchItem) {
    val uri = item.outputUri ?: return
    val mimeType = outputMimeType(item.info.kind) ?: return
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mimeType)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        context.startActivity(viewIntent)
    } catch (_: Throwable) {
        Toast.makeText(context, "No app available to open this file.", Toast.LENGTH_SHORT).show()
    }
}

fun shareOutput(context: Context, item: BatchItem) {
    val uri = item.outputUri ?: return
    val mimeType = outputMimeType(item.info.kind) ?: "application/octet-stream"
    val title = item.outputName.ifBlank { item.input.displayName }
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        clipData = ClipData.newUri(context.contentResolver, title, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    try {
        val chooser = Intent.createChooser(sendIntent, "Share $title")
        context.startActivity(chooser)
    } catch (_: Throwable) {
        Toast.makeText(context, "No app available to share this file.", Toast.LENGTH_SHORT).show()
    }
}
