package com.livemanager.app

import android.content.Context
import android.net.Uri
import android.database.sqlite.SQLiteDatabase
import java.io.File
import java.util.UUID

/**
 * Manual, offline SQLite backup and restore through a user-selected document URI.
 * Restores are validated before replacing the active database and keep a rollback copy
 * until SQLiteOpenHelper has successfully opened and migrated the restored file.
 */
class DatabaseBackupManager(
    private val context: Context,
    private val helper: LiveManagerDatabase
) {
    fun export(uri: Uri) {
        val database = helper.writableDatabase
        database.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { }
        helper.close()
        try {
            val source = context.getDatabasePath(DATABASE_NAME)
            require(source.isFile && source.length() > 0L) { "ملف قاعدة البيانات غير موجود" }
            val output = context.contentResolver.openOutputStream(uri, "wt")
                ?: error("تعذر إنشاء ملف النسخة الاحتياطية")
            source.inputStream().use { input -> output.use { input.copyTo(it) } }
        } finally {
            helper.writableDatabase
        }
    }

    fun restore(uri: Uri) {
        val incoming = File(context.cacheDir, "restore-${UUID.randomUUID()}.db")
        val rollback = File(context.cacheDir, "rollback-${UUID.randomUUID()}.db")
        var preserveRollback = false
        try {
            val input = context.contentResolver.openInputStream(uri) ?: error("تعذر قراءة ملف النسخة الاحتياطية")
            input.use { source -> incoming.outputStream().use { source.copyTo(it) } }
            validate(incoming)

            helper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { }
            helper.close()
            val target = context.getDatabasePath(DATABASE_NAME)
            require(target.isFile) { "قاعدة البيانات الحالية غير موجودة" }
            target.copyTo(rollback, overwrite = true)
            File(target.path + "-wal").delete()
            File(target.path + "-shm").delete()
            File(target.path + "-journal").delete()
            try {
                incoming.copyTo(target, overwrite = true)
                // Opening the helper also runs any supported upgrade migration.
                helper.writableDatabase
                rollback.delete()
            } catch (failure: Throwable) {
                helper.close()
                try {
                    rollback.copyTo(target, overwrite = true)
                    File(target.path + "-wal").delete()
                    File(target.path + "-shm").delete()
                    File(target.path + "-journal").delete()
                    helper.writableDatabase
                } catch (rollbackFailure: Throwable) {
                    preserveRollback = true
                    failure.addSuppressed(rollbackFailure)
                    throw IllegalStateException("تعذر الاستعادة التلقائية. احتُفظ بنسخة الاسترجاع في: ${rollback.absolutePath}", failure)
                }
                throw failure
            }
        } finally {
            incoming.delete()
            if (!preserveRollback) rollback.delete()
        }
    }

    private fun validate(file: File) {
        require(file.isFile && file.length() > 0L) { "الملف المحدد فارغ أو غير صالح" }
        val db = SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
        try {
            db.rawQuery("PRAGMA integrity_check", null).use {
                require(it.moveToFirst() && it.getString(0).equals("ok", true)) { "فشل فحص سلامة قاعدة البيانات" }
            }
            val version = db.rawQuery("PRAGMA user_version", null).use { if (it.moveToFirst()) it.getInt(0) else -1 }
            require(version in 1..SUPPORTED_DATABASE_VERSION) { "إصدار قاعدة البيانات غير مدعوم" }
            val ledgerVersion = db.rawQuery("SELECT COALESCE(MAX(version),0) FROM schema_migrations", null).use {
                if (it.moveToFirst()) it.getInt(0) else 0
            }
            require(ledgerVersion in 1..SUPPORTED_DATABASE_VERSION) { "سجل ترحيلات قاعدة البيانات غير مدعوم" }
            db.rawQuery("PRAGMA foreign_key_check", null).use {
                require(it.count == 0) { "تحتوي النسخة على ارتباطات قاعدة بيانات غير سليمة" }
            }
            listOf("categories", "daily_tasks", "schema_migrations").forEach { table ->
                db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use {
                    require(it.moveToFirst()) { "الملف المحدد ليس نسخة Live Manager صالحة" }
                }
            }
        } finally {
            db.close()
        }
    }

    private companion object {
        const val DATABASE_NAME = "live_manager.db"
        const val SUPPORTED_DATABASE_VERSION = 4
    }
}
