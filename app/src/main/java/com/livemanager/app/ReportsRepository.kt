package com.livemanager.app

import java.time.LocalDate

data class DailyReport(
    val day: String,
    val taskCount: Int,
    val completedCount: Int,
    val progressPercent: Double,
    val trackedSeconds: Long
)

/** Builds a compact offline daily report from immutable daily execution records. */
class ReportsRepository(private val database: LiveManagerDatabase) {
    fun forDay(day: String): DailyReport {
        val cleanDay = LocalDate.parse(day).toString()
        val sql = database.readAsset("queries/daily_report.sql")
        return database.readableDatabase.rawQuery(sql, arrayOf(cleanDay, cleanDay)).use { cursor ->
            check(cursor.moveToFirst()) { "تعذر إنشاء التقرير" }
            DailyReport(
                day = cleanDay,
                taskCount = cursor.getInt(0),
                completedCount = cursor.getInt(1),
                progressPercent = cursor.getDouble(2),
                trackedSeconds = cursor.getLong(3)
            )
        }
    }
}
