-- Add project planning and journaling without altering existing execution history.
CREATE TABLE IF NOT EXISTS project_plans (
  id TEXT PRIMARY KEY,
  project_id TEXT NOT NULL UNIQUE REFERENCES projects(id) ON DELETE CASCADE,
  goal TEXT NOT NULL DEFAULT '',
  reason TEXT NOT NULL DEFAULT '',
  verifiable_outcome TEXT NOT NULL DEFAULT '',
  resources TEXT NOT NULL DEFAULT '',
  progress_metric TEXT NOT NULL DEFAULT '',
  blockers TEXT NOT NULL DEFAULT '',
  solutions TEXT NOT NULL DEFAULT '',
  review_date TEXT,
  target_date TEXT,
  status TEXT NOT NULL DEFAULT 'planning' CHECK(status IN ('planning','active','paused','completed')),
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS plan_stages (
  id TEXT PRIMARY KEY,
  plan_id TEXT NOT NULL REFERENCES project_plans(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  description TEXT NOT NULL DEFAULT '',
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS plan_steps (
  id TEXT PRIMARY KEY,
  stage_id TEXT NOT NULL REFERENCES plan_stages(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  description TEXT NOT NULL DEFAULT '',
  estimated_minutes INTEGER CHECK(estimated_minutes IS NULL OR estimated_minutes >= 0),
  status TEXT NOT NULL DEFAULT 'pending' CHECK(status IN ('pending','in_progress','completed','skipped')),
  sort_order INTEGER NOT NULL DEFAULT 0,
  notes TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
ALTER TABLE daily_tasks ADD COLUMN plan_step_id TEXT REFERENCES plan_steps(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_plan_stages_parent ON plan_stages(plan_id,sort_order);
CREATE INDEX IF NOT EXISTS idx_plan_steps_parent ON plan_steps(stage_id,sort_order);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_plan_step ON daily_tasks(plan_step_id);
CREATE TABLE IF NOT EXISTS journal_templates (
  id TEXT PRIMARY KEY,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  body_markdown TEXT NOT NULL DEFAULT '',
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS journal_entries (
  id TEXT PRIMARY KEY,
  title TEXT NOT NULL CHECK(length(trim(title)) > 0),
  body_markdown TEXT NOT NULL DEFAULT '',
  entry_date TEXT NOT NULL DEFAULT (date('now')),
  project_id TEXT REFERENCES projects(id) ON DELETE SET NULL,
  task_template_id TEXT REFERENCES task_templates(id) ON DELETE SET NULL,
  daily_task_id TEXT REFERENCES daily_tasks(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE INDEX IF NOT EXISTS idx_journal_entries_date ON journal_entries(entry_date DESC,updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_journal_entries_project ON journal_entries(project_id);
CREATE INDEX IF NOT EXISTS idx_journal_entries_task ON journal_entries(task_template_id,daily_task_id);
CREATE INDEX IF NOT EXISTS idx_journal_templates_name ON journal_templates(name);
INSERT OR IGNORE INTO schema_migrations(version) VALUES(3);
