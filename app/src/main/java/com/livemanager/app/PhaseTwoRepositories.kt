package com.livemanager.app

import android.content.ContentValues
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Phase 2 operations for daily execution; all data stays in the local SQLite database. */
class ExecutionRepository(private val helper: LiveManagerDatabase) {
    fun setSchedule(taskId: String, start: String?, end: String?) {
        val cleanStart = start?.trim()?.takeIf(String::isNotEmpty)?.let(::validTime)
        val cleanEnd = end?.trim()?.takeIf(String::isNotEmpty)?.let(::validTime)
        require(cleanStart == null || cleanEnd == null || cleanEnd >= cleanStart) { "وقت النهاية يجب أن يأتي بعد البداية" }
        val values = ContentValues().apply {
            if (cleanStart == null) putNull("planned_start") else put("planned_start", cleanStart)
            if (cleanEnd == null) putNull("planned_end") else put("planned_end", cleanEnd)
        }
        check(helper.writableDatabase.update("daily_tasks", values, "id = ?", arrayOf(taskId)) == 1) { "المهمة غير موجودة" }
    }

    fun setAutoCompleteQuantitative(enabled: Boolean) {
        helper.writableDatabase.insertWithOnConflict("app_settings", null, ContentValues().apply {
            put("key", "auto_complete_quantitative"); put("value", if (enabled) "1" else "0")
        }, android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun updateQuantity(taskId: String, amount: Double): Boolean {
        require(amount >= 0.0) { "الكمية لا يمكن أن تكون سالبة" }
        val db = helper.writableDatabase
        val target = db.rawQuery("SELECT target_amount FROM daily_tasks WHERE id = ? AND tracking_type = 'quantity'", arrayOf(taskId)).use {
            require(it.moveToFirst()) { "المهمة الكمية غير موجودة" }
            if (it.isNull(0)) null else it.getDouble(0)
        }
        val auto = db.rawQuery("SELECT value FROM app_settings WHERE key = 'auto_complete_quantitative'", null).use { it.moveToFirst() && it.getString(0) == "1" }
        val status = if (auto && target != null && amount >= target) "completed" else if (amount > 0) "in_progress" else "pending"
        return db.update("daily_tasks", ContentValues().apply { put("actual_amount", amount); put("status", status) }, "id = ?", arrayOf(taskId)) == 1
    }

    fun setSubtaskTemplate(taskTemplateId: String, name: String): String {
        val clean = requiredExecutionName(name)
        val db = helper.writableDatabase
        val order = db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM subtask_templates WHERE task_template_id=?", arrayOf(taskTemplateId)).use { it.moveToFirst(); it.getInt(0) }
        val id = UUID.randomUUID().toString()
        db.insertOrThrow("subtask_templates", null, ContentValues().apply { put("id", id); put("task_template_id", taskTemplateId); put("name", clean); put("sort_order", order) })
        return id
    }

    fun addSubtask(dailyTaskId: String, name: String): String {
        val db = helper.writableDatabase
        val id = UUID.randomUUID().toString()
        val order = db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM subtasks WHERE daily_task_id=?", arrayOf(dailyTaskId)).use { it.moveToFirst(); it.getInt(0) }
        db.insertOrThrow("subtasks", null, ContentValues().apply { put("id", id); put("daily_task_id", dailyTaskId); put("name", requiredExecutionName(name)); put("sort_order", order) })
        return id
    }

    fun listSubtasks(dailyTaskId: String): List<Subtask> {
        val out = mutableListOf<Subtask>()
        helper.readableDatabase.query("subtasks", arrayOf("id", "name", "is_completed"), "daily_task_id=?", arrayOf(dailyTaskId), null, null, "sort_order, created_at").use { c ->
            while (c.moveToNext()) out += Subtask(c.getString(0), c.getString(1), c.getInt(2) != 0)
        }
        return out
    }

    fun setSubtaskCompleted(id: String, completed: Boolean) = helper.writableDatabase.update("subtasks", ContentValues().apply { put("is_completed", if (completed) 1 else 0) }, "id=?", arrayOf(id)) == 1

    fun addSideTaskTemplate(taskTemplateId: String, name: String): String {
        val id = UUID.randomUUID().toString()
        helper.writableDatabase.insertOrThrow("side_task_templates", null, ContentValues().apply {
            put("id", id); put("task_template_id", taskTemplateId); put("name", requiredExecutionName(name))
        })
        return id
    }

    fun addTemporarySideTask(dailyTaskId: String, name: String): String {
        val db = helper.writableDatabase
        val id = UUID.randomUUID().toString()
        val order = db.rawQuery("SELECT COALESCE(MAX(sort_order),-1)+1 FROM daily_side_tasks WHERE daily_task_id=?", arrayOf(dailyTaskId)).use { it.moveToFirst(); it.getInt(0) }
        db.insertOrThrow("daily_side_tasks", null, ContentValues().apply {
            put("id", id); put("daily_task_id", dailyTaskId); put("name_snapshot", requiredExecutionName(name)); put("is_temporary", 1); put("sort_order", order)
        })
        return id
    }

    fun listSideTasks(dailyTaskId: String): List<SideTask> {
        val out = mutableListOf<SideTask>()
        helper.readableDatabase.query("daily_side_tasks", arrayOf("id", "name_snapshot", "status", "is_temporary"), "daily_task_id=?", arrayOf(dailyTaskId), null, null, "sort_order, created_at").use { c ->
            while (c.moveToNext()) out += SideTask(c.getString(0), c.getString(1), c.getString(2), c.getInt(3) != 0)
        }
        return out
    }

    fun setSideTaskStatus(id: String, status: String): Boolean {
        require(status in setOf("pending", "in_progress", "completed", "skipped"))
        return helper.writableDatabase.update("daily_side_tasks", ContentValues().apply { put("status", status) }, "id=?", arrayOf(id)) == 1
    }

    fun setRecurrence(templateId: String, frequency: String, interval: Int = 1, weekdays: Set<Int> = emptySet(), start: String = LocalDate.now().toString(), end: String? = null): String {
        require(frequency in setOf("daily", "workdays", "weekly", "monthly", "every_n_days", "every_n_weeks", "every_n_months"))
        require(interval >= 1 && (weekdays.isEmpty() || weekdays.all { it in 1..7 }))
        val startDate = LocalDate.parse(start)
        val endDate = end?.let(LocalDate::parse)
        require(endDate == null || !endDate.isBefore(startDate))
        val db = helper.writableDatabase
        val existing = db.rawQuery("SELECT id FROM recurrence_rules WHERE template_id=?", arrayOf(templateId)).use { if (it.moveToFirst()) it.getString(0) else null }
        val id = existing ?: UUID.randomUUID().toString()
        val values = ContentValues().apply {
            put("id", id); put("template_id", templateId); put("frequency", frequency); put("interval_count", interval)
            val weekdayText = weekdays.sorted().joinToString(",")
            val weekdayValue: String? = if (weekdayText.isEmpty()) null else weekdayText
            put("weekdays", weekdayValue); put("start_date", startDate.toString())
            if (endDate == null) putNull("end_date") else put("end_date", endDate.toString()); put("is_active", 1)
        }
        // Update in place: REPLACE would delete the old row and cascade-delete its occurrence history.
        if (existing == null) db.insertOrThrow("recurrence_rules", null, values)
        else check(db.update("recurrence_rules", values, "id=?", arrayOf(id)) == 1)
        return id
    }

    fun disableRecurrence(templateId: String): Boolean = helper.writableDatabase.update("recurrence_rules", ContentValues().apply { put("is_active", 0) }, "template_id=?", arrayOf(templateId)) == 1

    /** Adds all due rules for a date once. Safe to call every time the Today screen opens. */
    fun materializeRecurringTasks(day: String): Int {
        val date = LocalDate.parse(day)
        val db = helper.writableDatabase
        var created = 0
        db.beginTransaction()
        try {
            db.rawQuery("SELECT r.id,r.template_id,r.frequency,r.interval_count,r.weekdays,r.start_date,r.end_date FROM recurrence_rules r JOIN task_templates t ON t.id=r.template_id WHERE t.is_active=1 AND r.is_active=1 AND r.start_date<=? AND (r.end_date IS NULL OR r.end_date>=?)", arrayOf(day, day)).use { c ->
                while (c.moveToNext()) {
                    val ruleId = c.getString(0); val templateId = c.getString(1); val frequency = c.getString(2)
                    val interval = c.getInt(3); val weekdays = c.getString(4)?.split(",")?.mapNotNull(String::toIntOrNull)?.toSet().orEmpty()
                    val start = LocalDate.parse(c.getString(5)); val end = if (c.isNull(6)) null else LocalDate.parse(c.getString(6))
                    if (!isDue(date, start, end, frequency, interval, weekdays)) continue
                    val exists = db.rawQuery("SELECT 1 FROM recurrence_occurrences WHERE rule_id=? AND day=?", arrayOf(ruleId, day)).use { it.moveToFirst() }
                    if (exists) continue
                    val taskId = DailyTaskRepository(helper).addFromTemplate(templateId, day)
                    db.insertOrThrow("recurrence_occurrences", null, ContentValues().apply { put("id", UUID.randomUUID().toString()); put("rule_id", ruleId); put("day", day); put("daily_task_id", taskId) })
                    created++
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
        return created
    }

    private fun isDue(date: LocalDate, start: LocalDate, end: LocalDate?, frequency: String, interval: Int, weekdays: Set<Int>): Boolean {
        if (date.isBefore(start) || (end != null && date.isAfter(end))) return false
        val days = ChronoUnit.DAYS.between(start, date)
        return when (frequency) {
            "daily" -> days % interval == 0L
            "workdays" -> if (weekdays.isEmpty()) date.dayOfWeek.value <= 5 else date.dayOfWeek.value in weekdays
            "weekly" -> {
                val selectedDays = if (weekdays.isEmpty()) setOf(start.dayOfWeek.value) else weekdays
                val startWeek = start.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                val currentWeek = date.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                date.dayOfWeek.value in selectedDays && ChronoUnit.WEEKS.between(startWeek, currentWeek) % interval == 0L
            }
            "monthly" -> {
                val targetDay = minOf(start.dayOfMonth, date.lengthOfMonth())
                date.dayOfMonth == targetDay && ChronoUnit.MONTHS.between(start.withDayOfMonth(1), date.withDayOfMonth(1)) % interval == 0L
            }
            "every_n_days" -> days % interval == 0L
            "every_n_weeks" -> days % (7L * interval) == 0L
            "every_n_months" -> {
                val targetDay = minOf(start.dayOfMonth, date.lengthOfMonth())
                date.dayOfMonth == targetDay && ChronoUnit.MONTHS.between(start.withDayOfMonth(1), date.withDayOfMonth(1)) % interval == 0L
            }
            else -> false
        }
    }

    fun startTimer(taskId: String): String {
        val id = UUID.randomUUID().toString()
        helper.writableDatabase.insertOrThrow("timer_sessions", null, ContentValues().apply { put("id", id); put("daily_task_id", taskId); put("started_at", java.time.Instant.now().toString()) })
        return id
    }

    fun stopTimer(taskId: String): Boolean {
        val now = java.time.Instant.now().toString()
        return helper.writableDatabase.update("timer_sessions", ContentValues().apply { put("ended_at", now) }, "daily_task_id=? AND ended_at IS NULL", arrayOf(taskId)) == 1
    }

    fun timerRunning(taskId: String): Boolean = helper.readableDatabase.rawQuery("SELECT 1 FROM timer_sessions WHERE daily_task_id=? AND ended_at IS NULL", arrayOf(taskId)).use { it.moveToFirst() }

    fun elapsedSeconds(taskId: String): Long {
        val now = java.time.Instant.now()
        var total = 0L
        helper.readableDatabase.query("timer_sessions", arrayOf("started_at", "ended_at"), "daily_task_id=?", arrayOf(taskId), null, null, null).use { c ->
            while (c.moveToNext()) {
                val start = java.time.Instant.parse(c.getString(0)); val end = if (c.isNull(1)) now else java.time.Instant.parse(c.getString(1))
                total += Duration.between(start, end).seconds.coerceAtLeast(0)
            }
        }
        return total
    }
}

data class Subtask(val id: String, val name: String, val completed: Boolean)
data class SideTask(val id: String, val name: String, val status: String, val temporary: Boolean)

private fun requiredExecutionName(name: String): String = name.trim().also { require(it.isNotEmpty()) { "الاسم مطلوب" } }
private fun validTime(value: String): String = LocalTime.parse(value).toString().let { if (it.length == 5) it else it.substring(0, 5) }
