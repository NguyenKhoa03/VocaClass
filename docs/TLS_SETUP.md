# Cấu hình TLS cho Server và Client

VocaClass dùng chung một chứng chỉ X.509 cho TCP/TLS và HTTPS. Server giữ file chứa private key; mỗi Client chỉ cần truststore chứa chứng chỉ công khai. Không gửi file `vocaclass-server.p12` cho Client.

## 1. Tạo chứng chỉ trên máy Server

Nếu Server báo `TLS store file not found: config/tls/vocaclass-server.p12`, chứng chỉ chưa được tạo. Mở PowerShell tại thư mục dự án và chạy lệnh sau, thay IP bằng IPv4 LAN của máy Server (xem bằng `ipconfig`):

```powershell
.\scripts\setup-tls.ps1 -ServerIp 192.168.1.20
```

Script tạo keystore/truststore với mật khẩu ngẫu nhiên, cập nhật các dòng TLS trong `config/server.env`, đồng thời tạo `config/client.env`. Các thiết lập Database đang có trong `server.env` được giữ nguyên. Khi dùng Client trên máy khác, chỉ chép `config/client.env` và `config/tls/vocaclass-trust.p12` sang máy đó; không gửi `vocaclass-server.p12`.

Script không ghi đè chứng chỉ đã có. Chỉ dùng `-Force` khi muốn tạo lại chứng chỉ; lúc đó cần chép lại `client.env` và truststore mới tới mọi Client.

### Tạo thủ công

Chạy PowerShell tại thư mục gốc dự án. Thay `192.168.1.20` bằng IPv4 LAN thực tế của laptop Server. Nếu IP DHCP thay đổi, cần tạo lại chứng chỉ hoặc cấp IP cố định.

```powershell
New-Item -ItemType Directory -Force config/tls
keytool -genkeypair -alias vocaclass-server -keyalg RSA -keysize 3072 -validity 825 `
  -storetype PKCS12 -keystore config/tls/vocaclass-server.p12 `
  -storepass "REPLACE_WITH_SERVER_STORE_PASSWORD" -keypass "REPLACE_WITH_SERVER_STORE_PASSWORD" `
  -dname "CN=VocaClass Server" `
  -ext "SAN=ip:192.168.1.20,ip:127.0.0.1,dns:localhost"

keytool -exportcert -rfc -alias vocaclass-server `
  -keystore config/tls/vocaclass-server.p12 -storepass "REPLACE_WITH_SERVER_STORE_PASSWORD" `
  -file config/tls/vocaclass-server.crt

keytool -importcert -noprompt -alias vocaclass-server -file config/tls/vocaclass-server.crt `
  -storetype PKCS12 -keystore config/tls/vocaclass-trust.p12 `
  -storepass "REPLACE_WITH_CLIENT_TRUSTSTORE_PASSWORD"
```

Dùng đúng mật khẩu keystore cho `-storepass` và `-keypass`. Truststore có mật khẩu riêng. Thay các placeholder trước khi chạy; không commit mật khẩu hoặc file trong `config/tls/`.

## 2. Cấu hình

Trên máy Server, sao chép `config/server.env.example` thành `config/server.env`, điền thông tin MySQL và đặt:

```properties
SERVER_PORT=8888
HTTPS_PORT=8443
TLS_KEYSTORE_PATH=config/tls/vocaclass-server.p12
TLS_KEYSTORE_PASSWORD=<cùng mật khẩu đã dùng tạo server.p12>
```

Trên mỗi máy Client, người cài đặt sao chép `config/client.env.example` thành `config/client.env`, đặt `CLIENT_SERVER_HOST` là IP LAN của Server, chép riêng file công khai `vocaclass-trust.p12` vào đường dẫn đã cấu hình và đặt mật khẩu truststore tương ứng. Tệp này là cấu hình nội bộ; người dùng Client không thấy màn hình IP/port và không đọc DB credentials trong `server.env`.

Chứng chỉ phải chứa SAN khớp `CLIENT_SERVER_HOST`. Ví dụ cấu hình Client dùng `192.168.1.20` thì SAN phải có `ip:192.168.1.20`. Java kiểm tra cả chuỗi tin cậy và hostname/IP; không có chế độ bỏ qua xác minh chứng chỉ.

## 3. Luồng giao tiếp

| Chức năng | Kênh | Cổng mặc định |
| --- | --- | ---: |
| Kết nối, heartbeat, presence, phòng, thành viên, bắt đầu thi, gửi câu trả lời, kết quả thời gian thực | TCP Socket bọc TLS, JSON lines | 8888 |
| Đăng ký, đăng nhập, tra từ vựng, lịch sử học tập | HTTPS API có TLS | 8443 |
| Tài khoản MySQL/JDBC và DAO | Chỉ phía Server | MySQL cục bộ |

Đăng nhập HTTPS gắn vào socket TCP/TLS đang mở bằng mã kết nối ngẫu nhiên; mật khẩu không được gửi trong JSON TCP. Cả hai listener chạy trong cùng Server Java và dùng chung DAO/Database.

## 4. Kiểm tra

Sau khi đăng nhập Admin, Server tự bật hai listener trong console. Nếu cần bật lại sau khi cấu hình TLS:

```powershell
Test-NetConnection 127.0.0.1 -Port 8888
Test-NetConnection 127.0.0.1 -Port 8443
curl.exe --cacert config/tls/vocaclass-server.crt https://127.0.0.1:8443/api/v1/health
mvn -Dtest=TlsTransportIntegrationTest test
```

Hai lệnh cổng chỉ xác nhận listener nhận TCP. `curl --cacert` xác minh HTTPS bằng chứng chỉ Server. Maven integration test tạo chứng chỉ tạm, thực hiện TLS handshake, gửi JSON qua TCP/TLS và gọi health/login route qua HTTPS; test này không truy cập MySQL.
