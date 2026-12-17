package vn.vocaclass.server.dao;

import vn.vocaclass.common.AppException;
import vn.vocaclass.common.DateTimeFormats;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ExamDao {
    public Map<String, Object> start(long ownerId, long roomId) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                String roomName;
                int requestedCount;
                int durationSeconds;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT name,question_count,exam_duration_seconds FROM rooms WHERE room_id=? AND created_by=? AND status='OPEN' FOR UPDATE")) {
                    statement.setLong(1, roomId);
                    statement.setLong(2, ownerId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Chỉ chủ phòng mới được bắt đầu bài thi đang chờ.");
                        roomName = result.getString("name");
                        requestedCount = result.getInt("question_count");
                        durationSeconds = result.getInt("exam_duration_seconds");
                    }
                }
                if (durationSeconds < 60 || durationSeconds > 7200)
                    throw new AppException("Thời gian làm bài của phòng phải từ 1 đến 120 phút.");
                List<Long> questionIds = new ArrayList<>();
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT q.question_id FROM questions q WHERE q.status='ACTIVE' "
                                + "AND (SELECT COUNT(*) FROM answers a WHERE a.question_id=q.question_id)>=2 "
                                + "ORDER BY RAND() LIMIT ?")) {
                    statement.setInt(1, requestedCount);
                    try (ResultSet result = statement.executeQuery()) { while (result.next()) questionIds.add(result.getLong(1)); }
                }
                if (questionIds.size() < requestedCount) throw new AppException("Ngân hàng hiện chỉ có " + questionIds.size() + " câu đủ điều kiện; hãy giảm số câu hoặc bổ sung nội dung.");

                long examId;
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO exam_sessions(room_id,created_by,title,question_count,duration_seconds,status,started_at,ends_at) "
                                + "VALUES(?,?,?,?,?,'RUNNING',UTC_TIMESTAMP(3),TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(3)))", Statement.RETURN_GENERATED_KEYS)) {
                    statement.setLong(1, roomId);
                    statement.setLong(2, ownerId);
                    statement.setString(3, "Bài thi chung — " + roomName);
                    statement.setInt(4, questionIds.size());
                    statement.setInt(5, durationSeconds);
                    statement.setInt(6, durationSeconds);
                    statement.executeUpdate();
                    try (ResultSet keys = statement.getGeneratedKeys()) {
                        if (!keys.next()) throw new SQLException("MySQL did not return the exam ID.");
                        examId = keys.getLong(1);
                    }
                }
                try (PreparedStatement question = connection.prepareStatement(
                        "INSERT INTO exam_questions(exam_session_id,question_id,position) VALUES(?,?,?)")) {
                    for (int index = 0; index < questionIds.size(); index++) {
                        question.setLong(1, examId);
                        question.setLong(2, questionIds.get(index));
                        question.setInt(3, index + 1);
                        question.addBatch();
                    }
                    question.executeBatch();
                }
                try (PreparedStatement participants = connection.prepareStatement(
                        "INSERT INTO exam_participants(exam_session_id,user_id,status,started_at) "
                                + "SELECT ?,user_id,'IN_PROGRESS',UTC_TIMESTAMP(3) FROM room_members WHERE room_id=? AND status IN ('ACTIVE','DISCONNECTED')")) {
                    participants.setLong(1, examId);
                    participants.setLong(2, roomId);
                    if (participants.executeUpdate() == 0) throw new AppException("Phòng chưa có thành viên tham gia.");
                }
                try (PreparedStatement room = connection.prepareStatement("UPDATE rooms SET status='PLAYING' WHERE room_id=?")) {
                    room.setLong(1, roomId);
                    room.executeUpdate();
                }
                connection.commit();
                Map<String, Object> launch = launchData(connection, examId);
                launch.put("roomId", roomId);
                return launch;
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void saveAnswer(long userId, long examId, long questionId, long answerId) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long participantId;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT ep.exam_participant_id,ep.status AS participant_status,es.ends_at<=UTC_TIMESTAMP(3) AS expired,es.status FROM exam_participants ep "
                                + "JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                                + "WHERE ep.exam_session_id=? AND ep.user_id=? FOR UPDATE")) {
                    statement.setLong(1, examId);
                    statement.setLong(2, userId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Tài khoản này không thuộc phiên thi.");
                        if (!"RUNNING".equals(result.getString("status")) || result.getBoolean("expired"))
                            throw new AppException("Thời gian làm bài đã kết thúc.");
                        if (!"IN_PROGRESS".equals(result.getString("participant_status"))) throw new AppException("Bài thi này đã được nộp.");
                        participantId = result.getLong("exam_participant_id");
                    }
                }
                boolean correct;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT a.is_correct FROM exam_questions eq JOIN answers a ON a.question_id=eq.question_id "
                                + "WHERE eq.exam_session_id=? AND eq.question_id=? AND a.answer_id=?")) {
                    statement.setLong(1, examId);
                    statement.setLong(2, questionId);
                    statement.setLong(3, answerId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Câu hỏi hoặc phương án trả lời không thuộc phiên thi.");
                        correct = result.getBoolean("is_correct");
                    }
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO exam_answers(exam_participant_id,question_id,selected_answer_id,is_correct,answered_at) "
                                + "VALUES(?,?,?,?,UTC_TIMESTAMP(3)) ON DUPLICATE KEY UPDATE "
                                + "selected_answer_id=VALUES(selected_answer_id),is_correct=VALUES(is_correct),answered_at=UTC_TIMESTAMP(3)")) {
                    statement.setLong(1, participantId);
                    statement.setLong(2, questionId);
                    statement.setLong(3, answerId);
                    statement.setBoolean(4, correct);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public Map<String, Object> finish(long userId, long examId) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                Map<String, Object> own = finishParticipant(connection, userId, examId);
                int remaining;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT COUNT(*) FROM exam_participants WHERE exam_session_id=? AND status<>'COMPLETED'")) {
                    statement.setLong(1, examId);
                    try (ResultSet result = statement.executeQuery()) { result.next(); remaining = result.getInt(1); }
                }
                if (remaining == 0) completeSession(connection, examId);
                connection.commit();
                Map<String, Object> response = new LinkedHashMap<>();
                response.put("examId", examId);
                response.put("ownResult", own);
                response.put("complete", remaining == 0);
                response.put("roomId", roomId(connection, examId));
                if (remaining == 0) response.put("results", results(connection, examId));
                else response.put("waitingFor", remaining);
                return response;
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public List<Long> closeExpired() throws SQLException {
        List<Long> expired = new ArrayList<>();
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT exam_session_id FROM exam_sessions WHERE status='RUNNING' AND ends_at<=UTC_TIMESTAMP(3) ORDER BY ends_at LIMIT 100");
             ResultSet result = statement.executeQuery()) {
            while (result.next()) expired.add(result.getLong(1));
        }
        for (long examId : expired) closeSession(examId);
        return expired;
    }

    public Map<String, Object> completedResults(long examId) throws SQLException {
        try (Connection connection = Database.open()) {
            Map<String,Object> result = new LinkedHashMap<>();
            result.put("examId", examId);
            result.put("roomId", roomId(connection, examId));
            result.put("complete", true);
            result.put("results", results(connection, examId));
            return result;
        }
    }

    public Map<String, Object> leaderboardForUser(long userId, long examId) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            String title;
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT es.title FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                            + "WHERE ep.exam_session_id=? AND ep.user_id=?")) {
                statement.setLong(1, examId);
                statement.setLong(2, userId);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) throw new AppException("Tài khoản này không thuộc bài thi trong lịch sử.");
                    title = result.getString("title");
                }
            }
            Map<String, Object> leaderboard = new LinkedHashMap<>();
            leaderboard.put("examId", examId);
            leaderboard.put("title", title);
            leaderboard.put("results", results(connection, examId));
            return leaderboard;
        }
    }

    public List<Map<String, Object>> historyForUser(long userId) throws SQLException {
        String sql = "SELECT es.exam_session_id,es.title,es.started_at,es.completed_at,ep.score,ep.status,es.question_count "
                + "FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                + "WHERE ep.user_id=? ORDER BY es.started_at DESC LIMIT 500";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            try (ResultSet result = statement.executeQuery()) { return mapRows(result); }
        }
    }

    public Map<String, Object> reviewForUser(long userId, long examId) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            long participantId;
            Map<String, Object> review = new LinkedHashMap<>();
            try (PreparedStatement statement = connection.prepareStatement(
                    "SELECT ep.exam_participant_id,ep.score,ep.status AS participant_status,ep.completed_at, "
                            + "es.title,es.started_at FROM exam_participants ep "
                            + "JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                            + "WHERE ep.exam_session_id=? AND ep.user_id=?")) {
                statement.setLong(1, examId);
                statement.setLong(2, userId);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) throw new AppException("Không tìm thấy bài thi trong lịch sử tài khoản này.");
                    participantId = result.getLong("exam_participant_id");
                    review.put("examId", examId);
                    review.put("title", result.getString("title"));
                    review.put("score", result.getInt("score"));
                    review.put("status", result.getString("participant_status"));
                    review.put("startedAt", DateTimeFormats.jsonValue(result.getObject("started_at")));
                    review.put("completedAt", DateTimeFormats.jsonValue(result.getObject("completed_at")));
                }
            }

            List<Map<String, Object>> questions = new ArrayList<>();
            Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
            String sql = "SELECT q.question_id,eq.position,q.prompt,a.answer_id,a.answer_text,a.is_correct AS option_correct, "
                    + "ea.question_id AS saved_question_id,ea.selected_answer_id,ea.is_correct AS saved_is_correct "
                    + "FROM exam_questions eq JOIN questions q ON q.question_id=eq.question_id "
                    + "LEFT JOIN answers a ON a.question_id=q.question_id "
                    + "LEFT JOIN exam_answers ea ON ea.exam_participant_id=? AND ea.question_id=eq.question_id "
                    + "WHERE eq.exam_session_id=? ORDER BY eq.position,a.sort_order";
            try (PreparedStatement statement = connection.prepareStatement(sql)) {
                statement.setLong(1, participantId);
                statement.setLong(2, examId);
                try (ResultSet result = statement.executeQuery()) {
                    while (result.next()) {
                        long questionId = result.getLong("question_id");
                        Map<String, Object> question = byId.get(questionId);
                        if (question == null) {
                            question = new LinkedHashMap<>();
                            question.put("questionId", questionId);
                            question.put("position", result.getInt("position"));
                            question.put("prompt", result.getString("prompt"));
                            question.put("options", new ArrayList<Map<String, Object>>());
                            Long selectedAnswerId = nullableLong(result, "selected_answer_id");
                            boolean answered = result.getObject("saved_question_id") != null && selectedAnswerId != null;
                            Object savedCorrect = result.getObject("saved_is_correct");
                            boolean correct = savedCorrect != null && result.getBoolean("saved_is_correct");
                            question.put("selectedAnswerId", selectedAnswerId);
                            question.put("outcome", !answered ? "UNANSWERED" : correct ? "CORRECT" : "INCORRECT");
                            byId.put(questionId, question);
                            questions.add(question);
                        }
                        Long answerId = nullableLong(result, "answer_id");
                        if (answerId != null) {
                            boolean correct = result.getBoolean("option_correct");
                            if (correct) question.put("correctAnswerId", answerId);
                            @SuppressWarnings("unchecked") List<Map<String, Object>> options =
                                    (List<Map<String, Object>>) question.get("options");
                            Map<String, Object> option = new LinkedHashMap<>();
                            option.put("answerId", answerId);
                            option.put("text", result.getString("answer_text"));
                            option.put("correct", correct);
                            option.put("selected", answerId.equals(question.get("selectedAnswerId")));
                            options.add(option);
                        }
                    }
                }
            }
            review.put("questions", questions);
            return review;
        }
    }

    private static Long nullableLong(ResultSet result, String column) throws SQLException {
        long value = result.getLong(column);
        return result.wasNull() ? null : value;
    }

    public List<Map<String, Object>> adminHistory() throws SQLException {
        String sql = "SELECT es.exam_session_id,es.title,es.started_at,es.status,es.question_count,u.username,ep.score,ep.status AS participant_status "
                + "FROM exam_sessions es JOIN exam_participants ep ON ep.exam_session_id=es.exam_session_id "
                + "JOIN users u ON u.user_id=ep.user_id ORDER BY es.started_at DESC,u.username LIMIT 2000";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) { return mapRows(result); }
    }

    private void closeSession(long examId) throws SQLException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                List<Object[]> pending = new ArrayList<>();
                String scoresSql = "SELECT ep.exam_participant_id,es.question_count,COALESCE(SUM(ea.is_correct),0) AS correct_count "
                        + "FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                        + "LEFT JOIN exam_answers ea ON ea.exam_participant_id=ep.exam_participant_id "
                        + "WHERE ep.exam_session_id=? AND ep.status<>'COMPLETED' GROUP BY ep.exam_participant_id,es.question_count";
                try (PreparedStatement statement = connection.prepareStatement(scoresSql)) {
                    statement.setLong(1, examId);
                    try (ResultSet result = statement.executeQuery()) {
                        while (result.next()) {
                            int total = result.getInt("question_count");
                            long correct = result.getLong("correct_count");
                            int score = total == 0 ? 0 : (int) Math.round(correct * 100.0 / total);
                            pending.add(new Object[]{result.getLong("exam_participant_id"), score});
                        }
                    }
                }
                try (PreparedStatement update = connection.prepareStatement(
                        "UPDATE exam_participants SET score=?,status='COMPLETED',completed_at=UTC_TIMESTAMP(3) WHERE exam_participant_id=?")) {
                    for (Object[] row : pending) {
                        update.setInt(1, (Integer) row[1]);
                        update.setLong(2, (Long) row[0]);
                        update.addBatch();
                    }
                    update.executeBatch();
                }
                completeSession(connection, examId);
                connection.commit();
            } catch (SQLException exception) { connection.rollback(); throw exception; }
            finally { connection.setAutoCommit(true); }
        }
    }

    private Map<String, Object> finishParticipant(Connection connection, long userId, long examId) throws SQLException, AppException {
        long participantId;
        int total;
        String participantStatus;
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT ep.exam_participant_id,ep.status,es.question_count,es.status AS exam_status "
                        + "FROM exam_participants ep JOIN exam_sessions es ON es.exam_session_id=ep.exam_session_id "
                        + "WHERE ep.exam_session_id=? AND ep.user_id=? FOR UPDATE")) {
            statement.setLong(1, examId); statement.setLong(2, userId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) throw new AppException("Tài khoản này không thuộc phiên thi.");
                participantId = result.getLong("exam_participant_id");
                participantStatus = result.getString("status");
                total = result.getInt("question_count");
            }
        }
        if (!"COMPLETED".equals(participantStatus)) {
            long correct;
            try (PreparedStatement statement = connection.prepareStatement("SELECT COALESCE(SUM(is_correct),0) FROM exam_answers WHERE exam_participant_id=?")) {
                statement.setLong(1, participantId); try (ResultSet result = statement.executeQuery()) { result.next(); correct = result.getLong(1); }
            }
            int score = total == 0 ? 0 : (int) Math.round(correct * 100.0 / total);
            try (PreparedStatement statement = connection.prepareStatement(
                    "UPDATE exam_participants SET score=?,status='COMPLETED',completed_at=UTC_TIMESTAMP(3) WHERE exam_participant_id=?")) {
                statement.setInt(1, score); statement.setLong(2, participantId); statement.executeUpdate();
            }
        }
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT score,status,completed_at FROM exam_participants WHERE exam_participant_id=?")) {
            statement.setLong(1, participantId);
            try (ResultSet result = statement.executeQuery()) {
                result.next(); Map<String,Object> row = new LinkedHashMap<>();
                row.put("score", result.getInt("score")); row.put("status", result.getString("status"));
                row.put("completedAt", result.getTimestamp("completed_at")); return row;
            }
        }
    }

    private static void completeSession(Connection connection, long examId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
                "UPDATE exam_sessions SET status='COMPLETED',completed_at=UTC_TIMESTAMP(3) WHERE exam_session_id=? AND status='RUNNING'")) {
            statement.setLong(1, examId); statement.executeUpdate();
        }
        try (PreparedStatement statement = connection.prepareStatement("UPDATE rooms SET status='OPEN' WHERE room_id=(SELECT room_id FROM exam_sessions WHERE exam_session_id=?) AND status='PLAYING'")) {
            statement.setLong(1, examId); statement.executeUpdate();
        }
    }

    private static Map<String, Object> launchData(Connection connection, long examId) throws SQLException {
        Map<String, Object> data = new LinkedHashMap<>();
        try (PreparedStatement statement = connection.prepareStatement(
                "SELECT title,question_count,duration_seconds,started_at,ends_at, "
                        + "GREATEST(0,TIMESTAMPDIFF(MICROSECOND,UTC_TIMESTAMP(3),ends_at) DIV 1000) AS remaining_millis "
                        + "FROM exam_sessions WHERE exam_session_id=?")) {
            statement.setLong(1, examId);
            try (ResultSet result = statement.executeQuery()) {
                result.next();
                data.put("examId", examId); data.put("title", result.getString("title"));
                data.put("questionCount", result.getInt("question_count")); data.put("durationSeconds", result.getInt("duration_seconds"));
                data.put("startedAt", result.getTimestamp("started_at")); data.put("endsAt", result.getTimestamp("ends_at"));
                data.put("remainingMillis", result.getLong("remaining_millis"));
            }
        }
        List<Map<String, Object>> questions = new ArrayList<>();
        Map<Long, Map<String, Object>> byId = new LinkedHashMap<>();
        String sql = "SELECT q.question_id,eq.position,q.prompt,a.answer_id,a.answer_text,a.sort_order "
                + "FROM exam_questions eq JOIN questions q ON q.question_id=eq.question_id "
                + "JOIN answers a ON a.question_id=q.question_id WHERE eq.exam_session_id=? "
                + "ORDER BY eq.position,a.sort_order";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, examId);
            try (ResultSet result = statement.executeQuery()) {
                while (result.next()) {
                    long questionId = result.getLong("question_id");
                    Map<String, Object> question = byId.get(questionId);
                    if (question == null) {
                        question = new LinkedHashMap<>();
                        question.put("questionId", questionId); question.put("position", result.getInt("position"));
                        question.put("prompt", result.getString("prompt"));
                        question.put("options", new ArrayList<Map<String, Object>>());
                        byId.put(questionId, question); questions.add(question);
                    }
                    @SuppressWarnings("unchecked") List<Map<String, Object>> options = (List<Map<String, Object>>) question.get("options");
                    Map<String, Object> option = new LinkedHashMap<>();
                    option.put("answerId", result.getLong("answer_id")); option.put("text", result.getString("answer_text"));
                    options.add(option);
                }
            }
        }
        data.put("questions", questions);
        return data;
    }

    private static List<Map<String, Object>> results(Connection connection, long examId) throws SQLException {
        String sql = "SELECT u.user_id,u.username,u.display_name,ep.score,ep.completed_at "
                + "FROM exam_participants ep JOIN users u ON u.user_id=ep.user_id "
                + "WHERE ep.exam_session_id=? AND ep.status='COMPLETED'";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, examId);
            try (ResultSet result = statement.executeQuery()) {
                List<LeaderboardEntry> entries = new ArrayList<>();
                while (result.next()) {
                    entries.add(new LeaderboardEntry(result.getLong("user_id"), result.getString("username"),
                            result.getString("display_name"), result.getInt("score"), result.getObject("completed_at")));
                }
                return rankEntries(entries);
            }
        }
    }

    static List<Map<String, Object>> rankEntries(List<LeaderboardEntry> participants) {
        List<LeaderboardEntry> ordered = new ArrayList<>(participants);
        ordered.sort(Comparator.comparingInt(LeaderboardEntry::score).reversed()
                .thenComparing(entry -> completionInstant(entry.completedAt()), Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingLong(LeaderboardEntry::userId));
        List<Map<String, Object>> rows = new ArrayList<>(ordered.size());
        for (int index = 0; index < ordered.size(); index++) {
            LeaderboardEntry participant = ordered.get(index);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", participant.userId());
            row.put("username", participant.username());
            row.put("displayName", participant.displayName());
            row.put("score", participant.score());
            row.put("status", "COMPLETED");
            row.put("completedAt", DateTimeFormats.jsonValue(participant.completedAt()));
            row.put("rank", index + 1);
            rows.add(row);
        }
        return rows;
    }

    private static Instant completionInstant(Object completedAt) {
        Object normalized = DateTimeFormats.jsonValue(completedAt);
        if (normalized instanceof String value) {
            try { return Instant.parse(value); } catch (RuntimeException ignored) { }
        }
        return null;
    }

    record LeaderboardEntry(long userId, String username, String displayName, int score, Object completedAt) { }

    private static long roomId(Connection connection, long examId) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement("SELECT COALESCE(room_id,0) FROM exam_sessions WHERE exam_session_id=?")) {
            statement.setLong(1, examId);
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next()) return 0;
                return result.getLong(1);
            }
        }
    }

    private static List<Map<String, Object>> mapRows(ResultSet result) throws SQLException {
        List<Map<String, Object>> rows = new ArrayList<>();
        java.sql.ResultSetMetaData metadata = result.getMetaData();
        while (result.next()) {
            Map<String, Object> row = new LinkedHashMap<>();
            for (int i = 1; i <= metadata.getColumnCount(); i++)
                row.put(metadata.getColumnLabel(i), DateTimeFormats.jsonValue(result.getObject(i)));
            rows.add(row);
        }
        return rows;
    }
}
