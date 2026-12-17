USE vocaclass_db;
SET NAMES utf8mb4;

-- Built only from complete rows present in E:\taixuong\a1_a2.sql.
-- That supplied file says 1,703 rows in its header but contains only 75 complete rows
-- and ends before the INSERT statement is closed. This migration therefore imports these 75 rows only.
-- Run manually after database/02_create_tables.sql. Existing questions are archived, not deleted,
-- so exam_sessions/exam_questions/exam_answers keep their historical references intact.

DROP TEMPORARY TABLE IF EXISTS tmp_oxford_a1_a2_import;
CREATE TEMPORARY TABLE tmp_oxford_a1_a2_import (
  source_key VARCHAR(80) NOT NULL PRIMARY KEY,
  prompt TEXT NOT NULL,
  option_1 VARCHAR(500) NOT NULL,
  option_2 VARCHAR(500) NOT NULL,
  option_3 VARCHAR(500) NOT NULL,
  option_4 VARCHAR(500) NOT NULL,
  correct_index TINYINT UNSIGNED NOT NULL
) ENGINE=InnoDB;

INSERT INTO tmp_oxford_a1_a2_import (source_key, prompt, option_1, option_2, option_3, option_4, correct_index) VALUES
('oxford3000-a1-a2-v1-0001', 'Choose the correct pair of indefinite articles:', 'a, the', 'an, the', 'a, an', 'a, and', 2),
('oxford3000-a1-a2-v1-0002', 'Choose the correctly spelled word:', 'abilityy', 'abelity', 'ability', 'ebility', 2),
('oxford3000-a1-a2-v1-0003', 'Choose the correctly spelled word:', 'able', 'albe', 'eble', 'abe', 0),
('oxford3000-a1-a2-v1-0004', 'Choose the correctly spelled word:', 'aboutt', 'aobut', 'about', 'abotu', 2),
('oxford3000-a1-a2-v1-0005', 'Choose the correctly spelled word:', 'abave', 'abvoe', 'above', 'abovve', 2),
('oxford3000-a1-a2-v1-0006', 'Choose the correctly spelled word:', 'abrad', 'abroad', 'abbroad', 'abload', 1),
('oxford3000-a1-a2-v1-0007', 'Choose the correctly spelled word:', 'accept', 'acsept', 'acceept', 'accipt', 0),
('oxford3000-a1-a2-v1-0008', 'Choose the correctly spelled word:', 'accidentt', 'accidnet', 'eccident', 'accident', 3),
('oxford3000-a1-a2-v1-0009', 'Choose the correctly spelled word:', 'according do', 'according tos', 'according ta', 'according to', 3),
('oxford3000-a1-a2-v1-0010', 'Choose the correctly spelled word:', 'ashieve', 'achiefe', 'achive', 'achieve', 3),
('oxford3000-a1-a2-v1-0011', 'Choose the correctly spelled word:', 'acros', 'arcoss', 'accross', 'across', 3),
('oxford3000-a1-a2-v1-0012', 'Choose the correctly spelled word:', 'ect', 'acd', 'act', 'ast', 2),
('oxford3000-a1-a2-v1-0013', 'Choose the correctly spelled word:', 'acction', 'acttion', 'action', 'actioon', 2),
('oxford3000-a1-a2-v1-0014', 'Choose the correctly spelled word:', 'active', 'actiive', 'actife', 'acteve', 0),
('oxford3000-a1-a2-v1-0015', 'Choose the correctly spelled word:', 'activiyt', 'actividy', 'activity', 'activety', 2),
('oxford3000-a1-a2-v1-0016', 'Choose the correctly spelled word:', 'acor', 'actor', 'ator', 'atcor', 1),
('oxford3000-a1-a2-v1-0017', 'Choose the correctly spelled word:', 'actress', 'actresc', 'actriss', 'actrecs', 0),
('oxford3000-a1-a2-v1-0018', 'Choose the correctly spelled word:', 'actuallly', 'actualli', 'actually', 'acutally', 2),
('oxford3000-a1-a2-v1-0019', 'Choose the correctly spelled word:', 'edd', 'adt', 'add', 'atd', 2),
('oxford3000-a1-a2-v1-0020', 'Choose the correctly spelled word:', 'addrecs', 'address', 'addrress', 'adtress', 1),
('oxford3000-a1-a2-v1-0021', 'Choose the correctly spelled word:', 'aduld', 'adult', 'adlt', 'atult', 1),
('oxford3000-a1-a2-v1-0022', 'Choose the correctly spelled word:', 'advantaeg', 'advandage', 'advantage', 'advantagee', 2),
('oxford3000-a1-a2-v1-0023', 'Choose the correctly spelled word:', 'addventure', 'advinture', 'adventture', 'adventure', 3),
('oxford3000-a1-a2-v1-0024', 'Choose the correctly spelled word:', 'advertse', 'advertise', 'adverdise', 'advirtise', 1),
('oxford3000-a1-a2-v1-0025', 'Choose the correctly spelled word:', 'advirtisement', 'advertiseent', 'advertisement', 'advretisement', 2),
('oxford3000-a1-a2-v1-0026', 'Choose the correctly spelled word:', 'advetrising', 'advertisign', 'advertising', 'adverrtising', 2),
('oxford3000-a1-a2-v1-0027', 'Choose the correctly spelled word:', 'adviec', 'avdice', 'advece', 'advice', 3),
('oxford3000-a1-a2-v1-0028', 'Choose the correctly spelled word:', 'affect', 'affecct', 'avfect', 'affest', 0),
('oxford3000-a1-a2-v1-0029', 'Choose the correctly spelled word:', 'araid', 'efraid', 'afraid', 'afrait', 2),
('oxford3000-a1-a2-v1-0030', 'Choose the correctly spelled word:', 'after', 'atfer', 'affter', 'avter', 0),
('oxford3000-a1-a2-v1-0031', 'Choose the correctly spelled word:', 'afetrnoon', 'avternoon', 'afternoon', 'afternnoon', 2),
('oxford3000-a1-a2-v1-0032', 'Choose the correctly spelled word:', 'again', 'agein', 'agaain', 'agian', 0),
('oxford3000-a1-a2-v1-0033', 'Choose the correctly spelled word:', 'against', 'agianst', 'ageinst', 'aaginst', 0),
('oxford3000-a1-a2-v1-0034', 'Choose the correctly spelled word:', 'aje', 'agi', 'age', 'ege', 2),
('oxford3000-a1-a2-v1-0035', 'Choose the correctly spelled word:', 'ego', 'ago', 'ajo', 'aga', 1),
('oxford3000-a1-a2-v1-0036', 'Choose the correctly spelled word:', 'agrree', 'agree', 'aree', 'aggree', 1),
('oxford3000-a1-a2-v1-0037', 'Choose the correctly spelled word:', 'ak', 'ah', 'eh', 'ahs', 1),
('oxford3000-a1-a2-v1-0038', 'Choose the correctly spelled word:', 'air', 'aer', 'eir', 'ail', 0),
('oxford3000-a1-a2-v1-0039', 'Choose the correctly spelled word:', 'airline', 'airrline', 'ailine', 'airlini', 0),
('oxford3000-a1-a2-v1-0040', 'Choose the correctly spelled word:', 'airporrt', 'aiport', 'airport', 'airpotr', 2),
('oxford3000-a1-a2-v1-0041', 'Choose the correctly spelled word:', 'alivve', 'alife', 'alive', 'aliive', 2),
('oxford3000-a1-a2-v1-0042', 'Choose the correctly spelled word:', 'arl', 'alr', 'ell', 'all', 3),
('oxford3000-a1-a2-v1-0043', 'Choose the correctly spelled word:', 'all rightt', 'all right', 'all rigkt', 'all rijht', 1),
('oxford3000-a1-a2-v1-0044', 'Choose the correctly spelled word:', 'alolw', 'allaw', 'alllow', 'allow', 3),
('oxford3000-a1-a2-v1-0045', 'Choose the correctly spelled word:', 'armost', 'almots', 'almost', 'almmost', 2),
('oxford3000-a1-a2-v1-0046', 'Choose the correctly spelled word:', 'alone', 'alnoe', 'elone', 'alane', 0),
('oxford3000-a1-a2-v1-0047', 'Choose the correctly spelled word:', 'alng', 'alomg', 'alongg', 'along', 3),
('oxford3000-a1-a2-v1-0048', 'Choose the correctly spelled word:', 'arleady', 'alrady', 'arready', 'already', 3),
('oxford3000-a1-a2-v1-0049', 'Choose the correctly spelled word:', 'alsso', 'alos', 'allso', 'also', 3),
('oxford3000-a1-a2-v1-0050', 'Choose the correctly spelled word:', 'alternaive', 'alternateve', 'alternative', 'altelnative', 2),
('oxford3000-a1-a2-v1-0051', 'Choose the correctly spelled word:', 'alhough', 'athough', 'although', 'althouhg', 2),
('oxford3000-a1-a2-v1-0052', 'Choose the correctly spelled word:', 'alwayc', 'alwyas', 'always', 'arways', 2),
('oxford3000-a1-a2-v1-0053', 'Choose the correctly spelled word:', 'amazig', 'emazing', 'amazing', 'amzing', 2),
('oxford3000-a1-a2-v1-0054', 'Choose the correctly spelled word:', 'amnog', 'amogn', 'among', 'amang', 2),
('oxford3000-a1-a2-v1-0055', 'Choose the correctly spelled word:', 'amount', 'amounnt', 'amont', 'amuont', 0),
('oxford3000-a1-a2-v1-0056', 'Choose the correctly spelled word:', 'ans', 'an', 'en', 'am', 1),
('oxford3000-a1-a2-v1-0057', 'Choose the correctly spelled word:', 'ancientt', 'ancent', 'anccient', 'ancient', 3),
('oxford3000-a1-a2-v1-0058', 'Choose the correctly spelled word:', 'amd', 'ands', 'ant', 'and', 3),
('oxford3000-a1-a2-v1-0059', 'Choose the correctly spelled word:', 'amgry', 'anngry', 'angry', 'angrry', 2),
('oxford3000-a1-a2-v1-0060', 'Choose the correctly spelled word:', 'aimal', 'animla', 'aniaml', 'animal', 3),
('oxford3000-a1-a2-v1-0061', 'Choose the correctly spelled word:', 'annkle', 'aknle', 'ankle', 'anle', 2),
('oxford3000-a1-a2-v1-0062', 'Choose the correctly spelled word:', 'another', 'aother', 'anoher', 'aonther', 0),
('oxford3000-a1-a2-v1-0063', 'Choose the correctly spelled word:', 'enswer', 'ansswer', 'answer', 'anwer', 2),
('oxford3000-a1-a2-v1-0064', 'Choose the correctly spelled word:', 'ani', 'eny', 'any', 'amy', 2),
('oxford3000-a1-a2-v1-0065', 'Choose the correctly spelled word:', 'anybody', 'anyybody', 'anybodi', 'anybady', 0),
('oxford3000-a1-a2-v1-0066', 'Choose the correctly spelled word:', 'any mare', 'any morre', 'any more', 'any mre', 2),
('oxford3000-a1-a2-v1-0067', 'Choose the correctly spelled word:', 'anyone', 'anynoe', 'anyoen', 'anyonee', 0),
('oxford3000-a1-a2-v1-0068', 'Choose the correctly spelled word:', 'anything', 'anyting', 'anythingg', 'aynthing', 0),
('oxford3000-a1-a2-v1-0069', 'Choose the correctly spelled word:', 'anywey', 'anyway', 'anywway', 'anywaay', 1),
('oxford3000-a1-a2-v1-0070', 'Choose the correctly spelled word:', 'anywere', 'anywhere', 'anwhere', 'anywehre', 1),
('oxford3000-a1-a2-v1-0071', 'Choose the correctly spelled word:', 'apartmnet', 'apartmment', 'apaartment', 'apartment', 3),
('oxford3000-a1-a2-v1-0072', 'Choose the correctly spelled word:', 'app', 'apb', 'abp', 'epp', 0),
('oxford3000-a1-a2-v1-0073', 'Choose the correctly spelled word:', 'appiar', 'appaer', 'appearr', 'appear', 3),
('oxford3000-a1-a2-v1-0074', 'Choose the correctly spelled word:', 'eppearance', 'appearance', 'appeearance', 'apbearance', 1),
('oxford3000-a1-a2-v1-0075', 'Choose the correctly spelled word:', 'appel', 'apple', 'aplpe', 'aple', 1);

START TRANSACTION;

INSERT INTO categories (name, description)
VALUES ('Oxford 3000 A1-A2 Questions (user-provided file)', 'Question rows available in the supplied a1_a2.sql file; source and license should be verified independently.')
ON DUPLICATE KEY UPDATE category_id=LAST_INSERT_ID(category_id);
SET @oxford_a1_a2_category_id = LAST_INSERT_ID();

-- Stop offering prior active question sets to new exams while keeping all history intact.
UPDATE questions
SET status='ARCHIVED'
WHERE status='ACTIVE' AND (source_key IS NULL OR source_key NOT LIKE 'oxford3000-a1-a2-v1-%');

INSERT INTO questions
    (category_id, vocabulary_id, prompt, explanation, difficulty, source_note, source_key, status)
SELECT @oxford_a1_a2_category_id, NULL, source.prompt,
       'Choose the correctly spelled word or the requested correct form.',
       'BEGINNER',
       'Question and answer choices copied from the user-provided a1_a2.sql file. The file header claims 1,703 rows, but only 75 complete rows were present in the supplied file.',
       source.source_key, 'ACTIVE'
FROM tmp_oxford_a1_a2_import source
ON DUPLICATE KEY UPDATE
    category_id=VALUES(category_id), vocabulary_id=NULL, prompt=VALUES(prompt),
    explanation=VALUES(explanation), difficulty=VALUES(difficulty), source_note=VALUES(source_note), status='ACTIVE';

INSERT INTO answers (question_id, answer_text, is_correct, sort_order)
SELECT question.question_id,
       CASE choice.option_index
           WHEN 0 THEN source.option_1
           WHEN 1 THEN source.option_2
           WHEN 2 THEN source.option_3
           ELSE source.option_4
       END,
       choice.option_index = source.correct_index,
       choice.option_index + 1
FROM tmp_oxford_a1_a2_import source
JOIN questions question ON question.source_key = source.source_key
CROSS JOIN (
    SELECT 0 AS option_index UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
) choice
ON DUPLICATE KEY UPDATE
    answer_text=VALUES(answer_text), is_correct=VALUES(is_correct);

COMMIT;

SELECT COUNT(*) AS active_questions_in_replacement_set
FROM questions
WHERE source_key LIKE 'oxford3000-a1-a2-v1-%' AND status='ACTIVE';

DROP TEMPORARY TABLE tmp_oxford_a1_a2_import;

