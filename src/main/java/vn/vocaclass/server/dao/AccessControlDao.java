package vn.vocaclass.server.dao;

import vn.vocaclass.common.AppException;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Persistent account and source-IP blocks managed only by the Server Admin. */
public final class AccessControlDao {
    private static final java.util.concurrent.atomic.AtomicBoolean MISSING_IP_TABLE_REPORTED = new java.util.concurrent.atomic.AtomicBoolean();

    public boolean isIpBlocked(String ipAddress) throws SQLException {
        String normalized = normalizeIpUnchecked(ipAddress);
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM server_ip_blocks WHERE ip_address=? AND is_active=TRUE")) {
            statement.setString(1, normalized);
            try (ResultSet result = statement.executeQuery()) { return result.next(); }
        } catch (SQLException exception) {
            // Migration 12 is optional for legacy installs: keep login/connect working, but
            // report clearly that IP blocking is inactive until that migration is imported.
            if ("42S02".equals(exception.getSQLState()) || exception.getErrorCode() == 1146) {
                if (MISSING_IP_TABLE_REPORTED.compareAndSet(false, true))
                    System.err.println("IP blocking is not enabled: import database/12_server_access_blocks.sql.");
                return false;
            }
            throw exception;
        }
    }

    public void blockIp(String ipAddress, String actor, String reason) throws SQLException, AppException {
        String normalized = normalizeIp(ipAddress);
        validateReason(reason);
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "INSERT INTO server_ip_blocks(ip_address,is_active,reason,blocked_by,blocked_at,unblocked_by,unblocked_at) "
                        + "VALUES(?,TRUE,?,?,UTC_TIMESTAMP(3),NULL,NULL) ON DUPLICATE KEY UPDATE "
                        + "is_active=TRUE,reason=VALUES(reason),blocked_by=VALUES(blocked_by),blocked_at=UTC_TIMESTAMP(3),unblocked_by=NULL,unblocked_at=NULL")) {
            statement.setString(1, normalized); statement.setString(2, reason.trim()); statement.setString(3, actor);
            statement.executeUpdate();
        }
    }

    public boolean unblockIp(String ipAddress, String actor) throws SQLException, AppException {
        String normalized = normalizeIp(ipAddress);
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE server_ip_blocks SET is_active=FALSE,unblocked_by=?,unblocked_at=UTC_TIMESTAMP(3) "
                        + "WHERE ip_address=? AND is_active=TRUE")) {
            statement.setString(1, actor); statement.setString(2, normalized);
            return statement.executeUpdate() == 1;
        }
    }

    public List<Map<String, Object>> listIpBlocks() throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT ip_address,reason,blocked_by,blocked_at "
                        + "FROM server_ip_blocks WHERE is_active=TRUE ORDER BY blocked_at DESC");
             ResultSet result = statement.executeQuery()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (result.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("ipAddress", result.getString("ip_address"));
                row.put("reason", result.getString("reason")); row.put("blockedBy", result.getString("blocked_by"));
                row.put("blockedAt", result.getTimestamp("blocked_at")); rows.add(row);
            }
            return rows;
        }
    }

    /** Lists active account blocks, including legacy DISABLED users without a block row. */
    public List<Map<String, Object>> listAccountBlocks() throws SQLException {
        String sql = "SELECT u.user_id,u.username,u.display_name, "
                + "COALESCE(b.reason,'Tài khoản đã bị vô hiệu hóa trước khi bật quản lý chặn') AS reason, "
                + "COALESCE(b.blocked_by,'—') AS blocked_by,b.blocked_at, "
                + "TRUE AS active "
                + "FROM users u LEFT JOIN account_access_blocks b ON b.user_id=u.user_id "
                + "WHERE u.account_type='USER' AND u.status<>'DELETED' "
                + "AND (b.is_active=TRUE OR u.status='DISABLED') "
                + "ORDER BY b.blocked_at DESC,u.user_id DESC";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql);
             ResultSet result = statement.executeQuery()) {
            List<Map<String, Object>> rows = new ArrayList<>();
            while (result.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("userId", result.getLong("user_id"));
                row.put("username", result.getString("username"));
                row.put("displayName", result.getString("display_name"));
                row.put("reason", result.getString("reason"));
                row.put("blockedBy", result.getString("blocked_by"));
                row.put("blockedAt", result.getTimestamp("blocked_at"));
                row.put("active", result.getBoolean("active"));
                rows.add(row);
            }
            return rows;
        }
    }

    public void blockAccount(long userId, String actor, String reason) throws SQLException, AppException {
        validateReason(reason);
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                String accountType; String status;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT account_type,status FROM users WHERE user_id=? FOR UPDATE")) {
                    statement.setLong(1, userId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Không tìm thấy tài khoản.");
                        accountType = result.getString("account_type"); status = result.getString("status");
                    }
                }
                if (!"USER".equals(accountType)) throw new AppException("Chỉ có thể khóa tài khoản USER, không thể khóa Admin.");
                if ("DELETED".equals(status)) throw new AppException("Tài khoản đã bị xóa mềm.");
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE users SET status='DISABLED' WHERE user_id=? AND account_type='USER'")) {
                    statement.setLong(1, userId); statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO account_access_blocks(user_id,is_active,reason,blocked_by,blocked_at,unblocked_by,unblocked_at) "
                                + "VALUES(?,TRUE,?,?,UTC_TIMESTAMP(3),NULL,NULL) ON DUPLICATE KEY UPDATE "
                                + "is_active=TRUE,reason=VALUES(reason),blocked_by=VALUES(blocked_by),blocked_at=UTC_TIMESTAMP(3),unblocked_by=NULL,unblocked_at=NULL")) {
                    statement.setLong(1, userId); statement.setString(2, reason.trim()); statement.setString(3, actor);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | AppException failure) {
                connection.rollback(); throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public void unblockAccount(long userId, String actor) throws SQLException, AppException {
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                String accountType;
                String status;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT account_type,status FROM users WHERE user_id=? FOR UPDATE")) {
                    statement.setLong(1, userId);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Không tìm thấy tài khoản.");
                        accountType = result.getString("account_type");
                        status = result.getString("status");
                    }
                }
                if (!"USER".equals(accountType)) throw new AppException("Chỉ có thể mở khóa tài khoản USER.");

                boolean hasActiveBlock = false;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT is_active FROM account_access_blocks WHERE user_id=? FOR UPDATE")) {
                    statement.setLong(1, userId);
                    try (ResultSet result = statement.executeQuery()) {
                        hasActiveBlock = result.next() && result.getBoolean("is_active");
                    }
                }
                // Older Server versions could set users.status=DISABLED without creating
                // account_access_blocks. Allow those existing accounts to be unlocked too.
                if (!hasActiveBlock && !"DISABLED".equals(status))
                    throw new AppException("Tài khoản hiện không bị khóa.");
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE users SET status='ACTIVE' WHERE user_id=? AND account_type='USER' AND status='DISABLED'")) {
                    statement.setLong(1, userId);
                    statement.executeUpdate();
                }
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE account_access_blocks SET is_active=FALSE,unblocked_by=?,unblocked_at=UTC_TIMESTAMP(3) WHERE user_id=? AND is_active=TRUE")) {
                    statement.setString(1, actor); statement.setLong(2, userId); statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | AppException failure) {
                connection.rollback(); throw failure;
            } finally { connection.setAutoCommit(true); }
        }
    }

    public boolean isAccountDisabled(String identifier) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM users WHERE account_type='USER' AND status='DISABLED' "
                        + "AND (LOWER(username)=LOWER(?) OR LOWER(email)=LOWER(?)) LIMIT 1")) {
            statement.setString(1, identifier); statement.setString(2, identifier);
            try (ResultSet result = statement.executeQuery()) { return result.next(); }
        }
    }

    private static void validateReason(String reason) throws AppException {
        if (reason == null || reason.isBlank() || reason.trim().length() > 500)
            throw new AppException("Lý do cần từ 1 đến 500 ký tự.");
    }

    private static String normalizeIp(String ipAddress) throws AppException {
        String value=ipAddress==null?"":ipAddress.trim();
        int zone=value.indexOf('%');if(zone>0)value=value.substring(0,zone);
        if (value.isBlank() || !value.matches("[0-9a-fA-F:.]+"))
            throw new AppException("Nhập địa chỉ IPv4 hoặc IPv6 hợp lệ.");
        try { return InetAddress.getByName(value).getHostAddress(); }
        catch (UnknownHostException exception) { throw new AppException("Địa chỉ IP không hợp lệ."); }
    }

    public static String canonicalIp(String ipAddress) throws AppException { return normalizeIp(ipAddress); }

    private static String normalizeIpUnchecked(String ipAddress) {
        try { return normalizeIp(ipAddress); }
        catch (AppException exception) { throw new IllegalArgumentException(exception.getMessage(), exception); }
    }
}
