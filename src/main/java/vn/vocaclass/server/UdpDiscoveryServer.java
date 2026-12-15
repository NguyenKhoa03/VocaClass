package vn.vocaclass.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import vn.vocaclass.common.Protocol;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Answers nonce-based LAN UDP discovery probes; application data still uses TCP/TLS or HTTPS. */
public final class UdpDiscoveryServer implements AutoCloseable {
    public static final int DEFAULT_PORT = Protocol.LAN_DISCOVERY_PORT;
    private static final int MAX_PACKET_BYTES = 2048;
    private final int tcpPort;
    private final int httpsPort;
    private final String certificateFingerprint;
    private final String serverId = UUID.randomUUID().toString();
    private final InetAddress bindAddress;
    private final String serverName;
    private final AtomicBoolean running = new AtomicBoolean();
    private volatile DatagramSocket socket;
    private volatile Thread worker;

    public UdpDiscoveryServer(int tcpPort, int httpsPort, String certificateFingerprint) {
        this(tcpPort, httpsPort, certificateFingerprint, null);
    }

    UdpDiscoveryServer(int tcpPort, int httpsPort, String certificateFingerprint, InetAddress bindAddress) {
        if (tcpPort < 1 || tcpPort > 65535 || httpsPort < 1 || httpsPort > 65535)
            throw new IllegalArgumentException("TCP and HTTPS ports must be valid.");
        if (certificateFingerprint == null || !certificateFingerprint.matches("(?i)[0-9a-f]{64}"))
            throw new IllegalArgumentException("A SHA-256 TLS certificate fingerprint is required.");
        this.tcpPort = tcpPort;
        this.httpsPort = httpsPort;
        this.certificateFingerprint = certificateFingerprint.toLowerCase(java.util.Locale.ROOT);
        this.bindAddress = bindAddress;
        String machine;
        try { machine = InetAddress.getLocalHost().getHostName(); }
        catch (IOException ignored) { machine = "VocaClass Server"; }
        this.serverName = machine == null || machine.isBlank() ? "VocaClass Server" : machine;
    }

    public synchronized int start(int port) throws IOException {
        if (running.get()) throw new IllegalStateException("LAN discovery is already running.");
        DatagramSocket created = new DatagramSocket(null);
        try {
            created.setReuseAddress(true);
            created.bind(bindAddress == null ? new InetSocketAddress(port) : new InetSocketAddress(bindAddress, port));
            created.setBroadcast(true);
        } catch (IOException | RuntimeException exception) {
            created.close();
            throw exception;
        }
        socket = created;
        running.set(true);
        worker = new Thread(this::listen, "vocaclass-udp-discovery");
        worker.setDaemon(true);
        worker.start();
        return created.getLocalPort();
    }

    public boolean isRunning() { return running.get() && socket != null && !socket.isClosed(); }
    public int listeningPort() { DatagramSocket current = socket; return current == null ? -1 : current.getLocalPort(); }

    private void listen() {
        byte[] buffer = new byte[MAX_PACKET_BYTES];
        while (running.get()) {
            DatagramPacket packet = new DatagramPacket(buffer, buffer.length);
            try {
                socket.receive(packet);
                respond(packet);
            } catch (SocketException exception) {
                if (running.get()) System.err.println("LAN discovery socket failed: " + exception.getClass().getSimpleName());
                return;
            } catch (IOException | RuntimeException exception) {
                if (running.get()) System.err.println("LAN discovery request was ignored.");
            }
        }
    }

    private void respond(DatagramPacket packet) throws IOException {
        if (packet.getLength() <= 0 || packet.getLength() > MAX_PACKET_BYTES) return;
        JsonObject request;
        try {
            request = JsonParser.parseString(new String(packet.getData(), packet.getOffset(), packet.getLength(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (RuntimeException invalidJson) { return; }
        if (!"VOCACLASS_DISCOVER".equals(string(request, "type")) ||
                !"VocaClass".equals(string(request, "service")) ||
                !request.has("version") || request.get("version").getAsInt() != 1) return;
        String nonce = string(request, "nonce");
        if (nonce == null || !nonce.matches("[A-Za-z0-9-]{16,80}")) return;

        JsonObject response = new JsonObject();
        response.addProperty("type", "VOCACLASS_SERVER");
        response.addProperty("service", "VocaClass");
        response.addProperty("version", 1);
        response.addProperty("nonce", nonce);
        response.addProperty("serverId", serverId);
        response.addProperty("serverName", serverName);
        response.addProperty("tcpPort", tcpPort);
        response.addProperty("httpsPort", httpsPort);
        response.addProperty("certificateSha256", certificateFingerprint);
        byte[] bytes = response.toString().getBytes(StandardCharsets.UTF_8);
        DatagramPacket reply = new DatagramPacket(bytes, bytes.length, packet.getAddress(), packet.getPort());
        socket.send(reply);
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsString() : null;
    }

    @Override public synchronized void close() {
        running.set(false);
        DatagramSocket current = socket;
        socket = null;
        if (current != null) current.close();
        Thread thread = worker;
        worker = null;
        if (thread != null && thread != Thread.currentThread()) {
            try { thread.join(500); }
            catch (InterruptedException exception) { Thread.currentThread().interrupt(); }
        }
    }
}
