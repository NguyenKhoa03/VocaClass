# VocaClass — Java Network Programming

Ứng dụng desktop Java 17 Swing theo mô hình Client–Server TCP/TLS Socket và HTTPS API, JSON (Gson), JDBC PreparedStatement và MySQL. Client không truy cập trực tiếp MySQL.

## Chạy

1. Tạo database từ [database/IMPORT_GUIDE.md](database/IMPORT_GUIDE.md).
2. Sao chép `config/server.env.example` thành `config/server.env`, cấu hình MySQL và TLS theo [hướng dẫn TLS](docs/TLS_SETUP.md). Server là bên duy nhất kết nối DB.
3. Chạy `mvn clean package`, sau đó chạy `vn.vocaclass.server.ServerMain` từ IDE hoặc dùng lệnh bên dưới.
4. Server khởi động TCP/TLS cổng 8888, HTTPS cổng 8443 và UDP discovery cổng 8887, rồi hiện màn hình đăng nhập Admin riêng.
5. Chạy Client riêng. Client tự dò Server bằng UDP Broadcast, xác minh chứng chỉ công khai được đóng gói cùng ứng dụng rồi mở màn hình username/password; người dùng không nhập IP, port hoặc truststore. Đăng ký/đăng nhập, từ vựng và lịch sử đi qua HTTPS; phòng và thi nhóm đi qua TCP/TLS.

```powershell
java -cp target/vocaclass-network-app-1.0.0.jar vn.vocaclass.server.ServerMain
java -jar target/vocaclass-network-app-1.0.0.jar
```

Lệnh Maven: `mvn clean package`. Trong VS Code dùng Run/Debug Configuration `VocaClass Server` và `VocaClass Client` (đã có trong `.vscode/launch.json`). Có thể chạy Client nhiều lần; mỗi process mở socket riêng.

## Chức năng hiện có

- Đăng ký/đăng nhập USER, tra cứu từ vựng và lịch sử học qua HTTPS/TLS; BCrypt, login history và logout xử lý ở Server.
- Server Swing có màn hình đăng nhập Admin riêng, đổi mật khẩu Admin, theo dõi TCP IP/port và trạng thái kết nối, thống kê, quản lý tài khoản, quản lý phòng và xem thành viên phòng.
- Tạo/tìm/tham gia/rời phòng; mật khẩu phòng BCrypt; thành viên và capacity qua TCP/TLS.
- Chủ phòng có thể sửa hoặc đóng phòng từ Client; Admin có thể quản lý phòng trên Server. Đóng phòng sẽ ẩn phòng khỏi danh sách nhưng giữ lại phiên thi và lịch sử.
- Bài thi chung lấy câu hỏi từ MySQL, không gửi đáp án trước, chấm ở Server, lưu lịch sử/điểm. Sau khi import SQL, có bốn câu legacy demo và khoảng 3.2 nghìn câu hỏi từ vựng được sinh theo mẫu từ dữ liệu từ điển có ghi nguồn; câu hỏi sinh không phải bộ đề nguyên bản và lựa chọn nhiễu cần rà soát.
- Client Swing tra từ và tải lịch sử qua HTTPS; có ba bài học chủ đề với thẻ từ, nghĩa/IPA từ bộ từ điển hiện có và ví dụ do VocaClass biên soạn.

## Tài liệu

- [Kiến trúc mạng](docs/NETWORK_ARCHITECTURE.md)
- [Cấu hình chứng chỉ TLS](docs/TLS_SETUP.md)
- [Hướng dẫn demo LAN](docs/LAN_TEST_GUIDE.md)
- [Nhập database](database/IMPORT_GUIDE.md)
- [Nguồn và ghi công](database/DATA_SOURCES.md)

## Giới hạn hiện tại

Client chỉ chấp nhận chứng chỉ TLS công khai được pin trong ứng dụng; khi thay chứng chỉ, cần cập nhật resource công khai và phân phối lại bản Client. Hướng dẫn chỉ nhắm đến LAN; chưa thiết lập Public IP hay chứng chỉ CA công khai. Nghiệp vụ nhóm thi/lịch sử bền vững qua MySQL, còn socket/broadcast là runtime trong RAM. Mật khẩu khởi tạo Admin `123` chỉ dùng lần đầu; hãy đổi thành mật khẩu riêng.
