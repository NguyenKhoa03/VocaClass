# Nguồn dữ liệu và ghi công

## Bộ câu hỏi

`03_seed_demo_questions.sql` giữ nguyên bốn câu hỏi mẫu được tìm thấy trong seed của QuizApp cũ. Dự án cũ không ghi nhận nguồn ngoài cho các câu này; chúng được giữ lại như dữ liệu demo legacy.

`05_seed_dictionary_questions.sql` tạo thêm câu hỏi theo mẫu từ các mục từ BEGINNER/INTERMEDIATE được nhập bởi `04_seed_open_vocabulary.sql`. Câu hỏi hỏi nghĩa tiếng Việt của headword; đáp án đúng lấy từ nghĩa đầu tiên trong bản ghi từ điển, còn ba lựa chọn nhiễu lấy từ các nghĩa khác trong cùng nhóm độ khó và từ loại. Mỗi câu có `source_key` bắt đầu bằng `dict-vocab-v1-` và `source_note` ghi rõ đây là câu sinh theo mẫu, không phải câu hỏi nguyên bản từ một bộ đề bên ngoài. Vì lựa chọn nhiễu được ghép tự động và chưa qua biên tập từng câu, cần rà soát trước khi dùng cho bài thi chính thức.

`09_replace_active_questions_oxford_a1_a2.sql` nạp câu hỏi chính tả/lựa chọn dạng từ có trong file `E:\taixuong\a1_a2.sql` do người dùng cung cấp và lưu trữ các bộ câu hỏi cũ khỏi danh sách đề thi mới. File có tiêu đề 1.703 câu nhưng thực tế chỉ cung cấp 75 dòng câu hỏi hoàn chỉnh, nên script chỉ chứa 75 câu đó. Tên/tiêu đề có chữ Oxford nhưng file không kèm giấy phép hoặc chứng minh là nội dung Oxford chính thức; dự án không khẳng định đây là bộ chính thức.

`10_replace_active_questions_english_mcq.sql` dùng 75 đáp án chuẩn lấy từ các dòng hoàn chỉnh trong cùng file làm từ khóa cho 75 câu trắc nghiệm mới. Câu hỏi dạng định nghĩa hoặc điền từ, còn prompt và bốn lựa chọn đều bằng tiếng Anh. Phần định nghĩa/ngữ cảnh do VocaClass biên soạn; script không tuyên bố đây là câu hỏi nguyên bản hay bộ chính thức của Oxford. Câu cũ được lưu trữ để giữ liên kết lịch sử thi.

Phần nghĩa và headword kế thừa nguồn/ghi công ở mục **Từ vựng mở** bên dưới. Việc tạo câu hỏi là phép chuyển đổi bổ sung của VocaClass; không gán bộ câu hỏi này cho Skypedia hoặc các nguồn dữ liệu từ điển.

## Từ vựng mở

`04_seed_open_vocabulary.sql` được chuyển nguyên từ seed từ vựng có trong dự án QuizApp cũ. Đây là bộ dữ liệu dẫn xuất theo giấy phép CC BY-SA 4.0:

- Từ điển Anh–Việt Skypedia, dẫn xuất từ MinhQND Dictionary và các nguồn ngôn ngữ mở được ghi trong repo nguồn: [repository](https://github.com/skypediacode/english-vietnamese-dictionary), [attribution](https://github.com/skypediacode/english-vietnamese-dictionary/blob/main/ATTRIBUTION.md), [license](https://github.com/skypediacode/english-vietnamese-dictionary/blob/main/LICENSE).
- Phiên âm IPA chỉ ghép theo headword khớp chính xác từ [open-dict-data/ipa-dict](https://github.com/open-dict-data/ipa-dict), theo điều kiện giấy phép của dữ liệu nguồn và CMUdict.
- Xếp hạng tần suất lấy từ [Nonkid Open Data](https://nonkid.com/open-data), giấy phép CC BY 4.0; chỉ dùng để chia dải học tương đối.

Các ví dụ tự sinh đã bị loại khỏi nguồn mở trước khi chuyển. Các hàng không có phiên âm được giữ `NULL`; không tự tạo IPA. Script thêm các từ chưa có, không xóa hoặc thay thế từ có sẵn. Theo bộ seed nguồn, file chứa 104,738 headword duy nhất; con số nhập thực tế phụ thuộc số từ đã tồn tại trong database đích. Hãy chạy truy vấn kiểm tra trong `IMPORT_GUIDE.md` sau khi import.

File `04_seed_open_vocabulary.sql` được phân phối theo CC BY-SA 4.0; giữ lại thông tin ghi công này nếu tiếp tục phân phối hoặc chỉnh sửa file.

## Bài học chủ đề trong Client

Ba bộ bài “Gia đình”, “Trường học” và “Thành phố & đi lại” chọn một nhóm headword thông dụng từ chính bảng `vocabulary` hiện có. Nghĩa và IPA được tải từ cùng dữ liệu từ điển qua HTTPS; Client không chứa bản sao từ điển. Các câu ví dụ ngắn trong bài do VocaClass biên soạn, không được lấy hoặc gán cho Skypedia, VEnglish hay Parroto. Nếu một headword chưa có trong database, bài học sẽ hiển thị số từ tải được thay vì tự tạo nghĩa.

## Bộ CSV 5000 từ do chủ dự án cung cấp

`07_seed_oxford_5000.sql` được tạo từ file `VocaClass_Oxford_5000_DOI_CHIEU_TU_DIEN (1).csv` do chủ dự án cung cấp. File có các cột từ tiếng Anh, từ loại, CEFR, nghĩa tiếng Việt, IPA, ví dụ tiếng Anh và bản dịch ví dụ. Tên file có chữ “Oxford”, nhưng CSV không kèm ghi công hoặc thông tin giấy phép; vì vậy dự án không khẳng định đây là bản dữ liệu chính thức của Oxford và cần xác minh quyền phân phối trước khi chia sẻ ra ngoài.

Trong 5.000 dòng gốc, 22 dòng lặp headword được gộp thành 4.978 mục; từ loại, nghĩa, ví dụ và CEFR khác nhau được giữ lại trong cùng mục. Có 4.845 mục có nghĩa được đưa vào trạng thái `ACTIVE`; 133 mục thiếu nghĩa được lưu `ARCHIVED` để tra cứu không hiển thị nội dung rỗng. Trường `cefr_level` giữ nguyên các nhãn CEFR; `difficulty` dùng nhóm A → `BEGINNER`, B → `INTERMEDIATE`, C → `ADVANCED` (lấy nhóm cao nhất khi một từ có nhiều cấp độ). CSV không có bản dịch ví dụ ở bất kỳ dòng nào; VocaClass không tự bịa bản dịch. Các trường IPA/định nghĩa được giữ theo file người dùng cung cấp, chưa được hiệu đính độc lập.
