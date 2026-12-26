-- Live Manager v3 local SQLite schema
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS categories (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  description TEXT,
  color TEXT,
  is_archived INTEGER NOT NULL DEFAULT 0 CHECK(is_archived IN (0,1)),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS projects (
  id TEXT PRIMARY KEY,
  category_id TEXT REFERENCES categories(id) ON DELETE SET NULL,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  description TEXT,
  status TEXT NOT NULL DEFAULT 'active' CHECK(status IN ('active','paused','completed','archived')),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS task_templates (
  id TEXT PRIMARY KEY,
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  description TEXT,
  tracking_type TEXT NOT NULL DEFAULT 'boolean' CHECK(tracking_type IN ('boolean','quantity')),
  unit TEXT,
  target_amount REAL CHECK(target_amount IS NULL OR target_amount >= 0),
  is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0,1)),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  CHECK((tracking_type = 'quantity' AND target_amount IS NOT NULL AND unit IS NOT NULL) OR tracking_type = 'boolean')
);
CREATE TABLE IF NOT EXISTS daily_tasks (
  id TEXT PRIMARY KEY,
  template_id TEXT REFERENCES task_templates(id) ON DELETE SET NULL,
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  day TEXT NOT NULL CHECK(length(day) = 10),
  name_snapshot TEXT NOT NULL CHECK(length(trim(name_snapshot)) > 0),
  description_snapshot TEXT,
  tracking_type TEXT NOT NULL CHECK(tracking_type IN ('boolean','quantity')),
  unit_snapshot TEXT,
  target_amount REAL CHECK(target_amount IS NULL OR target_amount >= 0),
  actual_amount REAL NOT NULL DEFAULT 0 CHECK(actual_amount >= 0),
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  planned_start TEXT,
  planned_end TEXT,
  notes TEXT,
  sort_order INTEGER NOT NULL DEFAULT 0,
  plan_step_id TEXT REFERENCES plan_steps(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  CHECK(planned_start IS NULL OR planned_end IS NULL OR planned_end >= planned_start)
);
CREATE TABLE IF NOT EXISTS project_plans (
  id TEXT PRIMARY KEY,
  project_id TEXT NOT NULL UNIQUE REFERENCES projects(id) ON DELETE CASCADE,
  goal TEXT NOT NULL DEFAULT '', reason TEXT NOT NULL DEFAULT '', verifiable_outcome TEXT NOT NULL DEFAULT '',
  resources TEXT NOT NULL DEFAULT '', progress_metric TEXT NOT NULL DEFAULT '', blockers TEXT NOT NULL DEFAULT '', solutions TEXT NOT NULL DEFAULT '',
  review_date TEXT, target_date TEXT,
  status TEXT NOT NULL DEFAULT 'planning' CHECK(status IN ('planning','active','paused','completed')),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS plan_stages (
  id TEXT PRIMARY KEY, plan_id TEXT NOT NULL REFERENCES project_plans(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0), description TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS plan_steps (
  id TEXT PRIMARY KEY, stage_id TEXT NOT NULL REFERENCES plan_stages(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0), description TEXT NOT NULL DEFAULT '',
  estimated_minutes INTEGER CHECK(estimated_minutes IS NULL OR estimated_minutes >= 0),
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  sort_order INTEGER NOT NULL DEFAULT 0, notes TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS subtask_templates (
  id TEXT PRIMARY KEY,
  task_template_id TEXT NOT NULL REFERENCES task_templates(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS subtasks (
  id TEXT PRIMARY KEY,
  daily_task_id TEXT NOT NULL REFERENCES daily_tasks(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  is_completed INTEGER NOT NULL DEFAULT 0 CHECK(is_completed IN (0,1)),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  template_subtask_id TEXT REFERENCES subtask_templates(id) ON DELETE SET NULL
);
CREATE TABLE IF NOT EXISTS side_task_templates (
  id TEXT PRIMARY KEY,
  task_template_id TEXT NOT NULL REFERENCES task_templates(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0,1)),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS daily_side_tasks (
  id TEXT PRIMARY KEY,
  daily_task_id TEXT NOT NULL REFERENCES daily_tasks(id) ON DELETE CASCADE,
  template_id TEXT REFERENCES side_task_templates(id) ON DELETE SET NULL,
  name_snapshot TEXT NOT NULL CHECK(length(trim(name_snapshot)) > 0),
  is_temporary INTEGER NOT NULL DEFAULT 0 CHECK(is_temporary IN (0,1)),
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS recurrence_rules (
  id TEXT PRIMARY KEY,
  template_id TEXT NOT NULL UNIQUE REFERENCES task_templates(id) ON DELETE CASCADE,
  frequency TEXT NOT NULL CHECK(frequency IN ('daily','workdays','weekly','monthly','every_n_days','every_n_weeks','every_n_months')),
  interval_count INTEGER NOT NULL DEFAULT 1 CHECK(interval_count >= 1),
  weekdays TEXT,
  start_date TEXT NOT NULL,
  end_date TEXT,
  is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0,1)),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  CHECK(end_date IS NULL OR end_date >= start_date)
);
CREATE TABLE IF NOT EXISTS recurrence_occurrences (
  id TEXT PRIMARY KEY,
  rule_id TEXT NOT NULL REFERENCES recurrence_rules(id) ON DELETE CASCADE,
  day TEXT NOT NULL,
  daily_task_id TEXT REFERENCES daily_tasks(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  UNIQUE(rule_id, day)
);
CREATE TABLE IF NOT EXISTS timer_sessions (
  id TEXT PRIMARY KEY,
  daily_task_id TEXT NOT NULL REFERENCES daily_tasks(id) ON DELETE CASCADE,
  started_at TEXT NOT NULL,
  ended_at TEXT,
  CHECK(ended_at IS NULL OR ended_at >= started_at)
);
CREATE TABLE IF NOT EXISTS app_settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL
);
INSERT OR IGNORE INTO app_settings(key, value) VALUES('auto_complete_quantitative', '1');
CREATE TABLE IF NOT EXISTS journal_templates (
  id TEXT PRIMARY KEY, name TEXT NOT NULL CHECK(length(trim(name)) > 0), body_markdown TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS journal_entries (
  id TEXT PRIMARY KEY, title TEXT NOT NULL CHECK(length(trim(title)) > 0), body_markdown TEXT NOT NULL DEFAULT '',
  entry_date TEXT NOT NULL DEFAULT (date('now')),
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  task_template_id TEXT REFERENCES task_templates(id) ON DELETE SET NULL,
  daily_task_id TEXT REFERENCES daily_tasks(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS schema_migrations (
  version INTEGER PRIMARY KEY,
  applied_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
INSERT OR IGNORE INTO schema_migrations(version) VALUES(3);

CREATE INDEX IF NOT EXISTS idx_projects_category ON projects(category_id);
CREATE INDEX IF NOT EXISTS idx_plan_stages_parent ON plan_stages(plan_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_plan_steps_parent ON plan_steps(stage_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_plan_step ON daily_tasks(plan_step_id);
CREATE INDEX IF NOT EXISTS idx_journal_entries_date ON journal_entries(entry_date DESC, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_journal_entries_project ON journal_entries(project_id);
CREATE INDEX IF NOT EXISTS idx_journal_entries_task ON journal_entries(task_template_id, daily_task_id);
CREATE INDEX IF NOT EXISTS idx_journal_templates_name ON journal_templates(name);
CREATE INDEX IF NOT EXISTS idx_templates_project ON task_templates(project_id);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_day_order ON daily_tasks(day, sort_order);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_project ON daily_tasks(project_id);
CREATE INDEX IF NOT EXISTS idx_subtasks_parent_order ON subtasks(daily_task_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_subtask_templates_parent ON subtask_templates(task_template_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_side_task_templates_parent ON side_task_templates(task_template_id, is_active, sort_order);
CREATE INDEX IF NOT EXISTS idx_daily_side_tasks_parent ON daily_side_tasks(daily_task_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_recurrence_active ON recurrence_rules(is_active, start_date, end_date);
CREATE INDEX IF NOT EXISTS idx_recurrence_occurrences_day ON recurrence_occurrences(day);
CREATE INDEX IF NOT EXISTS idx_timer_task ON timer_sessions(daily_task_id);
CREATE UNIQUE INDEX IF NOT EXISTS idx_timer_single_active ON timer_sessions((1)) WHERE ended_at IS NULL;


-- Knowledge workspace schema (v4).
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
