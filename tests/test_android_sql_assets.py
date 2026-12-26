"""Checks that the SQL assets actually packaged by Android match a canonical v4 schema."""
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
        self.assertTrue({"daily_tasks", "recurrence_rules", "timer_sessions", "subtasks", "daily_side_tasks", "knowledge_pages", "knowledge_groups", "knowledge_tags", "knowledge_links", "knowledge_entity_links", "journal_sync_files"} <= tables)
        self.assertEqual(db.execute("SELECT value FROM app_settings WHERE key='auto_complete_quantitative'").fetchone()[0], "1")
        db.close()

    def test_fresh_install_asset_creates_planning_and_journal_schema(self):
        db = sqlite3.connect(":memory:")
        db.executescript((ASSETS / "schema.sql").read_text(encoding="utf-8"))
        tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
        self.assertTrue({"project_plans", "plan_stages", "plan_steps", "journal_entries", "journal_templates"} <= tables)
        self.assertEqual(db.execute("SELECT MAX(version) FROM schema_migrations").fetchone()[0], 4)
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
        db.close()

    def test_packaged_fresh_schema_matches_canonical_columns(self):
        source = sqlite3.connect(":memory:")
        packaged = sqlite3.connect(":memory:")
        source.executescript((ROOT / "src" / "database" / "schema.sql").read_text(encoding="utf-8"))
        packaged.executescript((ASSETS / "schema.sql").read_text(encoding="utf-8"))
        tables = {r[0] for r in source.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")}
        self.assertEqual(tables, {r[0] for r in packaged.execute("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'")})
        for table in tables:
            cols = lambda db: [(r[1], r[2], r[3], r[4], r[5]) for r in db.execute(f'PRAGMA table_info("{table}")')]
            self.assertEqual(cols(source), cols(packaged), table)
        source.close(); packaged.close()

    def test_v2_database_upgrade_asset_adds_planning_and_journal_tables(self):
        db = sqlite3.connect(":memory:")
        db.execute("PRAGMA foreign_keys=ON")
        migrations = ROOT / "src" / "database" / "migrations"
        db.executescript((migrations / "001_initial.sql").read_text(encoding="utf-8"))
        db.executescript((migrations / "002_execution.sql").read_text(encoding="utf-8"))
        db.executescript((ASSETS / "migrations" / "003_planning_journal.sql").read_text(encoding="utf-8"))
        db.executescript((ASSETS / "migrations" / "004_knowledge.sql").read_text(encoding="utf-8"))
        tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
        self.assertTrue({"project_plans", "plan_stages", "plan_steps", "journal_entries", "journal_templates",
                         "knowledge_pages", "knowledge_groups", "knowledge_tags", "knowledge_links", "knowledge_entity_links", "journal_sync_files"} <= tables)
        self.assertIn("plan_step_id", {r[1] for r in db.execute("PRAGMA table_info(daily_tasks)")})
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
        db.close()

    def test_v1_to_v4_upgrade_preserves_daily_history(self):
        db = sqlite3.connect(":memory:")
        db.execute("PRAGMA foreign_keys=ON")
        migrations = ROOT / "src" / "database" / "migrations"
        db.executescript((migrations / "001_initial.sql").read_text(encoding="utf-8"))
        db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type) VALUES('history','2026-12-20','محفوظة','boolean')")
        db.executescript((ASSETS / "migrations" / "002_execution.sql").read_text(encoding="utf-8"))
        db.executescript((ASSETS / "migrations" / "003_planning_journal.sql").read_text(encoding="utf-8"))
        db.executescript((ASSETS / "migrations" / "004_knowledge.sql").read_text(encoding="utf-8"))
        self.assertEqual(db.execute("SELECT name_snapshot FROM daily_tasks WHERE id='history'").fetchone()[0], "محفوظة")
        self.assertTrue(db.execute("SELECT 1 FROM sqlite_master WHERE name='knowledge_pages'").fetchone())
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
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


    def test_v3_to_v4_upgrade_preserves_existing_journal_and_execution_history(self):
        db = sqlite3.connect(":memory:")
        db.execute("PRAGMA foreign_keys=ON")
        migrations = ROOT / "src" / "database" / "migrations"
        for name in ("001_initial.sql", "002_execution.sql", "003_planning_journal.sql"):
            db.executescript((migrations / name).read_text(encoding="utf-8"))
        db.execute("INSERT INTO projects(id,name) VALUES('p','مشروع محفوظ')")
        db.execute("INSERT INTO task_templates(id,project_id,name) VALUES('t','p','قالب محفوظ')")
        db.execute("INSERT INTO daily_tasks(id,template_id,project_id,day,name_snapshot,tracking_type,status) VALUES('d','t','p','2026-12-20','تنفيذ محفوظ','boolean','completed')")
        db.execute("INSERT INTO journal_entries(id,title,body_markdown,entry_date,project_id,task_template_id,daily_task_id) VALUES('j','يومية محفوظة','**نص**','2026-12-20','p','t','d')")
        migration = (ASSETS / "migrations" / "004_knowledge.sql").read_text(encoding="utf-8")
        db.executescript(migration)
        db.executescript(migration)
        self.assertEqual(db.execute("SELECT name_snapshot,status FROM daily_tasks WHERE id='d'").fetchone(), ("تنفيذ محفوظ", "completed"))
        self.assertEqual(db.execute("SELECT title,body_markdown,project_id,task_template_id,daily_task_id FROM journal_entries WHERE id='j'").fetchone(),
                         ("يومية محفوظة", "**نص**", "p", "t", "d"))
        self.assertEqual(db.execute("SELECT MAX(version) FROM schema_migrations").fetchone()[0], 4)
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
        db.close()

    def test_packaged_v4_migration_matches_canonical_source(self):
        packaged = (ASSETS / "migrations" / "004_knowledge.sql").read_text(encoding="utf-8").replace("\r\n", "\n")
        canonical = (MIGRATIONS / "004_knowledge.sql").read_text(encoding="utf-8").replace("\r\n", "\n")
        self.assertEqual(packaged, canonical)

    def test_v4_migration_contains_no_destructive_table_operations(self):
        migration = (ASSETS / "migrations" / "004_knowledge.sql").read_text(encoding="utf-8").upper()
        self.assertNotIn("DROP TABLE", migration)
        self.assertNotIn("DELETE FROM", migration)



if __name__ == "__main__":
    unittest.main()
