# Hướng dẫn chạy và demo LAN

## Chuẩn bị

- Cài JDK 17+, Maven 3.9+ và MySQL 8.0+.
- Import database theo `database/IMPORT_GUIDE.md`.
- Tạo chứng chỉ/truststore theo `docs/TLS_SETUP.md`. Sao chép `config/server.env.example` thành `config/server.env`, điền DB host/user/password và keystore password. Người cài đặt đặt `CLIENT_SERVER_HOST` cùng truststore trong `config/client.env`; màn hình Client chỉ có tài khoản/mật khẩu. Admin mặc định lần đầu là `admin` / `123`; hãy đổi sau khi đăng nhập.
- Server machine: mở PowerShell `ipconfig`, ghi lại IPv4 LAN (ví dụ `192.168.1.20`). Không dùng `127.0.0.1` từ máy Client khác.

## Chạy Server và Client bằng VS Code

Mở folder `VocaClass_New`, chạy Maven `package`, sau đó chọn `ServerMain.java` để Run. Server mở màn hình đăng nhập Admin. Sau khi đăng nhập, console tự bật TCP/TLS `8888` và HTTPS `8443`.

Chọn `ClientMain.java` để Run trên máy Server hoặc máy khác. Client tự kết nối tới địa chỉ nội bộ đã cấu hình; người dùng chỉ nhập tài khoản/mật khẩu. Client kiểm tra TCP/TLS và HTTPS trước khi gửi thông tin đăng nhập. Có thể mở nhiều tiến trình Client riêng.

## Kiểm tra kết nối LAN

1. Trên Server kiểm tra hai listener: `netstat -ano | findstr ":8888 :8443"`.
2. Từ Client kiểm tra `Test-NetConnection <IP_Server> -Port 8888` và `Test-NetConnection <IP_Server> -Port 8443`.
3. Nếu lỗi TLS, kiểm tra SAN IP, truststore, mật khẩu cấu hình và đồng hồ hệ thống; nếu timeout, kiểm tra cả hai máy cùng LAN và Windows Firewall. Chỉ tạo firewall rule trên máy chủ nếu được phép bởi quản trị mạng.
4. Địa chỉ sai phải báo không kết nối; ứng dụng không đổi sang localhost.

## Demo đề xuất

Đăng ký hai tài khoản; mở 2–5 Client, đăng nhập, tạo phòng ở một Client, tham gia từ các Client còn lại, bắt đầu thi, trả lời câu hỏi, nộp bài; quan sát Client trong trang quản trị Server và kết quả trong Lịch sử thi. Tắt một Client đột ngột để xem lịch sử phiên cập nhật khi socket đóng.

## Lưu ý vận hành

Đóng Server bằng nút dừng hoặc đóng cửa sổ. Dữ liệu tài khoản, từ vựng, câu hỏi, lịch sử phiên và kết quả thi vẫn ở MySQL. File cấu hình local và mật khẩu không được commit.
