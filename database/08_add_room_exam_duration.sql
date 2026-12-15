-- Adds per-room exam duration without changing existing room settings.
-- Existing rooms retain the current 10-minute default (600 seconds).
USE vocaclass_db;

SET @room_duration_column_exists = (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = DATABASE()
      AND TABLE_NAME = 'rooms'
      AND COLUMN_NAME = 'exam_duration_seconds'
);

SET @room_duration_ddl = IF(
    @room_duration_column_exists = 0,
    'ALTER TABLE rooms ADD COLUMN exam_duration_seconds INT UNSIGNED NOT NULL DEFAULT 600 AFTER question_count, ADD CONSTRAINT chk_rooms_exam_duration CHECK (exam_duration_seconds BETWEEN 60 AND 7200)',
    'SELECT 1'
);

PREPARE room_duration_stmt FROM @room_duration_ddl;
EXECUTE room_duration_stmt;
DEALLOCATE PREPARE room_duration_stmt;
