param(
    [string]$ServerIp,
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
Set-Location $projectRoot

if ([string]::IsNullOrWhiteSpace($ServerIp)) {
    $candidates = @(Get-NetIPAddress -AddressFamily IPv4 -ErrorAction SilentlyContinue |
        Where-Object { $_.IPAddress -notmatch '^(127\.|169\.254\.)' } |
        Select-Object -ExpandProperty IPAddress -Unique)

    if ($candidates.Count -eq 1) {
        $ServerIp = $candidates[0]
        Write-Host "Dùng IPv4 LAN tìm thấy: $ServerIp"
    } elseif ($candidates.Count -gt 1) {
        Write-Host 'Chọn IPv4 của card mạng đang dùng chung LAN với Client:'
        for ($i = 0; $i -lt $candidates.Count; $i++) { Write-Host ("{0}. {1}" -f ($i + 1), $candidates[$i]) }
        $ServerIp = Read-Host 'Nhập số thứ tự hoặc IPv4'
        $choice = 0
        if ([int]::TryParse($ServerIp, [ref]$choice) -and $choice -ge 1 -and $choice -le $candidates.Count) {
            $ServerIp = $candidates[$choice - 1]
        }
    } else {
        $ServerIp = Read-Host 'Nhập IPv4 LAN của máy Server (xem bằng lệnh ipconfig)'
    }
}

$parsedIp = $null
if (-not [System.Net.IPAddress]::TryParse($ServerIp, [ref]$parsedIp) -or
    $parsedIp.AddressFamily -ne [System.Net.Sockets.AddressFamily]::InterNetwork -or
    $ServerIp -match '^(127\.|169\.254\.)') {
    throw 'ServerIp phải là IPv4 LAN, không dùng 127.0.0.1 hoặc địa chỉ tự gán 169.254.x.x.'
}

$keytoolCommand = Get-Command keytool.exe -ErrorAction SilentlyContinue
if ($keytoolCommand) {
    $keytool = $keytoolCommand.Source
} elseif (-not [string]::IsNullOrWhiteSpace($env:JAVA_HOME) -and (Test-Path (Join-Path $env:JAVA_HOME 'bin\keytool.exe'))) {
    $keytool = Join-Path $env:JAVA_HOME 'bin\keytool.exe'
} else {
    throw 'Không tìm thấy keytool.exe. Cài JDK 17+ hoặc đặt JAVA_HOME trỏ tới JDK.'
}

function New-LocalPassword {
    $bytes = New-Object byte[] 36
    $generator = [System.Security.Cryptography.RandomNumberGenerator]::Create()
    try { $generator.GetBytes($bytes) } finally { $generator.Dispose() }
    return [Convert]::ToBase64String($bytes).TrimEnd('=').Replace('+', 'A').Replace('/', 'B')
}

function Invoke-Keytool([string[]]$Arguments) {
    & $script:keytool @Arguments
    if ($LASTEXITCODE -ne 0) { throw 'keytool không tạo được chứng chỉ TLS; kiểm tra lỗi ở phía trên.' }
}

function Set-EnvValue([string]$Path, [string]$Name, [string]$Value) {
    $lines = [System.Collections.Generic.List[string]]::new()
    if (Test-Path $Path) {
        foreach ($line in [System.IO.File]::ReadAllLines($Path)) { $lines.Add($line) }
    }
    $pattern = '^\s*' + [Regex]::Escape($Name) + '\s*='
    $found = $false
    for ($i = 0; $i -lt $lines.Count; $i++) {
        if ($lines[$i] -match $pattern) { $lines[$i] = "$Name=$Value"; $found = $true }
    }
    if (-not $found) { $lines.Add("$Name=$Value") }
    [System.IO.File]::WriteAllLines($Path, $lines, [System.Text.UTF8Encoding]::new($false))
}

$tlsDirectory = Join-Path $projectRoot 'config\tls'
$keyStore = Join-Path $tlsDirectory 'vocaclass-server.p12'
$certificate = Join-Path $tlsDirectory 'vocaclass-server.crt'
$trustStore = Join-Path $tlsDirectory 'vocaclass-trust.p12'
$existing = @(@($keyStore, $certificate, $trustStore) | Where-Object { Test-Path $_ })
if ($existing.Count -gt 0 -and -not $Force) {
    throw 'Đã có chứng chỉ TLS. Không ghi đè. Nếu muốn tạo lại và cập nhật cấu hình Client, chạy lại với tham số -Force.'
}
if ($Force) {
    foreach ($path in @($keyStore, $certificate, $trustStore)) {
        if (Test-Path $path) { Remove-Item -LiteralPath $path -Force }
    }
}
New-Item -ItemType Directory -Path $tlsDirectory -Force | Out-Null

$serverPassword = New-LocalPassword
$clientPassword = New-LocalPassword
$san = "SAN=ip:$ServerIp,ip:127.0.0.1,dns:localhost"
Invoke-Keytool @('-genkeypair', '-alias', 'vocaclass-server', '-keyalg', 'RSA', '-keysize', '3072',
    '-validity', '825', '-storetype', 'PKCS12', '-keystore', $keyStore, '-storepass', $serverPassword,
    '-keypass', $serverPassword, '-dname', 'CN=VocaClass Server', '-ext', $san, '-noprompt')
Invoke-Keytool @('-exportcert', '-rfc', '-alias', 'vocaclass-server', '-keystore', $keyStore,
    '-storepass', $serverPassword, '-file', $certificate)
Invoke-Keytool @('-importcert', '-noprompt', '-alias', 'vocaclass-server', '-file', $certificate,
    '-storetype', 'PKCS12', '-keystore', $trustStore, '-storepass', $clientPassword)

$serverConfig = Join-Path $projectRoot 'config\server.env'
$clientConfig = Join-Path $projectRoot 'config\client.env'
Set-EnvValue $serverConfig 'TLS_KEYSTORE_PATH' 'config/tls/vocaclass-server.p12'
Set-EnvValue $serverConfig 'TLS_KEYSTORE_PASSWORD' $serverPassword
Set-EnvValue $clientConfig 'CLIENT_SERVER_HOST' $ServerIp
Set-EnvValue $clientConfig 'CLIENT_SERVER_PORT' '8888'
Set-EnvValue $clientConfig 'CLIENT_HTTPS_PORT' '8443'
Set-EnvValue $clientConfig 'TLS_TRUSTSTORE_PATH' 'config/tls/vocaclass-trust.p12'
Set-EnvValue $clientConfig 'TLS_TRUSTSTORE_PASSWORD' $clientPassword

Write-Host ''
Write-Host 'Đã tạo chứng chỉ TLS và cập nhật cấu hình TCP/TLS + HTTPS.'
Write-Host 'Giữ vocaclass-server.p12 trên máy Server; không gửi file này cho Client.'
Write-Host 'Để kết nối từ máy khác, chép config/client.env và config/tls/vocaclass-trust.p12 sang đúng các đường dẫn tương ứng trên máy Client.'
Write-Host 'Nếu tạo lại chứng chỉ bằng -Force, cần chép lại cấu hình Client và truststore mới.'
