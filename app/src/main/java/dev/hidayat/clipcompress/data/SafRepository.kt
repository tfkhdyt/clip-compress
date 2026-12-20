package dev.hidayat.clipcompress.data

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import dev.hidayat.clipcompress.domain.extensionOf
import dev.hidayat.clipcompress.domain.isSupportedMediaName
import dev.hidayat.clipcompress.model.DestinationFolder
import dev.hidayat.clipcompress.model.InputFile
import java.io.File
import java.util.Locale

const val DEFAULT_MEDIASTORE_PATH = "Download/Clip Compress"
private const val SHARED_CACHE_DIR = "shared_inputs"

data class FolderChild(
    val docId: String,
    val uri: Uri,
    val displayName: String,
    val mimeType: String?,
    val sizeBytes: Long?,
    val isDirectory: Boolean
)

data class DestinationSnapshot(
    val existingNames: Set<String> = emptySet(),
    val childDocIds: Set<String> = emptySet()
)

object SafRepository {

    fun takeReadPermission(context: Context, uri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            // Some document providers do not support persistable permissions.
        } catch (_: Throwable) {
            // Keep the temporary grant from the picker.
        }
    }

    fun takeTreePermission(context: Context, treeUri: Uri) {
        try {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            )
        } catch (_: SecurityException) {
            try {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: Throwable) {
                // Keep the temporary grant from the picker.
            }
        } catch (_: Throwable) {
            // Keep the temporary grant from the picker.
        }
    }

    fun folderFromTree(context: Context, treeUri: Uri, isAutoDelivery: Boolean = false): DestinationFolder.Saf? {
        return try {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val name = queryDisplayName(context.contentResolver, docUri) ?: "Selected folder"
            DestinationFolder.Saf(
                treeUri = treeUri,
                documentUri = docUri,
                docId = docId,
                displayName = name,
                isAutoDelivery = isAutoDelivery
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun defaultDestination(): DestinationFolder? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return null
        }
        return DestinationFolder.MediaStore(
            relativePath = DEFAULT_MEDIASTORE_PATH,
            displayName = DEFAULT_MEDIASTORE_PATH,
            isAutoDelivery = true
        )
    }

    fun ensureDeliveryFolder(context: Context, inputTreeUri: Uri): DestinationFolder.Saf? {
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(inputTreeUri)
            val children = listChildren(context.contentResolver, inputTreeUri, rootDocId)
            val existing = children.firstOrNull { child ->
                child.isDirectory && child.displayName.equals("delivery", ignoreCase = true)
            }
            if (existing != null) {
                DestinationFolder.Saf(
                    treeUri = inputTreeUri,
                    documentUri = DocumentsContract.buildDocumentUriUsingTree(inputTreeUri, existing.docId),
                    docId = existing.docId,
                    displayName = existing.displayName,
                    isAutoDelivery = true
                )
            } else {
                val rootDocumentUri = DocumentsContract.buildDocumentUriUsingTree(inputTreeUri, rootDocId)
                val created = DocumentsContract.createDocument(
                    context.contentResolver,
                    rootDocumentUri,
                    DocumentsContract.Document.MIME_TYPE_DIR,
                    "delivery"
                ) ?: return null
                val createdDocId = try {
                    DocumentsContract.getDocumentId(created)
                } catch (_: Throwable) {
                    listChildren(context.contentResolver, inputTreeUri, rootDocId)
                        .firstOrNull { it.displayName.equals("delivery", ignoreCase = true) }
                        ?.docId
                        ?: return null
                }
                DestinationFolder.Saf(
                    treeUri = inputTreeUri,
                    documentUri = DocumentsContract.buildDocumentUriUsingTree(inputTreeUri, createdDocId),
                    docId = createdDocId,
                    displayName = "delivery",
                    isAutoDelivery = true
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun listInputFilesFromTree(context: Context, treeUri: Uri): List<InputFile> {
        return try {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            listChildren(context.contentResolver, treeUri, rootDocId)
                .filter { child -> !child.isDirectory && isSupportedMediaName(child.displayName) }
                .map { child ->
                    InputFile(
                        uri = child.uri,
                        displayName = child.displayName,
                        docId = child.docId,
                        sizeBytes = child.sizeBytes
                    )
                }
                .sortedBy { it.displayName.lowercase(Locale.ROOT) }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun describeInputUri(context: Context, uri: Uri): InputFile? {
        val resolver = context.contentResolver
        var displayName: String? = null
        var sizeBytes: Long? = null
        try {
            resolver.query(
                uri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE
                ),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    if (nameIndex >= 0 && !cursor.isNull(nameIndex)) {
                        displayName = cursor.getString(nameIndex)
                    }
                    if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        sizeBytes = cursor.getLong(sizeIndex)
                    }
                }
            }
        } catch (_: Throwable) {
            // Some shared content providers do not expose document columns.
        }
        val name = displayName
            ?: uri.lastPathSegment
                ?.substringAfterLast(':')
                ?.substringAfterLast('/')
                ?.takeIf { it.isNotBlank() }
            ?: return null
        val docId = try {
            DocumentsContract.getDocumentId(uri)
        } catch (_: Throwable) {
            null
        }
        return InputFile(
            uri = uri,
            displayName = name,
            docId = docId,
            sizeBytes = sizeBytes
        )
    }

    fun cacheSharedInput(context: Context, input: InputFile): InputFile? {
        if (input.localPath != null) return input
        val extension = extensionOf(input.displayName).takeIf { ext ->
            ext.isNotEmpty() && ext.all { char -> char.isLetterOrDigit() }
        }
        val folder = File(context.cacheDir, SHARED_CACHE_DIR)
        if (!folder.exists() && !folder.mkdirs()) return null
        val file = try {
            File.createTempFile("shared_", extension?.let { ".$it" }.orEmpty(), folder)
        } catch (_: Throwable) {
            return null
        }
        return try {
            val source = context.contentResolver.openInputStream(input.uri)
                ?: throw java.io.IOException("Could not open shared file.")
            source.use { inputStream ->
                file.outputStream().use { outputStream ->
                    val buffer = ByteArray(256 * 1024)
                    while (true) {
                        val read = inputStream.read(buffer)
                        if (read < 0) break
                        outputStream.write(buffer, 0, read)
                    }
                }
            }
            input.copy(
                uri = Uri.fromFile(file),
                docId = null,
                sizeBytes = file.length().takeIf { it > 0L } ?: input.sizeBytes,
                localPath = file.absolutePath
            )
        } catch (_: Throwable) {
            file.delete()
            null
        }
    }

    fun deleteCachedInput(input: InputFile) {
        val path = input.localPath ?: return
        try {
            File(path).delete()
        } catch (_: Throwable) {
            // The cache file may already be deleted.
        }
    }

    fun snapshotDestination(context: Context, folder: DestinationFolder): DestinationSnapshot {
        return when (folder) {
            is DestinationFolder.Saf -> {
                val children = listChildren(context.contentResolver, folder.treeUri, folder.docId)
                DestinationSnapshot(
                    existingNames = children.map { it.displayName }.toSet(),
                    childDocIds = children.map { it.docId }.toSet()
                )
            }
            is DestinationFolder.MediaStore -> mediaStoreSnapshot(context, folder)
        }
    }

    fun createOutputDocument(
        context: Context,
        folder: DestinationFolder,
        displayName: String,
        mimeType: String
    ): Uri? {
        return try {
            when (folder) {
                is DestinationFolder.Saf -> DocumentsContract.createDocument(
                    context.contentResolver,
                    folder.documentUri,
                    mimeType,
                    displayName
                )
                is DestinationFolder.MediaStore -> createMediaStoreDocument(
                    context,
                    folder,
                    displayName,
                    mimeType
                )
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun finalizeOutputDocument(context: Context, documentUri: Uri) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        if (documentUri.authority != MediaStore.AUTHORITY) return
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.IS_PENDING, 0)
        }
        val updated = context.contentResolver.update(documentUri, values, null, null)
        if (updated <= 0) {
            throw java.io.IOException("Could not finalize the output file.")
        }
    }

    fun deleteDocument(context: Context, documentUri: Uri) {
        try {
            if (documentUri.authority == MediaStore.AUTHORITY) {
                context.contentResolver.delete(documentUri, null, null)
            } else {
                DocumentsContract.deleteDocument(context.contentResolver, documentUri)
            }
        } catch (_: Throwable) {
            // The document may already be gone or the provider may deny delete.
        }
    }

    private fun normalizedMediaStorePath(path: String): Pair<String, String> {
        val trimmed = path.trim().trim('/')
        return "$trimmed/" to trimmed
    }

    private fun mediaStoreSnapshot(
        context: Context,
        folder: DestinationFolder.MediaStore
    ): DestinationSnapshot {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return DestinationSnapshot()
        val names = mutableSetOf<String>()
        try {
            val (withSlash, withoutSlash) = normalizedMediaStorePath(folder.relativePath)
            val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Downloads._ID,
                MediaStore.Downloads.DISPLAY_NAME
            )
            val selection = "(${MediaStore.Downloads.RELATIVE_PATH} = ? OR ${MediaStore.Downloads.RELATIVE_PATH} = ?)"
            context.contentResolver.query(
                collection,
                projection,
                selection,
                arrayOf(withSlash, withoutSlash),
                null
            )?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(MediaStore.Downloads.DISPLAY_NAME)
                if (nameIndex >= 0) {
                    while (cursor.moveToNext()) {
                        if (!cursor.isNull(nameIndex)) {
                            cursor.getString(nameIndex)?.let { names += it }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // The media store may not be available.
        }
        return DestinationSnapshot(existingNames = names)
    }

    private fun createMediaStoreDocument(
        context: Context,
        folder: DestinationFolder.MediaStore,
        displayName: String,
        mimeType: String
    ): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val (withSlash, _) = normalizedMediaStorePath(folder.relativePath)
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, displayName)
            put(MediaStore.Downloads.MIME_TYPE, mimeType)
            put(MediaStore.Downloads.RELATIVE_PATH, withSlash)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        return context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
    }

    private fun listChildren(resolver: ContentResolver, treeUri: Uri, parentDocId: String): List<FolderChild> {
        val result = mutableListOf<FolderChild>()
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE
        )
        try {
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)
                val sizeIndex = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                if (idIndex < 0 || nameIndex < 0) return emptyList()
                while (cursor.moveToNext()) {
                    if (cursor.isNull(idIndex) || cursor.isNull(nameIndex)) continue
                    val docId = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    val mimeType = if (mimeIndex >= 0 && !cursor.isNull(mimeIndex)) {
                        cursor.getString(mimeIndex)
                    } else {
                        null
                    }
                    val sizeBytes = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) {
                        cursor.getLong(sizeIndex)
                    } else {
                        null
                    }
                    result += FolderChild(
                        docId = docId,
                        uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId),
                        displayName = name,
                        mimeType = mimeType,
                        sizeBytes = sizeBytes,
                        isDirectory = mimeType == DocumentsContract.Document.MIME_TYPE_DIR
                    )
                }
            }
        } catch (_: Throwable) {
            return emptyList()
        }
        return result
    }

    private fun queryDisplayName(resolver: ContentResolver, uri: Uri): String? {
        var name: String? = null
        try {
            resolver.query(
                uri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val index = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (index >= 0 && !cursor.isNull(index)) {
                        name = cursor.getString(index)
                    }
                }
            }
        } catch (_: Throwable) {
            return null
        }
        return name
    }
}
