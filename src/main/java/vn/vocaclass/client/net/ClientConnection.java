package vn.vocaclass.client.net;

import com.google.gson.JsonObject;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.Request;
import vn.vocaclass.common.Response;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import javax.net.SocketFactory;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;

/** One TCP socket and exactly one reader thread per ClientConnection. */
public final class ClientConnection implements AutoCloseable {
    private final Map<String, CompletableFuture<Response>> pending = new ConcurrentHashMap<>();
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile ScheduledExecutorService heartbeat = newHeartbeatExecutor();
    private volatile Socket socket;
    private volatile BufferedReader reader;
    private volatile BufferedWriter writer;
    private volatile Consumer<JsonObject> eventListener = ignored -> { };
    private volatile Consumer<String> disconnectListener = ignored -> { };
    private volatile String host;
    private volatile int port;

    public void setEventListener(Consumer<JsonObject> listener) { eventListener = listener == null ? ignored -> { } : listener; }
    public void setDisconnectListener(Consumer<String> listener) { disconnectListener = listener == null ? ignored -> { } : listener; }

    public synchronized void connect(String host, int port, int timeoutMillis) throws IOException {
        connect(host, port, timeoutMillis, SocketFactory.getDefault(), true);
    }

    public synchronized void connectTls(String host, int port, int timeoutMillis, SocketFactory socketFactory) throws IOException {
        if (socketFactory == null || !(socketFactory instanceof javax.net.ssl.SSLSocketFactory))
            throw new IllegalArgumentException("An SSL socket factory is required for TLS.");
        connect(host, port, timeoutMillis, socketFactory, true);
    }

    /** Uses strict certificate pinning from the supplied SSLContext; the LAN address may change between leases. */
    public synchronized void connectTlsPinned(String host, int port, int timeoutMillis, SocketFactory socketFactory) throws IOException {
        if (socketFactory == null || !(socketFactory instanceof javax.net.ssl.SSLSocketFactory))
            throw new IllegalArgumentException("An SSL socket factory is required for TLS.");
        connect(host, port, timeoutMillis, socketFactory, false);
    }

    private synchronized void connect(String host, int port, int timeoutMillis, SocketFactory socketFactory,
                                      boolean verifyAddressAsHostname) throws IOException {
        if (running.get()) throw new IllegalStateException("Đã kết nối tới Server.");
        if (host == null || host.isBlank()) throw new IllegalArgumentException("Nhập địa chỉ IP hoặc tên máy Server.");
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Cổng phải từ 1 đến 65535.");
        Socket newSocket = socketFactory.createSocket();
        try {
            newSocket.connect(new InetSocketAddress(host.trim(), port), timeoutMillis);
            newSocket.setSoTimeout(timeoutMillis);
            if (newSocket instanceof SSLSocket tlsSocket) {
                SSLParameters parameters = tlsSocket.getSSLParameters();
                parameters.setEndpointIdentificationAlgorithm(verifyAddressAsHostname ? "HTTPS" : null);
                tlsSocket.setSSLParameters(parameters);
                tlsSocket.startHandshake();
            }
            newSocket.setKeepAlive(true);
            newSocket.setTcpNoDelay(true);
            newSocket.setSoTimeout(60_000);
            this.host = host.trim();
            this.port = port;
            this.socket = newSocket;
            this.reader = new BufferedReader(new java.io.InputStreamReader(newSocket.getInputStream(), StandardCharsets.UTF_8));
            this.writer = new BufferedWriter(new java.io.OutputStreamWriter(newSocket.getOutputStream(), StandardCharsets.UTF_8));
            newSocket.setSoTimeout(60_000);
            if (heartbeat.isShutdown() || heartbeat.isTerminated()) heartbeat = newHeartbeatExecutor();
            running.set(true);
            heartbeat.scheduleWithFixedDelay(this::sendHeartbeat, 15, 15, TimeUnit.SECONDS);
            Thread readerThread = new Thread(this::readLoop, "vocaclass-client-reader-" + port);
            readerThread.setDaemon(true);
            readerThread.start();
        } catch (IOException | RuntimeException exception) {
            try { newSocket.close(); } catch (IOException ignored) { }
            running.set(false);
            heartbeat.shutdownNow();
            throw exception;
        }
    }

    public CompletableFuture<Response> request(String action, Map<String, ?> values) {
        if (!running.get()) return CompletableFuture.failedFuture(new IOException("Chưa kết nối đến Server."));
        String requestId = UUID.randomUUID().toString();
        JsonObject data = values == null ? new JsonObject() : Protocol.GSON.toJsonTree(values).getAsJsonObject();
        Request request = new Request("REQUEST", requestId, action, data, System.currentTimeMillis());
        CompletableFuture<Response> future = new CompletableFuture<>();
        pending.put(requestId, future);
        try {
            String line = Protocol.GSON.toJson(request);
            if (line.length() > Protocol.MAX_FRAME_CHARS) throw new IOException("Yêu cầu vượt quá giới hạn 1 MB.");
            synchronized (this) {
                if (!running.get()) throw new IOException("Kết nối đã đóng.");
                writer.write(line);
                writer.write('\n');
                writer.flush();
            }
        } catch (IOException exception) {
            pending.remove(requestId);
            future.completeExceptionally(exception);
            terminate("Không gửi được dữ liệu đến " + host + ":" + port + ". " + exception.getMessage());
        }
        future.orTimeout(20, TimeUnit.SECONDS).whenComplete((response, exception) -> pending.remove(requestId));
        return future;
    }

    public boolean isConnected() { return running.get() && socket != null && socket.isConnected() && !socket.isClosed(); }
    public String host() { return host; }
    public int port() { return port; }

    private void readLoop() {
        String reason = "Kết nối Server đã đóng.";
        try {
            String line;
            while (running.get() && (line = Protocol.readFrame(reader)) != null) {
                if (line.length() > Protocol.MAX_FRAME_CHARS) throw new IOException("Server gửi thông điệp vượt quá giới hạn.");
                Response response;
                try { response = Protocol.GSON.fromJson(line, Response.class); }
                catch (RuntimeException exception) { continue; }
                if (response == null) continue;
                if ("RESPONSE".equals(response.type()) && response.requestId() != null) {
                    CompletableFuture<Response> future = pending.remove(response.requestId());
                    if (future != null) future.complete(response);
                } else if ("EVENT".equals(response.type()) && response.data() != null && response.data().isJsonObject()) {
                    try { eventListener.accept(response.data().getAsJsonObject()); }
                    catch (RuntimeException exception) { System.err.println("Client event listener failed."); }
                }
            }
        } catch (IOException exception) {
            reason = "Mất kết nối tới " + host + ":" + port + ". " + exception.getMessage();
        } finally { terminate(reason); }
    }

    private void sendHeartbeat() {
        if (!running.get()) return;
        request("PING", Map.of()).orTimeout(8, TimeUnit.SECONDS).exceptionally(exception -> {
            terminate("Server không phản hồi heartbeat.");
            return null;
        });
    }

    private void terminate(String reason) {
        if (!running.compareAndSet(true, false)) return;
        try { if (socket != null) socket.close(); } catch (IOException ignored) { }
        pending.values().forEach(future -> future.completeExceptionally(new IOException(reason)));
        pending.clear();
        heartbeat.shutdownNow();
        try { disconnectListener.accept(reason); }
        catch (RuntimeException exception) { System.err.println("Client disconnect listener failed."); }
    }

    private static ScheduledExecutorService newHeartbeatExecutor() {
        return Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "vocaclass-client-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override public void close() { terminate("Đã ngắt kết nối."); }
}
