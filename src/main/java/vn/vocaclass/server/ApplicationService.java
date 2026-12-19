package vn.vocaclass.server;

import vn.vocaclass.common.AppException;
import vn.vocaclass.common.Json;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.Request;
import vn.vocaclass.common.Response;
import vn.vocaclass.server.dao.ExamDao;
import vn.vocaclass.server.dao.LoginHistoryDao;
import vn.vocaclass.server.dao.RoomDao;
import vn.vocaclass.server.dao.SupervisionDao;
import vn.vocaclass.server.model.UserPrincipal;

import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Map;

public final class ApplicationService implements TcpServer.RequestHandler {
    private final LoginHistoryDao loginHistory;
    private final RoomDao rooms;
    private final ExamDao exams;
    private final ConnectionRegistry connections;
    private final SupervisionDao supervision = new SupervisionDao();

    public ApplicationService(LoginHistoryDao loginHistory, RoomDao rooms,
                              ExamDao exams, ConnectionRegistry connections) {
        this.loginHistory = loginHistory;
        this.rooms = rooms;
        this.exams = exams;
        this.connections = connections;
    }

    @Override
    public Response handle(ClientPeer peer, Request request) throws Exception {
        var data = request.data();
        return switch (request.action()) {
            case "PING" -> Protocol.success(request.requestId(), "PONG", Map.of("serverTime", System.currentTimeMillis()));
            case "REGISTER", "LOGIN" -> Protocol.failure(request.requestId(), "Đăng ký và đăng nhập chỉ được gửi qua HTTPS API.");
            case "LOGOUT" -> logout(peer, request);
            case "ROOM_LIST" -> authenticated(peer, () -> Protocol.success(request.requestId(), "Đã tải phòng.", Map.of("rooms", rooms.listRooms(Json.optionalString(data, "search")))));
            case "ROOM_CREATE" -> createRoom(peer, request, data);
            case "ROOM_UPDATE" -> updateRoom(peer, request, data);
            case "ROOM_CLOSE" -> closeRoom(peer, request, data);
            case "ROOM_JOIN" -> joinRoom(peer, request, data);
            case "ROOM_LEAVE" -> leaveRoom(peer, request, data);
            case "ROOM_MEMBERS" -> roomMembers(peer, request, data);
            case "EXAM_START" -> startExam(peer, request, data);
            case "EXAM_RESUME" -> resumeExam(peer, request, data);
            case "EXAM_ANSWER" -> submitAnswer(peer, request, data);
            case "EXAM_FINISH" -> finishExam(peer, request, data);
            case "EXAM_LEADERBOARD" -> examLeaderboard(peer, request, data);
            case "EXAM_FOCUS_START" -> startFocusEpisode(peer, request, data);
            case "EXAM_VIOLATION" -> reportViolation(peer, request, data);
            case "VOCABULARY_SEARCH", "MY_HISTORY" -> Protocol.failure(request.requestId(), "Tra cứu từ vựng và lịch sử chỉ được gửi qua HTTPS API.");
            case "DEVICE_NAME" -> setDeviceName(peer, request, data);
            default -> Protocol.failure(request.requestId(), "Hành động không được hỗ trợ.");
        };
    }

    private Response logout(ClientPeer peer, Request request) throws SQLException, AppException {
        UserPrincipal user = requireUser(peer);
        String historyId = peer.loginHistoryId();
        if (historyId != null) loginHistory.logout(historyId);
        connections.loggedOut(peer);
        if (!connections.isUserAuthenticated(user.userId())) rooms.markDisconnected(user.userId());
        return Protocol.success(request.requestId(), "Đã đăng xuất. Kết nối TCP vẫn mở.", Map.of("loggedOut", true));
    }

    public void onDisconnect(ClientPeer peer) {
        String historyId = peer.loginHistoryId();
        UserPrincipal user = peer.principal();
        try {
            if (historyId != null) loginHistory.disconnected(historyId);
            if (user != null && !connections.isUserAuthenticated(user.userId())) rooms.markDisconnected(user.userId());
        } catch (SQLException exception) {
            System.err.println("Disconnect history update failed: " + exception.getSQLState());
        }
        connections.notifySupervisionChanged();
    }

    private Response createRoom(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        Map<String, Object> room = rooms.create(user.userId(), Json.string(data, "name"),
                Json.boundedInt(data, "maxMembers", 2, 200, 50), Json.boundedInt(data, "questionCount", 1, 100, 4),
                Json.boundedInt(data, "durationSeconds", 60, 7200, 600),
                Json.boundedInt(data, "maxViolations", 1, 20, 3),
                defaultAction(Json.optionalString(data, "violationAction")), Json.optionalString(data, "password"));
        long roomId = ((Number) room.get("roomId")).longValue();
        peer.joinedRooms().add(roomId);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        return Protocol.success(request.requestId(), "Tạo phòng thành công.", room);
    }

    private Response joinRoom(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        Map<String, Object> room = rooms.join(user.userId(), Json.string(data, "roomCode"), Json.optionalString(data, "password"));
        long roomId = ((Number) room.get("roomId")).longValue();
        peer.joinedRooms().add(roomId);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        connections.broadcastRoom(roomId, "ROOM_MEMBER_CHANGED", Map.of("roomId", roomId, "event", "JOINED"));
        return Protocol.success(request.requestId(), "Tham gia phòng thành công.", room);
    }

    private Response updateRoom(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        rooms.updateRoom(roomId, user.userId(), user.isAdmin(), Json.string(data, "name"),
                Json.boundedInt(data, "maxMembers", 2, 200, 50),
                Json.boundedInt(data, "questionCount", 1, 100, 4),
                data.has("durationSeconds") ? Json.boundedInt(data, "durationSeconds", 60, 7200, 600) : 0,
                data.has("maxViolations") ? Json.boundedInt(data, "maxViolations", 1, 20, 3) : 0,
                data.has("violationAction") ? defaultAction(Json.optionalString(data, "violationAction")) : null);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        return Protocol.success(request.requestId(), "Đã cập nhật phòng.", rooms.room(roomId));
    }

    private Response closeRoom(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        rooms.closeRoom(roomId, user.userId(), user.isAdmin());
        peer.joinedRooms().remove(roomId);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        connections.broadcastRoom(roomId, "ROOM_MEMBER_CHANGED", Map.of("roomId", roomId, "event", "CLOSED"));
        return Protocol.success(request.requestId(), "Đã đóng phòng. Lịch sử bài thi vẫn được lưu.", Map.of("roomId", roomId));
    }

    private Response leaveRoom(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        rooms.leave(roomId, user.userId());
        peer.joinedRooms().remove(roomId);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        connections.broadcastRoom(roomId, "ROOM_MEMBER_CHANGED", Map.of("roomId", roomId, "event", "LEFT"));
        return Protocol.success(request.requestId(), "Đã rời phòng.", Map.of("roomId", roomId));
    }

    private Response roomMembers(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        Map<String, Object> room = rooms.room(roomId);
        if (((Number) room.get("ownerId")).longValue() != user.userId() && !peer.joinedRooms().contains(roomId))
            throw new AppException("Chỉ thành viên hoặc chủ phòng mới được xem danh sách.");
        return Protocol.success(request.requestId(), "Danh sách thành viên.", Map.of("members", rooms.members(roomId)));
    }

    private Response startExam(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        Map<String, Object> launch = exams.start(user.userId(), roomId);
        connections.broadcastRoom(roomId, "EXAM_STARTED", launch);
        connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
        connections.notifySupervisionChanged();
        return Protocol.success(request.requestId(), "Bài thi chung đã bắt đầu.", launch);
    }

    private Response resumeExam(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long roomId = Json.positiveLong(data, "roomId");
        if (!peer.joinedRooms().contains(roomId)) throw new AppException("Hãy tham gia phòng trước khi tiếp tục bài thi.");
        Map<String, Object> launch = exams.resume(user.userId(), roomId);
        return Protocol.success(request.requestId(), "Đã khôi phục bài thi đang làm.", launch);
    }

    private Response submitAnswer(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        exams.saveAnswer(user.userId(), Json.positiveLong(data, "examId"),
                Json.positiveLong(data, "questionId"), Json.positiveLong(data, "answerId"));
        return Protocol.success(request.requestId(), "Đã lưu câu trả lời.", Map.of("saved", true));
    }

    private Response reportViolation(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        long examId = Json.positiveLong(data, "examId");
        String eventId = Json.string(data, "eventId");
        String violationType = Json.string(data, "violationType");
        long durationMillis = Json.boundedInt(data, "durationMillis", 0, 86_400_000, 0);
        Instant clientOccurredAt = null;
        String clientTimestamp = Json.optionalString(data, "occurredAt");
        if (clientTimestamp != null && !clientTimestamp.isBlank()) {
            try { clientOccurredAt = Instant.parse(clientTimestamp); }
            catch (DateTimeParseException ignored) { /* Client time is descriptive, never authoritative. */ }
        }

        Map<String, Object> recorded = supervision.recordViolation(user.userId(), examId, eventId,
                violationType, durationMillis, clientOccurredAt);
        long roomId = ((Number) recorded.get("roomId")).longValue();
        int count = ((Number) recorded.get("violationCount")).intValue();
        int maximum = ((Number) recorded.get("maxViolations")).intValue();
        String action = String.valueOf(recorded.get("violationAction"));
        boolean overLimit = Boolean.TRUE.equals(recorded.get("overLimit"));
        boolean duplicate = Boolean.TRUE.equals(recorded.get("duplicate"));
        String actionMessage = "";

        if (Boolean.TRUE.equals(recorded.get("violationRecorded")) && overLimit && !duplicate) {
            String reason = "Vượt giới hạn vi phạm (" + count + "/" + maximum + ").";
            if ("AUTO_SUBMIT".equals(action)) {
                Map<String, Object> result = exams.finishForSupervision(user.userId(), examId, reason);
                supervision.recordAction(examId, roomId, user.userId(), "AUTO_SUBMIT", "SYSTEM", reason);
                Map<String, Object> event = new java.util.LinkedHashMap<>();
                event.put("examId", examId); event.put("reason", reason); event.put("result", result);
                connections.sendToUser(user.userId(), "EXAM_AUTO_SUBMITTED", event);
                if (Boolean.TRUE.equals(result.get("complete"))) connections.broadcastRoom(roomId, "EXAM_RESULTS", result);
                actionMessage = "Bài thi đã được Server tự động nộp.";
            } else if ("BLOCK".equals(action)) {
                supervision.block(examId, roomId, user.userId(), "SYSTEM", reason);
                rooms.leave(roomId, user.userId());
                peer.joinedRooms().remove(roomId);
                connections.sendToUser(user.userId(), "EXAM_BLOCKED", Map.of(
                        "examId", examId, "roomId", roomId, "reason", reason));
                connections.broadcastRoom(roomId, "ROOM_MEMBER_CHANGED", Map.of("roomId", roomId,
                        "userId", user.userId(), "event", "BLOCKED"));
                connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", roomId));
                actionMessage = "Bạn đã bị chặn khỏi phòng thi.";
            } else {
                connections.sendToUser(user.userId(), "EXAM_WARNING", Map.of(
                        "examId", examId, "violationCount", count, "maxViolations", maximum,
                        "message", "Đã vượt giới hạn vi phạm. Hãy tiếp tục làm bài trong cửa sổ VocaClass."));
                actionMessage = "Đã gửi cảnh báo giám sát.";
            }
        }
        connections.notifySupervisionChanged();
        recorded.put("actionMessage", actionMessage);
        String message=Boolean.TRUE.equals(recorded.get("violationRecorded"))
                ?"Server đã xác nhận sự kiện giám sát."
                :"Thời gian rời cửa sổ dưới ngưỡng của Server; không tính vi phạm.";
        return Protocol.success(request.requestId(), message, recorded);
    }

    private Response startFocusEpisode(ClientPeer peer,Request request,com.google.gson.JsonObject data)
            throws Exception {
        UserPrincipal user=requireUser(peer);
        long examId=Json.positiveLong(data,"examId");
        supervision.startFocusEpisode(user.userId(),examId,Json.string(data,"eventId"),Json.string(data,"signal"));
        return Protocol.success(request.requestId(),"Server đã bắt đầu đo thời gian rời cửa sổ thi.",Map.of("examId",examId,"started",true));
    }

    private Response finishExam(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        Map<String, Object> result = exams.finish(user.userId(), Json.positiveLong(data, "examId"));
        connections.notifySupervisionChanged();
        Object roomId = result.get("roomId");
        if (Boolean.TRUE.equals(result.get("complete")) && roomId instanceof Number number && number.longValue() > 0) {
            connections.broadcastRoom(number.longValue(), "EXAM_RESULTS", result);
            connections.broadcastAll("ROOMS_CHANGED", Map.of("roomId", number.longValue()));
        }
        return Protocol.success(request.requestId(), Boolean.TRUE.equals(result.get("complete"))
                ? "Đã hoàn thành bài thi." : "Đã lưu kết quả, đang chờ thành viên khác.", result);
    }

    private Response examLeaderboard(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws Exception {
        UserPrincipal user = requireUser(peer);
        Map<String, Object> leaderboard = exams.leaderboardForUser(user.userId(), Json.positiveLong(data, "examId"));
        return Protocol.success(request.requestId(), "Đã tải xếp hạng bài thi.", leaderboard);
    }

    private Response setDeviceName(ClientPeer peer, Request request, com.google.gson.JsonObject data) throws AppException {
        if (peer.principal() != null) throw new AppException("Tên thiết bị chỉ được khai báo trước khi đăng nhập.");
        peer.setDeviceName(Json.optionalString(data, "deviceName"));
        return Protocol.success(request.requestId(), "Đã ghi nhận tên thiết bị.", Map.of("ok", true, "connectionId", peer.connectionId()));
    }

    private static Response authenticated(ClientPeer peer, SqlSupplier supplier) throws Exception {
        requireUser(peer);
        return supplier.get();
    }

    private static UserPrincipal requireUser(ClientPeer peer) throws AppException {
        UserPrincipal user = peer.principal();
        if (user == null || user.isAdmin()) throw new AppException("Hãy kết nối và đăng nhập tài khoản người dùng trước.");
        return user;
    }

    private static String defaultAction(String action) {
        return switch (action == null ? "" : action.trim().toUpperCase(java.util.Locale.ROOT)) {
            case "AUTO_SUBMIT" -> "AUTO_SUBMIT";
            case "BLOCK" -> "BLOCK";
            case "WARN" -> "WARN";
            default -> "BLOCK";
        };
    }

    @FunctionalInterface private interface SqlSupplier { Response get() throws Exception; }
}
