package com.livemanager.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Local-only database bootstrap. Schema migrations must be additive to protect user data. */
class LiveManagerDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.setForeignKeyConstraintsEnabled(true)
    }

    override fun onCreate(db: SQLiteDatabase) {
        val sql = contextAssetsSchema()
        sql.split(';')
            .map(String::trim)
            .filter(String::isNotEmpty)
            .forEach(db::execSQL)
        db.execSQL("INSERT OR IGNORE INTO schema_migrations(version) VALUES (?)", arrayOf<Any?>(1))
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Never drop or recreate tables automatically. Add explicit migrations before bumping DB version.
        error("No safe migration registered from database version $oldVersion to $newVersion")
    }

    private fun contextAssetsSchema(): String = appContext.assets.open("schema.sql").bufferedReader().use { it.readText() }

    private companion object {
        const val DATABASE_NAME = "live_manager.db"
        const val DATABASE_VERSION = 1
    }
}
