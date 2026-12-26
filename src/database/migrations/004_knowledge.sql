-- Knowledge workspace: groups, pages, tags and durable internal-link targets.
CREATE TABLE IF NOT EXISTS knowledge_groups (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  parent_id TEXT REFERENCES knowledge_groups(id) ON DELETE SET NULL,
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS knowledge_pages (
  id TEXT PRIMARY KEY,
  group_id TEXT REFERENCES knowledge_groups(id) ON DELETE SET NULL,
  title TEXT NOT NULL CHECK(length(trim(title)) > 0),
  body_markdown TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS knowledge_tags (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL UNIQUE COLLATE NOCASE CHECK(length(trim(name)) > 0)
);
CREATE TABLE IF NOT EXISTS knowledge_page_tags (
  page_id TEXT NOT NULL REFERENCES knowledge_pages(id) ON DELETE CASCADE,
  tag_id TEXT NOT NULL REFERENCES knowledge_tags(id) ON DELETE CASCADE,
  PRIMARY KEY(page_id, tag_id)
);
CREATE TABLE IF NOT EXISTS knowledge_links (
  source_page_id TEXT NOT NULL REFERENCES knowledge_pages(id) ON DELETE CASCADE,
  target_page_id TEXT REFERENCES knowledge_pages(id) ON DELETE SET NULL,
  target_title TEXT NOT NULL,
  PRIMARY KEY(source_page_id, target_title)
);
CREATE INDEX IF NOT EXISTS idx_knowledge_pages_group ON knowledge_pages(group_id, title COLLATE NOCASE);
CREATE INDEX IF NOT EXISTS idx_knowledge_links_target ON knowledge_links(target_page_id);
CREATE INDEX IF NOT EXISTS idx_knowledge_tags_name ON knowledge_tags(name COLLATE NOCASE);
INSERT OR IGNORE INTO schema_migrations(version) VALUES(4);
