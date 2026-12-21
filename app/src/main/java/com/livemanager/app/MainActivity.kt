package com.livemanager.app

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import java.time.LocalDate

class MainActivity : Activity() {
    private lateinit var database: LiveManagerDatabase
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var projectRepository: ProjectRepository
    private lateinit var templateRepository: TaskTemplateRepository
    private lateinit var dailyRepository: DailyTaskRepository
    private lateinit var executionRepository: ExecutionRepository
    private lateinit var page: LinearLayout
    private lateinit var status: TextView
    private var historyDay: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        database = LiveManagerDatabase(this)
        categoryRepository = CategoryRepository(database)
        projectRepository = ProjectRepository(database)
        templateRepository = TaskTemplateRepository(database)
        dailyRepository = DailyTaskRepository(database)
        executionRepository = ExecutionRepository(database)
        buildShell()
        showToday()
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(16), dp(16), dp(16), dp(12))
        }
        root.addView(TextView(this).apply {
            text = "Live Manager"
            textSize = 25f
            gravity = Gravity.RIGHT
        })

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER
        }
        nav.addView(navButton("اليوم") { showToday() }, weightedParams())
        nav.addView(navButton("المكتبة") { showLibrary() }, weightedParams())
        nav.addView(navButton("السجل") { showHistory() }, weightedParams())
        root.addView(nav)

        status = TextView(this).apply { textSize = 14f }
        root.addView(status)
        val scroll = ScrollView(this)
        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        setContentView(root)
    }

    private fun showToday() {
        historyDay = null
        page.removeAllViews()
        val today = LocalDate.now().toString()
        runCatching { executionRepository.materializeRecurringTasks(today) }
        page.addView(heading("اليوم — $today"))
        page.addView(actionButton("إضافة مهمة لليوم") { promptForDailyTask() })
        page.addView(actionButton("إضافة مهمة من المكتبة") { showLibrary() })
        val tasks = dailyRepository.listForDay(today)
        if (tasks.isEmpty()) page.addView(label("لا توجد مهام اليوم. أضف مهمة أو اختر قالبًا من المكتبة."))
        tasks.forEach { task ->
            page.addView(section("${task.name} · ${statusLabel(task.status)}"))
            if (task.trackingType == "quantity") {
                page.addView(label("الإنجاز: ${task.actualAmount} ${task.unit.orEmpty()} من ${task.targetAmount ?: "—"}"))
                page.addView(actionButton("تحديث الإنجاز") { promptForAmount(task) })
            } else {
                page.addView(actionButton(if (task.status == "completed") "إعادة فتح المهمة" else "إكمال المهمة") {
                    dailyRepository.setStatus(task.id, if (task.status == "completed") "pending" else "completed")
                    showToday()
                })
            }
            page.addView(actionButton("موعد المهمة") { promptForSchedule(task.id) })
            page.addView(actionButton(if (executionRepository.timerRunning(task.id)) "إيقاف المؤقت" else "بدء / استئناف المؤقت") {
                runCatching {
                    if (executionRepository.timerRunning(task.id)) executionRepository.stopTimer(task.id) else executionRepository.startTimer(task.id)
                }.onFailure { status.text = "يوجد مؤقت آخر يعمل؛ أوقفه أولًا" }
                showToday()
            })
            page.addView(label("الوقت المسجل: ${formatDuration(executionRepository.elapsedSeconds(task.id))}"))
            page.addView(section("المهام الفرعية"))
            executionRepository.listSubtasks(task.id).forEach { sub ->
                page.addView(actionButton("${if (sub.completed) "☑" else "□"} ${sub.name}") {
                    executionRepository.setSubtaskCompleted(sub.id, !sub.completed)
                    showToday()
                })
            }
            page.addView(actionButton("إضافة مهمة فرعية") { promptForSubtask(task.id) })
            page.addView(section("المهام الجانبية"))
            executionRepository.listSideTasks(task.id).forEach { side ->
                page.addView(actionButton("${side.name} · ${statusLabel(side.status)}") {
                    executionRepository.setSideTaskStatus(side.id, if (side.status == "completed") "pending" else "completed")
                    showToday()
                })
            }
            page.addView(actionButton("إضافة مهمة جانبية مؤقتة") { promptForSideTask(task.id) })
        }
        status.text = "التنفيذ والمؤقتات تُحفظ محليًا على الجهاز"
    }

    private fun showLibrary() {
        page.removeAllViews()
        page.addView(heading("المكتبة"))

        page.addView(section("التصنيفات"))
        val categoryInput = input("اسم التصنيف")
        page.addView(categoryInput)
        page.addView(actionButton("إضافة تصنيف") {
            perform("تمت إضافة التصنيف") { categoryRepository.create(categoryInput.text.toString()) }
            showLibrary()
        })
        categoryRepository.listActive().forEach { category ->
            addRow(page, category.name) {
                categoryRepository.archive(category.id)
                showLibrary()
            }
        }

        page.addView(section("المشاريع"))
        val projectInput = input("اسم المشروع")
        page.addView(projectInput)
        val categories = categoryRepository.listActive()
        val categorySpinner = spinner(listOf("دون تصنيف") + categories.map { it.name })
        page.addView(categorySpinner)
        page.addView(actionButton("إضافة مشروع") {
            val selected = categorySpinner.selectedItemPosition - 1
            val categoryId = categories.getOrNull(selected)?.id
            perform("تمت إضافة المشروع") { projectRepository.create(projectInput.text.toString(), categoryId) }
            showLibrary()
        })
        projectRepository.listActive().forEach { project ->
            addRow(page, project.name) {
                projectRepository.archive(project.id)
                showLibrary()
            }
        }

        page.addView(section("قوالب المهام"))
        val templateInput = input("اسم قالب المهمة")
        page.addView(templateInput)
        val projects = projectRepository.listActive()
        val projectSpinner = spinner(listOf("دون مشروع") + projects.map { it.name })
        page.addView(projectSpinner)
        page.addView(actionButton("إضافة قالب مهمة عادية") {
            val selected = projectSpinner.selectedItemPosition - 1
            val projectId = projects.getOrNull(selected)?.id
            perform("تمت إضافة القالب") { templateRepository.create(templateInput.text.toString(), projectId) }
            showLibrary()
        })
        val quantityUnit = input("وحدة القياس، مثل صفحة أو دقيقة")
        val quantityTarget = input("الهدف الرقمي")
        page.addView(quantityUnit); page.addView(quantityTarget)
        page.addView(actionButton("إضافة قالب مهمة كمية") {
            val selected = projectSpinner.selectedItemPosition - 1
            val projectId = projects.getOrNull(selected)?.id
            perform("تمت إضافة قالب المهمة الكمية") {
                templateRepository.create(templateInput.text.toString(), projectId, trackingType = "quantity", unit = quantityUnit.text.toString(), targetAmount = quantityTarget.text.toString().toDouble())
            }
            showLibrary()
        })
        templateRepository.listActive().forEach { template ->
            addRow(page, template.name, secondaryAction = "لليوم" ) {
                perform("أضيفت المهمة إلى اليوم") {
                    dailyRepository.addFromTemplate(template.id, LocalDate.now().toString())
                }
                showToday()
            }
            page.addView(actionButton("إضافة خطوة فرعية للقالب") {
                promptName("خطوة فرعية للقالب") { name -> perform("تمت إضافة الخطوة") { executionRepository.setSubtaskTemplate(template.id, name) }; showLibrary() }
            })
            page.addView(actionButton("إضافة مهمة جانبية للقالب") {
                promptName("مهمة جانبية للقالب") { name -> perform("تمت إضافة المهمة الجانبية") { executionRepository.addSideTaskTemplate(template.id, name) }; showLibrary() }
            })
            page.addView(actionButton("ضبط التكرار") { promptRecurrence(template.id) })
            page.addView(actionButton("إيقاف التكرار") {
                perform("تم إيقاف التكرار") { check(executionRepository.disableRecurrence(template.id)) { "لا يوجد تكرار نشط لهذا القالب" } }
                showLibrary()
            })
            val archiveButton = actionButton("أرشفة القالب") {
                templateRepository.archive(template.id)
                showLibrary()
            }
            page.addView(archiveButton)
        }
        status.text = "القوالب محفوظة في المكتبة؛ نسخها إلى اليوم لا يغيّر الأصل"
    }

    private fun showHistory() {
        page.removeAllViews()
        page.addView(heading("السجل التاريخي"))
        val selected = historyDay
        if (selected != null) {
            page.addView(actionButton("العودة إلى الأيام") {
                historyDay = null
                showHistory()
            })
            page.addView(section(selected))
            val records = dailyRepository.listHistoryDay(selected)
            if (records.isEmpty()) page.addView(label("لا توجد مهام محفوظة لهذا اليوم"))
            records.forEach { task -> page.addView(label("${task.name} · ${statusLabel(task.status)}")) }
            return
        }
        val days = dailyRepository.historyDays(LocalDate.now().toString())
        if (days.isEmpty()) page.addView(label("سيظهر هنا سجل الأيام السابقة بعد إضافة مهام إليها."))
        days.forEach { day ->
            page.addView(actionButton(day) {
                historyDay = day
                showHistory()
            })
        }
    }

    private fun promptForDailyTask() {
        val field = input("اسم المهمة")
        AlertDialog.Builder(this)
            .setTitle("مهمة جديدة")
            .setView(field)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("إضافة") { _, _ ->
                perform("تمت إضافة المهمة") {
                    dailyRepository.addCustom(field.text.toString(), LocalDate.now().toString())
                }
                showToday()
            }
            .show()
    }

    private fun promptForAmount(task: DailyTask) {
        val field = input("الكمية المنجزة").apply { setText(task.actualAmount.toString()) }
        AlertDialog.Builder(this).setTitle("تحديث الإنجاز").setView(field)
            .setNegativeButton("إلغاء", null).setPositiveButton("حفظ") { _, _ ->
                perform("تم تحديث الإنجاز") { executionRepository.updateQuantity(task.id, field.text.toString().toDouble()) }
                showToday()
            }.show()
    }

    private fun promptForSchedule(taskId: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
        val start = input("وقت البداية (مثال 09:00)"); val end = input("وقت النهاية (مثال 10:00)")
        box.addView(start); box.addView(end)
        AlertDialog.Builder(this).setTitle("موعد المهمة").setView(box).setNegativeButton("إلغاء", null)
            .setPositiveButton("حفظ") { _, _ ->
                perform("تم حفظ الموعد") { executionRepository.setSchedule(taskId, start.text.toString(), end.text.toString()) }
                showToday()
            }.show()
    }

    private fun promptForSubtask(taskId: String) = promptName("مهمة فرعية جديدة") { executionRepository.addSubtask(taskId, it) }
    private fun promptForSideTask(taskId: String) = promptName("مهمة جانبية مؤقتة") { executionRepository.addTemporarySideTask(taskId, it) }

    private fun promptName(title: String, save: (String) -> Unit) {
        val field = input("الاسم")
        AlertDialog.Builder(this).setTitle(title).setView(field).setNegativeButton("إلغاء", null)
            .setPositiveButton("إضافة") { _, _ -> perform("تمت الإضافة") { save(field.text.toString()) }; showToday() }.show()
    }

    private fun promptRecurrence(templateId: String) {
        val labels = arrayOf("يوميًا", "أيام العمل", "أسبوعيًا", "شهريًا")
        val values = arrayOf("daily", "workdays", "weekly", "monthly")
        AlertDialog.Builder(this).setTitle("تكرار المهمة").setItems(labels) { _, which ->
            perform("تم إعداد التكرار") { executionRepository.setRecurrence(templateId, values[which]) }
            showLibrary()
        }.setNegativeButton("إلغاء", null).show()
    }

    private fun formatDuration(seconds: Long): String = "%02d:%02d:%02d".format(seconds / 3600, (seconds % 3600) / 60, seconds % 60)

    private fun perform(successMessage: String, operation: () -> Unit) {
        runCatching(operation)
            .onSuccess { status.text = successMessage }
            .onFailure { status.text = it.message ?: "تعذر حفظ التغيير" }
    }

    private fun addRow(parent: LinearLayout, text: String, secondaryAction: String = "أرشفة", action: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        row.addView(label(text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(actionButton(secondaryAction, action))
        parent.addView(row)
    }

    private fun heading(text: String) = label(text).apply {
        textSize = 21f
        setPadding(0, dp(14), 0, dp(10))
    }

    private fun section(text: String) = label(text).apply {
        textSize = 18f
        setPadding(0, dp(18), 0, dp(8))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = text
        textSize = 16f
        textDirection = View.TEXT_DIRECTION_RTL
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun input(hintText: String) = EditText(this).apply {
        hint = hintText
        textDirection = View.TEXT_DIRECTION_RTL
        setSingleLine(true)
    }

    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, items).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    private fun navButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        setOnClickListener { action() }
    }

    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = text
        setOnClickListener { action() }
    }

    private fun weightedParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private fun statusLabel(value: String) = when (value) {
        "completed" -> "مكتملة"
        "in_progress" -> "قيد التنفيذ"
        "skipped" -> "مؤجلة"
        else -> "معلقة"
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        if (::database.isInitialized) database.close()
        super.onDestroy()
    }
}
