import pathlib
import sqlite3
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[1]
MIGRATIONS = ROOT / "src" / "database" / "migrations"

class KnowledgeWorkspaceTests(unittest.TestCase):
    def setUp(self):
        self.db = sqlite3.connect(":memory:")
        self.db.execute("PRAGMA foreign_keys=ON")
        for name in ("001_initial.sql", "002_execution.sql", "003_planning_journal.sql"):
            self.db.executescript((MIGRATIONS / name).read_text(encoding="utf-8"))
        self.db.executescript((MIGRATIONS / "004_knowledge.sql").read_text(encoding="utf-8"))

    def tearDown(self):
        self.db.close()

    def test_pages_tags_and_internal_links(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title,body_markdown) VALUES('a','الصفحة أ','[[الصفحة ب]]')")
        self.db.execute("INSERT INTO knowledge_pages(id,title,body_markdown) VALUES('b','الصفحة ب','نص')")
        self.db.execute("INSERT INTO knowledge_links(source_page_id,target_page_id,target_title) VALUES('a','b','الصفحة ب')")
        self.db.execute("INSERT INTO knowledge_tags(id,name) VALUES('t','تعلم')")
        self.db.execute("INSERT INTO knowledge_page_tags(page_id,tag_id) VALUES('a','t')")
        self.assertEqual(self.db.execute("SELECT target_page_id FROM knowledge_links WHERE source_page_id='a'").fetchone()[0], 'b')
        self.assertEqual(self.db.execute("SELECT name FROM knowledge_tags JOIN knowledge_page_tags ON knowledge_tags.id=knowledge_page_tags.tag_id WHERE page_id='a'").fetchone()[0], 'تعلم')

    def test_unresolved_link_survives_until_target_is_created(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title,body_markdown) VALUES('a','مصدر','[[لاحقًا]]')")
        self.db.execute("INSERT INTO knowledge_links(source_page_id,target_title) VALUES('a','لاحقًا')")
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('b','لاحقًا')")
        self.db.execute("UPDATE knowledge_links SET target_page_id='b' WHERE target_title='لاحقًا'")
        self.assertEqual(self.db.execute("SELECT target_page_id FROM knowledge_links WHERE source_page_id='a'").fetchone()[0], 'b')

    def test_delete_target_keeps_link_broken_not_lost(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('a','أ')")
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('b','ب')")
        self.db.execute("INSERT INTO knowledge_links(source_page_id,target_page_id,target_title) VALUES('a','b','ب')")
        self.db.execute("DELETE FROM knowledge_pages WHERE id='b'")
        self.assertEqual(self.db.execute("SELECT target_page_id,target_title FROM knowledge_links WHERE source_page_id='a'").fetchone(), (None,'ب'))

    def test_foreign_keys_remain_valid(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('a','أ')")
        self.assertEqual(self.db.execute("PRAGMA foreign_key_check").fetchall(), [])

    def test_group_deletion_preserves_pages_and_child_groups(self):
        self.db.execute("INSERT INTO knowledge_groups(id,name) VALUES('parent','مجموعة رئيسية')")
        self.db.execute("INSERT INTO knowledge_groups(id,name,parent_id) VALUES('child','مجموعة فرعية','parent')")
        self.db.execute("INSERT INTO knowledge_pages(id,title,group_id) VALUES('page','صفحة محفوظة','parent')")
        self.db.execute("DELETE FROM knowledge_groups WHERE id='parent'")
        self.assertEqual(self.db.execute("SELECT group_id FROM knowledge_pages WHERE id='page'").fetchone()[0], None)
        self.assertEqual(self.db.execute("SELECT parent_id FROM knowledge_groups WHERE id='child'").fetchone()[0], None)
        self.assertEqual(self.db.execute("PRAGMA foreign_key_check").fetchall(), [])

    def test_group_parent_requires_existing_group(self):
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("INSERT INTO knowledge_groups(id,name,parent_id) VALUES('child','فرعية','missing')")

    def test_knowledge_entity_links_connect_domains_and_cascade_with_page(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('page','مرجع')")
        self.db.execute("INSERT INTO projects(id,name) VALUES('project','مشروع تعلم')")
        self.db.execute("INSERT INTO journal_entries(id,title) VALUES('journal','مراجعة اليوم')")
        self.db.execute("INSERT INTO task_templates(id,name) VALUES('template','قراءة')")
        self.db.execute("INSERT INTO daily_tasks(id,day,name_snapshot,tracking_type) VALUES('daily','2026-12-26','قراءة اليوم','boolean')")
        self.db.execute("INSERT INTO knowledge_entity_links(page_id,entity_type,entity_id,label_snapshot) VALUES('page','project','project','مشروع تعلم')")
        self.db.execute("INSERT INTO knowledge_entity_links(page_id,entity_type,entity_id,label_snapshot) VALUES('page','journal','journal','مراجعة اليوم')")
        self.db.execute("INSERT INTO knowledge_entity_links(page_id,entity_type,entity_id,label_snapshot) VALUES('page','task_template','template','قراءة')")
        self.db.execute("INSERT INTO knowledge_entity_links(page_id,entity_type,entity_id,label_snapshot) VALUES('page','daily_task','daily','قراءة اليوم')")
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM knowledge_entity_links WHERE page_id='page'").fetchone()[0], 4)
        self.db.execute("DELETE FROM knowledge_pages WHERE id='page'")
        self.assertEqual(self.db.execute("SELECT COUNT(*) FROM knowledge_entity_links").fetchone()[0], 0)
        self.assertEqual(self.db.execute("PRAGMA foreign_key_check").fetchall(), [])

    def test_knowledge_entity_link_rejects_unknown_type(self):
        self.db.execute("INSERT INTO knowledge_pages(id,title) VALUES('page','مرجع')")
        with self.assertRaises(sqlite3.IntegrityError):
            self.db.execute("INSERT INTO knowledge_entity_links(page_id,entity_type,entity_id,label_snapshot) VALUES('page','unknown','x','x')")

if __name__ == "__main__":
    unittest.main()
