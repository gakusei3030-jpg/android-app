package com.livemanager.app

import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsProvider
import java.io.File

/** Debug-only DocumentsProvider used by instrumentation tests through real SAF APIs. */
class TestDocumentsProvider : DocumentsProvider() {
    companion object {
        const val AUTHORITY = "com.livemanager.test.documents"
        private const val ROOT_ID = "root"
        private val DEFAULT_DOCUMENT_COLUMNS = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_FLAGS,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED
        )
    }

    override fun onCreate(): Boolean {
        val appContext = requireNotNull(context)
        // The provider lives in the debug app (not the instrumentation APK), so it can
        // issue a genuine URI grant to the separate instrumentation package.
        appContext.grantUriPermission(
            "${appContext.packageName}.test",
            DocumentsContract.buildTreeDocumentUri(AUTHORITY, ROOT_ID),
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        )
        return true
    }

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val columns = projection ?: arrayOf(
            DocumentsContract.Root.COLUMN_ROOT_ID,
            DocumentsContract.Root.COLUMN_DOCUMENT_ID,
            DocumentsContract.Root.COLUMN_TITLE,
            DocumentsContract.Root.COLUMN_FLAGS,
            DocumentsContract.Root.COLUMN_MIME_TYPES
        )
        return MatrixCursor(columns).apply {
            val row = newRow()
            columns.forEach { column ->
                row.add(
                    when (column) {
                        DocumentsContract.Root.COLUMN_ROOT_ID -> ROOT_ID
                        DocumentsContract.Root.COLUMN_DOCUMENT_ID -> ROOT_ID
                        DocumentsContract.Root.COLUMN_TITLE -> "Test documents"
                        DocumentsContract.Root.COLUMN_FLAGS -> DocumentsContract.Root.FLAG_SUPPORTS_CREATE
                        DocumentsContract.Root.COLUMN_MIME_TYPES -> "*/*"
                        else -> null
                    }
                )
            }
        }
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        documentCursor(documentId, projection)

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        require(parentDocumentId == ROOT_ID)
        val columns = projection ?: DEFAULT_DOCUMENT_COLUMNS
        val cursor = MatrixCursor(columns)
        directory().listFiles()?.sortedBy { it.name }?.forEach { file ->
            addDocumentRow(cursor, columns, file)
        }
        return cursor
    }

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        require(parentDocumentId == ROOT_ID)
        val safeName = displayName.replace('/', '_').ifBlank { "document" }
        val file = File(directory(), safeName)
        check(file.createNewFile() || file.isFile)
        return file.name
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        require(documentId != ROOT_ID)
        return ParcelFileDescriptor.open(
            File(directory(), documentId),
            ParcelFileDescriptor.parseMode(mode)
        )
    }

    override fun deleteDocument(documentId: String) {
        require(documentId != ROOT_ID)
        check(File(directory(), documentId).delete())
    }

    override fun renameDocument(documentId: String, displayName: String): String {
        require(documentId != ROOT_ID)
        val source = File(directory(), documentId)
        val target = File(directory(), displayName.replace('/', '_'))
        check(source.renameTo(target))
        return target.name
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        parentDocumentId == ROOT_ID && documentId != ROOT_ID

    private fun documentCursor(documentId: String, projection: Array<out String>?): Cursor {
        val columns = projection ?: DEFAULT_DOCUMENT_COLUMNS
        val cursor = MatrixCursor(columns)
        if (documentId == ROOT_ID) {
            cursor.addRow(columns.map { column ->
                when (column) {
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID -> ROOT_ID
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME -> "Test documents"
                    DocumentsContract.Document.COLUMN_MIME_TYPE -> DocumentsContract.Document.MIME_TYPE_DIR
                    DocumentsContract.Document.COLUMN_FLAGS -> DocumentsContract.Document.FLAG_DIR_SUPPORTS_CREATE
                    DocumentsContract.Document.COLUMN_SIZE -> 0L
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED -> 0L
                    else -> null
                }
            })
        } else {
            val file = File(directory(), documentId)
            if (file.exists()) addDocumentRow(cursor, columns, file)
        }
        return cursor
    }

    private fun addDocumentRow(cursor: MatrixCursor, columns: Array<out String>, file: File) {
        cursor.addRow(columns.map { column ->
            when (column) {
                DocumentsContract.Document.COLUMN_DOCUMENT_ID -> file.name
                DocumentsContract.Document.COLUMN_DISPLAY_NAME -> file.name
                DocumentsContract.Document.COLUMN_MIME_TYPE ->
                    if (file.isDirectory) DocumentsContract.Document.MIME_TYPE_DIR else "text/markdown"
                DocumentsContract.Document.COLUMN_FLAGS ->
                    DocumentsContract.Document.FLAG_SUPPORTS_WRITE or
                        DocumentsContract.Document.FLAG_SUPPORTS_DELETE or
                        DocumentsContract.Document.FLAG_SUPPORTS_RENAME
                DocumentsContract.Document.COLUMN_SIZE -> file.length()
                DocumentsContract.Document.COLUMN_LAST_MODIFIED -> file.lastModified()
                else -> null
            }
        })
    }

    private fun directory(): File =
        File(requireNotNull(context).cacheDir, "test-documents").apply { mkdirs() }
}
