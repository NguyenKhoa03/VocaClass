USE vocaclass_db;
SET NAMES utf8mb4;

-- Kept from the original QuizApp sample set, per the user's choice to retain it.
-- The old project did not document an external source for these four demo items.
INSERT INTO categories(name, description)
VALUES ('Demo English', 'Bộ câu hỏi demo được giữ nguyên từ QuizApp cũ; nguồn ngoài không được ghi nhận.')
ON DUPLICATE KEY UPDATE category_id=LAST_INSERT_ID(category_id);
SET @demo_category_id=LAST_INSERT_ID();

INSERT INTO questions(category_id,vocabulary_id,prompt,explanation,difficulty,source_note,source_key,status)
VALUES
(@demo_category_id,NULL,'What is a synonym of happy?','Joyful has a meaning similar to happy.','BEGINNER','Preserved from the original QuizApp demo seed; external provenance was not documented.','legacy-demo-1','ACTIVE'),
(@demo_category_id,NULL,'Choose the simple past form of go.','The simple past form of go is went.','BEGINNER','Preserved from the original QuizApp demo seed; external provenance was not documented.','legacy-demo-2','ACTIVE'),
(@demo_category_id,NULL,'What is the plural form of child?','Child has the irregular plural form children.','BEGINNER','Preserved from the original QuizApp demo seed; external provenance was not documented.','legacy-demo-3','ACTIVE'),
(@demo_category_id,NULL,'Choose the correct article: ___ book is on the desk.','Use a before a singular countable noun when it is not specified.','BEGINNER','Preserved from the original QuizApp demo seed; external provenance was not documented.','legacy-demo-4','ACTIVE')
ON DUPLICATE KEY UPDATE prompt=VALUES(prompt),explanation=VALUES(explanation),status=VALUES(status);

INSERT INTO answers(question_id,answer_text,is_correct,sort_order)
SELECT q.question_id,a.answer_text,a.is_correct,a.sort_order
FROM questions q JOIN (
  SELECT 'legacy-demo-1' source_key,'Joyful' answer_text,TRUE is_correct,1 sort_order UNION ALL
  SELECT 'legacy-demo-1','Angry',FALSE,2 UNION ALL SELECT 'legacy-demo-1','Tired',FALSE,3 UNION ALL SELECT 'legacy-demo-1','Afraid',FALSE,4 UNION ALL
  SELECT 'legacy-demo-2','Gone',FALSE,1 UNION ALL SELECT 'legacy-demo-2','Goes',FALSE,2 UNION ALL SELECT 'legacy-demo-2','Went',TRUE,3 UNION ALL SELECT 'legacy-demo-2','Going',FALSE,4 UNION ALL
  SELECT 'legacy-demo-3','Childs',FALSE,1 UNION ALL SELECT 'legacy-demo-3','Children',TRUE,2 UNION ALL SELECT 'legacy-demo-3','Childrens',FALSE,3 UNION ALL SELECT 'legacy-demo-3','Childes',FALSE,4 UNION ALL
  SELECT 'legacy-demo-4','A',TRUE,1 UNION ALL SELECT 'legacy-demo-4','An',FALSE,2 UNION ALL SELECT 'legacy-demo-4','The',FALSE,3 UNION ALL SELECT 'legacy-demo-4','No article',FALSE,4
) a ON a.source_key=q.source_key
ON DUPLICATE KEY UPDATE answer_text=VALUES(answer_text),is_correct=VALUES(is_correct);

SELECT COUNT(*) AS preserved_demo_questions FROM questions WHERE source_key LIKE 'legacy-demo-%';
