package com.livemanager.app

/**
 * Splits a SQL script only at statement terminators, not at semicolons inside
 * quoted values or SQL comments. Android SQLiteDatabase.execSQL accepts one
 * statement at a time, so a plain String.split(';') is not safe for scripts.
 */
internal fun splitSqlStatements(script: String): List<String> {
    val statements = mutableListOf<String>()
    val current = StringBuilder()
    var index = 0
    var quote: Char? = null
    var lineComment = false
    var blockComment = false

    while (index < script.length) {
        val ch = script[index]
        val next = script.getOrNull(index + 1)

        when {
            lineComment -> {
                current.append(ch)
                if (ch == '\\n') lineComment = false
                index++
            }
            blockComment -> {
                current.append(ch)
                if (ch == '*' && next == '/') {
                    current.append('/')
                    index += 2
                    blockComment = false
                } else index++
            }
            quote != null -> {
                current.append(ch)
                if (ch == quote) {
                    if (next == quote) {
                        current.append(next)
                        index += 2
                    } else {
                        quote = null
                        index++
                    }
                } else index++
            }
            ch == '-' && next == '-' -> {
                current.append("--")
                index += 2
                lineComment = true
            }
            ch == '/' && next == '*' -> {
                current.append("/*")
                index += 2
                blockComment = true
            }
            ch == '\'' || ch == '"' || ch == '`' -> {
                quote = ch
                current.append(ch)
                index++
            }
            ch == '[' -> {
                // SQLite's bracket-quoted identifiers end at the next closing bracket.
                quote = ']'
                current.append(ch)
                index++
            }
            ch == ';' -> {
                val statement = current.toString().trim()
                if (statement.isNotEmpty()) statements += statement
                current.setLength(0)
                index++
            }
            else -> {
                current.append(ch)
                index++
            }
        }
    }

    val trailing = current.toString().trim()
    if (trailing.isNotEmpty()) statements += trailing
    return statements
}

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local SQLite bootstrap. Upgrades are additive so existing offline records are preserved. */
class LiveManagerDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        executeScript(db, readAsset("schema.sql"))
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // SQLite's user_version and our migration ledger may disagree in interim installs.
        // Re-run additive migration scripts and skip only ALTERs whose columns already exist.
        if (oldVersion < 2 && newVersion >= 2) executeMigration(db, readAsset("migrations/002_execution.sql"))
        if (oldVersion < 3 && newVersion >= 3) executeMigration(db, readAsset("migrations/003_planning_journal.sql"))
        if (oldVersion < 4 && newVersion >= 4) executeMigration(db, readAsset("migrations/004_knowledge.sql"))
        if (newVersion > DATABASE_VERSION) error("No safe migration registered to database version $newVersion")
    }

    private fun executeMigration(db: SQLiteDatabase, script: String) {
        splitSqlStatements(script).forEach { statement ->
            val alter = Regex("(?i)^ALTER\\s+TABLE\\s+(\\w+)\\s+ADD\\s+COLUMN\\s+(\\w+)").find(statement)
            if (alter == null || !hasColumn(db, alter.groupValues[1], alter.groupValues[2])) {
                try {
                    db.execSQL(statement)
                } catch (failure: Throwable) {
                    throw IllegalStateException("Database migration SQL failed: ${statement.take(240)}", failure)
                }
            }
        }
    }

    private fun hasColumn(db: SQLiteDatabase, table: String, column: String): Boolean =
        db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) if (cursor.getString(nameIndex).equals(column, ignoreCase = true)) return@use true
            false
        }

    internal fun readAsset(path: String): String =
        appContext.assets.open(path).bufferedReader().use { it.readText() }

    private fun executeScript(db: SQLiteDatabase, script: String) {
        splitSqlStatements(script)
            // Foreign keys are enabled in onConfigure, before SQLiteOpenHelper opens
            // its creation transaction. Executing this PRAGMA inside onCreate's
            // transaction is invalid on Android SQLite.
            .filterNot { it.startsWith("PRAGMA foreign_keys", ignoreCase = true) }
            .forEach { statement ->
                try {
                    db.execSQL(statement)
                } catch (failure: Throwable) {
                    throw IllegalStateException("Database schema SQL failed: ${statement.take(240)}", failure)
                }
            }
    }

    private companion object {
        const val DATABASE_NAME = "live_manager.db"
        const val DATABASE_VERSION = 4
    }
}
