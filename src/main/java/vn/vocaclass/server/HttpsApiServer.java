package vn.vocaclass.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import vn.vocaclass.common.ApiEnvelope;
import vn.vocaclass.common.Protocol;

import javax.net.ssl.SSLContext;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** HTTPS-only API listener. All requests are dispatched to server-side application services. */
public final class HttpsApiServer implements AutoCloseable {
    public static final int MAX_BODY_BYTES = Protocol.MAX_FRAME_CHARS;

    @FunctionalInterface
    public interface Handler {
        ApiResult handle(String method, String path, java.net.InetAddress remoteAddress, JsonObject body) throws Exception;
    }

    public record ApiResult(int status, boolean success, String message, Object data) {
        public static ApiResult ok(String message, Object data) { return new ApiResult(200, true, message, data); }
        public static ApiResult failure(int status, String message) { return new ApiResult(status, false, message, null); }
    }

    public static final class ApiException extends Exception {
        private final int status;
        public ApiException(int status, String message) { super(message); this.status = status; }
        public int status() { return status; }
    }

    private final Handler handler;
    private volatile HttpsServer server;
    private volatile ExecutorService executor;
    private volatile java.util.function.Predicate<String> blockedIp = ignored -> false;

    public HttpsApiServer(Handler handler) { this.handler = handler; }

    public void setBlockedIpPredicate(java.util.function.Predicate<String> predicate) {
        blockedIp = predicate == null ? ignored -> false : predicate;
    }

    public synchronized void start(int port, SSLContext tlsContext) throws IOException {
        if (server != null) throw new IllegalStateException("HTTPS API is already running.");
        HttpsServer created = HttpsServer.create(new InetSocketAddress("0.0.0.0", port), 64);
        ExecutorService pool = Executors.newFixedThreadPool(8, runnable -> {
            Thread thread = new Thread(runnable, "vocaclass-https-api");
            thread.setDaemon(true);
            return thread;
        });
        try {
            created.setHttpsConfigurator(new HttpsConfigurator(tlsContext));
            created.setExecutor(pool);
            created.createContext("/api/v1/", exchange -> {
                int status = 500;
                ApiEnvelope envelope;
                try {
                    String remoteIp = exchange.getRemoteAddress().getAddress().getHostAddress();
                    if (blockedIp.test(remoteIp)) throw new ApiException(403, "Địa chỉ IP này đã bị chặn bởi quản trị viên Server.");
                    byte[] raw = exchange.getRequestMethod().equalsIgnoreCase("POST")
                            ? exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1) : new byte[0];
                    if (raw.length > MAX_BODY_BYTES) throw new ApiException(413, "Nội dung yêu cầu vượt quá giới hạn.");
                    JsonObject request = raw.length == 0 ? new JsonObject()
                            : JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject();
                    ApiResult result = handler.handle(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
                            exchange.getRemoteAddress().getAddress(), request);
                    status = result.status();
                    envelope = new ApiEnvelope(result.success(), result.message(),
                            result.data() == null ? null : Protocol.GSON.toJsonTree(result.data()));
                } catch (ApiException exception) {
                    status = exception.status(); envelope = new ApiEnvelope(false, exception.getMessage(), null);
                } catch (com.google.gson.JsonParseException | IllegalStateException exception) {
                    status = 400; envelope = new ApiEnvelope(false, "JSON yêu cầu không hợp lệ.", null);
                } catch (vn.vocaclass.common.AppException exception) {
                    status = 400; envelope = new ApiEnvelope(false, exception.getMessage(), null);
                } catch (java.sql.SQLException exception) {
                    status = 503; envelope = new ApiEnvelope(false, "Server không truy cập được dữ liệu MySQL.", null);
                    System.err.println("HTTPS API database operation failed: " + exception.getSQLState());
                } catch (Exception exception) {
                    status = 500; envelope = new ApiEnvelope(false, "Server không thể xử lý yêu cầu HTTPS.", null);
                    System.err.println("HTTPS API request failed: " + exception.getClass().getSimpleName());
                }
                try {
                    byte[] response = Protocol.GSON.toJson(envelope).getBytes(StandardCharsets.UTF_8);
                    Headers headers = exchange.getResponseHeaders();
                    headers.set("Content-Type", "application/json; charset=utf-8");
                    headers.set("Cache-Control", "no-store");
                    headers.set("X-Content-Type-Options", "nosniff");
                    exchange.sendResponseHeaders(status, response.length);
                    exchange.getResponseBody().write(response);
                } finally { exchange.close(); }
            });
            created.start();
            server = created;
            executor = pool;
        } catch (RuntimeException exception) {
            created.stop(0); pool.shutdownNow(); throw exception;
        }
    }

    public boolean isRunning() { return server != null; }
    public int listeningPort() { HttpsServer current = server; return current == null ? -1 : current.getAddress().getPort(); }

    public synchronized void stop() {
        HttpsServer current = server; server = null;
        if (current != null) current.stop(0);
        ExecutorService pool = executor; executor = null;
        if (pool != null) pool.shutdownNow();
    }

    @Override public void close() { stop(); }
}
