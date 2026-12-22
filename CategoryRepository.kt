package com.livemanager.app

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import java.time.Instant
import java.util.UUID

data class Category(
    val id: String,
    val name: String,
    val description: String?,
    val color: String?
)

/** Data access for user-managed categories. Categories are archived, not hard-deleted. */
class CategoryRepository(private val helper: LiveManagerDatabase) {

    fun create(name: String, description: String? = null, color: String? = null): String {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "اسم التصنيف مطلوب" }
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("name", cleanName)
            put("description", description?.trim()?.takeIf(String::isNotEmpty))
            put("color", color)
        }
        helper.writableDatabase.insertOrThrow("categories", null, values)
        return id
    }

    fun listActive(): List<Category> = readCategories(
        helper.readableDatabase,
        "is_archived = 0",
        null
    )

    fun rename(id: String, name: String): Boolean {
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "اسم التصنيف مطلوب" }
        val values = ContentValues().apply {
            put("name", cleanName)
            put("updated_at", Instant.now().toString())
        }
        return helper.writableDatabase.update(
            "categories", values, "id = ? AND is_archived = 0", arrayOf(id)
        ) == 1
    }

    fun archive(id: String): Boolean {
        val values = ContentValues().apply {
            put("is_archived", 1)
            put("updated_at", Instant.now().toString())
        }
        return helper.writableDatabase.update(
            "categories", values, "id = ? AND is_archived = 0", arrayOf(id)
        ) == 1
    }

    private fun readCategories(
        database: SQLiteDatabase,
        selection: String,
        selectionArgs: Array<String>?
    ): List<Category> {
        val result = mutableListOf<Category>()
        database.query(
            "categories",
            arrayOf("id", "name", "description", "color"),
            selection,
            selectionArgs,
            null,
            null,
            "name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) {
                result += Category(
                    id = cursor.getString(0),
                    name = cursor.getString(1),
                    description = if (cursor.isNull(2)) null else cursor.getString(2),
                    color = if (cursor.isNull(3)) null else cursor.getString(3)
                )
            }
        }
        return result
    }
}
