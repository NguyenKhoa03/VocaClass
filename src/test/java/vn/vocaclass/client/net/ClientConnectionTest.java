package vn.vocaclass.client.net;

import org.junit.jupiter.api.Test;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.server.ConnectionRegistry;
import vn.vocaclass.server.TcpServer;

import java.net.ConnectException;
import java.net.ServerSocket;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class ClientConnectionTest {
    @Test
    void connectsAndExchangesAJsonRequestWithTcpServer() throws Exception {
        TcpServer server = new TcpServer(4, new ConnectionRegistry(),
                (peer, request) -> Protocol.success(request.requestId(), "PONG", Map.of("ok", true)));
        ClientConnection client = new ClientConnection();
        try {
            server.start(0);
            client.connect("127.0.0.1", server.listeningPort(), 1500);
            var response = client.request("PING", Map.of()).get(3, TimeUnit.SECONDS);
            assertTrue(response.success());
            assertEquals("PONG", response.message());
        } finally {
            client.close();
            server.close();
        }
    }

    @Test
    void reportsRefusedConnectionAndRejectsInvalidPort() throws Exception {
        int closedPort;
        try (ServerSocket reservation = new ServerSocket(0)) { closedPort = reservation.getLocalPort(); }
        try (ClientConnection client = new ClientConnection()) {
            assertThrows(ConnectException.class, () -> client.connect("127.0.0.1", closedPort, 1000));
            assertFalse(client.isConnected());
            assertThrows(IllegalArgumentException.class, () -> client.connect("127.0.0.1", 65536, 1000));
        }
    }
}
