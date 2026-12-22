package com.livemanager.app

import android.content.ContentValues
import java.time.LocalDate
import java.time.Instant
import java.util.UUID

/** CRUD for the durable project library. Archiving keeps linked historical records intact. */
class ProjectRepository(private val helper: LiveManagerDatabase) {
    fun create(name: String, categoryId: String? = null, description: String? = null): String {
        val cleanName = requiredName(name)
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("category_id", categoryId)
            put("name", cleanName)
            put("description", description?.trim()?.takeIf(String::isNotEmpty))
        }
        helper.writableDatabase.insertOrThrow("projects", null, values)
        return id
    }

    fun listActive(): List<Project> {
        val result = mutableListOf<Project>()
        helper.readableDatabase.query(
            "projects", arrayOf("id", "category_id", "name", "description", "status"),
            "status != 'archived'", null, null, null, "name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) result += Project(
                id = cursor.getString(0),
                categoryId = if (cursor.isNull(1)) null else cursor.getString(1),
                name = cursor.getString(2),
                description = if (cursor.isNull(3)) null else cursor.getString(3),
                status = cursor.getString(4)
            )
        }
        return result
    }

    fun rename(id: String, name: String): Boolean {
        val values = ContentValues().apply {
            put("name", requiredName(name))
            put("updated_at", Instant.now().toString())
        }
        return helper.writableDatabase.update("projects", values, "id = ? AND status != 'archived'", arrayOf(id)) == 1
    }

    fun archive(id: String): Boolean {
        val values = ContentValues().apply {
            put("status", "archived")
            put("updated_at", Instant.now().toString())
        }
        return helper.writableDatabase.update("projects", values, "id = ? AND status != 'archived'", arrayOf(id)) == 1
    }
}

data class Project(
    val id: String,
    val categoryId: String?,
    val name: String,
    val description: String?,
    val status: String
)

/** Reusable task definitions shown in the Library, never the daily execution record. */
class TaskTemplateRepository(private val helper: LiveManagerDatabase) {
    fun create(
        name: String,
        projectId: String? = null,
        description: String? = null,
        trackingType: String = "boolean",
        unit: String? = null,
        targetAmount: Double? = null
    ): String {
        val cleanName = requiredName(name)
        require(trackingType == "boolean" || trackingType == "quantity") { "نوع تتبع غير صالح" }
        if (trackingType == "quantity") {
            require(!unit.isNullOrBlank()) { "وحدة القياس مطلوبة للمهمة الكمية" }
            require(targetAmount != null && targetAmount >= 0) { "المقدار المستهدف مطلوب" }
        }
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("project_id", projectId)
            put("name", cleanName)
            put("description", description?.trim()?.takeIf(String::isNotEmpty))
            put("tracking_type", trackingType)
            put("unit", unit?.trim()?.takeIf(String::isNotEmpty))
            if (targetAmount == null) putNull("target_amount") else put("target_amount", targetAmount)
        }
        helper.writableDatabase.insertOrThrow("task_templates", null, values)
        return id
    }

    fun listActive(): List<TaskTemplate> {
        val result = mutableListOf<TaskTemplate>()
        helper.readableDatabase.query(
            "task_templates",
            arrayOf("id", "project_id", "name", "description", "tracking_type", "unit", "target_amount"),
            "is_active = 1", null, null, null, "name COLLATE NOCASE ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) result += TaskTemplate(
                id = cursor.getString(0),
                projectId = if (cursor.isNull(1)) null else cursor.getString(1),
                name = cursor.getString(2),
                description = if (cursor.isNull(3)) null else cursor.getString(3),
                trackingType = cursor.getString(4),
                unit = if (cursor.isNull(5)) null else cursor.getString(5),
                targetAmount = if (cursor.isNull(6)) null else cursor.getDouble(6)
            )
        }
        return result
    }

    fun archive(id: String): Boolean {
        val values = ContentValues().apply { put("is_active", 0) }
        return helper.writableDatabase.update("task_templates", values, "id = ? AND is_active = 1", arrayOf(id)) == 1
    }
}

data class TaskTemplate(
    val id: String,
    val projectId: String?,
    val name: String,
    val description: String?,
    val trackingType: String,
    val unit: String?,
    val targetAmount: Double?
)

data class DailyTask(
    val id: String,
    val templateId: String?,
    val projectId: String?,
    val day: String,
    val name: String,
    val description: String?,
    val trackingType: String,
    val unit: String?,
    val targetAmount: Double?,
    val actualAmount: Double,
    val status: String,
    val notes: String?
)

/** Daily execution copies are snapshots; changing library definitions cannot rewrite history. */
class DailyTaskRepository(private val helper: LiveManagerDatabase) {
    fun addFromTemplate(templateId: String, day: String): String {
        val cleanDay = validDay(day)
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val template = db.query(
                "task_templates",
                arrayOf("project_id", "name", "description", "tracking_type", "unit", "target_amount"),
                "id = ? AND is_active = 1", arrayOf(templateId), null, null, null
            ).use { cursor ->
                require(cursor.moveToFirst()) { "القالب غير موجود أو مؤرشف" }
                arrayOf(
                    if (cursor.isNull(0)) null else cursor.getString(0), cursor.getString(1),
                    if (cursor.isNull(2)) null else cursor.getString(2), cursor.getString(3),
                    if (cursor.isNull(4)) null else cursor.getString(4),
                    if (cursor.isNull(5)) null else cursor.getDouble(5)
                )
            }
            val id = UUID.randomUUID().toString()
            val order = db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM daily_tasks WHERE day = ?", arrayOf(cleanDay))
                .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
            val values = ContentValues().apply {
                put("id", id); put("template_id", templateId); put("project_id", template[0] as String?)
                put("day", cleanDay); put("name_snapshot", template[1] as String)
                put("description_snapshot", template[2] as String?); put("tracking_type", template[3] as String)
                put("unit_snapshot", template[4] as String?)
                val target = template[5] as Double?
                if (target == null) putNull("target_amount") else put("target_amount", target)
                put("sort_order", order)
            }
            db.insertOrThrow("daily_tasks", null, values)
            db.rawQuery("SELECT id,name,sort_order FROM subtask_templates WHERE task_template_id=? ORDER BY sort_order,id", arrayOf(templateId)).use { cursor ->
                while (cursor.moveToNext()) db.insertOrThrow("subtasks", null, ContentValues().apply {
                    put("id", UUID.randomUUID().toString()); put("daily_task_id", id); put("name", cursor.getString(1))
                    put("sort_order", cursor.getInt(2)); put("template_subtask_id", cursor.getString(0))
                })
            }
            db.rawQuery("SELECT id,name,sort_order FROM side_task_templates WHERE task_template_id=? AND is_active=1 ORDER BY sort_order,id", arrayOf(templateId)).use { cursor ->
                while (cursor.moveToNext()) db.insertOrThrow("daily_side_tasks", null, ContentValues().apply {
                    put("id", UUID.randomUUID().toString()); put("daily_task_id", id); put("template_id", cursor.getString(0))
                    put("name_snapshot", cursor.getString(1)); put("sort_order", cursor.getInt(2))
                })
            }
            db.setTransactionSuccessful()
            return id
        } finally { db.endTransaction() }
    }

    fun addCustom(name: String, day: String, projectId: String? = null): String {
        val cleanName = requiredName(name)
        val cleanDay = validDay(day)
        val db = helper.writableDatabase
        val order = db.rawQuery("SELECT COALESCE(MAX(sort_order), -1) + 1 FROM daily_tasks WHERE day = ?", arrayOf(cleanDay))
            .use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
        val id = UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id)
            put("project_id", projectId)
            put("day", cleanDay)
            put("name_snapshot", cleanName)
            put("tracking_type", "boolean")
            put("sort_order", order)
        }
        db.insertOrThrow("daily_tasks", null, values)
        return id
    }

    fun listForDay(day: String): List<DailyTask> = readTasks("day = ?", arrayOf(validDay(day)))

    fun listHistoryDay(day: String): List<DailyTask> = readTasks("day = ?", arrayOf(validDay(day)))

    fun historyDays(beforeDay: String): List<String> {
        val result = mutableListOf<String>()
        helper.readableDatabase.rawQuery(
            "SELECT DISTINCT day FROM daily_tasks WHERE day < ? ORDER BY day DESC", arrayOf(validDay(beforeDay))
        ).use { cursor -> while (cursor.moveToNext()) result += cursor.getString(0) }
        return result
    }

    fun setStatus(id: String, status: String): Boolean {
        require(status in setOf("pending", "in_progress", "completed", "skipped")) { "حالة غير صالحة" }
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            val changed = db.update("daily_tasks", ContentValues().apply { put("status", status) }, "id = ?", arrayOf(id)) == 1
            if (!changed) return false
            db.rawQuery("SELECT plan_step_id FROM daily_tasks WHERE id=?", arrayOf(id)).use { c ->
                if (c.moveToFirst() && !c.isNull(0)) {
                    val stepId = c.getString(0)
                    val aggregate = db.rawQuery(
                        "SELECT CASE WHEN SUM(CASE WHEN status='completed' THEN 1 ELSE 0 END)>0 THEN 'completed' " +
                            "WHEN SUM(CASE WHEN status='in_progress' THEN 1 ELSE 0 END)>0 THEN 'in_progress' " +
                            "WHEN SUM(CASE WHEN status='skipped' THEN 1 ELSE 0 END)=COUNT(*) THEN 'skipped' ELSE 'pending' END " +
                            "FROM daily_tasks WHERE plan_step_id=?", arrayOf(stepId)
                    ).use { it.moveToFirst(); it.getString(0) }
                    db.update("plan_steps", ContentValues().apply { put("status", aggregate) }, "id=?", arrayOf(stepId))
                }
            }
            db.setTransactionSuccessful()
            return true
        } finally { db.endTransaction() }
    }

    private fun readTasks(selection: String, args: Array<String>): List<DailyTask> {
        val result = mutableListOf<DailyTask>()
        helper.readableDatabase.query(
            "daily_tasks",
            arrayOf("id", "template_id", "project_id", "day", "name_snapshot", "description_snapshot",
                "tracking_type", "unit_snapshot", "target_amount", "actual_amount", "status", "notes"),
            selection, args, null, null, "sort_order ASC, created_at ASC"
        ).use { cursor ->
            while (cursor.moveToNext()) result += DailyTask(
                id = cursor.getString(0),
                templateId = if (cursor.isNull(1)) null else cursor.getString(1),
                projectId = if (cursor.isNull(2)) null else cursor.getString(2),
                day = cursor.getString(3),
                name = cursor.getString(4),
                description = if (cursor.isNull(5)) null else cursor.getString(5),
                trackingType = cursor.getString(6),
                unit = if (cursor.isNull(7)) null else cursor.getString(7),
                targetAmount = if (cursor.isNull(8)) null else cursor.getDouble(8),
                actualAmount = cursor.getDouble(9),
                status = cursor.getString(10),
                notes = if (cursor.isNull(11)) null else cursor.getString(11)
            )
        }
        return result
    }
}

private fun requiredName(name: String): String = name.trim().also {
    require(it.isNotEmpty()) { "الاسم مطلوب" }
}

private fun validDay(day: String): String = LocalDate.parse(day).toString()
