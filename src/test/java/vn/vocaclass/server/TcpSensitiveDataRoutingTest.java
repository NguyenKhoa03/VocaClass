package vn.vocaclass.server;

import org.junit.jupiter.api.Test;
import vn.vocaclass.client.net.ClientConnection;
import vn.vocaclass.server.dao.ExamDao;
import vn.vocaclass.server.dao.LoginHistoryDao;
import vn.vocaclass.server.dao.RoomDao;

import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TcpSensitiveDataRoutingTest {
    @Test
    void accountVocabularyAndHistoryActionsAreRejectedOnTcp() throws Exception {
        ConnectionRegistry registry = new ConnectionRegistry();
        ApplicationService service = new ApplicationService(new LoginHistoryDao(), new RoomDao(), new ExamDao(), registry);
        TcpServer server = new TcpServer(4, registry, service);
        ClientConnection client = new ClientConnection();
        try {
            server.start(0);
            client.connect("127.0.0.1", server.listeningPort(), 1500);
            for (String action : new String[]{"REGISTER", "LOGIN", "VOCABULARY_SEARCH", "MY_HISTORY"}) {
                var response = client.request(action, Map.of("password", "test-secret")).get(2, TimeUnit.SECONDS);
                assertFalse(response.success(), action + " must use HTTPS instead of ordinary TCP.");
                assertTrue(response.message().contains("HTTPS"));
            }
        } finally {
            client.close(); server.close();
        }
    }
}
