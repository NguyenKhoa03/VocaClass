# Cài database MySQL

1. Mở MySQL Workbench hoặc MySQL CLI và chạy theo thứ tự:
   - `01_create_database.sql`
   - `02_create_tables.sql`
   - `03_seed_demo_questions.sql`
   - `04_seed_open_vocabulary.sql` (file khoảng 33 MB, có thể mất vài phút)
   - `05_seed_dictionary_questions.sql` (tạo bộ câu hỏi từ từ vựng đã nhập)
   - `06_add_vocabulary_cefr.sql` (migration an toàn, có thể chạy lại)
   - `07_seed_oxford_5000.sql` (thêm bộ CSV được cung cấp; khoảng 4.978 headword sau khi gộp mục trùng)
   - `08_add_room_exam_duration.sql` (nếu database đã được tạo trước thay đổi này; thêm thời lượng thi theo phòng và giữ phòng cũ ở mặc định 10 phút)
   - `09_replace_active_questions_oxford_a1_a2.sql` (bản trắc nghiệm chính tả cũ; có thể bỏ qua nếu dùng bộ câu hỏi tiếng Anh ở bước 10)
   - `10_replace_active_questions_english_mcq.sql` (bước cuối được khuyến nghị; lưu trữ bộ câu hỏi đang hoạt động và dùng 75 từ này làm trắc nghiệm tiếng Anh)
2. Không cần file SQL seed Admin riêng: tài khoản Admin được Server tạo lần đầu khi mở màn hình đăng nhập; mật khẩu mặc định là `admin` / `123` (hoặc giá trị `ADMIN_USERNAME` / `ADMIN_PASSWORD` trong `config/server.env`) và chỉ lưu BCrypt. Sau khi vào console có thể đổi mật khẩu Admin.
3. Kiểm tra dữ liệu bằng:

```sql
USE vocaclass_db;
SELECT COUNT(*) AS total_active_vocab FROM vocabulary WHERE status='ACTIVE';
SELECT COUNT(DISTINCT LOWER(TRIM(word))) AS unique_active_words FROM vocabulary WHERE status='ACTIVE';
SELECT COUNT(*) AS active_questions FROM questions WHERE status='ACTIVE';
SELECT COUNT(*) AS active_oxford_a1_a2_questions FROM questions WHERE source_key LIKE 'oxford3000-a1-a2-v1-%' AND status='ACTIVE';
SELECT COUNT(*) AS dictionary_derived_questions FROM questions WHERE source_key LIKE 'dict-vocab-v1-%' AND status='ACTIVE';
SELECT COUNT(*) AS admin_accounts FROM users WHERE account_type='ADMIN' AND status='ACTIVE';
SELECT c.name,v.status,COUNT(*) AS words FROM vocabulary v JOIN categories c ON c.category_id=v.category_id
WHERE c.name='Oxford 5000 (CSV người dùng cung cấp)' GROUP BY c.name,v.status;
SELECT cefr_level,COUNT(*) AS words FROM vocabulary WHERE cefr_level IS NOT NULL AND status='ACTIVE'
GROUP BY cefr_level ORDER BY cefr_level;
```

`05_seed_dictionary_questions.sql` sinh khoảng 3.2 nghìn câu hỏi trắc nghiệm theo mẫu từ các mục từ BEGINNER/INTERMEDIATE trong từ điển mở. Câu hỏi và lựa chọn không phải đề thi có sẵn từ nguồn ngoài; đáp án đúng là nghĩa tiếng Việt đầu tiên của mục từ, còn các phương án nhiễu được lấy từ các mục từ khác cùng nhóm độ khó/từ loại. Hãy rà soát các phương án trước khi dùng cho bài thi chính thức.

Database được tạo mới độc lập tên `vocaclass_db`; các file này không DROP database/bảng, không xóa nội dung hiện tại. Seed từ vựng dùng `INSERT IGNORE` và bỏ qua headword đã có. Không chạy bất kỳ file nào trên DB hiện có nếu chưa chọn schema đích rõ ràng.

Nếu database đã có các bảng, chỉ cần chạy những migration cần thiết: `06_add_vocabulary_cefr.sql`, `07_seed_oxford_5000.sql` nếu chưa seed CSV, và `08_add_room_exam_duration.sql` để bật giới hạn thời gian theo phòng. Migration 08 chỉ thêm cột nếu cột chưa có và giữ phòng cũ ở mặc định 10 phút. Seed 07 tạo một category riêng, không thay thế từ vựng cũ; các mục thiếu nghĩa trong CSV được lưu `ARCHIVED` để không xuất hiện như mục từ chưa hoàn chỉnh. Bản CSV có 22 dòng trùng headword được gộp theo từ, từ loại, nghĩa và CEFR.

Để bật chức năng giám sát thi và chặn Client theo phòng, sau khi các bảng thi đã được tạo, chọn schema `vocaclass_db` rồi chạy **một lần** `11_exam_supervision.sql`. Migration này chỉ thêm cấu hình chính sách vào `rooms`, lý do kết thúc vào `exam_participants` và hai bảng ghi sự kiện/chặn; không xóa hoặc reset dữ liệu. Phòng cũ nhận mặc định 3 lần vi phạm và chính sách `WARN` (chỉ cảnh báo). Phòng mới cho phép chủ phòng chọn `WARN`, `AUTO_SUBMIT` hoặc `BLOCK`.

Để bật chặn tài khoản/IP và chặn phòng mặc định sau khi vượt số lần vi phạm, chạy `12_server_access_blocks.sql` sau migration 11. Migration này không xóa dữ liệu; tạo bảng trạng thái khóa tài khoản và IP, đồng thời chuyển các phòng hiện còn `WARN` sang `BLOCK` để khớp yêu cầu tự chặn từ lần vi phạm vượt ngưỡng (mặc định 4/3). Chủ phòng vẫn có thể chọn `WARN` hoặc `AUTO_SUBMIT` khi tạo/sửa phòng. Server dùng danh sách IP này cho cả TCP/TLS và HTTPS; khóa tài khoản chỉ áp dụng cho USER, không khóa tài khoản Admin.

Ngưỡng mất focus mặc định là 3 giây. Có thể đổi trên Server bằng `EXAM_FOCUS_THRESHOLD_MILLIS` trong `config/server.env` (giới hạn hợp lệ 1000–10000 ms); Server gửi cùng ngưỡng cho tất cả Client khi bắt đầu/khôi phục phiên thi và từ chối báo cáo focus chưa đủ ngưỡng.

`10_replace_active_questions_english_mcq.sql` là bộ được khuyến nghị cho đề mới: 75 câu hỏi và lựa chọn đều bằng tiếng Anh, xây dựng từ 75 đáp án từ vựng chuẩn trong file người dùng gửi. Script chuyển câu hỏi cũ sang `ARCHIVED`, không xóa câu/đáp án để lịch sử cũ vẫn xem lại được. Các câu định nghĩa và ngữ cảnh tiếng Anh do VocaClass biên soạn, không phải câu hỏi trích từ một đề Oxford chính thức. `09_replace_active_questions_oxford_a1_a2.sql` là bản spelling cũ; không cần chạy nếu chỉ muốn dùng bộ mới ở bước 10. Chạy file 10 trên schema `vocaclass_db`.

Server đọc thông số từ biến môi trường, hoặc `config/server.env` được tạo bằng cách sao chép `config/server.env.example`. Tài khoản MySQL chỉ được cấu hình phía Server; Client không kết nối trực tiếp database. Nếu tài khoản Admin cũ còn dùng đúng mật khẩu khởi tạo trước đây `ChangeMe-Local-Only`, lần bootstrap tiếp theo sẽ chuyển hash của riêng tài khoản đó sang mật khẩu cấu hình mới; mật khẩu Admin đã đổi sẽ được giữ nguyên.
