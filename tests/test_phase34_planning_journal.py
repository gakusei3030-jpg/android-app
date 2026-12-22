"""SQLite behavior tests for project planning and journal persistence (phase 3/4)."""
import pathlib
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
MIGRATIONS = ROOT / "src" / "database" / "migrations"


class PlanningJournalTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys=ON")
        self.db.executescript((MIGRATIONS / "001_initial.sql").read_text(encoding="utf-8"))
        self.db.executescript((MIGRATIONS / "002_execution.sql").read_text(encoding="utf-8"))
        self.db.executescript((MIGRATIONS / "003_planning_journal.sql").read_text(encoding="utf-8"))
        self.db.execute("INSERT INTO projects(id,name) VALUES('p1','مشروع القراءة')")
        self.db.execute("INSERT INTO task_templates(id,project_id,name) VALUES('t1','p1','قراءة يومية')")

    def tearDown(self):
        self.db.close()

    def test_project_plan_has_complete_planning_fields(self):
        self.db.execute("INSERT INTO project_plans(id,project_id,goal,reason,verifiable_outcome,resources,progress_metric,blockers,solutions,review_date,target_date) VALUES('pl1','p1','إنهاء كتاب','التعلم','ملخص مكتمل','كتاب','الفصول','ضيق الوقت','قراءة يومية','2027-01-01','2027-02-01')")
        self.db.execute("INSERT INTO plan_stages(id,plan_id,name) VALUES('s1','pl1','المرحلة الأولى')")
        self.db.execute("INSERT INTO plan_steps(id,stage_id,name,estimated_minutes) VALUES('st1','s1','قراءة الفصل الأول',30)")
        result = self.db.execute("SELECT name,estimated_minutes FROM plan_steps WHERE id='st1'").fetchone()
        self.assertEqual(result, ('قراءة الفصل الأول', 30))

    def test_daily_task_can_link_to_planned_step_without_changing_existing_snapshot(self):
        self.db.execute("INSERT INTO project_plans(id,project_id,goal) VALUES('pl1','p1','إنهاء كتاب')")
        self.db.execute("INSERT INTO plan_stages(id,plan_id,name) VALUES('s1','pl1','الفصل الأول')")
        self.db.execute("INSERT INTO plan_steps(id,stage_id,name) VALUES('st1','s1','صفحات البداية')")
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type,plan_step_id) VALUES('d1','2026-12-22','نسخة اليوم','boolean','st1')")
        self.db.execute("UPDATE plan_steps SET status='completed' WHERE id='st1'")
        self.assertEqual(self.db.execute("SELECT name_snapshot FROM daily_tasks WHERE id='d1'").fetchone()[0], 'نسخة اليوم')

    def test_journal_markdown_search_and_optional_project_link(self):
        body = '# ملاحظات القراءة\n- إنهاء الفصل الأول'
        self.db.execute("INSERT INTO journal_entries(id,title,body_markdown,project_id) VALUES('j1','جلسة اليوم',?,'p1')", (body,))
        self.assertEqual(self.db.execute("SELECT body_markdown FROM journal_entries WHERE id='j1'").fetchone()[0], body)
        self.assertEqual(self.db.execute("SELECT id FROM journal_entries WHERE body_markdown LIKE '%الفصل الأول%'").fetchone()[0], 'j1')

    def test_journal_templates_copy_body_without_mutating_template(self):
        self.db.execute("INSERT INTO journal_templates(id,name,body_markdown) VALUES('jt1','مراجعة','## ماذا أنجزت؟')")
        self.db.execute("INSERT INTO journal_entries(id,title,body_markdown) SELECT 'j1',name,body_markdown FROM journal_templates WHERE id='jt1'")
        self.db.execute("UPDATE journal_entries SET body_markdown='إجابة' WHERE id='j1'")
        self.assertEqual(self.db.execute("SELECT body_markdown FROM journal_templates WHERE id='jt1'").fetchone()[0], '## ماذا أنجزت؟')

    def test_plan_and_journal_links_are_foreign_key_safe(self):
        self.db.execute("INSERT INTO journal_entries(id,title,body_markdown,project_id) VALUES('j1','مراجعة','نص','p1')")
        self.db.execute("DELETE FROM projects WHERE id='p1'")
        self.assertIsNone(self.db.execute("SELECT project_id FROM journal_entries WHERE id='j1'").fetchone()[0])
        self.assertEqual(self.db.execute("PRAGMA foreign_key_check").fetchall(), [])


if __name__ == "__main__":
    unittest.main()
