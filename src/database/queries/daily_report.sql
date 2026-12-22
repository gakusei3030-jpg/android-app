-- Daily progress avoids treating a quantitative task as a simple completed/not-completed item.
SELECT
  COUNT(*) AS task_count,
  COALESCE(SUM(CASE WHEN status = 'completed' THEN 1 ELSE 0 END), 0) AS completed_count,
  COALESCE(ROUND(AVG(
    CASE
      WHEN tracking_type = 'quantity' AND target_amount > 0 THEN MIN(1.0, actual_amount / target_amount)
      WHEN status = 'completed' THEN 1.0
      ELSE 0.0
    END
  ) * 100.0, 1), 0.0) AS progress_percent,
  COALESCE((
    SELECT SUM(CAST(
      strftime('%s', COALESCE(ts.ended_at, strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))) - strftime('%s', ts.started_at)
      AS INTEGER
    ))
    FROM timer_sessions AS ts
    JOIN daily_tasks AS timed_task ON timed_task.id = ts.daily_task_id
    WHERE timed_task.day = ?
  ), 0) AS tracked_seconds
FROM daily_tasks
WHERE day = ?;
