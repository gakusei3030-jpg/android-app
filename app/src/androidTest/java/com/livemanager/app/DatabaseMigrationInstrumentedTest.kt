package com.livemanager.app

import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import java.io.File
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationInstrumentedTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun sqlScriptSplitterDoesNotSplitCommentsOrQuotedValues() {
        val statements = splitSqlStatements(
            """
            -- A comment; the semicolon belongs to the comment.
            CREATE TABLE parser_test (value TEXT);
            INSERT INTO parser_test(value) VALUES('left;right');
            /* A block; comment */ SELECT value FROM parser_test;
            """.trimIndent()
        )
        assertEquals(3, statements.size)
        assertTrue(statements[0].contains("CREATE TABLE parser_test"))
        assertTrue(statements[1].contains("'left;right'"))
        assertTrue(statements[2].contains("SELECT value FROM parser_test"))
    }

    @Test
    fun freshInstallCreatesV4SchemaAndValidForeignKeys() {
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        val db = helper.writableDatabase
        try {
            assertTableExists(db, "daily_tasks")
            assertTableExists(db, "journal_entries")
            assertTableExists(db, "knowledge_pages")
            assertTableExists(db, "knowledge_entity_links")
            assertTableExists(db, "journal_sync_files")
            db.rawQuery("SELECT MAX(version) FROM schema_migrations", null).use {
                assertTrue(it.moveToFirst())
                assertEquals(4, it.getInt(0))
            }
            db.rawQuery("PRAGMA foreign_key_check", null).use { assertEquals(0, it.count) }
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
        }
    }

    @Test
    fun upgradingV3DatabasePreservesTasksAndJournalLinks() {
        context.deleteDatabase("live_manager.db")
        val file = context.getDatabasePath("live_manager.db")
        file.parentFile?.mkdirs()
        val old = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            old.setForeignKeyConstraintsEnabled(true)
            listOf(
                "migrations/001_initial.sql",
                "migrations/002_execution.sql",
                "migrations/003_planning_journal.sql"
            ).forEach { asset ->
                val sql = context.assets.open(asset).bufferedReader().use { it.readText() }
                splitSqlStatements(sql)
                    .filterNot { it.startsWith("PRAGMA foreign_keys", ignoreCase = true) }
                    .forEach(old::execSQL)
            }
            old.execSQL("INSERT INTO projects(id,name) VALUES('project-v3','مشروع قديم')")
            old.execSQL("INSERT INTO task_templates(id,project_id,name) VALUES('template-v3','project-v3','قالب قديم')")
            old.execSQL("INSERT INTO daily_tasks(id,template_id,project_id,day,name_snapshot,tracking_type,status) VALUES('task-v3','template-v3','project-v3','2026-12-20','سجل قديم','boolean','completed')")
            old.execSQL("INSERT INTO journal_entries(id,title,body_markdown,entry_date,project_id,task_template_id,daily_task_id) VALUES('journal-v3','يومية قديمة','نص محفوظ','2026-12-20','project-v3','template-v3','task-v3')")
            old.version = 3
        } finally {
            old.close()
        }

        val helper = LiveManagerDatabase(context)
        val upgraded = helper.writableDatabase
        try {
            upgraded.rawQuery("SELECT name_snapshot,status FROM daily_tasks WHERE id='task-v3'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("سجل قديم", it.getString(0))
                assertEquals("completed", it.getString(1))
            }
            upgraded.rawQuery("SELECT title,body_markdown,project_id,task_template_id,daily_task_id FROM journal_entries WHERE id='journal-v3'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("يومية قديمة", it.getString(0))
                assertEquals("نص محفوظ", it.getString(1))
                assertEquals("project-v3", it.getString(2))
                assertEquals("template-v3", it.getString(3))
                assertEquals("task-v3", it.getString(4))
            }
            assertTableExists(upgraded, "knowledge_pages")
            assertTableExists(upgraded, "knowledge_entity_links")
            assertTableExists(upgraded, "journal_sync_files")
            upgraded.rawQuery("PRAGMA foreign_key_check", null).use { assertEquals(0, it.count) }
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
        }
    }


    @Test
    fun planAndLinkedDailyTaskStatusesStayInSyncInBothDirections() {
        context.deleteDatabase("live_manager.db")
        val helper = LiveManagerDatabase(context)
        try {
            val projectId = ProjectRepository(helper).create("Project for status sync")
            val planning = ProjectPlanningRepository(helper)
            val planId = planning.savePlan(projectId, "", "", "", "", "", "", "", "", null, null)
            val stageId = planning.addStage(planId, "Stage")
            val stepId = planning.addStep(stageId, "Step")
            val dailyTaskId = planning.addStepToDay(stepId, "2026-12-26")

            assertTrue(planning.markStep(stepId, "completed"))
            helper.readableDatabase.rawQuery(
                "SELECT status FROM daily_tasks WHERE id=?", arrayOf(dailyTaskId)
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("completed", it.getString(0))
            }

            assertTrue(DailyTaskRepository(helper).setStatus(dailyTaskId, "in_progress"))
            helper.readableDatabase.rawQuery(
                "SELECT status FROM plan_steps WHERE id=?", arrayOf(stepId)
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("in_progress", it.getString(0))
            }

            assertTrue(planning.markStep(stepId, "skipped"))
            helper.readableDatabase.rawQuery(
                "SELECT status FROM daily_tasks WHERE id=?", arrayOf(dailyTaskId)
            ).use {
                assertTrue(it.moveToFirst())
                assertEquals("skipped", it.getString(0))
            }
        } finally {
            helper.close()
            context.deleteDatabase("live_manager.db")
        }
    }

    @Test
    fun backupAndRestoreRoundTripRestoresTheSavedDatabase() {
        context.deleteDatabase("live_manager.db")
        val backup = File(context.cacheDir, "live-manager-instrumented-backup.db")
        val helper = LiveManagerDatabase(context)
        try {
            val db = helper.writableDatabase
            db.execSQL("INSERT INTO projects(id,name) VALUES('before-backup','مشروع محفوظ')")
            db.execSQL("INSERT INTO daily_tasks(id,project_id,day,name_snapshot,tracking_type,status) VALUES('task-before-backup','before-backup','2026-12-20','مهمة محفوظة','boolean','completed')")
            DatabaseBackupManager(context, helper).export(Uri.fromFile(backup))
            assertTrue(backup.isFile && backup.length() > 0L)

            helper.writableDatabase.execSQL("INSERT INTO projects(id,name) VALUES('after-backup','مشروع جديد')")
            DatabaseBackupManager(context, helper).restore(Uri.fromFile(backup))

            helper.readableDatabase.rawQuery("SELECT name_snapshot,status FROM daily_tasks WHERE id='task-before-backup'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("مهمة محفوظة", it.getString(0))
                assertEquals("completed", it.getString(1))
            }
            helper.readableDatabase.rawQuery("SELECT 1 FROM projects WHERE id='after-backup'", null).use {
                assertEquals(0, it.count)
            }
        } finally {
            helper.close()
            backup.delete()
            context.deleteDatabase("live_manager.db")
        }
    }



    @Test
    fun invalidBackupIsRejectedWithoutChangingCurrentDatabase() {
        context.deleteDatabase("live_manager.db")
        val invalid = File(context.cacheDir, "invalid-live-manager-backup.db")
        val helper = LiveManagerDatabase(context)
        try {
            helper.writableDatabase.execSQL("INSERT INTO projects(id,name) VALUES('keep-current','بيانات حالية')")
            invalid.writeText("not a sqlite database")
            val failure = runCatching { DatabaseBackupManager(context, helper).restore(Uri.fromFile(invalid)) }.exceptionOrNull()
            assertTrue("An invalid backup must be rejected", failure != null)
            helper.readableDatabase.rawQuery("SELECT name FROM projects WHERE id='keep-current'", null).use {
                assertTrue(it.moveToFirst())
                assertEquals("بيانات حالية", it.getString(0))
            }
        } finally {
            helper.close()
            invalid.delete()
            context.deleteDatabase("live_manager.db")
        }
    }


    private fun assertTableExists(db: SQLiteDatabase, table: String) {
        db.rawQuery("SELECT 1 FROM sqlite_master WHERE type='table' AND name=?", arrayOf(table)).use {
            assertTrue("Missing table: $table", it.moveToFirst())
        }
    }
}
