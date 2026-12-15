package vn.vocaclass.client.net;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import vn.vocaclass.common.Protocol;

import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Broadcasts nonce-based probes and collects Server endpoints from reachable LAN interfaces. */
public final class ServerDiscoveryClient {
    private static final int MAX_PACKET_BYTES = 2048;
    private static final InetAddress GLOBAL_BROADCAST;

    static {
        try { GLOBAL_BROADCAST = InetAddress.getByName("255.255.255.255"); }
        catch (IOException exception) { throw new ExceptionInInitializerError(exception); }
    }

    public record Candidate(InetAddress address, int tcpPort, int httpsPort, String serverName,
                            String certificateSha256) {
        public String label() {
            return serverName + " — " + address.getHostAddress() + " (TCP/TLS " + tcpPort + ")";
        }
    }

    public List<Candidate> discover(int port, int timeoutMillis) throws IOException, InterruptedException {
        return discover(port, timeoutMillis, broadcastTargets());
    }

    public List<Candidate> discover(int timeoutMillis) throws IOException, InterruptedException {
        return discover(Protocol.LAN_DISCOVERY_PORT, timeoutMillis);
    }

    public List<Candidate> discover(int port, int timeoutMillis, Collection<InetAddress> targets)
            throws IOException, InterruptedException {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Discovery port is invalid.");
        if (timeoutMillis < 100 || timeoutMillis > 10_000) throw new IllegalArgumentException("Discovery timeout is invalid.");
        String nonce = UUID.randomUUID().toString();
        JsonObject probe = new JsonObject();
        probe.addProperty("type", "VOCACLASS_DISCOVER");
        probe.addProperty("service", "VocaClass");
        probe.addProperty("version", 1);
        probe.addProperty("nonce", nonce);
        byte[] request = probe.toString().getBytes(StandardCharsets.UTF_8);
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        Map<String, Candidate> found = new LinkedHashMap<>();

        try (DatagramSocket socket = new DatagramSocket(null)) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{0, 0, 0, 0}), 0));
            socket.setBroadcast(true);
            for (InetAddress target : targets) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Discovery cancelled.");
                try { socket.send(new DatagramPacket(request, request.length, target, port)); }
                catch (IOException ignored) { }
            }
            byte[] responseBuffer = new byte[MAX_PACKET_BYTES];
            while (System.nanoTime() < deadline) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Discovery cancelled.");
                int remaining = (int) Math.max(1, Math.min(250, (deadline - System.nanoTime()) / 1_000_000L));
                socket.setSoTimeout(remaining);
                DatagramPacket response = new DatagramPacket(responseBuffer, responseBuffer.length);
                try { socket.receive(response); }
                catch (java.net.SocketTimeoutException timeout) { continue; }
                Candidate candidate = parse(response, nonce);
                if (candidate != null) {
                    String key = candidate.address().getHostAddress() + ":" + candidate.tcpPort() + ":" + candidate.httpsPort();
                    found.putIfAbsent(key, candidate);
                }
            }
        }
        return List.copyOf(found.values());
    }

    static List<InetAddress> broadcastTargets() throws IOException {
        Map<String, InetAddress> targets = new LinkedHashMap<>();
        targets.put(GLOBAL_BROADCAST.getHostAddress(), GLOBAL_BROADCAST);
        InetAddress loopback = InetAddress.getByAddress(new byte[]{127, 0, 0, 1});
        targets.put(loopback.getHostAddress(), loopback);
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        if (interfaces != null) while (interfaces.hasMoreElements()) {
            NetworkInterface network = interfaces.nextElement();
            if (!network.isUp() || network.isLoopback()) continue;
            network.getInterfaceAddresses().forEach(address -> {
                InetAddress broadcast = address.getBroadcast();
                if (broadcast instanceof Inet4Address) targets.put(broadcast.getHostAddress(), broadcast);
            });
        }
        return new ArrayList<>(targets.values());
    }

    private static Candidate parse(DatagramPacket packet, String expectedNonce) {
        if (!(packet.getAddress() instanceof Inet4Address) || packet.getLength() <= 0 || packet.getLength() > MAX_PACKET_BYTES)
            return null;
        try {
            JsonObject value = JsonParser.parseString(new String(packet.getData(), packet.getOffset(), packet.getLength(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
            if (!"VOCACLASS_SERVER".equals(string(value, "type")) || !"VocaClass".equals(string(value, "service"))
                    || number(value, "version") != 1 || !expectedNonce.equals(string(value, "nonce"))) return null;
            int tcpPort = number(value, "tcpPort"), httpsPort = number(value, "httpsPort");
            String fingerprint = string(value, "certificateSha256");
            if (tcpPort < 1 || tcpPort > 65535 || httpsPort < 1 || httpsPort > 65535
                    || fingerprint == null || !fingerprint.matches("(?i)[0-9a-f]{64}")) return null;
            String name = string(value, "serverName");
            if (name == null || name.isBlank()) name = "VocaClass Server";
            name = name.replaceAll("\\p{Cntrl}", " ").trim();
            if (name.length() > 120) name = name.substring(0, 120);
            return new Candidate(packet.getAddress(), tcpPort, httpsPort, name,
                    fingerprint.toLowerCase(java.util.Locale.ROOT));
        } catch (RuntimeException invalidResponse) { return null; }
    }

    private static String string(JsonObject object, String key) {
        return object.has(key) && !object.get(key).isJsonNull() && object.get(key).isJsonPrimitive()
                ? object.get(key).getAsString() : null;
    }

    private static int number(JsonObject object, String key) {
        try { return object.get(key).getAsInt(); }
        catch (RuntimeException ignored) { return -1; }
    }
}
