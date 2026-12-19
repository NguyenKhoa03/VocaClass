package vn.vocaclass.server.dao;

import vn.vocaclass.common.AppException;
import vn.vocaclass.common.DateTimeFormats;
import vn.vocaclass.server.AppConfig;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Server-side persistence and validation for exam supervision events and room-scoped blocks. */
public final class SupervisionDao {
    private static final long MAX_EVENT_DURATION_MILLIS = 24L * 60 * 60 * 1_000;

    public void startFocusEpisode(long userId, long examId, String eventId, String signal)
            throws SQLException, AppException {
        try { UUID.fromString(eventId); }
        catch (RuntimeException invalid) { throw new AppException("Mã phiên giám sát không hợp lệ."); }
        if (!List.of("FOCUS_LOST", "WINDOW_MINIMIZED").contains(signal))
            throw new AppException("Loại bắt đầu giám sát không hợp lệ.");
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                try (PreparedStatement existing = connection.prepareStatement(
                        "SELECT exam_session_id,user_id FROM exam_supervision_events WHERE event_id=?")) {
                    existing.setString(1,eventId);
                    try(ResultSet row=existing.executeQuery()) {
                        if(row.next()) {
                            if(row.getLong("exam_session_id")!=examId||row.getLong("user_id")!=userId)
                                throw new AppException("Mã phiên giám sát đã được sử dụng.");
                            connection.commit();return;
                        }
                    }
                }
                ActiveParticipant active=activeParticipant(connection,userId,examId);
                try(PreparedStatement limit=connection.prepareStatement(
                        "SELECT COUNT(*) FROM exam_supervision_events WHERE user_id=? AND "
                                + "(event_type IN ('FOCUS_START','FOCUS_RETURNED') OR "
                                + "(event_type='VIOLATION' AND (violation_type LIKE '%FOCUS_LOST%' OR violation_type LIKE '%WINDOW_MINIMIZED%'))) "
                                + "AND server_received_at>=TIMESTAMPADD(SECOND,-60,UTC_TIMESTAMP(3))")) {
                    limit.setLong(1,userId);try(ResultSet row=limit.executeQuery()){row.next();if(row.getInt(1)>=120)
                        throw new AppException("Server đang nhận quá nhiều tín hiệu giám sát từ Client.");}
                }
                insertEvent(connection,eventId,examId,active.participantId(),active.roomId(),userId,
                        "FOCUS_START",signal,null,null,null,null);
                connection.commit();
            } catch(SQLException|AppException failure){connection.rollback();throw failure;}
            finally{connection.setAutoCommit(true);}
        }
    }

    public Map<String, Object> recordViolation(long userId, long examId, String eventId,
                                                String violationType, long durationMillis,
                                                Instant clientOccurredAt)
            throws SQLException, AppException {
        try { UUID.fromString(eventId); }
        catch (RuntimeException invalid) { throw new AppException("Mã sự kiện giám sát không hợp lệ."); }
        if (violationType == null || violationType.isBlank() || violationType.length() > 80
                || !violationType.matches("[A-Z_+]+"))
            throw new AppException("Loại hành vi giám sát không hợp lệ.");
        if (durationMillis < 0 || durationMillis > MAX_EVENT_DURATION_MILLIS)
            throw new AppException("Thời lượng sự kiện giám sát không hợp lệ.");
        boolean focusBased = violationType.contains("FOCUS_LOST") || violationType.contains("WINDOW_MINIMIZED");
        boolean fullscreenOnly = "FULLSCREEN_EXITED".equals(violationType);
        if (!focusBased && !fullscreenOnly) throw new AppException("Sự kiện không thuộc phạm vi giám sát.");
        long focusThreshold = AppConfig.integer("EXAM_FOCUS_THRESHOLD_MILLIS", 3000, 1000, 10000);

        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                Long participantId = null;
                long roomId = 0;
                int maxViolations = 3;
                String action = "WARN";
                boolean duplicate = false;
                boolean violationRecorded = false;
                long acceptedDurationMillis = durationMillis;
                String existingType = null;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT exam_session_id,exam_participant_id,room_id,user_id,event_type FROM exam_supervision_events WHERE event_id=? FOR UPDATE")) {
                    statement.setString(1, eventId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (result.next()) {
                            if (result.getLong("exam_session_id") != examId || result.getLong("user_id") != userId)
                                throw new AppException("Mã sự kiện đã được sử dụng cho một thí sinh khác.");
                            participantId = result.getLong("exam_participant_id");
                            roomId = result.getLong("room_id");
                            existingType = result.getString("event_type");
                            if ("VIOLATION".equals(existingType)) { duplicate = true; violationRecorded = true; }
                            else if ("FOCUS_RETURNED".equals(existingType)) duplicate = true;
                            else if (!"FOCUS_START".equals(existingType)||!focusBased)
                                throw new AppException("Sự kiện giám sát đã được hoàn tất hoặc không hợp lệ.");
                        }
                    }
                }
                if (!duplicate) {
                    ActiveParticipant active=activeParticipant(connection,userId,examId);
                    participantId=active.participantId();roomId=active.roomId();
                    maxViolations=active.maxViolations();action=active.action();
                    if(existingType!=null&&!"FOCUS_START".equals(existingType))
                        throw new AppException("Không tìm thấy phiên focus đang chờ xử lý.");
                    if(focusBased&&existingType==null)
                        throw new AppException("Server chưa nhận được tín hiệu bắt đầu rời cửa sổ thi.");
                    if("FOCUS_START".equals(existingType)) {
                        try(PreparedStatement elapsed=connection.prepareStatement(
                                "SELECT GREATEST(0,TIMESTAMPDIFF(MICROSECOND,server_received_at,UTC_TIMESTAMP(3)) DIV 1000) "
                                        + "FROM exam_supervision_events WHERE event_id=? AND user_id=? AND exam_session_id=?")) {
                            elapsed.setString(1,eventId);elapsed.setLong(2,userId);elapsed.setLong(3,examId);
                            try(ResultSet row=elapsed.executeQuery()){
                                if(!row.next())throw new AppException("Không còn phiên focus đang chờ xử lý.");
                                acceptedDurationMillis=row.getLong(1);
                            }
                        }
                        boolean counted=acceptedDurationMillis>=focusThreshold;
                        try(PreparedStatement update=connection.prepareStatement(
                                "UPDATE exam_supervision_events SET event_type=?,violation_type=?,duration_ms=?,client_occurred_at=?,server_received_at=UTC_TIMESTAMP(3) "
                                        + "WHERE event_id=? AND event_type='FOCUS_START'")) {
                            update.setString(1,counted?"VIOLATION":"FOCUS_RETURNED");update.setString(2,violationType);
                            update.setLong(3,acceptedDurationMillis);
                            if(clientOccurredAt==null)update.setNull(4,java.sql.Types.TIMESTAMP);else update.setTimestamp(4,Timestamp.from(clientOccurredAt));
                            update.setString(5,eventId);if(update.executeUpdate()!=1)throw new AppException("Không thể hoàn tất phiên focus.");
                        }
                        violationRecorded=counted;
                    } else if(fullscreenOnly) {
                    insertEvent(connection, eventId, examId, participantId, roomId, userId, "VIOLATION",
                            violationType, 0L, null, null, clientOccurredAt);
                    acceptedDurationMillis=0;violationRecorded=true;
                    }
                }

                if(violationRecorded&&!duplicate){
                    try (PreparedStatement statement = connection.prepareStatement(
                            "SELECT COUNT(*) FROM exam_supervision_events WHERE user_id=? AND event_type='VIOLATION' "
                                    + "AND server_received_at>=TIMESTAMPADD(SECOND,-60,UTC_TIMESTAMP(3))")) {
                        statement.setLong(1,userId);
                        try(ResultSet result=statement.executeQuery()){
                            result.next();if(result.getInt(1)>20)
                                throw new AppException("Đã nhận quá nhiều sự kiện giám sát. Hãy tiếp tục thi; Server đã ghi các sự kiện trước đó.");
                        }
                    }
                }

                int count;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT COUNT(*) FROM exam_supervision_events WHERE exam_session_id=? AND user_id=? AND event_type='VIOLATION'")) {
                    statement.setLong(1, examId); statement.setLong(2, userId);
                    try (ResultSet result = statement.executeQuery()) { result.next(); count = result.getInt(1); }
                }
                if (duplicate || !violationRecorded) {
                    try (PreparedStatement statement = connection.prepareStatement(
                            "SELECT r.max_violations,r.violation_action FROM rooms r WHERE r.room_id=?")) {
                        statement.setLong(1, roomId);
                        try (ResultSet result = statement.executeQuery()) {
                            if (result.next()) { maxViolations = result.getInt(1); action = result.getString(2); }
                        }
                    }
                }
                connection.commit();
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("examId", examId); response.put("roomId", roomId); response.put("userId", userId);
                response.put("violationCount", count); response.put("maxViolations", maxViolations);
                response.put("violationAction", action); response.put("duplicate", duplicate);
                response.put("overLimit", count > maxViolations);
                response.put("violationRecorded",violationRecorded);
                response.put("durationMillis",acceptedDurationMillis);
                return response;
            } catch (SQLException | AppException failure) {
                connection.rollback();
                throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void recordAction(long examId, long roomId, long userId, String eventType,
                             String actor, String reason) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long participantId = requireParticipant(connection, examId, roomId, userId);
                insertEvent(connection, UUID.randomUUID().toString(), examId, participantId, roomId, userId,
                        eventType, null, null, reason, actor, null);
                connection.commit();
            } catch (SQLException | AppException failure) {
                connection.rollback(); throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void block(long examId, long roomId, long userId, String actor, String reason)
            throws SQLException, AppException {
        if (reason == null || reason.isBlank()) throw new AppException("Nhập lý do chặn thí sinh.");
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long participantId = requireParticipant(connection, examId, roomId, userId);
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO room_member_blocks(room_id,user_id,is_active,reason,blocked_by,blocked_at,unblocked_by,unblocked_at) "
                                + "VALUES(?,?,TRUE,?,?,UTC_TIMESTAMP(3),NULL,NULL) ON DUPLICATE KEY UPDATE "
                                + "is_active=TRUE,reason=VALUES(reason),blocked_by=VALUES(blocked_by),blocked_at=UTC_TIMESTAMP(3),unblocked_by=NULL,unblocked_at=NULL")) {
                    statement.setLong(1, roomId); statement.setLong(2, userId);
                    statement.setString(3, reason.trim()); statement.setString(4, actor);
                    statement.executeUpdate();
                }
                insertEvent(connection, UUID.randomUUID().toString(), examId, participantId, roomId, userId,
                        "BLOCK", null, null, reason.trim(), actor, null);
                connection.commit();
            } catch (SQLException | AppException failure) {
                connection.rollback(); throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public boolean unblock(long examId, long roomId, long userId, String actor, String reason)
            throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long participantId = requireParticipant(connection, examId, roomId, userId);
                int updated;
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE room_member_blocks SET is_active=FALSE,unblocked_by=?,unblocked_at=UTC_TIMESTAMP(3) "
                                + "WHERE room_id=? AND user_id=? AND is_active=TRUE")) {
                    statement.setString(1, actor); statement.setLong(2, roomId); statement.setLong(3, userId);
                    updated = statement.executeUpdate();
                }
                if (updated > 0) insertEvent(connection, UUID.randomUUID().toString(), examId, participantId,
                        roomId, userId, "UNBLOCK", null, null,
                        reason == null || reason.isBlank() ? "Bỏ chặn bởi quản trị viên." : reason.trim(), actor, null);
                connection.commit();
                return updated > 0;
            } catch (SQLException | AppException failure) {
                connection.rollback(); throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public boolean isBlocked(long roomId, long userId) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM room_member_blocks WHERE room_id=? AND user_id=? AND is_active=TRUE")) {
            statement.setLong(1, roomId); statement.setLong(2, userId);
            try (ResultSet result = statement.executeQuery()) { return result.next(); }
        }
    }

    public List<Map<String, Object>> monitoringRows() throws SQLException {
        String sql = "SELECT es.exam_session_id,es.room_id,r.room_code,r.name AS room_name,ep.user_id,u.username,u.display_name, "
                + "ep.status AS participant_status,ep.started_at,ep.completed_at,ep.termination_reason, "
                + "COALESCE(v.violation_count,0) AS violation_count,v.last_violation,b.is_active AS blocked,b.reason AS block_reason "
                + "FROM exam_sessions es JOIN rooms r ON r.room_id=es.room_id "
                + "JOIN exam_participants ep ON ep.exam_session_id=es.exam_session_id JOIN users u ON u.user_id=ep.user_id "
                + "LEFT JOIN (SELECT exam_session_id,user_id,COUNT(*) AS violation_count,MAX(server_received_at) AS last_violation "
                + "FROM exam_supervision_events WHERE event_type='VIOLATION' GROUP BY exam_session_id,user_id) v "
                + "ON v.exam_session_id=es.exam_session_id AND v.user_id=ep.user_id "
                + "LEFT JOIN room_member_blocks b ON b.room_id=es.room_id AND b.user_id=ep.user_id AND b.is_active=TRUE "
                + "WHERE es.status='RUNNING' OR b.is_active=TRUE ORDER BY es.started_at DESC,r.room_code,u.username";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (result.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("examId", result.getLong("exam_session_id")); row.put("roomId", result.getLong("room_id"));
                row.put("roomCode", result.getString("room_code")); row.put("roomName", result.getString("room_name"));
                row.put("userId", result.getLong("user_id")); row.put("username", result.getString("username"));
                row.put("displayName", result.getString("display_name")); row.put("participantStatus", result.getString("participant_status"));
                row.put("startedAt", DateTimeFormats.jsonValue(result.getObject("started_at")));
                row.put("completedAt", DateTimeFormats.jsonValue(result.getObject("completed_at")));
                row.put("terminationReason", result.getString("termination_reason"));
                row.put("violationCount", result.getInt("violation_count"));
                row.put("lastViolation", DateTimeFormats.jsonValue(result.getObject("last_violation")));
                row.put("blocked", result.getBoolean("blocked")); row.put("blockReason", result.getString("block_reason"));
                rows.add(row);
            }
            return rows;
        }
    }

    public List<Map<String, Object>> eventHistory(long examId, long userId) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT event_type,violation_type,duration_ms,reason,actor,client_occurred_at,server_received_at "
                        + "FROM exam_supervision_events WHERE exam_session_id=? AND user_id=? "
                        + "AND event_type NOT IN ('FOCUS_START','FOCUS_RETURNED') ORDER BY server_received_at,event_id")) {
            statement.setLong(1, examId); statement.setLong(2, userId);
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> events = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> event = new LinkedHashMap<>();
                    event.put("type", result.getString("event_type")); event.put("violationType", result.getString("violation_type"));
                    event.put("durationMillis", result.getObject("duration_ms")); event.put("reason", result.getString("reason"));
                    event.put("actor", result.getString("actor"));
                    event.put("clientOccurredAt", DateTimeFormats.jsonValue(result.getObject("client_occurred_at")));
                    event.put("serverReceivedAt", DateTimeFormats.jsonValue(result.getObject("server_received_at")));
                    events.add(event);
                }
                return events;
            }
        }
    }

    private static long requireParticipant(Connection connection, long examId, long roomId, long userId)
            throws SQLException, AppException {
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT ep.exam_participant_id FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                        + "WHERE ep.exam_session_id=? AND es.room_id=? AND ep.user_id=?")) {
            statement.setLong(1, examId); statement.setLong(2, roomId); statement.setLong(3, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AppException("Thí sinh không thuộc phiên thi/phòng đã chọn.");
                return result.getLong(1);
            }
        }
    }

    private record ActiveParticipant(long participantId,long roomId,int maxViolations,String action) { }

    private static ActiveParticipant activeParticipant(Connection connection,long userId,long examId)
            throws SQLException,AppException {
        try(PreparedStatement statement=connection.prepareStatement(
                "SELECT ep.exam_participant_id,es.room_id,r.max_violations,r.violation_action "
                        + "FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                        + "JOIN rooms r ON r.room_id=es.room_id "
                        + "LEFT JOIN room_member_blocks b ON b.room_id=es.room_id AND b.user_id=ep.user_id AND b.is_active=TRUE "
                        + "WHERE ep.exam_session_id=? AND ep.user_id=? AND ep.status='IN_PROGRESS' "
                        + "AND es.status='RUNNING' AND es.ends_at>UTC_TIMESTAMP(3) AND b.user_id IS NULL FOR UPDATE")) {
            statement.setLong(1,examId);statement.setLong(2,userId);
            try(ResultSet result=statement.executeQuery()){
                if(!result.next())throw new AppException("Không có phiên thi đang hoạt động để ghi nhận sự kiện.");
                return new ActiveParticipant(result.getLong("exam_participant_id"),result.getLong("room_id"),
                        result.getInt("max_violations"),result.getString("violation_action"));
            }
        }
    }

    private static void insertEvent(Connection connection, String id, long examId, long participantId,
                                    long roomId, long userId, String type, String violationType,
                                    Long durationMillis, String reason, String actor, Instant clientOccurredAt)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO exam_supervision_events(event_id,exam_session_id,exam_participant_id,room_id,user_id,event_type, "
                        + "violation_type,duration_ms,reason,actor,client_occurred_at,server_received_at) "
                        + "VALUES(?,?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(3))")) {
            statement.setString(1, id); statement.setLong(2, examId); statement.setLong(3, participantId);
            statement.setLong(4, roomId); statement.setLong(5, userId); statement.setString(6, type);
            statement.setString(7, violationType);
            if (durationMillis == null) statement.setNull(8, java.sql.Types.BIGINT); else statement.setLong(8, durationMillis);
            statement.setString(9, reason); statement.setString(10, actor);
            if (clientOccurredAt == null) statement.setNull(11, java.sql.Types.TIMESTAMP);
            else statement.setTimestamp(11, Timestamp.from(clientOccurredAt));
            statement.executeUpdate();
        }
    }
}
