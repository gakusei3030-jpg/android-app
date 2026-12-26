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

-- Journal Markdown folder sync metadata; hashes prevent silent overwrites.
CREATE TABLE IF NOT EXISTS journal_sync_files (
  entry_id TEXT PRIMARY KEY REFERENCES journal_entries(id) ON DELETE CASCADE,
  document_uri TEXT NOT NULL,
  base_hash TEXT NOT NULL,
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);

-- Cross-domain links connect knowledge pages to existing local work without copying records.
CREATE TABLE IF NOT EXISTS knowledge_entity_links (
  page_id TEXT NOT NULL REFERENCES knowledge_pages(id) ON DELETE CASCADE,
  entity_type TEXT NOT NULL CHECK(entity_type IN ('project','journal','task_template','daily_task')),
  entity_id TEXT NOT NULL,
  label_snapshot TEXT NOT NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  PRIMARY KEY(page_id, entity_type, entity_id)
);
CREATE INDEX IF NOT EXISTS idx_knowledge_entity_links_entity ON knowledge_entity_links(entity_type, entity_id);
