package com.livemanager.app

import androidx.activity.ComponentActivity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.app.AlertDialog
import android.graphics.Typeface
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.text.Editable
import android.text.TextWatcher
import io.noties.markwon.Markwon
import io.noties.markwon.ext.tables.TablePlugin
import io.noties.markwon.ext.tasklist.TaskListPlugin
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin
import java.time.LocalDate
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy

private class LocalizedStatusTextView(context: Context) : TextView(context) {
    override fun setText(text: CharSequence?, type: TextView.BufferType?) {
        val source = text?.toString()
        super.setText(source?.let { UiText.translate(context, it) }, type)
    }
}

class MainActivity : ComponentActivity() {
    private lateinit var database: LiveManagerDatabase
    private lateinit var categoryRepository: CategoryRepository
    private lateinit var projectRepository: ProjectRepository
    private lateinit var templateRepository: TaskTemplateRepository
    private lateinit var dailyRepository: DailyTaskRepository
    private lateinit var executionRepository: ExecutionRepository
    private lateinit var planningRepository: ProjectPlanningRepository
    private lateinit var journalRepository: JournalRepository
    private lateinit var reportsRepository: ReportsRepository
    private lateinit var knowledgeRepository: KnowledgeRepository
    private lateinit var page: LinearLayout
    private lateinit var taskNavigation: HorizontalScrollView
    private lateinit var status: TextView
    private var historyDay: String? = null
    private var selectedDomain: AppDomain = AppDomain.TASKS
    private var journalResults: LinearLayout? = null
    @Volatile private var syncInProgress = false
    private var syncWorker: Thread? = null
    private val regularTypeface by lazy { Typeface.createFromAsset(assets, "fonts/thmanyah-sans-regular.otf") }
    private val mediumTypeface by lazy { Typeface.createFromAsset(assets, "fonts/thmanyah-sans-medium.otf") }
    private val boldTypeface by lazy { Typeface.createFromAsset(assets, "fonts/thmanyah-sans-bold.otf") }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(AppPreferences.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        setTheme(if (AppPreferences.isDarkTheme(this)) R.style.AppTheme_Dark else R.style.AppTheme_Light)
        super.onCreate(savedInstanceState)
        selectedDomain = savedInstanceState?.getString(STATE_SELECTED_DOMAIN)?.let { value ->
            runCatching { AppDomain.valueOf(value) }.getOrNull()
        } ?: AppDomain.TASKS
        database = LiveManagerDatabase(this)
        categoryRepository = CategoryRepository(database)
        projectRepository = ProjectRepository(database)
        templateRepository = TaskTemplateRepository(database)
        dailyRepository = DailyTaskRepository(database)
        executionRepository = ExecutionRepository(database)
        planningRepository = ProjectPlanningRepository(database)
        journalRepository = JournalRepository(database)
        reportsRepository = ReportsRepository(database)
        knowledgeRepository = KnowledgeRepository(database)
        buildShell()
        selectDomain(selectedDomain)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_SELECTED_DOMAIN, selectedDomain.name)
        super.onSaveInstanceState(outState)
    }

    private fun buildShell() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
            setPadding(dp(16), 0, dp(16), dp(8))
        }
        root.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val darkTheme = AppPreferences.isDarkTheme(this@MainActivity)
                LiveManagerTheme(darkTheme) {
                    AppHeader(darkTheme, onToggleTheme = {
                        AppPreferences.setDarkTheme(this@MainActivity, !darkTheme); recreate()
                    }, onLanguageSelected = { language ->
                        AppPreferences.setLanguage(this@MainActivity, language); recreate()
                    })
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        taskNavigation = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                layoutDirection = View.LAYOUT_DIRECTION_LOCALE
                addView(navButton(getString(R.string.nav_today)) { showToday() })
                addView(navButton(getString(R.string.nav_library)) { showLibrary() })
                addView(navButton(getString(R.string.nav_planning)) { showPlanning() })
                addView(navButton(getString(R.string.nav_history)) { showHistory() })
                addView(navButton(getString(R.string.nav_reports)) { showReports() })
            })
        }
        root.addView(taskNavigation)
        status = LocalizedStatusTextView(this).apply { textSize = 14f }
        root.addView(status)
        val scroll = ScrollView(this)
        page = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LOCALE }
        scroll.addView(page)
        root.addView(scroll, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent {
                val selected = androidx.compose.runtime.remember {
                    androidx.compose.runtime.mutableStateOf(selectedDomain)
                }
                LiveManagerTheme(AppPreferences.isDarkTheme(this@MainActivity)) {
                    MainDomainNavigation(selected.value) { domain ->
                        selected.value = domain
                        selectedDomain = domain
                        selectDomain(domain)
                    }
                }
            }
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(root)
    }

    private fun selectDomain(domain: AppDomain) {
        taskNavigation.visibility = if (domain == AppDomain.TASKS) View.VISIBLE else View.GONE
        when (domain) {
            AppDomain.TASKS -> showToday()
            AppDomain.JOURNAL -> showJournal()
            AppDomain.KNOWLEDGE -> showKnowledge()
        }
    }

    private fun showKnowledge(queryText: String = "") {
        historyDay = null
        page.removeAllViews()
        page.addView(heading(getString(R.string.knowledge_title)))
        page.addView(label("صفحات مترابطة ووسوم وروابط داخلية وخلفية — تعمل محليًا."))
        val search = input("ابحث في الصفحات والنصوص والوسوم").apply { setText(queryText) }
        page.addView(search)
        page.addView(actionButton("بحث") { showKnowledge(search.text.toString()) })
        page.addView(actionButton("صفحة جديدة") { promptKnowledgePage(null) })
        page.addView(actionButton("مجموعة جديدة") { promptKnowledgeGroup() })
        val groups = knowledgeRepository.listGroups()
        val matchingPages = knowledgeRepository.search(search.text.toString())
        if (groups.isNotEmpty()) {
            page.addView(section("المجموعات"))
            groups.forEach { group ->
                page.addView(label("📁 " + group.name))
                page.addView(actionButton("إعادة تسمية المجموعة") { promptRenameKnowledgeGroup(group) })
                page.addView(actionButton("نقل المجموعة") { promptMoveKnowledgeGroup(group) })
                page.addView(actionButton("حذف المجموعة مع الاحتفاظ بالصفحات") {
                    AlertDialog.Builder(this).setTitle(t("حذف المجموعة؟"))
                        .setMessage(t("ستبقى صفحاتها وصفحات مجموعاتها الفرعية محفوظة، وستُنقل إلى المستوى الأعلى."))
                        .setNegativeButton(t("إلغاء"), null).setPositiveButton(t("حذف")) { _, _ ->
                            perform("تم حذف المجموعة") { check(knowledgeRepository.deleteGroup(group.id)) }
                            showKnowledge(search.text.toString())
                        }.show()
                })
                matchingPages.filter { it.groupId == group.id }.forEach { item ->
                    page.addView(actionButton("  " + item.title + " · " + item.tags.joinToString("، ").ifBlank { "بلا وسوم" }) { showKnowledgePage(item.id) })
                }
            }
        }
        page.addView(section("الصفحات"))
        val pages = matchingPages
        if (pages.isEmpty()) page.addView(label("لا توجد صفحات مطابقة. أنشئ صفحة للبدء."))
        pages.filter { it.groupId == null || groups.none { group -> group.id == it.groupId } }.forEach { item ->
            page.addView(actionButton(item.title + " · " + item.tags.joinToString("، ").ifBlank { "بلا وسوم" }) { showKnowledgePage(item.id) })
        }
        status.text = "المعرفة محفوظة محليًا؛ الروابط غير المحلولة تبقى ظاهرة لإصلاحها."
    }

    private fun showKnowledgePage(pageId: String) {
        val item = knowledgeRepository.getPage(pageId) ?: return showKnowledge()
        page.removeAllViews()
        page.addView(actionButton("العودة إلى الصفحات") { showKnowledge() })
        page.addView(heading(item.title))
        page.addView(label("الوسوم: " + item.tags.joinToString("، ").ifBlank { "لا توجد" }))
        val preview = TextView(this).apply { textSize = 16f; setPadding(dp(8), dp(12), dp(8), dp(12)); typeface = regularTypeface }
        markdownRenderer().setMarkdown(preview, item.markdown)
        page.addView(preview)
        page.addView(actionButton("تعديل الصفحة") { promptKnowledgePage(item) })
        page.addView(section("الروابط الداخلية"))
        val links = knowledgeRepository.links(pageId)
        if (links.isEmpty()) page.addView(label("لا توجد روابط داخلية."))
        links.forEach { link ->
            if (link.pageId != null) page.addView(actionButton("↗ " + link.title) { showKnowledgePage(link.pageId) })
            else page.addView(label("رابط غير محلول: [[" + link.title + "]]"))
        }
        page.addView(section("روابط عكسية"))
        val backlinks = knowledgeRepository.backlinks(pageId)
        if (backlinks.isEmpty()) page.addView(label("لا توجد صفحات تشير إلى هذه الصفحة."))
        backlinks.forEach { source -> page.addView(actionButton(source.title) { showKnowledgePage(source.id) }) }
        page.addView(section("الارتباطات مع بقية التطبيق"))
        val entityLinks = knowledgeRepository.entityLinks(pageId)
        if (entityLinks.isEmpty()) page.addView(label("لا توجد ارتباطات بعد."))
        entityLinks.forEach { link ->
            val typeLabel = when(link.type) {
                "project" -> "مشروع"
                "journal" -> "يومية"
                "task_template" -> "قالب مهمة"
                else -> "مهمة يومية"
            }
            page.addView(actionButton("$typeLabel: ${link.label} · إزالة الارتباط") {
                perform("تمت إزالة الارتباط") { knowledgeRepository.unlinkEntity(pageId, link.type, link.entityId) }
                showKnowledgePage(pageId)
            })
        }
        page.addView(actionButton("ربط بمشروع") { promptKnowledgeEntityLink(pageId, "project") })
        page.addView(actionButton("ربط بتدوينة") { promptKnowledgeEntityLink(pageId, "journal") })
        page.addView(actionButton("ربط بقالب مهمة") { promptKnowledgeEntityLink(pageId, "task_template") })
        page.addView(actionButton("ربط بمهمة اليوم") { promptKnowledgeEntityLink(pageId, "daily_task") })
        page.addView(actionButton("حذف الصفحة") {
            AlertDialog.Builder(this).setTitle(t("حذف الصفحة؟")).setMessage(t("ستبقى الروابط إليها محفوظة كروابط غير محلولة."))
                .setNegativeButton(t("إلغاء"), null).setPositiveButton(t("حذف")) { _, _ -> knowledgeRepository.deletePage(pageId); showKnowledge() }.show()
        })
        status.text = "آخر تحديث: " + item.updatedAt
    }

    private fun promptKnowledgeEntityLink(pageId:String,type:String) {
        val choices:List<Pair<String,String>> = when(type) {
            "project" -> projectRepository.listActive().map { it.id to it.name }
            "journal" -> journalRepository.search("").map { it.id to (it.title + " · " + it.date) }
            "task_template" -> templateRepository.listActive().map { it.id to it.name }
            "daily_task" -> dailyRepository.listForDay(LocalDate.now().toString()).map { it.id to it.name }
            else -> emptyList()
        }
        if(choices.isEmpty()) {
            status.text = "لا توجد عناصر متاحة للربط في هذا القسم."
            return
        }
        val picker=spinner(choices.map { it.second })
        val title=when(type) {
            "project" -> "اختر مشروعًا"
            "journal" -> "اختر تدوينة"
            "task_template" -> "اختر قالب مهمة"
            else -> "اختر مهمة اليوم"
        }
        AlertDialog.Builder(this).setTitle(t(title)).setView(picker)
            .setNegativeButton(t("إلغاء"),null).setPositiveButton(t("ربط")) { _,_ ->
                val selected=choices.getOrNull(picker.selectedItemPosition) ?: return@setPositiveButton
                perform("تم ربط العنصر بالصفحة") { knowledgeRepository.linkEntity(pageId,type,selected.first) }
                showKnowledgePage(pageId)
            }.show()
    }

    private fun promptKnowledgeGroup() {
        val name = input("اسم المجموعة")
        AlertDialog.Builder(this).setTitle(t("مجموعة جديدة")).setView(name).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تم إنشاء المجموعة") { knowledgeRepository.createGroup(name.text.toString()) }; showKnowledge() }.show()
    }
    private fun promptRenameKnowledgeGroup(group: KnowledgeGroup) {
        val name = input("اسم المجموعة").apply { setText(group.name) }
        AlertDialog.Builder(this).setTitle(t("إعادة تسمية المجموعة")).setView(name)
            .setNegativeButton(t("إلغاء"), null).setPositiveButton(t("حفظ")) { _, _ ->
                perform("تم تحديث اسم المجموعة") { check(knowledgeRepository.renameGroup(group.id, name.text.toString())) }
                showKnowledge()
            }.show()
    }

    private fun promptMoveKnowledgeGroup(group: KnowledgeGroup) {
        val candidates = knowledgeRepository.listGroups().filter { it.id != group.id }
        val picker = spinner(listOf("المستوى الأعلى") + candidates.map { it.name })
        AlertDialog.Builder(this).setTitle(t("نقل المجموعة")).setMessage(t("يمكن نقلها إلى المستوى الأعلى أو إلى مجموعة أخرى."))
            .setView(picker).setNegativeButton(t("إلغاء"), null).setPositiveButton(t("نقل")) { _, _ ->
                val parentId = candidates.getOrNull(picker.selectedItemPosition - 1)?.id
                perform("تم نقل المجموعة") { knowledgeRepository.moveGroup(group.id, parentId) }
                showKnowledge()
            }.show()
    }

    private fun promptKnowledgePage(item: KnowledgePage?) {
        val title = input("عنوان الصفحة").apply { setText(item?.title ?: "") }
        val tags = input("وسوم مفصولة بفواصل").apply { setText(item?.tags?.joinToString(", ") ?: "") }
        val groups = knowledgeRepository.listGroups()
        val groupPicker = spinner(listOf("دون مجموعة") + groups.map { it.name })
        item?.groupId?.let { id -> groupPicker.setSelection((groups.indexOfFirst { it.id == id } + 1).coerceAtLeast(0)) }
        val (editor, body) = buildMarkdownEditor(item?.markdown ?: "")
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(groupPicker); addView(tags); addView(editor) }
        val scroll = ScrollView(this).apply { addView(content) }
        AlertDialog.Builder(this).setTitle(t(if (item == null) "صفحة معرفة جديدة" else "تعديل صفحة المعرفة")).setView(scroll)
            .setNegativeButton(t("إلغاء"), null).setPositiveButton(t("حفظ")) { _, _ ->
                perform("تم حفظ الصفحة") {
                    knowledgeRepository.savePage(title.text.toString(), body.text.toString(), item?.id,
                        groups.getOrNull(groupPicker.selectedItemPosition - 1)?.id,
                        tags.text.toString().split(",").map(String::trim).filter(String::isNotEmpty))
                }
                showKnowledge()
            }.show()
    }

    private fun markdownRenderer(): Markwon = Markwon.builder(this)
        .usePlugin(StrikethroughPlugin.create())
        .usePlugin(TablePlugin.create(this))
        .usePlugin(TaskListPlugin.create(this))
        .build()

    private fun showMarkdownGuide() {
        val guide = """
# دليل Markdown داخل Live Manager

اكتب النص بصيغته العادية، ثم استخدم وضع المعاينة لمشاهدة النتيجة.

## الصيغ المدعومة في المعاينة
| الاستخدام | الكتابة |
| --- | --- |
| عنوان | # عنوان أو ## عنوان |
| عريض | **نص عريض** |
| مائل | *نص مائل* |
| مشطوب | ~~نص مشطوب~~ |
| قائمة | - عنصر |
| قائمة مرقمة | 1. عنصر |
| قائمة مهام | - [ ] مهمة |
| اقتباس | > اقتباس |
| رابط | [اسم](https://example.com) |
| صورة | ![وصف](https://example.com/image.png) |
| كود داخل السطر | \`code\` |
| كتلة كود | ثلاثة backticks قبل الكتلة وبعدها |
| جدول | صف عناوين ثم --- ثم الصفوف |
| فاصل | --- |

## أمثلة
### قائمة متداخلة
- عنصر رئيسي
  - عنصر فرعي
  - عنصر فرعي آخر

### قائمة مهام
- [ ] مهمة غير مكتملة
- [x] مهمة مكتملة

### كتلة كود
\`\`\`kotlin
fun greet() = "Hello"
\`\`\`

## صيغ موسعة وتوافق الملفات
المعاينة الحالية تدعم الصيغ الأساسية أعلاه، والجداول وقوائم المهام والشطب عبر إضافات Markdown.
يوفر شريط الأدوات قوالب لإدراج الحواشي وقوائم التعريف ومعرّفات العناوين والنص السفلي والعلوي ومحارف الهروب، كما يسمح بإنشاء كتل كود مع اختيار اللغة وروابط المعرفة الداخلية. هذه الصيغ لا تُعرض جميعها كتطبيق منسق في المعاينة الحالية؛ إدراجها لا يعني أن محرك المعاينة يدعمها.
قد تحتفظ ملفات Markdown بصيغ أخرى، لكن لا تعرضها المعاينة كتطبيق مضمون حاليًا. يظل النص الأصلي محفوظًا كما كُتب ولا نحذف الصيغ غير المعروفة عند الحفظ أو التصدير.
""".trimIndent()
        val content = TextView(this).apply { textSize = 15f; setPadding(dp(12), dp(12), dp(12), dp(12)); typeface = regularTypeface }
        markdownRenderer().setMarkdown(content, guide)
        val scroll = ScrollView(this).apply { addView(content) }
        AlertDialog.Builder(this).setTitle(t("دليل Markdown")).setView(scroll).setPositiveButton(t("إغلاق"), null).show()
    }

    private fun buildMarkdownEditor(initial: String): Pair<LinearLayout, EditText> {
        val body = multiInput("اكتب Markdown هنا").apply { setText(initial); minLines = 8; maxLines = 18 }
        val preview = TextView(this).apply { textSize = 16f; setPadding(dp(8), dp(8), dp(8), dp(8)); typeface = regularTypeface }
        val renderer = markdownRenderer()
        val modes = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val wideLayout = resources.configuration.screenWidthDp >= 600
        val panes = LinearLayout(this).apply { orientation = if (wideLayout) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL }
        var mode = "both"
        fun render() { renderer.setMarkdown(preview, body.text.toString()) }
        fun refreshMode() {
            panes.removeAllViews()
            val paneParams = if (wideLayout) LinearLayout.LayoutParams(0, dp(340), 1f) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240))
            if (mode != "preview") panes.addView(body, paneParams)
            if (mode != "edit") { render(); panes.addView(preview, if (wideLayout) LinearLayout.LayoutParams(0, dp(340), 1f) else LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(240))) }
        }
        fun insert(before: String, after: String = "") {
            val start = body.selectionStart.coerceAtLeast(0)
            val end = body.selectionEnd.coerceAtLeast(start)
            val selected = body.text.substring(start, end)
            body.text.replace(start, end, before + selected + after)
            body.setSelection((start + before.length + selected.length + after.length).coerceAtMost(body.length()))
            body.requestFocus()
        }
        listOf("معًا" to "both", "تحرير" to "edit", "معاينة" to "preview").forEach { (caption, value) ->
            modes.addView(actionButton(caption) { mode = value; refreshMode() })
        }
        val toolbar = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false }
        toolbar.addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            val items = listOf(
                "عريض" to { insert("**", "**") }, "مائل" to { insert("*", "*") },
                "عنوان" to { insert("## ") }, "قائمة" to { insert("- ") },
                "مرقمة" to { insert("1. ") }, "مهمة" to { insert("- [ ] ") },
                "اقتباس" to { insert("> ") }
            )
            items.forEach { (caption, action) -> addView(actionButton(caption, action)) }
            addView(actionButton("المزيد") {
                val advanced = arrayOf(
                    "مشطوب", "رابط خارجي", "صورة", "كود داخل السطر", "كتلة كود مع تحديد اللغة",
                    "جدول", "خط فاصل", "قائمة متداخلة", "حاشية سفلية", "قائمة تعريف",
                    "معرّف عنوان", "نص سفلي", "نص علوي", "رابط داخلي", "رمز تعبيري", "محارف هروب"
                )
                AlertDialog.Builder(this@MainActivity).setTitle(t("أدوات Markdown الإضافية")).setItems(advanced.map(::t).toTypedArray()) { _, choice ->
                    when (choice) {
                        0 -> insert("~~", "~~")
                        1 -> insert("[", "](https://)")
                        2 -> insert("![وصف](", ")")
                        3 -> insert("\u0060", "\u0060")
                        4 -> {
                            val languages = arrayOf("kotlin", "java", "python", "javascript", "json", "sql", "bash", "text")
                            AlertDialog.Builder(this@MainActivity).setTitle(t("لغة كتلة الكود")).setItems(languages) { _, language ->
                                insert("\u0060\u0060\u0060" + languages[language] + "\n", "\n\u0060\u0060\u0060")
                            }.show()
                        }
                        5 -> insert("| العمود 1 | العمود 2 |\n| --- | --- |\n| قيمة | قيمة |\n")
                        6 -> insert("\n---\n")
                        7 -> insert("- عنصر رئيسي\n  - عنصر فرعي\n")
                        8 -> insert("[^1]\n\n[^1]: نص الحاشية")
                        9 -> insert("\nمصطلح\n: تعريف المصطلح\n")
                        10 -> insert("## عنوان {#معرّف}")
                        11 -> insert("~", "~")
                        12 -> insert("^", "^")
                        13 -> insert("[[", "]]")
                        14 -> insert("😀")
                        15 -> insert("\\*", "\\*")
                    }
                }.show()
            })
            addView(actionButton("دليل Markdown") { showMarkdownGuide() })
        })
        body.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { if (mode != "edit") render() }
            override fun afterTextChanged(s: Editable?) {}
        })
        refreshMode()
        return LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(modes); addView(toolbar); addView(panes) } to body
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

        page.addView(section("النسخ الاحتياطي والاستعادة"))
        page.addView(label("أنشئ نسخة من قاعدة البيانات المحلية أو استعد نسخة سابقة. الاستعادة تستبدل بيانات التطبيق الحالية."))
        page.addView(actionButton("تصدير نسخة احتياطية") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/octet-stream"
                putExtra(Intent.EXTRA_TITLE, "live-manager-backup-${LocalDate.now()}.db")
            }
            startActivityForResult(intent, REQUEST_BACKUP_EXPORT)
        })
        page.addView(actionButton("استعادة نسخة احتياطية") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
            }
            startActivityForResult(intent, REQUEST_BACKUP_RESTORE)
        })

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

    private fun showPlanning() {
        historyDay = null
        page.removeAllViews()
        page.addView(heading("تخطيط المشاريع"))
        page.addView(label("الاقتراح يعرض خطوة مناسبة فقط؛ لا تضاف إلى اليوم إلا بعد ضغطك عليها."))
        page.addView(actionButton("حدود الخطوات والوقت لليوم") { promptDailyLimits() })
        val plans = planningRepository.listPlans()
        plans.forEach { plan ->
            page.addView(actionButton("${plan.projectName} · ${plan.goal.ifBlank { "خطة بلا هدف بعد" }}") { showPlan(plan.id) })
        }
        val projects = projectRepository.listActive().filter { project -> plans.none { it.projectId == project.id } }
        if (projects.isNotEmpty()) {
            page.addView(section("بدء خطة لمشروع"))
            projects.forEach { project -> page.addView(actionButton("إنشاء خطة: ${project.name}") { promptPlan(project.id, null) }) }
        }
        if (plans.isEmpty() && projects.isEmpty()) page.addView(label("أضف مشروعًا من المكتبة أولًا."))
    }

    private fun showPlan(planId: String) {
        val plan = planningRepository.getPlan(planId) ?: return showPlanning()
        page.removeAllViews()
        page.addView(heading("خطة المشروع"))
        page.addView(label("الهدف: ${plan.goal.ifBlank { "لم يحدد" }}"))
        page.addView(label("تقدم خطوات الخطة: ${planningRepository.progressPercent(planId)}%"))
        page.addView(label("سبب المشروع: ${plan.reason.ifBlank { "لم يحدد" }}"))
        page.addView(label("النتيجة المتحققة: ${plan.outcome.ifBlank { "لم تحدد" }}"))
        page.addView(label("الموارد: ${plan.resources.ifBlank { "لم تحدد" }}"))
        page.addView(label("مقياس التقدم: ${plan.metric.ifBlank { "لم يحدد" }}"))
        page.addView(label("العوائق: ${plan.blockers.ifBlank { "لم تحدد" }} · الحلول: ${plan.solutions.ifBlank { "لم تحدد" }}"))
        page.addView(label("الموعد المستهدف: ${plan.targetDate ?: "غير محدد"} · المراجعة: ${plan.reviewDate ?: "غير محددة"}"))
        page.addView(actionButton("تعديل تفاصيل الخطة") { promptPlan(plan.projectId, plan) })
        page.addView(actionButton("اقتراح الخطوة التالية لليوم") {
            val suggestion = planningRepository.suggestNextStep(planId, LocalDate.now().toString())
            if (suggestion == null) status.text = "لا توجد خطوة مناسبة ضمن الحدود اليومية المحددة"
            else AlertDialog.Builder(this).setTitle(t("الخطوة المقترحة")).setMessage(suggestion.name)
                .setNegativeButton(t("ليس الآن"), null).setPositiveButton(t("أضفها إلى اليوم")) { _, _ ->
                    perform("أضيفت الخطوة إلى اليوم") { planningRepository.addStepToDay(suggestion.id, LocalDate.now().toString()) }
                    showPlan(planId)
                }.show()
        })
        page.addView(actionButton("إضافة مرحلة") { promptPlanStage(planId) })
        planningRepository.listStages(planId).forEach { stage ->
            page.addView(section(stage.name))
            if (stage.description.isNotBlank()) page.addView(label(stage.description))
            page.addView(actionButton("إضافة خطوة إلى ${stage.name}") { promptPlanStep(stage.id, planId) })
            planningRepository.listSteps(stage.id).forEach { step ->
                page.addView(label("${step.name} · ${statusLabel(step.status)} · ${step.estimatedMinutes ?: "وقت غير محدد"} دقيقة"))
                if (step.description.isNotBlank()) page.addView(label(step.description))
                if (step.notes.isNotBlank()) page.addView(label("ملاحظات: ${step.notes}"))
                page.addView(actionButton("تعديل الخطوة: ${step.name}") { promptPlanStep(stage.id, planId, step) })
                page.addView(actionButton("${if (step.status == "completed") "إعادة فتح" else "وضع كمكتملة"} · ${step.name}") {
                    perform("تم تحديث الخطوة") { planningRepository.markStep(step.id, if (step.status == "completed") "pending" else "completed") }
                    showPlan(planId)
                })
                page.addView(actionButton("أضف الخطوة إلى جدول اليوم") {
                    perform("أضيفت الخطوة إلى اليوم") { planningRepository.addStepToDay(step.id, LocalDate.now().toString()) }
                    showPlan(planId)
                })
            }
        }
        status.text = "الخطة محفوظة محليًا. الإضافة لليوم تتم بموافقتك فقط."
    }

    private fun promptPlan(projectId: String, plan: ProjectPlan?) {
        val fields = listOf("الهدف النهائي" to (plan?.goal ?: ""), "سبب المشروع" to (plan?.reason ?: ""), "النتيجة القابلة للتحقق" to (plan?.outcome ?: ""), "الموارد والمصادر" to (plan?.resources ?: ""), "مقياس التقدم" to (plan?.metric ?: ""), "العوائق المتوقعة" to (plan?.blockers ?: ""), "الحلول المقترحة" to (plan?.solutions ?: ""), "تاريخ المراجعة YYYY-MM-DD" to (plan?.reviewDate ?: ""), "تاريخ الإنجاز المستهدف YYYY-MM-DD" to (plan?.targetDate ?: ""))
        val inputs = fields.map { (hint, value) -> multiInput(hint).apply { setText(value); minLines = 1; maxLines = 3 } }
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; inputs.forEach { addView(it) } }
        val scroll = ScrollView(this).apply { addView(content) }
        AlertDialog.Builder(this).setTitle(t("تفاصيل خطة المشروع")).setView(scroll).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تم حفظ الخطة") { planningRepository.savePlan(projectId, inputs[0].text.toString(), inputs[1].text.toString(), inputs[2].text.toString(), inputs[3].text.toString(), inputs[4].text.toString(), inputs[5].text.toString(), inputs[6].text.toString(), inputs[7].text.toString(), inputs[8].text.toString()) }; showPlanning() }.show()
    }

    private fun promptPlanStage(planId: String) {
        val name = input("اسم المرحلة"); val description = multiInput("وصف المرحلة")
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(name); addView(description) }
        AlertDialog.Builder(this).setTitle(t("مرحلة جديدة")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تمت إضافة المرحلة") { planningRepository.addStage(planId, name.text.toString(), description.text.toString()) }; showPlan(planId) }.show()
    }

    private fun promptPlanStep(stageId: String, planId: String, step: PlanStep? = null) {
        val title = input("اسم الخطوة").apply { setText(step?.name ?: "") }
        val description = multiInput("الوصف").apply { setText(step?.description ?: "") }
        val minutes = input("الوقت المتوقع بالدقائق (اختياري)").apply { setText(step?.estimatedMinutes?.toString() ?: "") }
        val notes = multiInput("ملاحظات").apply { setText(step?.notes ?: "") }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(description); addView(minutes); addView(notes) }
        AlertDialog.Builder(this).setTitle(t(if (step == null) "خطوة جديدة" else "تعديل الخطوة")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تم حفظ الخطوة") {
                val mins = minutes.text.toString().toIntOrNull()
                if (step == null) planningRepository.addStep(stageId, title.text.toString(), description.text.toString(), mins)
                else check(planningRepository.updateStep(step.id, title.text.toString(), description.text.toString(), mins, notes.text.toString()))
            }; showPlan(planId) }.show()
    }

    private fun promptDailyLimits() {
        val steps = input("أقصى عدد خطوات يوميًا").apply { setText("3") }
        val minutes = input("أقصى وقت بالدقائق").apply { setText("90") }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(steps); addView(minutes) }
        AlertDialog.Builder(this).setTitle(t("حدود الاقتراح اليومي")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تم حفظ الحدود") {
                val stepLimit = steps.text.toString().toIntOrNull() ?: error("أدخل عدد خطوات صحيحًا")
                val minuteLimit = minutes.text.toString().toIntOrNull() ?: error("أدخل وقتًا صحيحًا")
                planningRepository.setDailyLimits(stepLimit, minuteLimit)
            } }.show()
    }

    private fun showJournal() {
        historyDay = null
        journalResults = null
        page.removeAllViews()
        page.addView(heading("التدوين"))
        page.addView(label("اكتب Markdown مباشرة؛ النص يبقى محليًا ويمكن تعديله والبحث فيه."))
        val query = input("ابحث في العناوين أو النصوص")
        val period = spinner(listOf("كل الفترات", "اليوم", "هذا الأسبوع", "هذا الشهر", "هذه السنة"))
        page.addView(query)
        page.addView(period)
        page.addView(actionButton("بحث") {
            val today = LocalDate.now()
            val range = when (period.selectedItemPosition) {
                1 -> today to today
                2 -> today.with(java.time.DayOfWeek.MONDAY) to today
                3 -> today.withDayOfMonth(1) to today
                4 -> today.withDayOfYear(1) to today
                else -> null
            }
            renderJournalEntries(journalRepository.search(query.text.toString(), range?.first?.toString(), range?.second?.toString()))
        })
        page.addView(actionButton("اختيار مجلد Markdown") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            startActivityForResult(intent, REQUEST_MARKDOWN_FOLDER)
        })
        page.addView(actionButton("مزامنة مجلد Markdown الآن") { syncJournalFolder() })
        page.addView(actionButton("دليل Markdown") { showMarkdownGuide() })
        page.addView(actionButton("تدوينة جديدة") { promptJournal(null, null) })
        page.addView(section("قوالب التدوين"))
        page.addView(actionButton("إنشاء قالب") { promptJournalTemplate(null) })
        journalRepository.listTemplates().forEach { template ->
            page.addView(actionButton("${template.name} · ابدأ من القالب") { promptJournal(null, template) })
            page.addView(actionButton("تعديل القالب: ${template.name}") { promptJournalTemplate(template) })
            page.addView(actionButton("حذف القالب: ${template.name}") { journalRepository.deleteTemplate(template.id); showJournal() })
        }
        page.addView(section("التدوينات"))
        journalResults = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutDirection = View.LAYOUT_DIRECTION_LOCALE }
        page.addView(journalResults)
        renderJournalEntries(journalRepository.search(query.text.toString()))
    }

    private fun renderJournalEntries(entries: List<JournalEntry>) {
        val results = journalResults ?: LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; page.addView(this); journalResults = this }
        results.removeAllViews()
        results.addView(section("النتائج: ${entries.size}"))
        if (entries.isEmpty()) results.addView(label("لا توجد تدوينات مطابقة."))
        entries.forEach { entry ->
            results.addView(section("${entry.title} · ${entry.date}"))
            results.addView(label(entry.markdown.take(700)))
            results.addView(actionButton("تعديل التدوينة") { promptJournal(entry, null) })
            results.addView(actionButton("حفظ كقالب") { promptJournalTemplate(null, entry.title, entry.markdown) })
            results.addView(actionButton("حذف التدوينة") {
                AlertDialog.Builder(this).setMessage(t("حذف هذه التدوينة؟")).setNegativeButton(t("إلغاء"), null)
                    .setPositiveButton(t("حذف")) { _, _ -> journalRepository.delete(entry.id); showJournal() }.show()
            })
        }
    }

    private fun promptJournal(entry: JournalEntry?, template: JournalTemplate?) {
        val title = input("عنوان التدوينة").apply { setText(entry?.title ?: template?.name ?: "") }
        val (markdownEditor, body) = buildMarkdownEditor(entry?.markdown ?: template?.markdown ?: "")
        val templates = templateRepository.listActive()
        val taskChoices = listOf("دون ربط بمهمة") + templates.map { it.name }
        val taskPicker = spinner(taskChoices)
        entry?.taskTemplateId?.let { id -> taskPicker.setSelection((templates.indexOfFirst { it.id == id } + 1).coerceAtLeast(0)) }
        val projects = projectRepository.listActive()
        val projectPicker = spinner(listOf("دون ربط بمشروع") + projects.map { it.name })
        entry?.projectId?.let { id -> projectPicker.setSelection((projects.indexOfFirst { it.id == id } + 1).coerceAtLeast(0)) }
        val dailyTasks = dailyRepository.listForDay(LocalDate.now().toString())
        val dailyTaskPicker = spinner(listOf("دون ربط بمهمة اليوم") + dailyTasks.map { it.name })
        entry?.dailyTaskId?.let { id -> dailyTaskPicker.setSelection((dailyTasks.indexOfFirst { it.id == id } + 1).coerceAtLeast(0)) }
        val formatBar = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        formatBar.addView(actionButton("عنوان #") { body.text.insert(body.selectionStart.coerceAtLeast(0), "# ") })
        formatBar.addView(actionButton("قائمة") { body.text.insert(body.selectionStart.coerceAtLeast(0), "- ") })
        formatBar.addView(actionButton("مربع مهمة") { body.text.insert(body.selectionStart.coerceAtLeast(0), "- [ ] ") })
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(title); addView(projectPicker); addView(taskPicker); addView(dailyTaskPicker); addView(markdownEditor) }
        AlertDialog.Builder(this).setTitle(t(if (entry == null) "تدوينة جديدة" else "تعديل التدوينة")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ ->
                val projectId = projects.getOrNull(projectPicker.selectedItemPosition - 1)?.id
                val templateId = templates.getOrNull(taskPicker.selectedItemPosition - 1)?.id
                val dailyTaskId = dailyTasks.getOrNull(dailyTaskPicker.selectedItemPosition - 1)?.id
                    // Keep an old link only if the picker could not offer it (archived or from another day).
                    ?: entry?.dailyTaskId?.takeIf { old -> dailyTasks.none { it.id == old } }
                val linkedProjectId = projectId ?: entry?.projectId?.takeIf { old -> projects.none { it.id == old } }
                val linkedTemplateId = templateId ?: entry?.taskTemplateId?.takeIf { old -> templates.none { it.id == old } }
                perform("تم حفظ التدوينة") { journalRepository.save(title.text.toString(), body.text.toString(), entry?.id, linkedProjectId, linkedTemplateId, dailyTaskId) }
                showJournal()
            }.show()
    }

    private fun promptJournalTemplate(template: JournalTemplate?, initialName: String = "", initialBody: String = "") {
        val name = input("اسم القالب").apply { setText(template?.name ?: initialName) }
        val (markdownEditor, body) = buildMarkdownEditor(template?.markdown ?: initialBody)
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; addView(name); addView(markdownEditor) }
        AlertDialog.Builder(this).setTitle(t("قالب تدوين")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ -> perform("تم حفظ القالب") { journalRepository.saveTemplate(name.text.toString(), body.text.toString(), template?.id) }; showJournal() }.show()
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

    private fun showReports() {
        page.removeAllViews()
        page.addView(heading("تقارير الإنجاز"))
        page.addView(label("ملخص الأيام السبعة الأخيرة · محفوظ محليًا"))
        val end = LocalDate.now()
        val reports = (6L downTo 0L).map { offset -> reportsRepository.forDay(end.minusDays(offset).toString()) }
        val taskCount = reports.sumOf { it.taskCount }
        val completedCount = reports.sumOf { it.completedCount }
        val percent = if (reports.isEmpty()) 0.0 else reports.map { it.progressPercent }.average()
        val trackedSeconds = reports.sumOf { it.trackedSeconds }
        page.addView(section("ملخص الأسبوع"))
        page.addView(label("المهام المكتملة: $completedCount من $taskCount"))
        page.addView(label("متوسط الإنجاز اليومي: ${"%.1f".format(percent)}%"))
        page.addView(label("الوقت المسجل: ${formatDuration(trackedSeconds)}"))
        page.addView(section("تفصيل الأيام"))
        reports.forEach { report ->
            page.addView(label("${report.day} · ${report.completedCount}/${report.taskCount} مكتملة · ${"%.1f".format(report.progressPercent)}% · ${formatDuration(report.trackedSeconds)}"))
        }
    }

    private fun promptForDailyTask() {
        val field = input("اسم المهمة")
        AlertDialog.Builder(this)
            .setTitle(t("مهمة جديدة"))
            .setView(field)
            .setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("إضافة")) { _, _ ->
                perform("تمت إضافة المهمة") {
                    dailyRepository.addCustom(field.text.toString(), LocalDate.now().toString())
                }
                showToday()
            }
            .show()
    }

    private fun promptForAmount(task: DailyTask) {
        val field = input("الكمية المنجزة").apply { setText(task.actualAmount.toString()) }
        AlertDialog.Builder(this).setTitle(t("تحديث الإنجاز")).setView(field)
            .setNegativeButton(t("إلغاء"), null).setPositiveButton(t("حفظ")) { _, _ ->
                perform("تم تحديث الإنجاز") { executionRepository.updateQuantity(task.id, field.text.toString().toDouble()) }
                showToday()
            }.show()
    }

    private fun promptForSchedule(taskId: String) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), 0, dp(20), 0) }
        val start = input("وقت البداية (مثال 09:00)"); val end = input("وقت النهاية (مثال 10:00)")
        box.addView(start); box.addView(end)
        AlertDialog.Builder(this).setTitle(t("موعد المهمة")).setView(box).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("حفظ")) { _, _ ->
                perform("تم حفظ الموعد") { executionRepository.setSchedule(taskId, start.text.toString(), end.text.toString()) }
                showToday()
            }.show()
    }

    private fun promptForSubtask(taskId: String) = promptName("مهمة فرعية جديدة") { executionRepository.addSubtask(taskId, it) }
    private fun promptForSideTask(taskId: String) = promptName("مهمة جانبية مؤقتة") { executionRepository.addTemporarySideTask(taskId, it) }

    private fun promptName(title: String, save: (String) -> Unit) {
        val field = input("الاسم")
        AlertDialog.Builder(this).setTitle(t(title)).setView(field).setNegativeButton(t("إلغاء"), null)
            .setPositiveButton(t("إضافة")) { _, _ -> perform("تمت الإضافة") { save(field.text.toString()) }; showToday() }.show()
    }

    private fun promptRecurrence(templateId: String) {
        val labels = arrayOf("يوميًا", "كل يومين", "أيام العمل", "أسبوعيًا", "كل أسبوعين", "شهريًا", "كل شهرين")
        val values = arrayOf("daily", "every_n_days", "workdays", "weekly", "every_n_weeks", "monthly", "every_n_months")
        val intervals = intArrayOf(1, 2, 1, 1, 2, 1, 2)
        AlertDialog.Builder(this).setTitle(t("تكرار المهمة")).setItems(labels.map(::t).toTypedArray()) { _, which ->
            perform("تم إعداد التكرار") { executionRepository.setRecurrence(templateId, values[which], intervals[which]) }
            showLibrary()
        }.setNegativeButton(t("إلغاء"), null).show()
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
            layoutDirection = View.LAYOUT_DIRECTION_LOCALE
        }
        row.addView(label(text), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(actionButton(secondaryAction, action))
        parent.addView(row)
    }

    private fun t(text: String): String = UiText.translate(this, text)

    private fun heading(text: String) = label(text).apply {
        textSize = 21f
        typeface = boldTypeface
        setPadding(0, dp(14), 0, dp(10))
    }

    private fun section(text: String) = label(text).apply {
        textSize = 18f
        typeface = mediumTypeface
        setPadding(0, dp(18), 0, dp(8))
    }

    private fun label(text: String) = TextView(this).apply {
        this.text = t(text)
        textSize = 16f
        textDirection = View.TEXT_DIRECTION_LOCALE
        typeface = regularTypeface
        setPadding(dp(4), dp(8), dp(4), dp(8))
    }

    private fun input(hintText: String) = EditText(this).apply {
        hint = t(hintText)
        textDirection = View.TEXT_DIRECTION_LOCALE
        typeface = regularTypeface
        setSingleLine(true)
    }

    private fun multiInput(hintText: String) = EditText(this).apply {
        hint = t(hintText)
        textDirection = View.TEXT_DIRECTION_LOCALE
        typeface = regularTypeface
        setSingleLine(false)
        gravity = Gravity.TOP or Gravity.START
        minLines = 3
        maxLines = 8
        setPadding(dp(8), dp(8), dp(8), dp(8))
    }

    private fun spinner(items: List<String>) = Spinner(this).apply {
        adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_item, items.map(::t)).also {
            it.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        }
    }

    private fun navButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = t(text)
        typeface = mediumTypeface
        setOnClickListener { action() }
    }

    private fun actionButton(text: String, action: () -> Unit) = Button(this).apply {
        this.text = t(text)
        typeface = mediumTypeface
        setOnClickListener { action() }
    }

    private fun weightedParams() = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
    private fun statusLabel(value: String) = when (value) {
        "completed" -> t("مكتملة")
        "in_progress" -> t("قيد التنفيذ")
        "skipped" -> t("مؤجلة")
        else -> t("معلقة")
    }
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val STATE_SELECTED_DOMAIN = "selected_domain"
        const val REQUEST_MARKDOWN_FOLDER = 4102
        const val REQUEST_BACKUP_EXPORT = 4103
        const val REQUEST_BACKUP_RESTORE = 4104
    }

    private fun syncJournalFolder() {
        val uriText = getSharedPreferences("markdown_folder_sync", MODE_PRIVATE).getString("tree_uri", null)
        if (uriText == null) {
            status.text = "اختر مجلد Markdown أولًا."
            return
        }
        if (syncInProgress) {
            status.text = "المزامنة جارية بالفعل."
            return
        }
        syncInProgress = true
        status.text = "جارٍ فحص ملفات Markdown ومقارنة التغييرات..."
        syncWorker = Thread {
            val result = runCatching {
                MarkdownFolderSync(this, database, journalRepository).sync(Uri.parse(uriText))
            }
            runOnUiThread {
                syncInProgress = false
                if (isFinishing || isDestroyed) {
                    if (::database.isInitialized) database.close()
                    return@runOnUiThread
                }
                result.onSuccess { sync ->
                    status.text = "المزامنة: تصدير ${sync.exported}، استيراد ${sync.imported}، تحديث من الملفات ${sync.updatedFromFiles}، تعارضات ${sync.conflicts.size}، ملفات مفقودة ${sync.missingFiles.size}"
                    if (sync.conflicts.isNotEmpty() || sync.missingFiles.isNotEmpty()) {
                        AlertDialog.Builder(this).setTitle(t("تحتاج المزامنة إلى مراجعة"))
                            .setMessage(t("لم يتم استبدال الملفات المتعارضة أو المفقودة تلقائيًا.\n") +
                                (sync.conflicts.take(8).joinToString("\n").ifBlank { "لا توجد تعارضات" }) +
                                if (sync.missingFiles.isEmpty()) "" else t("\nملفات مفقودة:\n") + sync.missingFiles.take(8).joinToString("\n"))
                            .setPositiveButton(t("حسنًا"), null).show()
                    }
                    showJournal()
                }.onFailure { error ->
                    status.text = "تعذرت المزامنة: " + (error.message ?: "خطأ غير معروف")
                }
            }
        }.apply { name = "LiveManager-Markdown-Sync"; isDaemon = true; start() }
    }

    @Deprecated("Use the document picker result callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode == RESULT_OK && requestCode == REQUEST_BACKUP_EXPORT) {
            val uri = data?.data ?: return
            val result = runCatching { DatabaseBackupManager(this, database).export(uri) }
            showLibrary()
            result.onSuccess { status.text = "تم تصدير النسخة الاحتياطية بنجاح." }
                .onFailure { status.text = "تعذر تصدير النسخة: " + (it.message ?: "خطأ غير معروف") }
            return
        }
        if (resultCode == RESULT_OK && requestCode == REQUEST_BACKUP_RESTORE) {
            val uri = data?.data ?: return
            AlertDialog.Builder(this).setTitle(t("تأكيد استعادة النسخة"))
                .setMessage(t("ستُستبدل بيانات Live Manager الحالية بمحتوى النسخة المختارة. سيجري فحص الملف أولًا، والاحتفاظ بنسخة رجوع أثناء الاستعادة."))
                .setNegativeButton(t("إلغاء"), null)
                .setPositiveButton(t("استعادة")) { _, _ ->
                    val result = runCatching { DatabaseBackupManager(this, database).restore(uri) }
                    result.onSuccess {
                        showToday()
                        status.text = "تمت استعادة النسخة الاحتياطية بنجاح."
                    }.onFailure {
                        status.text = "تعذرت الاستعادة: " + (it.message ?: "خطأ غير معروف")
                    }
                }.show()
            return
        }
        if (requestCode == REQUEST_MARKDOWN_FOLDER && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            val requiredFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            val flags = data.flags and requiredFlags
            if (flags != requiredFlags) {
                status.text = "لم يمنح مزود الملفات صلاحية القراءة والكتابة معًا. اختر مجلدًا آخر."
                return
            }
            val permissionSaved = runCatching { contentResolver.takePersistableUriPermission(uri, flags) }.isSuccess
            if (!permissionSaved) {
                status.text = "تعذر حفظ صلاحية المجلد للاستخدام لاحقًا. أعد اختيار مجلد من مزود ملفات يدعم الصلاحيات الدائمة."
                return
            }
            getSharedPreferences("markdown_folder_sync", MODE_PRIVATE).edit().putString("tree_uri", uri.toString()).apply()
            status.text = "تم ربط المجلد بصلاحية دائمة. اضغط مزامنة الآن لبدء المقارنة الآمنة."
            showJournal()
        }
    }

    override fun onDestroy() {
        if (::database.isInitialized && !syncInProgress) database.close()
        super.onDestroy()
    }
}
