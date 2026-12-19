package vn.vocaclass.server;

import com.google.gson.JsonObject;
import com.google.gson.JsonElement;
import vn.vocaclass.common.AppException;
import vn.vocaclass.common.Json;
import vn.vocaclass.server.dao.ExamDao;
import vn.vocaclass.server.dao.LoginHistoryDao;
import vn.vocaclass.server.dao.UserDao;
import vn.vocaclass.server.dao.VocabularyDao;
import vn.vocaclass.server.model.UserPrincipal;

import java.net.InetAddress;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;

/** Account, vocabulary, and study-history API. It reuses the same server DAOs and TCP connection registry. */
public final class HttpsApiService implements HttpsApiServer.Handler {
    public interface AccountStore {
        UserPrincipal register(String username, String email, String displayName, String password) throws SQLException, AppException;
        UserPrincipal authenticate(String identifier, String password, boolean adminOnly) throws SQLException;
        default boolean isDisabledAccount(String identifier) throws SQLException { return false; }
    }
    @FunctionalInterface public interface LoginRecorder {
        String record(long userId, String ip, int port, String deviceName, Instant connectedAt) throws SQLException;
        default void disconnected(String sessionId) throws SQLException { }
    }
    @FunctionalInterface public interface VocabularySearch {
        List<Map<String,Object>> search(String query, int limit) throws SQLException;
        default List<Map<String,Object>> search(String query, String cefrLevel, int limit) throws SQLException {
            return search(query, limit);
        }
    }
    @FunctionalInterface public interface VocabularyWordLookup {
        List<Map<String,Object>> findExactWords(List<String> words) throws SQLException;
    }
    @FunctionalInterface public interface StudyHistory {
        List<Map<String,Object>> history(long userId) throws SQLException;
    }
    @FunctionalInterface public interface ExamReview {
        Map<String,Object> review(long userId, long examId) throws SQLException, AppException;
    }

    private final AccountStore accounts;
    private final LoginRecorder loginHistory;
    private final VocabularySearch vocabulary;
    private final VocabularyWordLookup vocabularyWordLookup;
    private final StudyHistory studyHistory;
    private final ExamReview examReview;
    private final ConnectionRegistry connections;

    public HttpsApiService(UserDao users, LoginHistoryDao loginHistory, VocabularyDao vocabulary,
                           ExamDao exams, ConnectionRegistry connections) {
        this(new AccountStore() {
            @Override public UserPrincipal register(String username, String email, String displayName, String password) throws SQLException, AppException {
                return users.register(username, email, displayName, password);
            }
            @Override public UserPrincipal authenticate(String identifier, String password, boolean adminOnly) throws SQLException {
                return users.authenticate(identifier, password, adminOnly);
            }
            @Override public boolean isDisabledAccount(String identifier) throws SQLException {
                return users.isDisabledAccount(identifier);
            }
        }, new LoginRecorder() {
            @Override public String record(long userId, String ip, int port, String deviceName, Instant connectedAt) throws SQLException {
                return loginHistory.recordLogin(userId, ip, port, deviceName, connectedAt);
            }
            @Override public void disconnected(String sessionId) throws SQLException { loginHistory.disconnected(sessionId); }
        }, new VocabularySearch() {
            @Override public List<Map<String, Object>> search(String query, int limit) throws SQLException {
                return vocabulary.search(query, limit);
            }
            @Override public List<Map<String, Object>> search(String query, String cefrLevel, int limit) throws SQLException {
                return vocabulary.search(query, cefrLevel, limit);
            }
        }, vocabulary::findExactWords, exams::historyForUser, exams::reviewForUser, connections);
    }

    public HttpsApiService(AccountStore accounts, LoginRecorder loginHistory, VocabularySearch vocabulary,
                           StudyHistory studyHistory, ConnectionRegistry connections) {
        this(accounts, loginHistory, vocabulary, words -> List.of(), studyHistory,
                (userId, examId) -> { throw new SQLException("Exam review storage is not configured."); }, connections);
    }

    public HttpsApiService(AccountStore accounts, LoginRecorder loginHistory, VocabularySearch vocabulary,
                           VocabularyWordLookup vocabularyWordLookup, StudyHistory studyHistory,
                           ConnectionRegistry connections) {
        this(accounts, loginHistory, vocabulary, vocabularyWordLookup, studyHistory,
                (userId, examId) -> { throw new SQLException("Exam review storage is not configured."); }, connections);
    }

    public HttpsApiService(AccountStore accounts, LoginRecorder loginHistory, VocabularySearch vocabulary,
                           VocabularyWordLookup vocabularyWordLookup, StudyHistory studyHistory,
                           ExamReview examReview, ConnectionRegistry connections) {
        this.accounts=accounts; this.loginHistory=loginHistory; this.vocabulary=vocabulary;
        this.vocabularyWordLookup=vocabularyWordLookup;
        this.studyHistory=studyHistory; this.examReview=examReview; this.connections=connections;
    }

    @Override public HttpsApiServer.ApiResult handle(String method, String path, InetAddress remoteAddress,
                                                      JsonObject body) throws Exception {
        if ("GET".equalsIgnoreCase(method) && "/api/v1/health".equals(path))
            return HttpsApiServer.ApiResult.ok("HTTPS/TLS đang hoạt động.", Map.of("status", "ok"));
        if (!"POST".equalsIgnoreCase(method)) throw new HttpsApiServer.ApiException(405, "Phương thức HTTP không được hỗ trợ.");
        return switch (path) {
            case "/api/v1/auth/register" -> register(body);
            case "/api/v1/auth/login" -> login(body, remoteAddress);
            case "/api/v1/vocabulary/search" -> searchVocabulary(body, remoteAddress);
            case "/api/v1/vocabulary/lesson" -> vocabularyLesson(body, remoteAddress);
            case "/api/v1/study/history" -> history(body, remoteAddress);
            case "/api/v1/study/review" -> review(body, remoteAddress);
            default -> throw new HttpsApiServer.ApiException(404, "Không tìm thấy HTTPS API endpoint.");
        };
    }

    private HttpsApiServer.ApiResult register(JsonObject body) throws SQLException, AppException {
        UserPrincipal user = accounts.register(Json.string(body, "username"), Json.optionalString(body, "email"),
                Json.string(body, "displayName"), Json.string(body, "password"));
        return HttpsApiServer.ApiResult.ok("Tạo tài khoản thành công. Đang đăng nhập an toàn qua HTTPS…", userMap(user));
    }

    private HttpsApiServer.ApiResult login(JsonObject body, InetAddress remoteAddress) throws Exception {
        ClientPeer peer = requirePeer(Json.string(body, "connectionId"), remoteAddress);
        String identifier = Json.string(body, "identifier");
        UserPrincipal user = accounts.authenticate(identifier, Json.string(body, "password"), false);
        if (user == null) {
            if (accounts.isDisabledAccount(identifier))
                throw new HttpsApiServer.ApiException(403, "Tài khoản đã bị khóa bởi quản trị viên Server.");
            throw new HttpsApiServer.ApiException(401, "Tên đăng nhập/email hoặc mật khẩu không chính xác.");
        }
        ConnectionRegistry.LoginReservation reservation = connections.reserveLogin(peer, user.userId());
        switch (reservation) {
            case ALREADY_AUTHENTICATED ->
                    { return HttpsApiServer.ApiResult.ok("Đăng nhập thành công.", userMap(user)); }
            case ACCOUNT_ACTIVE ->
                    throw new HttpsApiServer.ApiException(409,
                            "Tài khoản đang hoạt động trên thiết bị khác. Hãy đăng xuất ở thiết bị đó trước khi đăng nhập lại.");
            case LOGIN_IN_PROGRESS ->
                    throw new HttpsApiServer.ApiException(409,
                            "Tài khoản đang được đăng nhập. Hãy chờ một chút rồi thử lại.");
            case CONNECTION_UNAVAILABLE ->
                    throw new HttpsApiServer.ApiException(409, "Kết nối TCP đã đóng. Hãy kết nối lại.");
            case CONNECTION_IN_USE ->
                    throw new HttpsApiServer.ApiException(409, "Kết nối này đang đăng nhập tài khoản khác.");
            case RESERVED -> { }
        }

        String historyId = null;
        try {
            String device = Json.optionalString(body, "deviceName");
            peer.setDeviceName(device);
            historyId = loginHistory.record(user.userId(), peer.remoteIp(), peer.remotePort(), peer.deviceName(), peer.connectedAt());
            if (!connections.completeLogin(peer, user, historyId))
                throw new HttpsApiServer.ApiException(409, "Kết nối đã đóng trước khi hoàn tất đăng nhập. Hãy kết nối lại.");
        } catch (Exception failure) {
            connections.cancelLogin(peer, user.userId());
            if (historyId != null && peer.principal() == null) {
                try { loginHistory.disconnected(historyId); }
                catch (SQLException cleanupFailure) { failure.addSuppressed(cleanupFailure); }
            }
            throw failure;
        }
        return HttpsApiServer.ApiResult.ok("Đăng nhập thành công.", userMap(user));
    }

    private HttpsApiServer.ApiResult searchVocabulary(JsonObject body, InetAddress remoteAddress) throws Exception {
        UserPrincipal user = requireUser(Json.string(body, "connectionId"), remoteAddress);
        String cefrValue = Json.optionalString(body, "cefrLevel");
        String cefrLevel = cefrValue == null ? "" : cefrValue.trim().toUpperCase(java.util.Locale.ROOT);
        if (!cefrLevel.isEmpty() && !java.util.Set.of("A1", "A2", "B1", "B2", "C1", "C2").contains(cefrLevel))
            throw new HttpsApiServer.ApiException(400, "Cấp độ CEFR không hợp lệ.");
        return HttpsApiServer.ApiResult.ok("Đã tra cứu từ vựng qua HTTPS.",
                Map.of("items", vocabulary.search(Json.optionalString(body, "query"), cefrLevel, 100)));
    }

    private HttpsApiServer.ApiResult vocabularyLesson(JsonObject body, InetAddress remoteAddress) throws Exception {
        requireUser(Json.string(body, "connectionId"), remoteAddress);
        JsonElement value = body.get("words");
        if (value == null || !value.isJsonArray() || value.getAsJsonArray().isEmpty() || value.getAsJsonArray().size() > 20)
            throw new HttpsApiServer.ApiException(400, "Bài học phải có từ 1 đến 20 từ.");
        List<String> words = new java.util.ArrayList<>();
        for (JsonElement element : value.getAsJsonArray()) {
            if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString())
                throw new HttpsApiServer.ApiException(400, "Danh sách từ vựng không hợp lệ.");
            String word = element.getAsString().trim();
            if (word.isBlank() || word.length() > 160)
                throw new HttpsApiServer.ApiException(400, "Từ vựng trong bài học không hợp lệ.");
            words.add(word);
        }
        return HttpsApiServer.ApiResult.ok("Đã tải từ vựng bài học qua HTTPS.",
                Map.of("items", vocabularyWordLookup.findExactWords(words)));
    }

    private HttpsApiServer.ApiResult history(JsonObject body, InetAddress remoteAddress) throws Exception {
        UserPrincipal user = requireUser(Json.string(body, "connectionId"), remoteAddress);
        return HttpsApiServer.ApiResult.ok("Lịch sử học tập qua HTTPS.", Map.of("items", studyHistory.history(user.userId())));
    }

    private HttpsApiServer.ApiResult review(JsonObject body, InetAddress remoteAddress) throws Exception {
        UserPrincipal user = requireUser(Json.string(body, "connectionId"), remoteAddress);
        long examId = Json.positiveLong(body, "examId");
        return HttpsApiServer.ApiResult.ok("Chi tiết lần thi đã lưu.", examReview.review(user.userId(), examId));
    }

    private UserPrincipal requireUser(String connectionId, InetAddress remoteAddress) throws Exception {
        UserPrincipal user = requirePeer(connectionId, remoteAddress).principal();
        if (user == null || user.isAdmin()) throw new HttpsApiServer.ApiException(401, "Hãy đăng nhập tài khoản USER trước.");
        return user;
    }

    private ClientPeer requirePeer(String connectionId, InetAddress remoteAddress) throws Exception {
        ClientPeer peer = connections.find(connectionId);
        if (peer == null || !peer.isOpen()) throw new HttpsApiServer.ApiException(401, "Kết nối Client không còn hoạt động.");
        InetAddress socketAddress = InetAddress.getByName(peer.remoteIp());
        if (!socketAddress.equals(remoteAddress)) throw new HttpsApiServer.ApiException(403, "Yêu cầu HTTPS không khớp Client TCP đã kết nối.");
        return peer;
    }

    private static Map<String, Object> userMap(UserPrincipal user) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("userId", user.userId()); data.put("username", user.username());
        data.put("displayName", user.displayName()); data.put("accountType", user.accountType());
        return data;
    }
}
