package vn.vocaclass.integration;

import com.google.gson.JsonObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import vn.vocaclass.client.net.ClientConnection;
import vn.vocaclass.client.net.HttpsApiClient;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.TlsSupport;
import vn.vocaclass.server.ConnectionRegistry;
import vn.vocaclass.server.HttpsApiServer;
import vn.vocaclass.server.HttpsApiService;
import vn.vocaclass.server.TcpServer;
import vn.vocaclass.server.ApplicationService;
import vn.vocaclass.server.model.UserPrincipal;

import javax.net.ssl.SSLContext;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class TlsTransportIntegrationTest {
    private static final String KEY_PASSWORD = "server-test-pass";
    private static final String TRUST_PASSWORD = "trust-test-pass";

    @Test
    void realTlsTcpAndHttpsApiRequestsValidateTheSameServerCertificate(@TempDir Path temp) throws Exception {
        Path keyStore = temp.resolve("server.p12");
        Path certificate = temp.resolve("server.crt");
        Path trustStore = temp.resolve("client-trust.p12");
        generateStores(keyStore, certificate, trustStore);
        SSLContext serverTls = TlsSupport.serverContext(keyStore, KEY_PASSWORD.toCharArray());
        SSLContext clientTls = TlsSupport.clientContext(trustStore, TRUST_PASSWORD.toCharArray());

        ConnectionRegistry registry = new ConnectionRegistry();
        ApplicationService tcpService = new ApplicationService(new vn.vocaclass.server.dao.LoginHistoryDao(),
                new vn.vocaclass.server.dao.RoomDao(), new vn.vocaclass.server.dao.ExamDao(), registry);
        TcpServer tcp = new TcpServer(4, registry, tcpService);
        HttpsApiService.AccountStore fakeAccounts = new HttpsApiService.AccountStore() {
            @Override public UserPrincipal register(String username, String email, String displayName, String password) {
                return new UserPrincipal(42, username, displayName, "USER");
            }
            @Override public UserPrincipal authenticate(String identifier, String password, boolean adminOnly) {
                if (!adminOnly && "integration-user".equals(identifier) && "integration-secret".equals(password))
                    return new UserPrincipal(42, "integration-user", "Integration User", "USER");
                return null;
            }
        };
        String[] searchedCefr = {""};
        long[] reviewedUserId = {0};
        HttpsApiService apiService = new HttpsApiService(fakeAccounts, (userId, ip, port, device, connectedAt) -> "test-login-history",
                new HttpsApiService.VocabularySearch() {
                    @Override public List<Map<String, Object>> search(String query, int limit) {
                        return List.of(Map.of("word", "book", "meaningVi", "sách"));
                    }
                    @Override public List<Map<String, Object>> search(String query, String cefrLevel, int limit) {
                        searchedCefr[0] = cefrLevel;
                        return List.of(Map.of("word", "book", "meaningVi", "sách"));
                    }
                },
                words -> List.of(Map.of("word", "book", "meaningVi", "sách")),
                userId -> List.of(Map.of("title", "Test exam", "score", 90)),
                (userId, examId) -> {
                    reviewedUserId[0] = userId;
                    return Map.of("examId", examId, "questions", List.of(Map.of("questionId", 5, "outcome", "UNANSWERED")));
                }, registry);
        HttpsApiServer https = new HttpsApiServer(apiService);
        ClientConnection tcpClient = new ClientConnection();
        try {
            tcp.start(0, serverTls);
            https.start(0, serverTls);

            tcpClient.connectTls("127.0.0.1", tcp.listeningPort(), 2000, clientTls.getSocketFactory());
            var handshake = tcpClient.request("DEVICE_NAME", Map.of("deviceName", "TLS integration test")).get(3, TimeUnit.SECONDS);
            assertTrue(handshake.success());
            String connectionId = handshake.data().getAsJsonObject().get("connectionId").getAsString();
            var pong = tcpClient.request("PING", Map.of()).get(3, TimeUnit.SECONDS);
            assertTrue(pong.success());
            assertEquals("PONG", pong.message());

            HttpsApiClient apiClient = new HttpsApiClient("127.0.0.1", https.listeningPort(), clientTls.getSocketFactory());
            var health = apiClient.get("/api/v1/health");
            assertTrue(health.success());
            assertEquals("ok", health.data().getAsJsonObject().get("status").getAsString());

            JsonObject registration = new JsonObject();
            registration.addProperty("username", "integration-user"); registration.addProperty("email", "integration@example.test");
            registration.addProperty("displayName", "Integration User"); registration.addProperty("password", "integration-secret");
            var registered = apiClient.post("/api/v1/auth/register", registration);
            assertTrue(registered.success());
            assertEquals("integration-user", registered.data().getAsJsonObject().get("username").getAsString());

            JsonObject loginRequest = new JsonObject(); loginRequest.addProperty("connectionId", connectionId);
            loginRequest.addProperty("identifier", "integration-user"); loginRequest.addProperty("password", "integration-secret");
            loginRequest.addProperty("deviceName", "TLS integration test");
            JsonObject unboundRequest = loginRequest.deepCopy(); unboundRequest.addProperty("connectionId", "unknown-test-connection");
            var unboundLogin = apiClient.post("/api/v1/auth/login", unboundRequest);
            assertFalse(unboundLogin.success());
            assertTrue(unboundLogin.message().contains("không còn hoạt động"));
            var login = apiClient.post("/api/v1/auth/login", loginRequest);
            assertTrue(login.success());
            assertEquals("integration-user", login.data().getAsJsonObject().get("username").getAsString());

            JsonObject lookupRequest = new JsonObject(); lookupRequest.addProperty("connectionId", connectionId);
            lookupRequest.addProperty("query", "book");
            JsonObject invalidCefrRequest = lookupRequest.deepCopy(); invalidCefrRequest.addProperty("cefrLevel", "A9");
            var invalidCefr = apiClient.post("/api/v1/vocabulary/search", invalidCefrRequest);
            assertFalse(invalidCefr.success());
            assertTrue(invalidCefr.message().contains("CEFR"));
            lookupRequest.addProperty("cefrLevel", "A1");
            var vocabulary = apiClient.post("/api/v1/vocabulary/search", lookupRequest);
            assertTrue(vocabulary.success());
            assertEquals("A1", searchedCefr[0]);
            assertEquals("book", vocabulary.data().getAsJsonObject().getAsJsonArray("items").get(0).getAsJsonObject().get("word").getAsString());
            JsonObject lessonRequest = lookupRequest.deepCopy();
            lessonRequest.add("words", new com.google.gson.JsonArray());
            lessonRequest.getAsJsonArray("words").add("book");
            lessonRequest.getAsJsonArray("words").add("school");
            var lesson = apiClient.post("/api/v1/vocabulary/lesson", lessonRequest);
            assertTrue(lesson.success());
            assertEquals("book", lesson.data().getAsJsonObject().getAsJsonArray("items").get(0).getAsJsonObject().get("word").getAsString());
            var history = apiClient.post("/api/v1/study/history", lookupRequest);
            assertTrue(history.success());
            assertEquals(90, history.data().getAsJsonObject().getAsJsonArray("items").get(0).getAsJsonObject().get("score").getAsInt());
            JsonObject reviewRequest = lookupRequest.deepCopy(); reviewRequest.addProperty("examId", 1234);
            var review = apiClient.post("/api/v1/study/review", reviewRequest);
            assertTrue(review.success());
            assertEquals(42, reviewedUserId[0]);
            assertEquals(1234, review.data().getAsJsonObject().get("examId").getAsLong());
            assertEquals("UNANSWERED", review.data().getAsJsonObject().getAsJsonArray("questions")
                    .get(0).getAsJsonObject().get("outcome").getAsString());
        } finally {
            tcpClient.close(); https.close(); tcp.close();
        }
    }

    private static void generateStores(Path keyStore, Path certificate, Path trustStore) throws Exception {
        String keytool = Path.of(System.getProperty("java.home"), "bin",
                System.getProperty("os.name", "").toLowerCase().contains("win") ? "keytool.exe" : "keytool").toString();
        runKeytool(keytool, List.of("-genkeypair", "-alias", "vocaclass-test", "-keyalg", "RSA", "-keysize", "2048",
                "-validity", "30", "-storetype", "PKCS12", "-keystore", keyStore.toString(),
                "-storepass", KEY_PASSWORD, "-keypass", KEY_PASSWORD, "-dname", "CN=localhost",
                "-ext", "SAN=dns:localhost,ip:127.0.0.1"));
        runKeytool(keytool, List.of("-exportcert", "-rfc", "-alias", "vocaclass-test", "-keystore", keyStore.toString(),
                "-storepass", KEY_PASSWORD, "-file", certificate.toString()));
        runKeytool(keytool, List.of("-importcert", "-noprompt", "-alias", "vocaclass-test", "-file", certificate.toString(),
                "-storetype", "PKCS12", "-keystore", trustStore.toString(), "-storepass", TRUST_PASSWORD));
    }

    private static void runKeytool(String executable, List<String> arguments) throws Exception {
        var command = new java.util.ArrayList<String>(); command.add(executable); command.addAll(arguments);
        Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
        byte[] output = process.getInputStream().readAllBytes();
        if (!process.waitFor(15, TimeUnit.SECONDS)) { process.destroyForcibly(); fail("keytool timed out"); }
        if (process.exitValue() != 0) fail("keytool failed: " + new String(output, java.nio.charset.StandardCharsets.UTF_8));
    }
}
