-- Safe additive migration from database v1 to v2 (execution features).
CREATE TABLE IF NOT EXISTS app_settings (
  key TEXT PRIMARY KEY,
  value TEXT NOT NULL
);
INSERT OR IGNORE INTO app_settings(key, value) VALUES('auto_complete_quantitative', '1');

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
CREATE INDEX IF NOT EXISTS idx_recurrence_active ON recurrence_rules(is_active, start_date, end_date);

CREATE TABLE IF NOT EXISTS recurrence_occurrences (
  id TEXT PRIMARY KEY,
  rule_id TEXT NOT NULL REFERENCES recurrence_rules(id) ON DELETE CASCADE,
  day TEXT NOT NULL,
  daily_task_id TEXT REFERENCES daily_tasks(id) ON DELETE SET NULL,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
  UNIQUE(rule_id, day)
);
CREATE INDEX IF NOT EXISTS idx_recurrence_occurrences_day ON recurrence_occurrences(day);

CREATE TABLE IF NOT EXISTS subtask_templates (
  id TEXT PRIMARY KEY,
  task_template_id TEXT NOT NULL REFERENCES task_templates(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
ALTER TABLE subtasks ADD COLUMN template_subtask_id TEXT REFERENCES subtask_templates(id) ON DELETE SET NULL;
CREATE INDEX IF NOT EXISTS idx_subtask_templates_parent ON subtask_templates(task_template_id, sort_order);

CREATE TABLE IF NOT EXISTS side_task_templates (
  id TEXT PRIMARY KEY,
  task_template_id TEXT NOT NULL REFERENCES task_templates(id) ON DELETE CASCADE,
  name TEXT NOT NULL CHECK(length(trim(name)) > 0),
  is_active INTEGER NOT NULL DEFAULT 1 CHECK(is_active IN (0,1)),
  sort_order INTEGER NOT NULL DEFAULT 0,
  created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
);
CREATE INDEX IF NOT EXISTS idx_side_task_templates_parent ON side_task_templates(task_template_id, is_active, sort_order);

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
CREATE INDEX IF NOT EXISTS idx_daily_side_tasks_parent ON daily_side_tasks(daily_task_id, sort_order);

-- Pause/resume is represented by closing a session and starting another; allow only one active timer globally.
CREATE UNIQUE INDEX IF NOT EXISTS idx_timer_single_active ON timer_sessions((1)) WHERE ended_at IS NULL;
INSERT OR IGNORE INTO schema_migrations(version) VALUES(2);
