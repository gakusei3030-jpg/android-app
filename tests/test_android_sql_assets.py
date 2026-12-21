"""Checks that the SQL assets actually packaged by Android match a usable v2 schema."""
import pathlib
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app" / "src" / "main" / "assets"
MIGRATIONS = ROOT / "src" / "database" / "migrations"


class AndroidSqlAssetTests(unittest.TestCase):
    def test_fresh_install_asset_creates_phase_two_schema(self):
        db = sqlite3.connect(":memory:")
        db.executescript((ASSETS / "schema.sql").read_text(encoding="utf-8"))
        tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
        self.assertTrue({"daily_tasks", "recurrence_rules", "timer_sessions", "subtasks", "daily_side_tasks"} <= tables)
        self.assertEqual(db.execute("SELECT value FROM app_settings WHERE key='auto_complete_quantitative'").fetchone()[0], "1")
        db.close()

    def test_android_upgrade_asset_preserves_existing_stage_one_task(self):
        db = sqlite3.connect(":memory:")
        db.execute("PRAGMA foreign_keys=ON")
        db.executescript((MIGRATIONS / "001_initial.sql").read_text(encoding="utf-8"))
        db.execute("INSERT INTO task_templates(id,name) VALUES('t','قالب')")
        db.execute("INSERT INTO daily_tasks(id,template_id,day,name_snapshot,tracking_type) VALUES('d','t','2026-12-20','مهمة محفوظة','boolean')")
        db.executescript((ASSETS / "migrations" / "002_execution.sql").read_text(encoding="utf-8"))
        self.assertEqual(db.execute("SELECT name_snapshot FROM daily_tasks WHERE id='d'").fetchone()[0], "مهمة محفوظة")
        self.assertTrue(db.execute("SELECT 1 FROM sqlite_master WHERE name='idx_timer_single_active'").fetchone())
        db.close()


if __name__ == "__main__":
    unittest.main()
