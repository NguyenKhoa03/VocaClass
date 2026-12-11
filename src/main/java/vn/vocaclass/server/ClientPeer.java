package vn.vocaclass.server;

import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.Response;
import vn.vocaclass.server.model.UserPrincipal;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ClientPeer implements AutoCloseable {
    private final String connectionId = UUID.randomUUID().toString();
    private final Socket socket;
    private final BufferedReader reader;
    private final BufferedWriter writer;
    private final Instant connectedAt = Instant.now();
    private final Set<Long> joinedRooms = ConcurrentHashMap.newKeySet();
    private volatile UserPrincipal principal;
    private volatile UserPrincipal lastPrincipal;
    private volatile String loginHistoryId;
    private volatile Instant loginAt;
    private volatile Instant lastLoginAt;
    private volatile String state = "CONNECTED";
    private volatile String deviceName;

    public ClientPeer(Socket socket) throws IOException {
        this.socket = socket;
        this.reader = new BufferedReader(new java.io.InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
        this.writer = new BufferedWriter(new java.io.OutputStreamWriter(socket.getOutputStream(), StandardCharsets.UTF_8));
        this.deviceName = socket.getInetAddress().getHostAddress();
    }

    public String readLine() throws IOException { return Protocol.readFrame(reader); }

    public synchronized void send(Response response) throws IOException {
        String json = Protocol.GSON.toJson(response);
        if (json.length() > Protocol.MAX_FRAME_CHARS) throw new IOException("Outbound frame exceeds the configured limit.");
        writer.write(json);
        writer.write('\n');
        writer.flush();
    }

    @Override public void close() throws IOException { socket.close(); }

    public String connectionId() { return connectionId; }
    public String remoteIp() { return socket.getInetAddress().getHostAddress(); }
    public int remotePort() { return socket.getPort(); }
    public Instant connectedAt() { return connectedAt; }
    public UserPrincipal principal() { return principal; }
    public UserPrincipal lastPrincipal() { return lastPrincipal; }
    public String loginHistoryId() { return loginHistoryId; }
    public Instant loginAt() { return loginAt; }
    public Instant lastLoginAt() { return loginAt != null ? loginAt : lastLoginAt; }
    public String state() { return state; }
    public String deviceName() { return deviceName; }
    public Set<Long> joinedRooms() { return joinedRooms; }
    public boolean isOpen() { return !socket.isClosed(); }

    public void markAuthenticated(UserPrincipal principal, String historyId) {
        this.principal = principal;
        this.lastPrincipal = principal;
        this.loginHistoryId = historyId;
        this.loginAt = Instant.now();
        this.lastLoginAt = this.loginAt;
        this.state = "AUTHENTICATED";
    }

    public void markLoggedOut() {
        this.principal = null;
        this.loginHistoryId = null;
        this.loginAt = null;
        this.state = "LOGGED_OUT";
        joinedRooms.clear();
    }

    public void markDisconnected() { this.state = "DISCONNECTED"; }

    public void setDeviceName(String deviceName) {
        if (deviceName != null && !deviceName.isBlank()) this.deviceName = deviceName.substring(0, Math.min(160, deviceName.length()));
    }
}
