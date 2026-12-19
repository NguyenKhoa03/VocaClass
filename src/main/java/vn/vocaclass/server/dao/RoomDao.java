package vn.vocaclass.server.dao;

import org.mindrot.jbcrypt.BCrypt;
import vn.vocaclass.common.AppException;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class RoomDao {
    private static final SecureRandom RANDOM = new SecureRandom();

    public Map<String, Object> create(long ownerId, String name, int capacity, int questionCount, String password)
            throws SQLException, AppException {
        return create(ownerId, name, capacity, questionCount, 600, password);
    }

    public Map<String, Object> create(long ownerId, String name, int capacity, int questionCount,
                                      int durationSeconds, String password)
            throws SQLException, AppException {
        return create(ownerId, name, capacity, questionCount, durationSeconds, 3, "BLOCK", password);
    }

    public Map<String, Object> create(long ownerId, String name, int capacity, int questionCount,
                                      int durationSeconds, int maxViolations, String violationAction, String password)
            throws SQLException, AppException {
        if (name == null || name.isBlank() || name.length() > 120) throw new AppException("Tên phòng phải từ 1 đến 120 ký tự.");
        if (capacity < 2 || capacity > 200) throw new AppException("Số người tối đa phải từ 2 đến 200.");
        if (questionCount < 1 || questionCount > 100) throw new AppException("Số câu hỏi phải từ 1 đến 100.");
        if (durationSeconds < 60 || durationSeconds > 7200) throw new AppException("Thời gian làm bài phải từ 1 đến 120 phút.");
        validateSupervisionPolicy(maxViolations, violationAction);
        if (password != null && !password.isBlank() && password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new AppException("Mật khẩu phòng tối đa 72 byte UTF-8.");
        String hash = password == null || password.isBlank() ? null : BCrypt.hashpw(password, BCrypt.gensalt(10));
        for (int attempt = 0; attempt < 20; attempt++) {
            String code = String.format(Locale.ROOT, "%06d", RANDOM.nextInt(1_000_000));
            try (Connection connection = Database.open()) {
                connection.setAutoCommit(false);
                try {
                    long roomId;
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO rooms(room_code,created_by,name,max_members,question_count,exam_duration_seconds,max_violations,violation_action,password_hash,status) VALUES(?,?,?,?,?,?,?,?,?,'OPEN')",
                            Statement.RETURN_GENERATED_KEYS)) {
                        statement.setString(1, code);
                        statement.setLong(2, ownerId);
                        statement.setString(3, name.trim());
                        statement.setInt(4, capacity);
                        statement.setInt(5, questionCount);
                        statement.setInt(6, durationSeconds);
                        statement.setInt(7, maxViolations);
                        statement.setString(8, violationAction);
                        statement.setString(9, hash);
                        statement.executeUpdate();
                        try (ResultSet keys = statement.getGeneratedKeys()) {
                            if (!keys.next()) throw new SQLException("MySQL did not return the room ID.");
                            roomId = keys.getLong(1);
                        }
                    }
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO room_members(room_id,user_id,status) VALUES(?,?,'ACTIVE')")) {
                        statement.setLong(1, roomId);
                        statement.setLong(2, ownerId);
                        statement.executeUpdate();
                    }
                    connection.commit();
                    return findById(connection, roomId);
                } catch (SQLException exception) {
                    connection.rollback();
                    if ("23000".equals(exception.getSQLState()) && attempt < 19) continue;
                    throw exception;
                } finally { connection.setAutoCommit(true); }
            }
        }
        throw new SQLException("Không thể tạo mã phòng duy nhất sau nhiều lần thử.");
    }

    public List<Map<String, Object>> listRooms(String search) throws SQLException {
        String filter = search == null ? "" : search.trim();
        String sql = "SELECT r.room_id,r.room_code,r.name,r.created_by,u.display_name AS owner_name,r.max_members,r.question_count,r.exam_duration_seconds,r.max_violations,r.violation_action,r.status, "
                + "(r.password_hash IS NOT NULL) AS has_password,r.created_at, "
                + "(SELECT COUNT(*) FROM room_members rm WHERE rm.room_id=r.room_id AND rm.status IN ('ACTIVE','DISCONNECTED')) AS member_count "
                + "FROM rooms r JOIN users u ON u.user_id=r.created_by WHERE r.status<>'CLOSED' "
                + "AND (?='' OR LOWER(r.name) LIKE LOWER(?) OR r.room_code LIKE ?) ORDER BY r.created_at DESC LIMIT 500";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, filter);
            statement.setString(2, "%" + filter + "%");
            statement.setString(3, "%" + filter + "%");
            try (ResultSet result = statement.executeQuery()) { return rows(result); }
        }
    }

    public Map<String, Object> join(long userId, String code, String password) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long roomId;
                String passwordHash;
                String status;
                int capacity;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT room_id,password_hash,status,max_members FROM rooms WHERE room_code=? FOR UPDATE")) {
                    statement.setString(1, code);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Không tìm thấy phòng với mã này.");
                        roomId = result.getLong("room_id");
                        passwordHash = result.getString("password_hash");
                        status = result.getString("status");
                        capacity = result.getInt("max_members");
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT 1 FROM room_member_blocks WHERE room_id=? AND user_id=? AND is_active=TRUE")) {
                    statement.setLong(1, roomId); statement.setLong(2, userId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (result.next()) throw new AppException("Bạn đang bị chặn khỏi phòng thi này. Hãy liên hệ quản trị viên Server.");
                    }
                }
                boolean canResume = false;
                if ("PLAYING".equals(status)) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "SELECT 1 FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                                    + "WHERE es.room_id=? AND es.status='RUNNING' AND es.ends_at>UTC_TIMESTAMP(3) "
                                    + "AND ep.user_id=? AND ep.status='IN_PROGRESS' LIMIT 1")) {
                        statement.setLong(1, roomId); statement.setLong(2, userId);
                        try (ResultSet result = statement.executeQuery()) { canResume = result.next(); }
                    }
                }
                if (!"OPEN".equals(status) && !canResume) throw new AppException("Phòng không nhận thêm thành viên lúc này.");
                if (passwordHash != null && (password == null || !BCrypt.checkpw(password, passwordHash)))
                    throw new AppException("Mật khẩu phòng không chính xác.");
                boolean existing = false;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT status FROM room_members WHERE room_id=? AND user_id=? FOR UPDATE")) {
                    statement.setLong(1, roomId);
                    statement.setLong(2, userId);
                    try (ResultSet result = statement.executeQuery()) { if (result.next()) existing = true; }
                }
                int count = memberCount(connection, roomId);
                if (!existing && count >= capacity) throw new AppException("Phòng đã đủ số người tham gia.");
                if (existing) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "UPDATE room_members SET status='ACTIVE',joined_at=CURRENT_TIMESTAMP,left_at=NULL WHERE room_id=? AND user_id=?")) {
                        statement.setLong(1, roomId); statement.setLong(2, userId); statement.executeUpdate();
                    }
                } else {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "INSERT INTO room_members(room_id,user_id,status) VALUES(?,?,'ACTIVE')")) {
                        statement.setLong(1, roomId); statement.setLong(2, userId); statement.executeUpdate();
                    }
                }
                connection.commit();
                return findById(connection, roomId);
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void leave(long roomId, long userId) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE room_members SET status='LEFT',left_at=CURRENT_TIMESTAMP WHERE room_id=? AND user_id=? AND status<>'LEFT'")) {
            statement.setLong(1, roomId); statement.setLong(2, userId); statement.executeUpdate();
        }
    }

    public void markDisconnected(long userId) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE room_members SET status='DISCONNECTED' WHERE user_id=? AND status='ACTIVE'")) {
            statement.setLong(1, userId); statement.executeUpdate();
        }
    }

    public void updateRoomForAdmin(long roomId, String name, int capacity, int questionCount)
            throws SQLException, AppException {
        updateRoom(roomId, 0, true, name, capacity, questionCount, 0);
    }

    public void updateRoomForAdmin(long roomId, String name, int capacity, int questionCount, int durationSeconds)
            throws SQLException, AppException {
        updateRoom(roomId, 0, true, name, capacity, questionCount, durationSeconds);
    }

    public void updateRoom(long roomId, long userId, boolean admin, String name, int capacity, int questionCount)
            throws SQLException, AppException {
        updateRoom(roomId, userId, admin, name, capacity, questionCount, 0);
    }

    public void updateRoom(long roomId, long userId, boolean admin, String name, int capacity, int questionCount,
                           int durationSeconds)
            throws SQLException, AppException {
        updateRoom(roomId, userId, admin, name, capacity, questionCount, durationSeconds, 0, null);
    }

    public void updateRoom(long roomId, long userId, boolean admin, String name, int capacity, int questionCount,
                           int durationSeconds, int maxViolations, String violationAction)
            throws SQLException, AppException {
        if (name == null || name.isBlank() || name.length() > 120)
            throw new AppException("Tên phòng phải từ 1 đến 120 ký tự.");
        if (capacity < 2 || capacity > 200)
            throw new AppException("Số người tối đa phải từ 2 đến 200.");
        if (questionCount < 1 || questionCount > 100)
            throw new AppException("Số câu hỏi phải từ 1 đến 100.");
        if (durationSeconds != 0 && (durationSeconds < 60 || durationSeconds > 7200))
            throw new AppException("Thời gian làm bài phải từ 1 đến 120 phút.");
        if (maxViolations != 0 || violationAction != null) validateSupervisionPolicy(
                maxViolations == 0 ? 3 : maxViolations, violationAction == null ? "WARN" : violationAction);
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                String status;
                long ownerId;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT status,created_by FROM rooms WHERE room_id=? FOR UPDATE")) {
                    statement.setLong(1, roomId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Không tìm thấy phòng.");
                        status = result.getString("status");
                        ownerId = result.getLong("created_by");
                    }
                }
                if (!admin && ownerId != userId)
                    throw new AppException("Chỉ chủ phòng mới được sửa phòng này.");
                if (!"OPEN".equals(status))
                    throw new AppException("Chỉ có thể sửa phòng đang mở, chưa bắt đầu thi.");
                if (memberCount(connection, roomId) > capacity)
                    throw new AppException("Số người tối đa không thể thấp hơn số thành viên hiện tại.");
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE rooms SET name=?,max_members=?,question_count=?,exam_duration_seconds=COALESCE(NULLIF(?,0),exam_duration_seconds), "
                                + "max_violations=COALESCE(NULLIF(?,0),max_violations),violation_action=COALESCE(NULLIF(?,''),violation_action) "
                                + "WHERE room_id=? AND status='OPEN'")) {
                    statement.setString(1, name.trim());
                    statement.setInt(2, capacity);
                    statement.setInt(3, questionCount);
                    statement.setInt(4, durationSeconds);
                    statement.setInt(5, maxViolations);
                    statement.setString(6, violationAction);
                    statement.setLong(7, roomId);
                    if (statement.executeUpdate() != 1) throw new AppException("Không cập nhật được phòng.");
                }
                connection.commit();
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void closeRoom(long roomId, long userId, boolean admin) throws SQLException, AppException {
        String sql = admin ? "UPDATE rooms SET status='CLOSED',closed_at=CURRENT_TIMESTAMP WHERE room_id=? AND status<>'CLOSED'"
                : "UPDATE rooms SET status='CLOSED',closed_at=CURRENT_TIMESTAMP WHERE room_id=? AND created_by=? AND status<>'CLOSED'";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, roomId);
            if (!admin) statement.setLong(2, userId);
            if (statement.executeUpdate() != 1) throw new AppException("Không tìm thấy phòng hoặc bạn không có quyền đóng phòng.");
        }
    }

    public void deleteRoom(long roomId) throws SQLException, AppException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement("DELETE FROM rooms WHERE room_id=?")) {
            statement.setLong(1, roomId);
            if (statement.executeUpdate() != 1) throw new AppException("Không tìm thấy phòng.");
        }
    }

    public List<Map<String, Object>> members(long roomId) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT u.user_id,u.username,u.display_name,rm.status,rm.joined_at,rm.left_at FROM room_members rm "
                        + "JOIN users u ON u.user_id=rm.user_id WHERE rm.room_id=? ORDER BY rm.joined_at")) {
            statement.setLong(1, roomId);
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> members = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> member = new LinkedHashMap<>();
                    member.put("user_id", result.getLong("user_id"));
                    member.put("username", result.getString("username"));
                    member.put("display_name", result.getString("display_name"));
                    member.put("status", result.getString("status"));
                    member.put("joined_at", result.getTimestamp("joined_at"));
                    member.put("left_at", result.getTimestamp("left_at"));
                    members.add(member);
                }
                return members;
            }
        }
    }

    public Map<String, Object> room(long roomId) throws SQLException {
        try (Connection connection = Database.open()) { return findById(connection, roomId); }
    }

    public static int memberCount(Connection connection, long roomId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM room_members WHERE room_id=? AND status IN ('ACTIVE','DISCONNECTED')")) {
            statement.setLong(1, roomId);
            try (ResultSet result = statement.executeQuery()) { result.next(); return result.getInt(1); }
        }
    }

    private static Map<String, Object> findById(Connection connection, long roomId) throws SQLException {
        String sql = "SELECT r.room_id,r.room_code,r.name,r.created_by,u.display_name AS owner_name,r.max_members,r.question_count,r.exam_duration_seconds,r.max_violations,r.violation_action,r.status, "
                + "(r.password_hash IS NOT NULL) AS has_password,r.created_at, "
                + "(SELECT COUNT(*) FROM room_members rm WHERE rm.room_id=r.room_id AND rm.status IN ('ACTIVE','DISCONNECTED')) AS member_count "
                + "FROM rooms r JOIN users u ON u.user_id=r.created_by WHERE r.room_id=?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, roomId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new SQLException("Room disappeared during the transaction.");
                return row(result);
            }
        }
    }

    private static List<Map<String, Object>> rows(ResultSet result) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        while (result.next()) rows.add(row(result));
        return rows;
    }

    private static Map<String, Object> row(ResultSet result) throws SQLException {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("roomId", result.getLong("room_id"));
        row.put("roomCode", result.getString("room_code"));
        row.put("name", result.getString("name"));
        row.put("ownerId", result.getLong("created_by"));
        row.put("ownerName", result.getString("owner_name"));
        row.put("maxMembers", result.getInt("max_members"));
        row.put("questionCount", result.getInt("question_count"));
        row.put("durationSeconds", result.getInt("exam_duration_seconds"));
        row.put("maxViolations", result.getInt("max_violations"));
        row.put("violationAction", result.getString("violation_action"));
        row.put("status", result.getString("status"));
        row.put("hasPassword", result.getBoolean("has_password"));
        row.put("createdAt", result.getTimestamp("created_at"));
        row.put("memberCount", result.getInt("member_count"));
        return row;
    }

    private static void validateSupervisionPolicy(int maxViolations, String action) throws AppException {
        if (maxViolations < 1 || maxViolations > 20)
            throw new AppException("Số lần vi phạm cho phép phải từ 1 đến 20.");
        if (action == null || !List.of("WARN", "AUTO_SUBMIT", "BLOCK").contains(action))
            throw new AppException("Chính sách vi phạm không hợp lệ.");
    }
}
