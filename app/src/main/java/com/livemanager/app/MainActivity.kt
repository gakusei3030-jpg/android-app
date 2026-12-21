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
        page.addView(heading("اليوم — ${LocalDate.now()}"))
        page.addView(actionButton("إضافة مهمة لليوم") { promptForDailyTask() })
        page.addView(actionButton("إضافة مهمة من المكتبة") { showLibrary() })
        val tasks = dailyRepository.listForDay(LocalDate.now().toString())
        if (tasks.isEmpty()) page.addView(label("لا توجد مهام اليوم. أضف مهمة أو اختر قالبًا من المكتبة."))
        tasks.forEach { task ->
            addRow(page, "${task.name} · ${statusLabel(task.status)}") {
                val next = if (task.status == "completed") "pending" else "completed"
                dailyRepository.setStatus(task.id, next)
                showToday()
            }
        }
        status.text = "المهام اليومية محفوظة على الجهاز"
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
        page.addView(actionButton("إضافة قالب") {
            val selected = projectSpinner.selectedItemPosition - 1
            val projectId = projects.getOrNull(selected)?.id
            perform("تمت إضافة القالب") { templateRepository.create(templateInput.text.toString(), projectId) }
            showLibrary()
        })
        templateRepository.listActive().forEach { template ->
            addRow(page, template.name, secondaryAction = "لليوم" ) {
                perform("أضيفت المهمة إلى اليوم") {
                    dailyRepository.addFromTemplate(template.id, LocalDate.now().toString())
                }
                showToday()
            }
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
