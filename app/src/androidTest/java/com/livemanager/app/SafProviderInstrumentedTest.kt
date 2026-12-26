package com.livemanager.app

import android.net.Uri
import android.content.Intent
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SafProviderInstrumentedTest {
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val context get() = instrumentation.targetContext
    private val treeUri: Uri
        get() = DocumentsContract.buildTreeDocumentUri(TestDocumentsProvider.AUTHORITY, "root")

    @Test
    fun markdownSyncRejectsMissingPersistedFolderPermission() {
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        try {
            val sync = MarkdownFolderSync(context, helper, JournalRepository(helper)) { false }
            val failure = runCatching { sync.sync(treeUri) }.exceptionOrNull()
            assertNotNull(failure)
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
        }
    }

    @Test
    fun backupExportAndRestoreWorkThroughDocumentProviderUri() {
        clearDocuments()
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        try {
            helper.writableDatabase.execSQL("INSERT INTO projects(id,name) VALUES('saf-project','Before backup')")
            val root = DocumentFile.fromTreeUri(context, treeUri)
            assertNotNull(root)
            val backup = requireNotNull(root).createFile("application/octet-stream", "backup.db")
            assertNotNull(backup)
            val manager = DatabaseBackupManager(context, helper)
            manager.export(requireNotNull(backup).uri)

            helper.writableDatabase.execSQL("INSERT INTO projects(id,name) VALUES('saf-after','After backup')")
            manager.restore(backup.uri)

            helper.readableDatabase.rawQuery("SELECT name FROM projects WHERE id='saf-project'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("Before backup", it.getString(0))
            }
            helper.readableDatabase.rawQuery("SELECT 1 FROM projects WHERE id='saf-after'", null).use {
                assertEquals(0, it.count)
            }
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
            clearDocuments()
        }
    }

    @Test
    fun renamedAndDeletedManagedFilesAreReportedWithoutDeletingJournalEntries() {
        clearDocuments()
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        try {
            val journal = JournalRepository(helper)
            val entryId = journal.save("Keep this entry", "The content must survive a file rename.")
            val sync = MarkdownFolderSync(context, helper, journal) { true }
            assertEquals(1, sync.sync(treeUri).exported)

            val root = requireNotNull(DocumentFile.fromTreeUri(context, treeUri))
            val managed = requireNotNull(root.findFile("live-manager-$entryId.md"))
            assertTrue(managed.renameTo("renamed-by-user.md"))
            val renamed = requireNotNull(root.findFile("renamed-by-user.md"))
            val afterRename = sync.sync(treeUri)
            assertTrue(afterRename.missingFiles.contains("live-manager-$entryId.md"))
            assertEquals(1, afterRename.imported)
            assertEquals("Keep this entry", journal.get(entryId)?.title)

            assertTrue(renamed.delete())
            val afterDelete = sync.sync(treeUri)
            assertTrue(afterDelete.missingFiles.isNotEmpty())
            assertEquals("Keep this entry", journal.get(entryId)?.title)
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
            clearDocuments()
        }
    }

    @Test
    fun markdownSyncImportsExportsAndReportsExternalChangesThroughDocumentProvider() {
        clearDocuments()
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        try {
            val journal = JournalRepository(helper)
            val entryId = journal.save("Initial title", "Initial body")
            val sync = MarkdownFolderSync(context, helper, journal) { true }

            val first = sync.sync(treeUri)
            assertEquals(1, first.exported)
            val root = requireNotNull(DocumentFile.fromTreeUri(context, treeUri))
            val exported = requireNotNull(root.findFile("live-manager-$entryId.md"))
            val externalEdit = "# External title\n\nExternal body"
            context.contentResolver.openOutputStream(exported.uri, "wt")!!.use {
                it.write(externalEdit.toByteArray(Charsets.UTF_8))
            }

            val imported = sync.sync(treeUri)
            assertEquals(1, imported.updatedFromFiles)
            assertEquals("External title", journal.get(entryId)?.title)
            assertEquals("External body", journal.get(entryId)?.markdown)

            journal.save("Local title", "Local body", entryId)
            val exportedAgain = sync.sync(treeUri)
            assertEquals(1, exportedAgain.exported)
            val contents = context.contentResolver.openInputStream(exported.uri)!!.bufferedReader().use { it.readText() }
            assertEquals("# Local title\n\nLocal body", contents)
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
            clearDocuments()
        }
    }

    private fun clearDocuments() {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        val testPackage = instrumentation.context.packageName
        instrumentation.context.grantUriPermission(testPackage, treeUri, flags)
        instrumentation.context.grantUriPermission(context.packageName, treeUri, flags)
        val root = DocumentFile.fromTreeUri(context, treeUri) ?: return
        root.listFiles().forEach { it.delete() }
    }
}
