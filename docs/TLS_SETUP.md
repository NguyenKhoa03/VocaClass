# Cấu hình TLS và Server discovery

VocaClass dùng TCP/TLS `8888`, HTTPS/TLS `8443` và UDP Broadcast discovery `8887`. Client tải chứng chỉ X.509 công khai từ classpath trong ứng dụng; không đọc `config/tls` hoặc phụ thuộc thư mục chạy. TrustManager vẫn kiểm tra chứng chỉ X.509, Client chỉ tin đúng chứng chỉ công khai được đóng gói. TCP/TLS và HTTPS kiểm tra pin chứng chỉ này; không dùng trust-all.

## Tạo hoặc đổi chứng chỉ trên máy Server

Tạo/cấu hình chứng chỉ một lần trên laptop Server, từ thư mục dự án:

```powershell
.\scripts\setup-tls.ps1 -ServerIp 192.168.1.20
```

Thay IP ví dụ bằng IPv4 LAN hiện tại của Server. Script giữ private keystore trong `config/tls/vocaclass-server.p12`, cập nhật `config/server.env`, xuất chứng chỉ công khai và chép chứng chỉ đó vào `src/main/resources/tls/vocaclass-server.crt`. Private keystore và file cấu hình bí mật bị `.gitignore` loại khỏi Git.

Sau khi đổi hoặc tạo lại chứng chỉ, build lại bằng `mvn clean package`. Chứng chỉ công khai trong `src/main/resources/tls/vocaclass-server.crt` phải được chia sẻ cùng bản Client mới (commit/push file công khai rồi pull ở máy Client, hoặc phân phối JAR mới). Không chia sẻ `vocaclass-server.p12`. Với chứng chỉ hiện có của dự án, resource công khai đã được đưa vào Git để Client sau khi pull xác thực được Server mà không cần truststore rời.

Trên máy Server, `config/server.env` cần thông tin MySQL và keystore. Các cổng mặc định:

```properties
SERVER_PORT=8888
HTTPS_PORT=8443
DISCOVERY_PORT=8887
TLS_KEYSTORE_PATH=config/tls/vocaclass-server.p12
TLS_KEYSTORE_PASSWORD=<mật khẩu keystore>
```

Không đưa file `config/server.env` hay private keystore lên Git. Client không cần `config/client.env`, IP, port, truststore path hoặc truststore password.

## Tự tìm Server

Server mở TCP/TLS, HTTPS và UDP responder sau khi khởi động. Client chỉ dò qua IPv4 của interface LAN vật lý đang hoạt động; bỏ loopback, Wi-Fi Direct và các interface ảo phổ biến, đồng thời ưu tiên interface mà bảng định tuyến hiện tại sử dụng. Phản hồi ngoài subnet của các interface vật lý đủ điều kiện bị loại bỏ. Các phản hồi cùng Server process được gộp theo ID và fingerprint, giữ lại địa chỉ phù hợp nhất. Nếu chỉ còn một Server hợp lệ, Client tự kết nối; chỉ hỏi chọn khi có nhiều Server process khác nhau. Fingerprint không khớp hoặc TLS handshake thất bại thì Client từ chối kết nối. Khi chưa thấy Server hoặc mất kết nối, Client tiếp tục dò lại; nút **Thử kết nối lại** yêu cầu dò ngay.

UDP chỉ dùng để tìm endpoint, không gửi tài khoản hay dữ liệu học. Đăng nhập/đăng ký vẫn đi qua HTTPS; sau khi xác minh pin TLS, Java xác thực chứng chỉ rồi Client gửi request. Socket TCP/TLS dùng cùng chứng chỉ đã pin.

Nếu Windows Firewall chặn kết nối vào, cần cho phép Java/Server nhận TCP `8888`, TCP `8443` và UDP `8887` trên mạng Private. Không cần mở Database `3306` ra LAN; chỉ Server kết nối MySQL.

## Luồng giao tiếp

| Chức năng | Kênh | Cổng mặc định |
| --- | --- | ---: |
| Tìm Server trong LAN | UDP Broadcast, nonce + endpoint/fingerprint | 8887 |
| Heartbeat, phòng, thành viên, thi và cập nhật kết quả | TCP Socket/TLS, JSON lines | 8888 |
| Đăng ký, đăng nhập, tra từ vựng, lịch sử | HTTPS API/TLS | 8443 |
| MySQL/JDBC | Chỉ tiến trình Server | 3306 nội bộ |

## Kiểm tra

```powershell
Test-NetConnection 127.0.0.1 -Port 8888
Test-NetConnection 127.0.0.1 -Port 8443
mvn -Dtest=TlsTransportIntegrationTest,ServerDiscoveryTest test
```

Trên cùng máy, Client tìm Server qua loopback và/hoặc broadcast cục bộ. Giữa hai máy, cả hai cần vào cùng LAN/Wi-Fi có cho phép thiết bị liên lạc trực tiếp; Wi-Fi guest/client-isolation có thể chặn UDP discovery và kết nối ngang hàng. Đây vẫn là kết nối LAN, không mở public IP.
