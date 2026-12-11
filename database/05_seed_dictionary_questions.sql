USE vocaclass_db;
SET NAMES utf8mb4;

-- Build a reproducible vocabulary exercise set from the imported, attributed
-- English Dictionary - Open Data rows. This does not delete or import into MySQL
-- by itself; run it manually after 04_seed_open_vocabulary.sql.
DROP TEMPORARY TABLE IF EXISTS tmp_vocaclass_quiz_candidates;
DROP TEMPORARY TABLE IF EXISTS tmp_vocaclass_quiz_pool;
DROP TEMPORARY TABLE IF EXISTS tmp_vocaclass_quiz_answers;

CREATE TEMPORARY TABLE tmp_vocaclass_quiz_candidates AS
SELECT source_rows.*,
       ROW_NUMBER() OVER (
           PARTITION BY source_rows.difficulty, source_rows.pos_key, LOWER(source_rows.answer_text)
           ORDER BY CRC32(source_rows.word), source_rows.word
       ) AS meaning_rank
FROM (
    SELECT v.vocabulary_id,
           v.category_id,
           v.word,
           v.meaning_vi,
           v.difficulty,
           TRIM(SUBSTRING_INDEX(v.part_of_speech, ',', 1)) AS pos_key,
           TRIM(REGEXP_REPLACE(
               SUBSTRING_INDEX(v.meaning_vi, CHAR(10), 1),
               '^[0-9]+[.][[:space:]]*',
               ''
           )) AS answer_text
    FROM vocabulary v
    JOIN categories c ON c.category_id = v.category_id
    WHERE c.name = 'English Dictionary - Open Data'
      AND v.status = 'ACTIVE'
      AND v.difficulty IN ('BEGINNER', 'INTERMEDIATE')
      AND TRIM(SUBSTRING_INDEX(v.part_of_speech, ',', 1)) IN ('N', 'V', 'A', 'D')
      AND v.word REGEXP '^[A-Za-z][A-Za-z-]{1,30}$'
) AS source_rows
WHERE CHAR_LENGTH(source_rows.answer_text) BETWEEN 2 AND 350
  AND source_rows.answer_text NOT REGEXP '^[.[:space:]—-]+$';

-- Reuse only one word for an identical meaning in each difficulty/POS pool.
-- Deterministic CRC32 ordering makes distractor selection repeatable.
CREATE TEMPORARY TABLE tmp_vocaclass_quiz_pool AS
SELECT candidates.vocabulary_id,
       candidates.category_id,
       candidates.word,
       candidates.meaning_vi,
       candidates.difficulty,
       candidates.pos_key,
       candidates.answer_text,
       ROW_NUMBER() OVER (
           PARTITION BY candidates.difficulty, candidates.pos_key
           ORDER BY CRC32(candidates.word), candidates.word
       ) AS pool_pos,
       COUNT(*) OVER (PARTITION BY candidates.difficulty, candidates.pos_key) AS pool_size,
       ROW_NUMBER() OVER (
           PARTITION BY candidates.difficulty
           ORDER BY CRC32(candidates.word), candidates.word
       ) AS selection_pos
FROM tmp_vocaclass_quiz_candidates candidates
WHERE candidates.meaning_rank = 1;

START TRANSACTION;

INSERT INTO questions
    (category_id, vocabulary_id, prompt, explanation, difficulty, source_note, source_key, status)
SELECT pool.category_id,
       pool.vocabulary_id,
       CONCAT('Choose the Vietnamese meaning of "', pool.word, '".'),
       pool.meaning_vi,
       pool.difficulty,
       'Template-generated from the attributed English-Vietnamese dictionary. Distractors are other dictionary meanings sampled from the same difficulty and part-of-speech pool; this is not an externally authored or manually reviewed test item. See database/DATA_SOURCES.md.',
       CONCAT('dict-vocab-v1-', pool.vocabulary_id),
       'ACTIVE'
FROM tmp_vocaclass_quiz_pool pool
WHERE pool.selection_pos <= 2500
  AND pool.pool_size >= 4
ON DUPLICATE KEY UPDATE source_key = VALUES(source_key);

CREATE TEMPORARY TABLE tmp_vocaclass_quiz_answers AS
SELECT question.question_id,
       pool.word,
       pool.answer_text AS correct_text,
       d1.answer_text AS distractor_1,
       d2.answer_text AS distractor_2,
       d3.answer_text AS distractor_3,
       MOD(CRC32(CONCAT('vocaclass-answer-order:', pool.word)), 4) + 1 AS correct_order
FROM tmp_vocaclass_quiz_pool pool
JOIN questions question
  ON question.source_key = CONCAT('dict-vocab-v1-', pool.vocabulary_id)
JOIN tmp_vocaclass_quiz_pool d1
  ON d1.difficulty = pool.difficulty
 AND d1.pos_key = pool.pos_key
 AND d1.pool_pos = MOD(pool.pool_pos, pool.pool_size) + 1
JOIN tmp_vocaclass_quiz_pool d2
  ON d2.difficulty = pool.difficulty
 AND d2.pos_key = pool.pos_key
 AND d2.pool_pos = MOD(pool.pool_pos + 1, pool.pool_size) + 1
JOIN tmp_vocaclass_quiz_pool d3
  ON d3.difficulty = pool.difficulty
 AND d3.pos_key = pool.pos_key
 AND d3.pool_pos = MOD(pool.pool_pos + 2, pool.pool_size) + 1
WHERE pool.selection_pos <= 2500
  AND pool.pool_size >= 4;

INSERT INTO answers (question_id, answer_text, is_correct, sort_order)
SELECT question_id, correct_text, TRUE, correct_order
FROM tmp_vocaclass_quiz_answers
UNION ALL
SELECT question_id, distractor_1, FALSE, MOD(correct_order, 4) + 1
FROM tmp_vocaclass_quiz_answers
UNION ALL
SELECT question_id, distractor_2, FALSE, MOD(correct_order + 1, 4) + 1
FROM tmp_vocaclass_quiz_answers
UNION ALL
SELECT question_id, distractor_3, FALSE, MOD(correct_order + 2, 4) + 1
FROM tmp_vocaclass_quiz_answers
ON DUPLICATE KEY UPDATE
    answer_text = VALUES(answer_text),
    is_correct = VALUES(is_correct);

COMMIT;

SELECT COUNT(*) AS active_dictionary_quiz_questions
FROM questions
WHERE source_key LIKE 'dict-vocab-v1-%' AND status = 'ACTIVE';

DROP TEMPORARY TABLE tmp_vocaclass_quiz_answers;
DROP TEMPORARY TABLE tmp_vocaclass_quiz_pool;
DROP TEMPORARY TABLE tmp_vocaclass_quiz_candidates;
