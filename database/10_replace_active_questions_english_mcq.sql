USE vocaclass_db;
SET NAMES utf8mb4;

-- Creates 75 English multiple-choice vocabulary questions from the 75 correct headwords
-- in the user-provided a1_a2.sql file. Prompts and answer choices are in English.
-- The English definitions/example contexts are authored for VocaClass; they are not copied from
-- an official Oxford question bank. Run manually after database/02_create_tables.sql.

DROP TEMPORARY TABLE IF EXISTS tmp_english_vocab_mcq;
CREATE TEMPORARY TABLE tmp_english_vocab_mcq (
  source_key VARCHAR(80) NOT NULL PRIMARY KEY,
  prompt TEXT NOT NULL,
  option_1 VARCHAR(500) NOT NULL,
  option_2 VARCHAR(500) NOT NULL,
  option_3 VARCHAR(500) NOT NULL,
  option_4 VARCHAR(500) NOT NULL,
  correct_index TINYINT UNSIGNED NOT NULL
) ENGINE=InnoDB;

INSERT INTO tmp_english_vocab_mcq (source_key, prompt, option_1, option_2, option_3, option_4, correct_index) VALUES
('english-vocab-a1-a2-v1-0001', 'Which pair lists the two common indefinite articles in English?', 'a, the', 'an, the', 'a, an', 'a, and', 2),
('english-vocab-a1-a2-v1-0002', 'Which word means the skill or power to do something?', 'ability', 'activity', 'advantage', 'amount', 0),
('english-vocab-a1-a2-v1-0003', 'Which adjective means having the skill or opportunity to do something?', 'active', 'able', 'alive', 'alone', 1),
('english-vocab-a1-a2-v1-0004', 'Which word can mean concerning a subject or approximately a number?', 'above', 'about', 'after', 'along', 1),
('english-vocab-a1-a2-v1-0005', 'Which preposition means at a higher position than something?', 'across', 'after', 'above', 'along', 2),
('english-vocab-a1-a2-v1-0006', 'Which adverb means in or to a foreign country?', 'across', 'abroad', 'above', 'alone', 1),
('english-vocab-a1-a2-v1-0007', 'Which verb means to take something that is offered?', 'agree', 'allow', 'accept', 'add', 2),
('english-vocab-a1-a2-v1-0008', 'Which noun means an unexpected event that may cause damage or injury?', 'adventure', 'accident', 'activity', 'action', 1),
('english-vocab-a1-a2-v1-0009', 'Which phrase means as stated or reported by a person or source?', 'after', 'all right', 'according to', 'any more', 2),
('english-vocab-a1-a2-v1-0010', 'Which verb means to succeed in reaching a goal?', 'accept', 'achieve', 'appear', 'agree', 1),
('english-vocab-a1-a2-v1-0011', 'Which preposition means from one side to the other?', 'along', 'above', 'across', 'after', 2),
('english-vocab-a1-a2-v1-0012', 'Which verb means to do something or perform a role?', 'add', 'act', 'accept', 'appear', 1),
('english-vocab-a1-a2-v1-0013', 'Complete the sentence: "The police took ___ to solve the problem."', 'activity', 'accident', 'action', 'adventure', 2),
('english-vocab-a1-a2-v1-0014', 'Which adjective describes someone who is busy or taking part in activities?', 'able', 'active', 'alive', 'amazing', 1),
('english-vocab-a1-a2-v1-0015', 'Which noun means something people do for interest or enjoyment?', 'action', 'activity', 'adventure', 'advertising', 1),
('english-vocab-a1-a2-v1-0016', 'Complete the sentence: "The ___ won an award for his performance in the film."', 'adult', 'actress', 'actor', 'airline', 2),
('english-vocab-a1-a2-v1-0017', 'Complete the sentence: "The ___ won an award for her performance in the film."', 'actor', 'actress', 'adult', 'animal', 1),
('english-vocab-a1-a2-v1-0018', 'Which adverb means in fact or really?', 'almost', 'actually', 'already', 'always', 1),
('english-vocab-a1-a2-v1-0019', 'Which verb means to put something together with something else?', 'allow', 'add', 'act', 'agree', 1),
('english-vocab-a1-a2-v1-0020', 'Which noun means the details of where someone lives or a place is located?', 'apartment', 'address', 'airport', 'airline', 1),
('english-vocab-a1-a2-v1-0021', 'Which noun means a fully grown person?', 'actor', 'animal', 'adult', 'actress', 2),
('english-vocab-a1-a2-v1-0022', 'Which noun means something that helps you or gives you a better chance?', 'ability', 'advantage', 'amount', 'accident', 1),
('english-vocab-a1-a2-v1-0023', 'Which noun means an exciting or unusual experience?', 'activity', 'adventure', 'accident', 'action', 1),
('english-vocab-a1-a2-v1-0024', 'Which verb means to tell people about a product to encourage them to buy it?', 'advertise', 'achieve', 'agree', 'appear', 0),
('english-vocab-a1-a2-v1-0025', 'Which noun means a message that promotes a product or service?', 'advertising', 'advertisement', 'advice', 'address', 1),
('english-vocab-a1-a2-v1-0026', 'Which noun means the activity of promoting products to the public?', 'advertisement', 'advertising', 'activity', 'action', 1),
('english-vocab-a1-a2-v1-0027', 'Which noun means a suggestion about what someone should do?', 'answer', 'advice', 'ability', 'advantage', 1),
('english-vocab-a1-a2-v1-0028', 'Which verb means to influence or change someone or something?', 'accept', 'affect', 'add', 'allow', 1),
('english-vocab-a1-a2-v1-0029', 'Which adjective describes someone who feels fear?', 'angry', 'afraid', 'alone', 'alive', 1),
('english-vocab-a1-a2-v1-0030', 'Which preposition means later than a time or event?', 'ago', 'after', 'again', 'above', 1),
('english-vocab-a1-a2-v1-0031', 'Which noun means the part of the day between noon and evening?', 'after', 'afternoon', 'again', 'ago', 1),
('english-vocab-a1-a2-v1-0032', 'Which adverb means one more time?', 'already', 'always', 'again', 'almost', 2),
('english-vocab-a1-a2-v1-0033', 'Which preposition can mean in opposition to something?', 'across', 'along', 'against', 'above', 2),
('english-vocab-a1-a2-v1-0034', 'Which noun tells how many years someone has lived?', 'amount', 'adult', 'age', 'answer', 2),
('english-vocab-a1-a2-v1-0035', 'Which adverb is used with a past time to mean before now?', 'after', 'ago', 'again', 'already', 1),
('english-vocab-a1-a2-v1-0036', 'Which verb means to have the same opinion as someone?', 'accept', 'allow', 'agree', 'achieve', 2),
('english-vocab-a1-a2-v1-0037', 'Which interjection can express sudden understanding or mild surprise?', 'air', 'ah', 'all', 'age', 1),
('english-vocab-a1-a2-v1-0038', 'Which noun means the mixture of gases that people breathe?', 'airline', 'airport', 'air', 'animal', 2),
('english-vocab-a1-a2-v1-0039', 'Which company carries passengers by plane?', 'airport', 'airline', 'app', 'actor', 1),
('english-vocab-a1-a2-v1-0040', 'Which place do people go to catch a plane?', 'airline', 'airport', 'apartment', 'address', 1),
('english-vocab-a1-a2-v1-0041', 'Which adjective means living and not dead?', 'active', 'alive', 'able', 'afraid', 1),
('english-vocab-a1-a2-v1-0042', 'Which determiner means the whole amount or every member of a group?', 'any', 'all', 'another', 'anybody', 1),
('english-vocab-a1-a2-v1-0043', 'Which phrase can mean okay or in good condition?', 'all right', 'any more', 'according to', 'alternative', 0),
('english-vocab-a1-a2-v1-0044', 'Which verb means to let someone do something?', 'accept', 'allow', 'agree', 'achieve', 1),
('english-vocab-a1-a2-v1-0045', 'Which adverb means not quite or nearly?', 'actually', 'already', 'almost', 'always', 2),
('english-vocab-a1-a2-v1-0046', 'Which adjective means without other people?', 'alive', 'alone', 'able', 'amazing', 1),
('english-vocab-a1-a2-v1-0047', 'Which preposition can mean following the length of a road or river?', 'across', 'above', 'after', 'along', 3),
('english-vocab-a1-a2-v1-0048', 'Which adverb means before now or earlier than expected?', 'again', 'ago', 'already', 'always', 2),
('english-vocab-a1-a2-v1-0049', 'Which adverb means in addition?', 'again', 'also', 'almost', 'actually', 1),
('english-vocab-a1-a2-v1-0050', 'Which word means another choice or possibility?', 'advantage', 'activity', 'alternative', 'answer', 2),
('english-vocab-a1-a2-v1-0051', 'Which conjunction is used to introduce a contrast?', 'after', 'and', 'although', 'according to', 2),
('english-vocab-a1-a2-v1-0052', 'Which adverb means at all times?', 'almost', 'already', 'again', 'always', 3),
('english-vocab-a1-a2-v1-0053', 'Which adjective means extremely surprising or impressive?', 'active', 'alone', 'amazing', 'afraid', 2),
('english-vocab-a1-a2-v1-0054', 'Which preposition means surrounded by or included in a group?', 'above', 'across', 'along', 'among', 3),
('english-vocab-a1-a2-v1-0055', 'Which noun means a quantity of something?', 'age', 'amount', 'ability', 'advantage', 1),
('english-vocab-a1-a2-v1-0056', 'Which article is used before a vowel sound?', 'a', 'an', 'all', 'any', 1),
('english-vocab-a1-a2-v1-0057', 'Which adjective means very old, especially from a long time ago?', 'active', 'adult', 'ancient', 'amazing', 2),
('english-vocab-a1-a2-v1-0058', 'Which conjunction joins words, phrases, or ideas?', 'an', 'any', 'and', 'after', 2),
('english-vocab-a1-a2-v1-0059', 'Which adjective means feeling strong annoyance?', 'afraid', 'alive', 'angry', 'amazing', 2),
('english-vocab-a1-a2-v1-0060', 'Which noun names a living creature such as a dog, bird, or fish?', 'adult', 'animal', 'actor', 'apple', 1),
('english-vocab-a1-a2-v1-0061', 'Which body part forms the joint between the foot and the leg?', 'ankle', 'animal', 'apple', 'adult', 0),
('english-vocab-a1-a2-v1-0062', 'Which determiner means one more or a different one?', 'any', 'another', 'all', 'anybody', 1),
('english-vocab-a1-a2-v1-0063', 'Which noun means a reply to a question?', 'advice', 'address', 'answer', 'amount', 2),
('english-vocab-a1-a2-v1-0064', 'Which determiner can refer to one or more things without saying which?', 'all', 'another', 'any', 'an', 2),
('english-vocab-a1-a2-v1-0065', 'Complete the sentence: "___ with a ticket may enter."', 'anywhere', 'anybody', 'anything', 'all', 1),
('english-vocab-a1-a2-v1-0066', 'Which phrase refers to an additional quantity, as in "Do we need ___ milk?"', 'any more', 'according to', 'all right', 'another', 0),
('english-vocab-a1-a2-v1-0067', 'Complete the sentence: "Is ___ waiting outside?"', 'anywhere', 'anyone', 'anything', 'another', 1),
('english-vocab-a1-a2-v1-0068', 'Complete the sentence: "Would you like ___ to drink?"', 'anybody', 'anyone', 'anything', 'anywhere', 2),
('english-vocab-a1-a2-v1-0069', 'Which adverb can mean in any case?', 'always', 'already', 'anyway', 'actually', 2),
('english-vocab-a1-a2-v1-0070', 'Complete the sentence: "You may sit ___ you like."', 'anybody', 'anyone', 'anything', 'anywhere', 3),
('english-vocab-a1-a2-v1-0071', 'Which noun means a set of rooms for living in, usually in a larger building?', 'address', 'apartment', 'airport', 'airline', 1),
('english-vocab-a1-a2-v1-0072', 'Which informal noun is short for an application, especially a phone program?', 'air', 'app', 'actor', 'animal', 1),
('english-vocab-a1-a2-v1-0073', 'Which verb means to become visible?', 'accept', 'achieve', 'appear', 'add', 2),
('english-vocab-a1-a2-v1-0074', 'Which noun means the way someone or something looks?', 'advantage', 'activity', 'advertisement', 'appearance', 3),
('english-vocab-a1-a2-v1-0075', 'Which noun names a round fruit that can be red or green?', 'animal', 'ankle', 'adult', 'apple', 3);

START TRANSACTION;

INSERT INTO categories (name, description)
VALUES ('English A1-A2 Vocabulary MCQ (75 user-provided words)', 'English prompts and answer choices authored from the 75 headwords provided for VocaClass.')
ON DUPLICATE KEY UPDATE category_id=LAST_INSERT_ID(category_id);
SET @english_vocab_mcq_category_id = LAST_INSERT_ID();

-- Archive all other active question sets. Keep their rows and answers for old exam history.
UPDATE questions
SET status='ARCHIVED'
WHERE status='ACTIVE' AND (source_key IS NULL OR source_key NOT LIKE 'english-vocab-a1-a2-v1-%');

INSERT INTO questions
    (category_id, vocabulary_id, prompt, explanation, difficulty, source_note, source_key, status)
SELECT @english_vocab_mcq_category_id, NULL, staged.prompt, NULL, 'BEGINNER',
       'English MCQ authored by VocaClass using a correct headword from the user-provided a1_a2.sql file.',
       staged.source_key, 'ACTIVE'
FROM tmp_english_vocab_mcq staged
WHERE 1=1
ON DUPLICATE KEY UPDATE
    category_id=VALUES(category_id), vocabulary_id=NULL, prompt=VALUES(prompt),
    explanation=NULL, difficulty=VALUES(difficulty), source_note=VALUES(source_note), status='ACTIVE';

INSERT INTO answers (question_id, answer_text, is_correct, sort_order)
SELECT question.question_id,
       CASE choice.option_index
           WHEN 0 THEN staged.option_1
           WHEN 1 THEN staged.option_2
           WHEN 2 THEN staged.option_3
           ELSE staged.option_4
       END,
       choice.option_index = staged.correct_index,
       choice.option_index + 1
FROM tmp_english_vocab_mcq staged
JOIN questions question ON question.source_key = staged.source_key
CROSS JOIN (
    SELECT 0 AS option_index UNION ALL SELECT 1 UNION ALL SELECT 2 UNION ALL SELECT 3
) choice
WHERE 1=1
ON DUPLICATE KEY UPDATE
    answer_text=VALUES(answer_text), is_correct=VALUES(is_correct);

COMMIT;

SELECT COUNT(*) AS active_english_vocab_mcq_questions
FROM questions
WHERE source_key LIKE 'english-vocab-a1-a2-v1-%' AND status='ACTIVE';

DROP TEMPORARY TABLE tmp_english_vocab_mcq;

