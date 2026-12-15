# Hướng dẫn chạy và demo LAN

## Chuẩn bị

- Cài JDK 17+, Maven 3.9+ và MySQL 8.0+.
- Import database theo `database/IMPORT_GUIDE.md`.
- Tạo chứng chỉ theo `docs/TLS_SETUP.md`. Sao chép `config/server.env.example` thành `config/server.env`, điền DB host/user/password và keystore password. Client dùng certificate resource đã đóng gói; không cần `config/client.env`, IP hoặc truststore. Admin mặc định lần đầu là `admin` / `123`; hãy đổi sau khi đăng nhập.
- Server machine: mở PowerShell `ipconfig` để kiểm tra laptop đang ở mạng LAN. Client tự lấy IP từ phản hồi discovery, không cấu hình địa chỉ thủ công.

## Chạy Server và Client bằng VS Code

Mở folder `VocaClass_New`, chạy Maven `package`, sau đó chọn `ServerMain.java` để Run. Server khởi động UDP discovery `8887`, TCP/TLS `8888` và HTTPS `8443`, rồi mở màn hình đăng nhập Admin.

Chọn `ClientMain.java` để Run trên máy Server hoặc máy khác. Client tự dò Server bằng UDP Broadcast, tự kết nối khi chỉ có một Server hợp lệ và hỏi người dùng chọn nếu phát hiện nhiều Server. Người dùng chỉ nhập tài khoản/mật khẩu. Client kiểm tra TCP/TLS và HTTPS trước khi gửi thông tin đăng nhập. Có thể mở nhiều tiến trình Client riêng.

## Kiểm tra kết nối LAN

1. Trên Server kiểm tra các cổng: `netstat -ano | findstr ":8887 :8888 :8443"`.
2. Cho phép inbound UDP `8887`, TCP `8888` và TCP `8443` trên Windows Firewall cho mạng Private. Không mở cổng MySQL cho Client.
3. Nếu TLS báo chứng chỉ không khớp, đảm bảo Server đang dùng cùng certificate với `src/main/resources/tls/vocaclass-server.crt` trong bản Client. Nếu Client không tìm thấy Server, kiểm tra hai máy cùng mạng LAN và Wi-Fi không bật client isolation/guest isolation.
4. Client không chuyển về `127.0.0.1` làm fallback; nếu không có phản hồi hợp lệ, nó tiếp tục tìm và cho phép thử lại.

## Demo đề xuất

Đăng ký hai tài khoản; mở 2–5 Client, đăng nhập, tạo phòng ở một Client, tham gia từ các Client còn lại, bắt đầu thi, trả lời câu hỏi, nộp bài; quan sát Client trong trang quản trị Server và kết quả trong Lịch sử thi. Tắt một Client đột ngột để xem lịch sử phiên cập nhật khi socket đóng.

## Lưu ý vận hành

Đóng Server bằng nút dừng hoặc đóng cửa sổ. Dữ liệu tài khoản, từ vựng, câu hỏi, lịch sử phiên và kết quả thi vẫn ở MySQL. File cấu hình local và mật khẩu không được commit.
