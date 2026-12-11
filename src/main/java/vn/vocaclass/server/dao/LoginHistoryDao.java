package vn.vocaclass.server.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class LoginHistoryDao {
    public String recordLogin(long userId, String ip, int port, String deviceName, Instant connectedAt) throws SQLException {
        String sessionId = UUID.randomUUID().toString();
        String sql = "INSERT INTO login_history(session_id,user_id,remote_ip,remote_port,device_name,connected_at,login_at,status) "
                + "VALUES(?,?,?,?,?,?,?,'ACTIVE')";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, sessionId);
            statement.setLong(2, userId);
            statement.setString(3, ip);
            statement.setInt(4, port);
            statement.setString(5, deviceName);
            statement.setTimestamp(6, Timestamp.from(connectedAt));
            statement.setObject(7, LocalDateTime.now());
            statement.executeUpdate();
        }
        return sessionId;
    }

    public void logout(String sessionId) throws SQLException { finish(sessionId, "LOGGED_OUT", true); }
    public void disconnected(String sessionId) throws SQLException { finish(sessionId, "DISCONNECTED", false); }

    private void finish(String sessionId, String status, boolean logout) throws SQLException {
        String column = logout ? "logout_at" : "disconnected_at";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE login_history SET status=?, " + column + "=? WHERE session_id=? AND status='ACTIVE'")) {
            statement.setString(1, status);
            statement.setObject(2, LocalDateTime.now());
            statement.setString(3, sessionId);
            statement.executeUpdate();
        }
    }

    public List<Map<String, Object>> history(long userId, int limit) throws SQLException {
        String sql = "SELECT login_history_id,remote_ip,remote_port,device_name,connected_at,login_at,logout_at,disconnected_at,status "
                + "FROM login_history WHERE user_id=? ORDER BY login_at DESC LIMIT ?";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, userId);
            statement.setInt(2, Math.max(1, Math.min(500, limit)));
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", result.getLong("login_history_id"));
                    row.put("ip", result.getString("remote_ip"));
                    row.put("port", result.getInt("remote_port"));
                    row.put("device", result.getString("device_name"));
                    row.put("connectedAt", result.getObject("connected_at"));
                    row.put("loginAt", result.getObject("login_at"));
                    row.put("logoutAt", result.getObject("logout_at"));
                    row.put("disconnectedAt", result.getObject("disconnected_at"));
                    row.put("status", result.getString("status"));
                    rows.add(row);
                }
                return rows;
            }
        }
    }
}
