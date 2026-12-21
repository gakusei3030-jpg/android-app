-- Live Manager v1 local SQLite schema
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
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  CHECK(planned_start IS NULL OR planned_end IS NULL OR planned_end >= planned_start)
);
CREATE TABLE IF NOT EXISTS subtasks (
  id TEXT PRIMARY KEY,
  daily_task_id TEXT NOT NULL REFERENCES daily_tasks(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  is_completed INTEGER NOT NULL DEFAULT 0 CHECK(is_completed IN (0,1)),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE TABLE IF NOT EXISTS timer_sessions (
  id TEXT PRIMARY KEY,
  daily_task_id TEXT NOT NULL REFERENCES daily_tasks(id) ON DELETE CASCADE,
  started_at TEXT NOT NULL,
  ended_at TEXT,
  CHECK(ended_at IS NULL OR ended_at >= started_at)
);
CREATE TABLE IF NOT EXISTS schema_migrations (
  version INTEGER PRIMARY KEY,
  applied_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE INDEX IF NOT EXISTS idx_projects_category ON projects(category_id);
CREATE INDEX IF NOT EXISTS idx_templates_project ON task_templates(project_id);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_day_order ON daily_tasks(day, sort_order);
CREATE INDEX IF NOT EXISTS idx_daily_tasks_project ON daily_tasks(project_id);
CREATE INDEX IF NOT EXISTS idx_subtasks_parent_order ON subtasks(daily_task_id, sort_order);
CREATE INDEX IF NOT EXISTS idx_timer_task ON timer_sessions(daily_task_id);
