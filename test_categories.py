"""Stage 1 acceptance checks for category persistence using real SQLite."""
import pathlib
import sqlite3
import unittest

SCHEMA = pathlib.Path(__file__).resolve().parents[1] / "src" / "database" / "schema.sql"


class CategoryPersistenceTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys = ON")
        self.db.executescript(SCHEMA.read_text(encoding="utf-8"))

    def tearDown(self):
        self.db.close()

    def test_category_can_be_created_and_listed(self):
        self.db.execute("INSERT INTO categories(id,name) VALUES('c1','التعلم')")
        row = self.db.execute("SELECT id,name,is_archived FROM categories WHERE id='c1'").fetchone()
        self.assertEqual(row, ('c1', 'التعلم', 0))

    def test_renaming_category_does_not_break_project_link(self):
        self.db.execute("INSERT INTO categories(id,name) VALUES('c1','التعلم')")
        self.db.execute("INSERT INTO projects(id,category_id,name) VALUES('p1','c1','القراءة')")
        self.db.execute("UPDATE categories SET name='المعرفة' WHERE id='c1'")
        row = self.db.execute("SELECT c.name,p.name FROM categories c JOIN projects p "
                              "ON p.category_id=c.id WHERE p.id='p1'").fetchone()
        self.assertEqual(row, ('المعرفة', 'القراءة'))

    def test_archiving_hides_category_without_deleting_history(self):
        self.db.execute("INSERT INTO categories(id,name) VALUES('c1','العمل')")
        self.db.execute("INSERT INTO projects(id,category_id,name) VALUES('p1','c1','مشروع')")
        self.db.execute("UPDATE categories SET is_archived=1 WHERE id='c1'")
        visible = self.db.execute("SELECT count(*) FROM categories WHERE is_archived=0").fetchone()[0]
        linked_project = self.db.execute("SELECT category_id FROM projects WHERE id='p1'").fetchone()[0]
        self.assertEqual(visible, 0)
        self.assertEqual(linked_project, 'c1')

    def test_blank_category_name_is_rejected(self):
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("INSERT INTO categories(id,name) VALUES('c1','   ')")


if __name__ == "__main__":
    unittest.main()
