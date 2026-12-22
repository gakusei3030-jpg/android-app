"""SQLite-backed checks for daily and weekly report query assets."""
import pathlib
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
SCHEMA = ROOT / "src" / "database" / "schema.sql"
QUERY = ROOT / "src" / "database" / "queries" / "daily_report.sql"
ASSET_QUERY = ROOT / "app" / "src" / "main" / "assets" / "queries" / "daily_report.sql"


class ReportQueryTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.executescript(SCHEMA.read_text(encoding="utf-8"))
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type,status) VALUES('d1','2026-12-22','مهمة مكتملة','boolean','completed')")
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type,target_amount,actual_amount,status) VALUES('d2','2026-12-22','قراءة','quantity',4,3,'in_progress')")
        self.db.execute("INSERT INTO timer_sessions(id,daily_task_id,started_at,ended_at) VALUES('timer1','d1','2026-12-22T09:00:00Z','2026-12-22T09:01:30Z')")
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type,status) VALUES('d3','2026-12-21','مهمة أمس','boolean','pending')")

    def tearDown(self):
        self.db.close()

    def test_daily_report_counts_tasks_uses_quantitative_progress_and_timer_seconds(self):
        sql = QUERY.read_text(encoding="utf-8")
        row = self.db.execute(sql, ("2026-12-22", "2026-12-22")).fetchone()
        self.assertEqual(row[0:3], (2, 1, 87.5))
        self.assertEqual(row[3], 90)

    def test_empty_day_reports_zero_values_instead_of_nulls(self):
        row = self.db.execute(QUERY.read_text(encoding="utf-8"), ("2026-12-20", "2026-12-20")).fetchone()
        self.assertEqual(row, (0, 0, 0.0, 0))

    def test_report_asset_matches_canonical_query(self):
        self.assertEqual(QUERY.read_text(encoding="utf-8"), ASSET_QUERY.read_text(encoding="utf-8"))

    def test_thmanyah_sans_otf_assets_are_packaged_for_android(self):
        font_dir = ROOT / "app" / "src" / "main" / "assets" / "fonts"
        for weight in ("regular", "medium", "bold"):
            font = font_dir / f"thmanyah-sans-{weight}.otf"
            self.assertTrue(font.is_file(), f"Missing font asset: {font.name}")
            self.assertEqual(font.read_bytes()[:4], b"OTTO")


if __name__ == "__main__":
    unittest.main()
