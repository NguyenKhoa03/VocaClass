package vn.vocaclass.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import vn.vocaclass.client.net.ServerDiscoveryClient;

import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ServerDiscoveryTest {
    private static final String FINGERPRINT = "a".repeat(64);
    private static final InetAddress LOOPBACK;

    static {
        try { LOOPBACK = InetAddress.getByAddress(new byte[]{127, 0, 0, 1}); }
        catch (Exception exception) { throw new ExceptionInInitializerError(exception); }
    }

    @Test
    void discoversTheRunningServerOnTheLocalMachine() throws Exception {
        UdpDiscoveryServer server = new UdpDiscoveryServer(8888, 8443, FINGERPRINT);
        try {
            int port = server.start(0);
            List<ServerDiscoveryClient.Candidate> found = new ServerDiscoveryClient()
                    .discover(port, 500);

            assertEquals(1, found.size(), "one running Server should produce one candidate despite multiple NICs");
            assertTrue(!found.isEmpty());
            assertTrue(found.stream().allMatch(candidate -> candidate.tcpPort() == 8888));
            assertTrue(found.stream().allMatch(candidate -> candidate.httpsPort() == 8443));
            assertTrue(found.stream().allMatch(candidate -> candidate.certificateSha256().equals(FINGERPRINT)));
            assertTrue(found.get(0).serverId() != null && !found.get(0).serverId().isBlank());
        } finally { server.close(); }
    }

    @Test
    void reportsNoServerWhenNoResponderIsRunning() throws Exception {
        try (DatagramSocket reserved = new DatagramSocket(new InetSocketAddress(LOOPBACK, 0))) {
            List<ServerDiscoveryClient.Candidate> found = new ServerDiscoveryClient()
                    .discover(reserved.getLocalPort(), 180, List.of(LOOPBACK));
            assertTrue(found.isEmpty());
        }
    }

    @Test
    void findsServerAfterClientStartedAndFindsItAgainAfterServerRestart() throws Exception {
        int port;
        try (DatagramSocket reservation = new DatagramSocket(new InetSocketAddress(LOOPBACK, 0))) {
            port = reservation.getLocalPort();
        }
        ServerDiscoveryClient client = new ServerDiscoveryClient();
        assertTrue(client.discover(port, 150, List.of(LOOPBACK)).isEmpty());

        UdpDiscoveryServer first = new UdpDiscoveryServer(8888, 8443, FINGERPRINT, LOOPBACK);
        first.start(port);
        assertEquals(1, client.discover(port, 350, List.of(LOOPBACK)).size());
        first.close();
        assertTrue(client.discover(port, 150, List.of(LOOPBACK)).isEmpty());

        UdpDiscoveryServer restarted = new UdpDiscoveryServer(8888, 8443, FINGERPRINT, LOOPBACK);
        try {
            restarted.start(port);
            assertEquals(1, client.discover(port, 350, List.of(LOOPBACK)).size());
        } finally { restarted.close(); }
    }

    @Test
    void returnsEveryDiscoveredServerSoTheClientCanAskTheUserToChoose() throws Exception {
        try (DatagramSocket responder = new DatagramSocket(new InetSocketAddress(LOOPBACK, 0))) {
            Thread thread = new Thread(() -> respondWithTwoServers(responder), "test-multiple-udp-servers");
            thread.setDaemon(true);
            thread.start();

            List<ServerDiscoveryClient.Candidate> found = new ServerDiscoveryClient()
                    .discover(responder.getLocalPort(), 450, List.of(LOOPBACK));

            assertEquals(2, found.size());
            assertTrue(found.stream().anyMatch(candidate -> candidate.serverName().equals("Server A")));
            assertTrue(found.stream().anyMatch(candidate -> candidate.serverName().equals("Server B")));
        }
    }

    private static void respondWithTwoServers(DatagramSocket socket) {
        try {
            byte[] requestBuffer = new byte[2048];
            DatagramPacket request = new DatagramPacket(requestBuffer, requestBuffer.length);
            socket.receive(request);
            JsonObject probe = JsonParser.parseString(new String(request.getData(), request.getOffset(), request.getLength(),
                    StandardCharsets.UTF_8)).getAsJsonObject();
            String nonce = probe.get("nonce").getAsString();
            sendCandidate(socket, request, nonce, "Server A", 8888, 8443);
            sendCandidate(socket, request, nonce, "Server B", 9008, 9443);
        } catch (Exception ignored) { }
    }

    private static void sendCandidate(DatagramSocket socket, DatagramPacket request, String nonce, String name,
                                      int tcpPort, int httpsPort) throws Exception {
        JsonObject response = new JsonObject();
        response.addProperty("type", "VOCACLASS_SERVER");
        response.addProperty("service", "VocaClass");
        response.addProperty("version", 1);
        response.addProperty("nonce", nonce);
        response.addProperty("serverName", name);
        response.addProperty("tcpPort", tcpPort);
        response.addProperty("httpsPort", httpsPort);
        response.addProperty("certificateSha256", FINGERPRINT);
        byte[] bytes = response.toString().getBytes(StandardCharsets.UTF_8);
        socket.send(new DatagramPacket(bytes, bytes.length, request.getAddress(), request.getPort()));
    }
}
