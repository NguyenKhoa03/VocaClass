# Kiến trúc mạng VocaClass

```text
Java Swing Client A ── UDP Broadcast :8887 ─────────── Server discovery
       └────────────── TCP/TLS Socket :8888 ──┐
Java Swing Client B ── TCP/TLS Socket :8888 ──┼── Java 17 Server ── shared DAO/JDBC ── MySQL
Java Swing Client N ── TCP/TLS Socket :8888 ──┘          │
       └──────── HTTPS/TLS API :8443 ────────────────────┤
                                               Server Admin Swing
```

- Mỗi Client có một kết nối TCP độc lập được mã hóa TLS; newline kết thúc một JSON frame. Server giới hạn frame 1 MiB, duy trì một worker đọc cho mỗi socket và thread pool có hàng đợi hữu hạn.
- Client dò Server bằng UDP Broadcast trên IPv4 LAN; chỉ endpoint công bố đúng fingerprint TLS mới được kết nối. Một Server hợp lệ được dùng tự động; nhiều Server hợp lệ cần người dùng chọn. Người dùng chỉ thấy màn hình username/password. Socket ghi nhận địa chỉ IP và source port thật.
- Request/response ghép bằng `requestId`; push event sử dụng `type=EVENT`. Hệ thống hỗ trợ presence, danh sách phòng, thông báo bài thi và kết quả.
- HTTPS API có TLS xử lý đăng ký, đăng nhập, tra từ vựng và lịch sử học. Mật khẩu không được gửi trong JSON TCP. Mã phiên kết nối HTTPS được gắn với socket đang mở và cùng địa chỉ Client.
- Client tải các bộ từ vựng theo danh sách từ chính xác qua HTTPS; Server lấy nghĩa và IPA từ cùng MySQL với phần tra cứu. Chủ phòng sửa hoặc đóng phòng qua TCP/TLS; thao tác đóng là ẩn mềm để bảo toàn lịch sử.
- TCP/TLS xử lý heartbeat, presence, phòng học, thành viên, câu trả lời và kết quả cần cập nhật thời gian thực. TLS bảo vệ câu trả lời và session trên socket.
- Cả hai giao thức đi vào cùng Server Java, dùng chung DAO/JDBC và cùng database. Client tuyệt đối không có JDBC hay thông tin đăng nhập DB.
- Mật khẩu người dùng và mật khẩu phòng lưu BCrypt. Đáp án đúng không được gửi trong payload câu hỏi; Server chấm và lưu điểm.
- Cửa sổ Server Swing hiển thị trạng thái listener, MySQL, thiết bị kết nối, thống kê và các trang quản trị. Client chỉ có chức năng học.
- Bộ câu hỏi được chọn từ MySQL khi bắt đầu phiên; mã câu hỏi/thứ tự phiên được lưu, nên cả phòng nhận chung một bộ và thứ tự. Kết quả trận được lưu bền vững.

## Giao thức

Request tối thiểu: `type`, `requestId`, `action`, `data`, `timestamp`. Response có `success`, `message`, `data`; event có `type=EVENT` và tên action trong `data.action`. Một dòng JSON UTF-8 là một thông điệp độc lập. Heartbeat PING được gửi định kỳ; đóng socket sẽ cập nhật lịch sử phiên ở Server.

## Giới hạn cần biết

Server cần PKCS12 keystore chứa private key. Client dùng certificate công khai được đóng gói trong JAR để pin đúng Server; không cần đường dẫn truststore theo working directory. Sau khi đổi chứng chỉ Server, cập nhật resource công khai và phân phối lại Client. Cấu hình hiện hướng đến LAN, chưa thiết lập Public IP hoặc CA công khai. Trạng thái phòng được lưu MySQL, còn kết nối hiện thời và broadcast nằm trong RAM Server.
