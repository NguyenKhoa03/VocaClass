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
import java.net.SocketException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Broadcasts nonce-based probes only through active physical IPv4 LAN interfaces. */
public final class ServerDiscoveryClient {
    private static final int MAX_PACKET_BYTES = 2048;
    private static final Inet4Address ROUTE_PROBE_ADDRESS;

    static {
        try { ROUTE_PROBE_ADDRESS = (Inet4Address) InetAddress.getByAddress(new byte[]{1, 1, 1, 1}); }
        catch (IOException exception) { throw new ExceptionInInitializerError(exception); }
    }

    public record Candidate(InetAddress address, int tcpPort, int httpsPort, String serverName,
                            String certificateSha256, String serverId) {
        public Candidate(InetAddress address, int tcpPort, int httpsPort, String serverName,
                         String certificateSha256) {
            this(address, tcpPort, httpsPort, serverName, certificateSha256, null);
        }

        /** Stable for all NIC responses from one Server process; legacy responders use the certificate tuple. */
        public String identity() {
            return serverId == null || serverId.isBlank()
                    ? certificateSha256 + "|" + serverName + "|" + tcpPort + "|" + httpsPort
                    : certificateSha256 + "|" + serverId;
        }

        public String label() {
            return serverName + " — " + address.getHostAddress() + " (TCP/TLS " + tcpPort + ")";
        }
    }

    private record DiscoveryPath(InetAddress target, Inet4Address localAddress, short prefixLength,
                                 int priority, boolean subnetBound) {
        boolean contains(Inet4Address address) {
            if (!subnetBound) return true;
            byte[] local = localAddress.getAddress();
            byte[] remote = address.getAddress();
            int bits = Math.max(0, Math.min(32, prefixLength));
            int wholeBytes = bits / 8;
            int remainingBits = bits % 8;
            for (int index = 0; index < wholeBytes; index++) {
                if (local[index] != remote[index]) return false;
            }
            if (remainingBits == 0) return true;
            int mask = 0xff << (8 - remainingBits);
            return (local[wholeBytes] & mask) == (remote[wholeBytes] & mask);
        }
    }

    private record ScoredCandidate(Candidate candidate, int priority) { }

    public List<Candidate> discover(int port, int timeoutMillis) throws IOException, InterruptedException {
        return discoverOnPaths(port, timeoutMillis, activeLanPaths());
    }

    public List<Candidate> discover(int timeoutMillis) throws IOException, InterruptedException {
        return discover(Protocol.LAN_DISCOVERY_PORT, timeoutMillis);
    }

    /** Low-level overload used by isolated network tests and explicit probe destinations. */
    public List<Candidate> discover(int port, int timeoutMillis, Collection<InetAddress> targets)
            throws IOException, InterruptedException {
        List<DiscoveryPath> paths = targets.stream().distinct()
                .map(target -> new DiscoveryPath(target, null, (short) 0, 0, false)).toList();
        return discoverOnPaths(port, timeoutMillis, paths);
    }

    private List<Candidate> discoverOnPaths(int port, int timeoutMillis, List<DiscoveryPath> paths)
            throws IOException, InterruptedException {
        if (port < 1 || port > 65535) throw new IllegalArgumentException("Discovery port is invalid.");
        if (timeoutMillis < 100 || timeoutMillis > 10_000) throw new IllegalArgumentException("Discovery timeout is invalid.");
        if (paths.isEmpty()) return List.of();

        String nonce = UUID.randomUUID().toString();
        JsonObject probe = new JsonObject();
        probe.addProperty("type", "VOCACLASS_DISCOVER");
        probe.addProperty("service", "VocaClass");
        probe.addProperty("version", 1);
        probe.addProperty("nonce", nonce);
        byte[] request = probe.toString().getBytes(StandardCharsets.UTF_8);
        long deadline = System.nanoTime() + timeoutMillis * 1_000_000L;
        Map<String, ScoredCandidate> found = new LinkedHashMap<>();

        try (DatagramSocket socket = new DatagramSocket(null)) {
            socket.setReuseAddress(true);
            socket.bind(new InetSocketAddress(InetAddress.getByAddress(new byte[]{0, 0, 0, 0}), 0));
            socket.setBroadcast(true);
            for (DiscoveryPath path : paths) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException("Discovery cancelled.");
                try { socket.send(new DatagramPacket(request, request.length, path.target(), port)); }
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
                if (candidate == null) continue;
                int priority = endpointPriority(candidate.address(), paths);
                if (priority < 0) continue;
                ScoredCandidate previous = found.get(candidate.identity());
                if (previous == null || priority < previous.priority())
                    found.put(candidate.identity(), new ScoredCandidate(candidate, priority));
            }
        }
        return found.values().stream().sorted(Comparator.comparingInt(ScoredCandidate::priority))
                .map(ScoredCandidate::candidate).toList();
    }

    /** Visible package-locally for diagnostics and tests; excludes loopback and common virtual adapters. */
    static List<InetAddress> broadcastTargets() throws IOException {
        return activeLanPaths().stream().map(DiscoveryPath::target).distinct().toList();
    }

    private static List<DiscoveryPath> activeLanPaths() throws IOException {
        InetAddress preferredSource = routeSelectedSourceAddress();
        List<DiscoveryPath> paths = new ArrayList<>();
        Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
        if (interfaces == null) return paths;

        while (interfaces.hasMoreElements()) {
            NetworkInterface network = interfaces.nextElement();
            if (!isEligiblePhysicalLanInterface(network)) continue;
            for (var address : network.getInterfaceAddresses()) {
                if (!(address.getAddress() instanceof Inet4Address local) || !isUsableLocalAddress(local)) continue;
                InetAddress broadcast = address.getBroadcast();
                if (!(broadcast instanceof Inet4Address)) continue;
                int priority = local.equals(preferredSource) ? 0 : 1;
                addPath(paths, new DiscoveryPath(broadcast, local, address.getNetworkPrefixLength(), priority, true));
                // Also find a Server running on this same machine without ever probing 127.0.0.1.
                addPath(paths, new DiscoveryPath(local, local, address.getNetworkPrefixLength(), priority, true));
            }
        }
        paths.sort(Comparator.comparingInt(DiscoveryPath::priority));
        return paths;
    }

    private static void addPath(List<DiscoveryPath> paths, DiscoveryPath candidate) {
        boolean duplicate = paths.stream().anyMatch(path -> path.target().equals(candidate.target())
                && path.localAddress().equals(candidate.localAddress()) && path.prefixLength() == candidate.prefixLength());
        if (!duplicate) paths.add(candidate);
    }

    private static boolean isEligiblePhysicalLanInterface(NetworkInterface network) throws SocketException {
        if (!network.isUp() || network.isLoopback() || network.isPointToPoint() || network.isVirtual()) return false;
        if (network.getHardwareAddress() == null || looksVirtualOrNonLan(network.getName() + " " + network.getDisplayName()))
            return false;
        return network.getInterfaceAddresses().stream().anyMatch(address ->
                address.getAddress() instanceof Inet4Address ipv4 && isUsableLocalAddress(ipv4)
                        && address.getBroadcast() instanceof Inet4Address);
    }

    static boolean looksVirtualOrNonLan(String interfaceName) {
        String name = interfaceName == null ? "" : interfaceName.toLowerCase(Locale.ROOT);
        return List.of("virtualbox", "vmware", "virtual adapter", "virtual ethernet", "hyper-v", "hyperv",
                        "vethernet", "wsl", "docker", "container", "host-only", "host only", "loopback",
                        "wireguard", "tailscale", "zerotier", "vpn", "bluetooth", "wifi direct",
                        "wi-fi direct", "wi-fi virtual", "tap-", "tun-", "npcap", "bridge")
                .stream().anyMatch(name::contains);
    }

    private static boolean isUsableLocalAddress(Inet4Address address) {
        return !address.isAnyLocalAddress() && !address.isLoopbackAddress() && !address.isLinkLocalAddress()
                && !address.isMulticastAddress();
    }

    private static int endpointPriority(InetAddress endpoint, List<DiscoveryPath> paths) {
        if (!(endpoint instanceof Inet4Address ipv4)) return -1;
        if (ipv4.isLoopbackAddress()) {
            // The explicit-target overload is used by isolated loopback tests only;
            // the production LAN paths are subnet-bound and never contain loopback.
            return paths.stream().anyMatch(path -> !path.subnetBound()) ? 0 : -1;
        }
        if (!isUsableLocalAddress(ipv4)) return -1;
        int best = Integer.MAX_VALUE;
        for (DiscoveryPath path : paths) if (path.contains(ipv4)) best = Math.min(best, path.priority());
        return best == Integer.MAX_VALUE ? -1 : best;
    }

    private static InetAddress routeSelectedSourceAddress() {
        try (DatagramSocket routeProbe = new DatagramSocket()) {
            // UDP connect selects a route/source address locally; it sends no packet.
            routeProbe.connect(ROUTE_PROBE_ADDRESS, 9);
            InetAddress source = routeProbe.getLocalAddress();
            return source instanceof Inet4Address && isUsableLocalAddress((Inet4Address) source) ? source : null;
        } catch (IOException ignored) { return null; }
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
            String serverId = string(value, "serverId");
            if (serverId != null && !serverId.matches("(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"))
                serverId = null;
            return new Candidate(packet.getAddress(), tcpPort, httpsPort, name,
                    fingerprint.toLowerCase(Locale.ROOT), serverId);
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
