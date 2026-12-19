package vn.vocaclass.server;

import vn.vocaclass.common.AppException;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.Request;
import vn.vocaclass.common.Response;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketException;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

public final class TcpServer implements AutoCloseable {
    @FunctionalInterface
    public interface RequestHandler { Response handle(ClientPeer peer, Request request) throws Exception; }

    private final int maxClients;
    private final ConnectionRegistry connections;
    private final RequestHandler handler;
    private volatile ServerSocket serverSocket;
    private volatile ExecutorService workers;
    private volatile Thread acceptThread;
    private volatile UdpDiscoveryServer discoveryServer;
    private volatile Consumer<ClientPeer> disconnectListener = ignored -> { };
    private volatile java.util.function.Predicate<String> blockedIp = ignored -> false;

    public TcpServer(int maxClients, ConnectionRegistry connections, RequestHandler handler) {
        this.maxClients = maxClients;
        this.connections = connections;
        this.handler = handler;
    }

    public void setDisconnectListener(Consumer<ClientPeer> listener) {
        disconnectListener = listener == null ? ignored -> { } : listener;
    }

    public void setBlockedIpPredicate(java.util.function.Predicate<String> predicate) {
        blockedIp = predicate == null ? ignored -> false : predicate;
    }

    public synchronized void start(int port) throws IOException {
        start(port, null);
    }

    /** Starts TCP, optionally wrapping the same socket protocol in TLS for sensitive session data. */
    public synchronized void start(int port, SSLContext tlsContext) throws IOException {
        if (isRunning()) throw new IllegalStateException("Server is already running.");
        ServerSocket server = tlsContext == null ? new ServerSocket() : tlsContext.getServerSocketFactory().createServerSocket();
        try {
            server.setReuseAddress(true);
            server.bind(new java.net.InetSocketAddress(InetAddress.getByName("0.0.0.0"), port), maxClients);
        } catch (IOException | RuntimeException exception) {
            try { server.close(); } catch (IOException ignored) { }
            throw exception;
        }
        serverSocket = server;
        workers = new ThreadPoolExecutor(Math.min(8, maxClients), maxClients, 60, TimeUnit.SECONDS,
                new SynchronousQueue<>(), runnable -> {
                    Thread thread = new Thread(runnable, "vocaclass-client-worker");
                    thread.setDaemon(true);
                    return thread;
                }, new ThreadPoolExecutor.AbortPolicy());
        acceptThread = new Thread(this::acceptLoop, "vocaclass-tcp-accept");
        acceptThread.setDaemon(true);
        acceptThread.start();
    }

    /** Starts TCP/TLS together with the nonce-based UDP LAN discovery responder. */
    public synchronized void startWithDiscovery(int tcpPort, SSLContext tlsContext, int httpsPort,
                                                int discoveryPort, String certificateFingerprint) throws IOException {
        if (isRunning()) throw new IllegalStateException("Server is already running.");
        start(tcpPort, tlsContext);
        UdpDiscoveryServer discovery = new UdpDiscoveryServer(listeningPort(), httpsPort, certificateFingerprint);
        try {
            discovery.start(discoveryPort);
            discoveryServer = discovery;
        } catch (IOException | RuntimeException exception) {
            discovery.close();
            stop();
            throw exception;
        }
    }

    private void acceptLoop() {
        while (isRunning()) {
            Socket socket = null;
            try {
                socket = serverSocket.accept();
                try {
                    if (blockedIp.test(socket.getInetAddress().getHostAddress())) {
                        closeQuietly(socket);
                        continue;
                    }
                } catch (RuntimeException accessCheckFailure) {
                    System.err.println("Could not verify the TCP client IP against the Server block list.");
                    closeQuietly(socket);
                    continue;
                }
                if (socket instanceof SSLSocket secureSocket) {
                    socket.setSoTimeout(5_000);
                    secureSocket.setUseClientMode(false);
                    secureSocket.startHandshake();
                }
                socket.setKeepAlive(true);
                socket.setTcpNoDelay(true);
                socket.setSoTimeout(60_000);
                ClientPeer peer = new ClientPeer(socket);
                connections.add(peer);
                ExecutorService pool = workers;
                if (pool == null) {
                    connections.remove(peer);
                    closeQuietly(socket);
                    continue;
                }
                try { pool.execute(() -> handleClient(peer)); }
                catch (java.util.concurrent.RejectedExecutionException exception) {
                    connections.remove(peer);
                    closeQuietly(socket);
                }
            } catch (SocketException exception) {
                if (isRunning()) System.err.println("TCP accept error: " + exception.getClass().getSimpleName());
                closeQuietly(socket);
                break;
            } catch (IOException exception) {
                System.err.println("TCP connection setup failed: " + exception.getClass().getSimpleName());
                closeQuietly(socket);
            }
        }
    }

    private void handleClient(ClientPeer peer) {
        try (peer) {
            String line;
            while ((line = peer.readLine()) != null) {
                if (line.length() > Protocol.MAX_FRAME_CHARS) {
                    peer.send(Protocol.failure(null, "Thông điệp vượt quá giới hạn 1 MB."));
                    break;
                }
                Request request;
                try { request = Protocol.parseRequest(line); }
                catch (RuntimeException exception) {
                    peer.send(Protocol.failure(null, "Thông điệp JSON không hợp lệ."));
                    continue;
                }
                try { peer.send(handler.handle(peer, request)); }
                catch (AppException exception) { peer.send(Protocol.failure(request.requestId(), exception.getMessage())); }
                catch (SQLException exception) {
                    System.err.println("Database operation failed: SQLState=" + exception.getSQLState()
                            + ", errorCode=" + exception.getErrorCode());
                    peer.send(Protocol.failure(request.requestId(), databaseErrorMessage(exception)));
                } catch (Exception exception) {
                    System.err.println("Request failed: " + exception.getClass().getSimpleName());
                    peer.send(Protocol.failure(request.requestId(), "Server không thể xử lý yêu cầu này."));
                }
            }
        } catch (IOException exception) {
            if (isRunning()) System.err.println("Client socket ended: " + exception.getClass().getSimpleName());
        } finally {
            connections.remove(peer);
            try { disconnectListener.accept(peer); }
            catch (RuntimeException exception) { System.err.println("Disconnect handler failed: " + exception.getClass().getSimpleName()); }
        }
    }

    private static String databaseErrorMessage(SQLException exception) {
        String state = exception.getSQLState();
        String detail = exception.getMessage() == null ? "" : exception.getMessage().toLowerCase(java.util.Locale.ROOT);
        if ("42S22".equals(state) && detail.contains("exam_duration_seconds"))
            return "Database thiếu cột thời lượng phòng. Hãy chạy database/08_add_room_exam_duration.sql trên vocaclass_db rồi khởi động lại Server.";
        if ("42S02".equals(state))
            return "Không tìm thấy bảng Database. Kiểm tra vocaclass_db đã được import đầy đủ chưa.";
        if ((state != null && state.startsWith("08")) || "28000".equals(state))
            return "Server không kết nối được MySQL. Kiểm tra MySQL đang chạy và config/server.env.";
        String code = state == null ? "không rõ" : state + "/" + exception.getErrorCode();
        return "Không thể truy cập dữ liệu (MySQL " + code + "). Kiểm tra Database và cấu hình Server.";
    }

    public synchronized void stop() {
        UdpDiscoveryServer discovery = discoveryServer;
        discoveryServer = null;
        if (discovery != null) discovery.close();
        ServerSocket server = serverSocket;
        serverSocket = null;
        if (server != null) {
            try { server.close(); } catch (IOException ignored) { }
        }
        connections.closeAll();
        ExecutorService pool = workers;
        workers = null;
        if (pool != null) {
            pool.shutdownNow();
            try { pool.awaitTermination(2, TimeUnit.SECONDS); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
        }
    }

    public boolean isRunning() { return serverSocket != null && !serverSocket.isClosed(); }
    public int listeningPort() { return isRunning() ? serverSocket.getLocalPort() : -1; }
    public int discoveryPort() { UdpDiscoveryServer current = discoveryServer; return current == null ? -1 : current.listeningPort(); }
    @Override public void close() { stop(); }

    private static void closeQuietly(Socket socket) {
        if (socket == null) return;
        try { socket.close(); } catch (IOException ignored) { }
    }
}
