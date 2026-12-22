"""Executable checks for the Live Manager SQLite schema (Python 3 stdlib only)."""
import pathlib
import sqlite3
import unittest

SCHEMA = pathlib.Path(__file__).resolve().parents[1] / "src" / "database" / "schema.sql"


class SchemaTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys = ON")
        self.db.executescript(SCHEMA.read_text(encoding="utf-8"))

    def tearDown(self):
        self.db.close()

    def test_core_tables_are_created(self):
        actual = {row[0] for row in self.db.execute(
            "SELECT name FROM sqlite_master WHERE type='table'"
        )}
        self.assertTrue({"categories", "projects", "task_templates", "daily_tasks",
                         "subtasks", "timer_sessions", "schema_migrations"} <= actual)

    def test_daily_task_is_a_snapshot_not_a_live_template_reference(self):
        self.db.execute("INSERT INTO task_templates(id,name) VALUES('t1','قراءة')")
        self.db.execute("INSERT INTO daily_tasks(id,template_id,day,name_snapshot,tracking_type) "
                        "VALUES('d1','t1','2026-12-21','قراءة','boolean')")
        self.db.execute("UPDATE task_templates SET name='اسم جديد' WHERE id='t1'")
        name = self.db.execute("SELECT name_snapshot FROM daily_tasks WHERE id='d1'").fetchone()[0]
        self.assertEqual(name, "قراءة")

    def test_quantity_template_requires_target_and_unit(self):
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("INSERT INTO task_templates(id,name,tracking_type) "
                            "VALUES('t1','مشي','quantity')")

    def test_project_status_is_restricted(self):
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("INSERT INTO projects(id,name,status) VALUES('p1','مشروع','unknown')")

    def test_subtask_is_removed_with_its_daily_task(self):
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type) "
                        "VALUES('d1','2026-12-21','مهمة','boolean')")
        self.db.execute("INSERT INTO subtasks(id,daily_task_id,name) VALUES('s1','d1','خطوة')")
        self.db.execute("DELETE FROM daily_tasks WHERE id='d1'")
        self.assertEqual(self.db.execute("SELECT count(*) FROM subtasks").fetchone()[0], 0)

    def test_foreign_key_integrity_is_clean(self):
        self.assertEqual(self.db.execute("PRAGMA foreign_key_check").fetchall(), [])


if __name__ == "__main__":
    unittest.main()
