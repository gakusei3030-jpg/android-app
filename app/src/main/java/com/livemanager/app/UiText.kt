package com.livemanager.app

import android.content.Context

/**
 * Localized labels for the classic Android views. User-authored names and Markdown
 * content are intentionally left untouched.
 */
internal object UiText {
    private val translations = mapOf(
        "بحث" to arrayOf("Search", "検索", "Buscar", "Ara"),
        "صفحة جديدة" to arrayOf("New page", "新しいページ", "Página nueva", "Yeni sayfa"),
        "مجموعة جديدة" to arrayOf("New group", "新しいグループ", "Grupo nuevo", "Yeni grup"),
        "المجموعات" to arrayOf("Groups", "グループ", "Grupos", "Gruplar"),
        "إعادة تسمية المجموعة" to arrayOf("Rename group", "グループ名を変更", "Renombrar grupo", "Grubu yeniden adlandır"),
        "نقل المجموعة" to arrayOf("Move group", "グループを移動", "Mover grupo", "Grubu taşı"),
        "حذف المجموعة مع الاحتفاظ بالصفحات" to arrayOf("Delete group, keep pages", "ページを残してグループを削除", "Eliminar grupo y conservar páginas", "Sayfaları koruyarak grubu sil"),
        "حذف المجموعة؟" to arrayOf("Delete group?", "グループを削除しますか？", "¿Eliminar grupo?", "Grup silinsin mi?"),
        "إلغاء" to arrayOf("Cancel", "キャンセル", "Cancelar", "İptal"),
        "حذف" to arrayOf("Delete", "削除", "Eliminar", "Sil"),
        "الصفحات" to arrayOf("Pages", "ページ", "Páginas", "Sayfalar"),
        "لا توجد صفحات مطابقة. أنشئ صفحة للبدء." to arrayOf("No matching pages. Create a page to get started.", "一致するページはありません。新しいページを作成してください。", "No hay páginas coincidentes. Crea una para empezar.", "Eşleşen sayfa yok. Başlamak için bir sayfa oluşturun."),
        "العودة إلى الصفحات" to arrayOf("Back to pages", "ページに戻る", "Volver a páginas", "Sayfalara dön"),
        "لا توجد روابط داخلية." to arrayOf("No internal links.", "内部リンクはありません。", "No hay enlaces internos.", "Dahili bağlantı yok."),
        "روابط عكسية" to arrayOf("Backlinks", "バックリンク", "Enlaces inversos", "Geri bağlantılar"),
        "الارتباطات مع بقية التطبيق" to arrayOf("Links to the rest of the app", "アプリ内の関連項目", "Vínculos con el resto de la aplicación", "Uygulamanın diğer bölümlerine bağlantılar"),
        "لا توجد ارتباطات بعد." to arrayOf("No links yet.", "関連付けはまだありません。", "Aún no hay vínculos.", "Henüz bağlantı yok."),
        "مشروع" to arrayOf("Project", "プロジェクト", "Proyecto", "Proje"),
        "يومية" to arrayOf("Journal entry", "日記", "Entrada del diario", "Günlük kaydı"),
        "قالب مهمة" to arrayOf("Task template", "タスクテンプレート", "Plantilla de tarea", "Görev şablonu"),
        "مهمة يومية" to arrayOf("Daily task", "毎日のタスク", "Tarea diaria", "Günlük görev"),
        "تمت إزالة الارتباط" to arrayOf("Link removed", "リンクを削除しました", "Vínculo eliminado", "Bağlantı kaldırıldı"),
        "ربط بمشروع" to arrayOf("Link to project", "プロジェクトにリンク", "Vincular a proyecto", "Projeye bağla"),
        "ربط بتدوينة" to arrayOf("Link to journal entry", "日記にリンク", "Vincular a entrada", "Günlük kaydına bağla"),
        "ربط بقالب مهمة" to arrayOf("Link to task template", "タスクテンプレートにリンク", "Vincular a plantilla", "Görev şablonuna bağla"),
        "ربط بمهمة اليوم" to arrayOf("Link to today's task", "今日のタスクにリンク", "Vincular a tarea de hoy", "Bugünün görevine bağla"),
        "حذف الصفحة؟" to arrayOf("Delete page?", "ページを削除しますか？", "¿Eliminar página?", "Sayfa silinsin mi?"),
        "ربط" to arrayOf("Link", "リンク", "Vincular", "Bağla"),
        "تم ربط العنصر بالصفحة" to arrayOf("Item linked to page", "項目をページにリンクしました", "Elemento vinculado a la página", "Öğe sayfaya bağlandı"),
        "اسم المجموعة" to arrayOf("Group name", "グループ名", "Nombre del grupo", "Grup adı"),
        "حفظ" to arrayOf("Save", "保存", "Guardar", "Kaydet"),
        "تم إنشاء المجموعة" to arrayOf("Group created", "グループを作成しました", "Grupo creado", "Grup oluşturuldu"),
        "تم تحديث اسم المجموعة" to arrayOf("Group name updated", "グループ名を更新しました", "Nombre del grupo actualizado", "Grup adı güncellendi"),
        "المستوى الأعلى" to arrayOf("Top level", "最上位", "Nivel superior", "En üst düzey"),
        "نقل" to arrayOf("Move", "移動", "Mover", "Taşı"),
        "تم نقل المجموعة" to arrayOf("Group moved", "グループを移動しました", "Grupo movido", "Grup taşındı"),
        "عنوان الصفحة" to arrayOf("Page title", "ページタイトル", "Título de la página", "Sayfa başlığı"),
        "وسوم مفصولة بفواصل" to arrayOf("Tags separated by commas", "カンマ区切りのタグ", "Etiquetas separadas por comas", "Virgülle ayrılmış etiketler"),
        "دون مجموعة" to arrayOf("No group", "グループなし", "Sin grupo", "Grup yok"),
        "صفحة معرفة جديدة" to arrayOf("New knowledge page", "新しいナレッジページ", "Nueva página de conocimiento", "Yeni bilgi sayfası"),
        "تعديل صفحة المعرفة" to arrayOf("Edit knowledge page", "ナレッジページを編集", "Editar página de conocimiento", "Bilgi sayfasını düzenle"),
        "تم حفظ الصفحة" to arrayOf("Page saved", "ページを保存しました", "Página guardada", "Sayfa kaydedildi"),
        "اليوم" to arrayOf("Today", "今日", "Hoy", "Bugün"),
        "إضافة مهمة لليوم" to arrayOf("Add task for today", "今日のタスクを追加", "Añadir tarea para hoy", "Bugün için görev ekle"),
        "إضافة مهمة من المكتبة" to arrayOf("Add task from library", "ライブラリからタスクを追加", "Añadir tarea de la biblioteca", "Kitaplıktan görev ekle"),
        "لا توجد مهام اليوم. أضف مهمة أو اختر قالبًا من المكتبة." to arrayOf("No tasks today. Add a task or choose a library template.", "今日のタスクはありません。タスクを追加するか、ライブラリのテンプレートを選択してください。", "No hay tareas hoy. Añade una o elige una plantilla.", "Bugün görev yok. Bir görev ekleyin veya kitaplıktan şablon seçin."),
        "تحديث الإنجاز" to arrayOf("Update progress", "進捗を更新", "Actualizar progreso", "İlerlemeyi güncelle"),
        "إعادة فتح المهمة" to arrayOf("Reopen task", "タスクを再開", "Reabrir tarea", "Görevi yeniden aç"),
        "إكمال المهمة" to arrayOf("Complete task", "タスクを完了", "Completar tarea", "Görevi tamamla"),
        "موعد المهمة" to arrayOf("Task schedule", "タスクの予定", "Horario de la tarea", "Görev zamanlaması"),
        "إيقاف المؤقت" to arrayOf("Stop timer", "タイマーを停止", "Detener temporizador", "Zamanlayıcıyı durdur"),
        "بدء / استئناف المؤقت" to arrayOf("Start / resume timer", "タイマーを開始／再開", "Iniciar / reanudar temporizador", "Zamanlayıcıyı başlat / sürdür"),
        "المهام الفرعية" to arrayOf("Subtasks", "サブタスク", "Subtareas", "Alt görevler"),
        "إضافة مهمة فرعية" to arrayOf("Add subtask", "サブタスクを追加", "Añadir subtarea", "Alt görev ekle"),
        "المهام الجانبية" to arrayOf("Side tasks", "関連タスク", "Tareas secundarias", "Yan görevler"),
        "إضافة مهمة جانبية مؤقتة" to arrayOf("Add temporary side task", "一時的な関連タスクを追加", "Añadir tarea secundaria temporal", "Geçici yan görev ekle"),
        "المكتبة" to arrayOf("Library", "ライブラリ", "Biblioteca", "Kitaplık"),
        "النسخ الاحتياطي والاستعادة" to arrayOf("Backup and restore", "バックアップと復元", "Copia de seguridad y restauración", "Yedekleme ve geri yükleme"),
        "تصدير نسخة احتياطية" to arrayOf("Export backup", "バックアップをエクスポート", "Exportar copia de seguridad", "Yedeği dışa aktar"),
        "استعادة نسخة احتياطية" to arrayOf("Restore backup", "バックアップを復元", "Restaurar copia de seguridad", "Yedeği geri yükle"),
        "التصنيفات" to arrayOf("Categories", "カテゴリ", "Categorías", "Kategoriler"),
        "اسم التصنيف" to arrayOf("Category name", "カテゴリ名", "Nombre de categoría", "Kategori adı"),
        "إضافة تصنيف" to arrayOf("Add category", "カテゴリを追加", "Añadir categoría", "Kategori ekle"),
        "المشاريع" to arrayOf("Projects", "プロジェクト", "Proyectos", "Projeler"),
        "اسم المشروع" to arrayOf("Project name", "プロジェクト名", "Nombre del proyecto", "Proje adı"),
        "دون تصنيف" to arrayOf("No category", "カテゴリなし", "Sin categoría", "Kategori yok"),
        "إضافة مشروع" to arrayOf("Add project", "プロジェクトを追加", "Añadir proyecto", "Proje ekle"),
        "قوالب المهام" to arrayOf("Task templates", "タスクテンプレート", "Plantillas de tareas", "Görev şablonları"),
        "اسم قالب المهمة" to arrayOf("Task template name", "タスクテンプレート名", "Nombre de plantilla", "Görev şablonu adı"),
        "دون مشروع" to arrayOf("No project", "プロジェクトなし", "Sin proyecto", "Proje yok"),
        "إضافة قالب مهمة عادية" to arrayOf("Add standard task template", "通常タスクのテンプレートを追加", "Añadir plantilla de tarea estándar", "Standart görev şablonu ekle"),
        "إضافة قالب مهمة كمية" to arrayOf("Add quantitative task template", "数量タスクのテンプレートを追加", "Añadir plantilla de tarea cuantitativa", "Nicel görev şablonu ekle"),
        "وحدة القياس، مثل صفحة أو دقيقة" to arrayOf("Unit, e.g. page or minute", "単位（ページ、分など）", "Unidad, p. ej., página o minuto", "Birim, ör. sayfa veya dakika"),
        "الهدف الرقمي" to arrayOf("Numeric target", "数値目標", "Objetivo numérico", "Sayısal hedef"),
        "لليوم" to arrayOf("For today", "今日に追加", "Para hoy", "Bugün için"),
        "ضبط التكرار" to arrayOf("Set recurrence", "繰り返しを設定", "Configurar repetición", "Yinelemeyi ayarla"),
        "إيقاف التكرار" to arrayOf("Disable recurrence", "繰り返しを停止", "Desactivar repetición", "Yinelemeyi kapat"),
        "أرشفة القالب" to arrayOf("Archive template", "テンプレートをアーカイブ", "Archivar plantilla", "Şablonu arşivle"),
        "تخطيط المشاريع" to arrayOf("Project planning", "プロジェクト計画", "Planificación de proyectos", "Proje planlama"),
        "حدود الخطوات والوقت لليوم" to arrayOf("Daily step and time limits", "1日のステップ数と時間の上限", "Límites diarios de pasos y tiempo", "Günlük adım ve süre sınırları"),
        "خطة المشروع" to arrayOf("Project plan", "プロジェクト計画", "Plan del proyecto", "Proje planı"),
        "تعديل تفاصيل الخطة" to arrayOf("Edit plan details", "計画の詳細を編集", "Editar detalles del plan", "Plan ayrıntılarını düzenle"),
        "اقتراح الخطوة التالية لليوم" to arrayOf("Suggest next step for today", "今日の次のステップを提案", "Sugerir siguiente paso para hoy", "Bugün için sonraki adımı öner"),
        "إضافة مرحلة" to arrayOf("Add stage", "ステージを追加", "Añadir etapa", "Aşama ekle"),
        "أضف الخطوة إلى جدول اليوم" to arrayOf("Add step to today's schedule", "ステップを今日の予定に追加", "Añadir paso al horario de hoy", "Adımı bugünün programına ekle"),
        "التدوين" to arrayOf("Journal", "日記", "Diario", "Günlük"),
        "اختيار مجلد Markdown" to arrayOf("Choose Markdown folder", "Markdownフォルダーを選択", "Elegir carpeta Markdown", "Markdown klasörünü seç"),
        "مزامنة مجلد Markdown الآن" to arrayOf("Sync Markdown folder now", "Markdownフォルダーを今すぐ同期", "Sincronizar carpeta Markdown ahora", "Markdown klasörünü şimdi eşitle"),
        "تدوينة جديدة" to arrayOf("New journal entry", "新しい日記", "Nueva entrada", "Yeni günlük kaydı"),
        "قوالب التدوين" to arrayOf("Journal templates", "日記テンプレート", "Plantillas del diario", "Günlük şablonları"),
        "إنشاء قالب" to arrayOf("Create template", "テンプレートを作成", "Crear plantilla", "Şablon oluştur"),
        "التدوينات" to arrayOf("Entries", "エントリー", "Entradas", "Kayıtlar"),
        "تعديل التدوينة" to arrayOf("Edit entry", "エントリーを編集", "Editar entrada", "Kaydı düzenle"),
        "حفظ كقالب" to arrayOf("Save as template", "テンプレートとして保存", "Guardar como plantilla", "Şablon olarak kaydet"),
        "عنوان التدوينة" to arrayOf("Entry title", "エントリーのタイトル", "Título de la entrada", "Kayıt başlığı"),
        "اسم المهمة" to arrayOf("Task name", "タスク名", "Nombre de la tarea", "Görev adı"),
        "مهمة جديدة" to arrayOf("New task", "新しいタスク", "Nueva tarea", "Yeni görev"),
        "إضافة" to arrayOf("Add", "追加", "Añadir", "Ekle"),
        "الكمية المنجزة" to arrayOf("Completed amount", "完了した数量", "Cantidad completada", "Tamamlanan miktar"),
        "وقت البداية (مثال 09:00)" to arrayOf("Start time (e.g. 09:00)", "開始時刻（例 09:00）", "Hora de inicio (p. ej. 09:00)", "Başlangıç saati (örn. 09:00)"),
        "وقت النهاية (مثال 10:00)" to arrayOf("End time (e.g. 10:00)", "終了時刻（例 10:00）", "Hora de fin (p. ej. 10:00)", "Bitiş saati (örn. 10:00)"),
        "يوميًا" to arrayOf("Daily", "毎日", "Diariamente", "Günlük"),
        "كل يومين" to arrayOf("Every two days", "2日ごと", "Cada dos días", "İki günde bir"),
        "أيام العمل" to arrayOf("Workdays", "平日", "Días laborables", "İş günleri"),
        "أسبوعيًا" to arrayOf("Weekly", "毎週", "Semanalmente", "Haftalık"),
        "كل أسبوعين" to arrayOf("Every two weeks", "2週間ごと", "Cada dos semanas", "İki haftada bir"),
        "شهريًا" to arrayOf("Monthly", "毎月", "Mensualmente", "Aylık"),
        "كل شهرين" to arrayOf("Every two months", "2か月ごと", "Cada dos meses", "İki ayda bir"),
        "تكرار المهمة" to arrayOf("Task recurrence", "タスクの繰り返し", "Repetición de tarea", "Görev yinelemesi"),
        "السجل التاريخي" to arrayOf("History", "履歴", "Historial", "Geçmiş"),
        "تقارير الإنجاز" to arrayOf("Progress reports", "進捗レポート", "Informes de progreso", "İlerleme raporları"),
        "إغلاق" to arrayOf("Close", "閉じる", "Cerrar", "Kapat"),
        "مكتملة" to arrayOf("Completed", "完了", "Completada", "Tamamlandı"),
        "قيد التنفيذ" to arrayOf("In progress", "進行中", "En curso", "Devam ediyor"),
        "مؤجلة" to arrayOf("Skipped", "スキップ", "Omitida", "Atlandı"),
        "معلقة" to arrayOf("Pending", "保留中", "Pendiente", "Beklemede")
    )

    fun translate(context: Context, source: String): String {
        val language = context.resources.configuration.locales[0]?.language ?: "ar"
        val index = when (language) {
            "en" -> 0
            "ja" -> 1
            "es" -> 2
            "tr" -> 3
            else -> return source
        }
        translations[source]?.getOrNull(index)?.let { return it }
        return translateDynamic(source, index)
    }

    private fun translateDynamic(source: String, language: Int): String {
        val prefixes = listOf(
            "الإنجاز: " to arrayOf("Progress: ", "進捗: ", "Progreso: ", "İlerleme: "),
            "الوقت المسجل: " to arrayOf("Recorded time: ", "記録時間: ", "Tiempo registrado: ", "Kaydedilen süre: "),
            "ملاحظات: " to arrayOf("Notes: ", "メモ: ", "Notas: ", "Notlar: "),
            "آخر تحديث: " to arrayOf("Last updated: ", "最終更新: ", "Última actualización: ", "Son güncelleme: "),
            "الهدف: " to arrayOf("Goal: ", "目標: ", "Objetivo: ", "Hedef: "),
            "سبب المشروع: " to arrayOf("Reason: ", "理由: ", "Motivo: ", "Neden: "),
            "الموارد: " to arrayOf("Resources: ", "リソース: ", "Recursos: ", "Kaynaklar: "),
            "مقياس التقدم: " to arrayOf("Progress metric: ", "進捗指標: ", "Métrica de progreso: ", "İlerleme ölçütü: "),
            "العوائق: " to arrayOf("Blockers: ", "障害: ", "Obstáculos: ", "Engeller: "),
            "تعديل الخطوة: " to arrayOf("Edit step: ", "ステップを編集: ", "Editar paso: ", "Adımı düzenle: "),
            "تعذرت المزامنة: " to arrayOf("Sync failed: ", "同期に失敗しました: ", "Error de sincronización: ", "Eşitleme başarısız: "),
            "تعذر تصدير النسخة: " to arrayOf("Backup export failed: ", "バックアップのエクスポートに失敗: ", "Error al exportar copia: ", "Yedek dışa aktarılamadı: "),
            "تعذرت الاستعادة: " to arrayOf("Restore failed: ", "復元に失敗しました: ", "Error al restaurar: ", "Geri yükleme başarısız: ")
        )
        prefixes.firstOrNull { source.startsWith(it.first) }?.let {
            return it.second[language] + source.removePrefix(it.first)
        }
        return source
    }
}
