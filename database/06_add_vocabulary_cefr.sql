USE vocaclass_db;

-- Safe to run on an existing vocaclass_db or after the updated 02_create_tables.sql.
-- Adds only the CEFR column; it does not change or remove vocabulary rows.
SET @vocaclass_cefr_exists = (
  SELECT COUNT(*)
  FROM information_schema.columns
  WHERE table_schema = DATABASE()
    AND table_name = 'vocabulary'
    AND column_name = 'cefr_level'
);
SET @vocaclass_cefr_ddl = IF(
  @vocaclass_cefr_exists = 0,
  'ALTER TABLE vocabulary ADD COLUMN cefr_level VARCHAR(40) NULL AFTER difficulty',
  'SELECT 1'
);
PREPARE vocaclass_cefr_stmt FROM @vocaclass_cefr_ddl;
EXECUTE vocaclass_cefr_stmt;
DEALLOCATE PREPARE vocaclass_cefr_stmt;
