"""Stage 1 SQLite acceptance tests for projects, templates, daily tasks, and history."""
import pathlib
import sqlite3
import unittest

SCHEMA = pathlib.Path(__file__).resolve().parents[1] / "src" / "database" / "schema.sql"


class StageOneDataTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys = ON")
        self.db.executescript(SCHEMA.read_text(encoding="utf-8"))
        self.db.execute("INSERT INTO categories(id,name) VALUES('c1','التعلم')")
        self.db.execute("INSERT INTO projects(id,category_id,name) VALUES('p1','c1','القراءة')")
        self.db.execute("INSERT INTO task_templates(id,project_id,name,tracking_type,unit,target_amount) "
                        "VALUES('t1','p1','قراءة صفحات','quantity','صفحة',20)")

    def tearDown(self):
        self.db.close()

    def test_library_template_is_linked_to_its_project_and_category(self):
        row = self.db.execute(
            "SELECT c.name,p.name,t.name FROM task_templates t "
            "JOIN projects p ON p.id=t.project_id "
            "JOIN categories c ON c.id=p.category_id WHERE t.id='t1'"
        ).fetchone()
        self.assertEqual(row, ('التعلم', 'القراءة', 'قراءة صفحات'))

    def test_daily_copy_keeps_its_snapshot_after_library_changes(self):
        self.db.execute(
            "INSERT INTO daily_tasks(id,template_id,project_id,day,name_snapshot,tracking_type,unit_snapshot,target_amount) "
            "SELECT 'd1',id,project_id,'2026-12-21',name,tracking_type,unit,target_amount "
            "FROM task_templates WHERE id='t1'"
        )
        self.db.execute("UPDATE task_templates SET name='قراءة جديدة',unit='فصل',target_amount=5 WHERE id='t1'")
        snapshot = self.db.execute(
            "SELECT name_snapshot,unit_snapshot,target_amount FROM daily_tasks WHERE id='d1'"
        ).fetchone()
        self.assertEqual(snapshot, ('قراءة صفحات', 'صفحة', 20.0))

    def test_history_keeps_actual_progress_when_template_is_archived(self):
        self.db.execute(
            "INSERT INTO daily_tasks(id,template_id,project_id,day,name_snapshot,tracking_type,unit_snapshot,target_amount,actual_amount,status) "
            "VALUES('d1','t1','p1','2026-12-20','قراءة صفحات','quantity','صفحة',20,12,'in_progress')"
        )
        self.db.execute("UPDATE task_templates SET is_active=0 WHERE id='t1'")
        row = self.db.execute(
            "SELECT name_snapshot,actual_amount,status FROM daily_tasks WHERE day='2026-12-20'"
        ).fetchone()
        self.assertEqual(row, ('قراءة صفحات', 12.0, 'in_progress'))

    def test_today_and_past_day_are_queryable_separately(self):
        self.db.execute(
            "INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type) VALUES"
            "('d1','2026-12-20','مهمة سابقة','boolean'),('d2','2026-12-21','مهمة اليوم','boolean')"
        )
        today = self.db.execute("SELECT name_snapshot FROM daily_tasks WHERE day=? ORDER BY sort_order", ('2026-12-21',)).fetchall()
        history = self.db.execute("SELECT name_snapshot FROM daily_tasks WHERE day<? ORDER BY day DESC", ('2026-12-21',)).fetchall()
        self.assertEqual(today, [('مهمة اليوم',)])
        self.assertEqual(history, [('مهمة سابقة',)])


if __name__ == "__main__":
    unittest.main()
