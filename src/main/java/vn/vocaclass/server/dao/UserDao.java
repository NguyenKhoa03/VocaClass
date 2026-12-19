package vn.vocaclass.server.dao;

import vn.vocaclass.common.AppException;
import vn.vocaclass.server.PasswordHasher;
import vn.vocaclass.server.model.UserPrincipal;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public final class UserDao {
    private static final Pattern USERNAME = Pattern.compile("[A-Za-z0-9_.-]{3,50}");

    public UserPrincipal register(String username, String email, String displayName, String password) throws SQLException, AppException {
        validateRegistration(username, email, displayName, password);
        String sql = "INSERT INTO users (username, email, display_name, password_hash, account_type, status) VALUES (?, ?, ?, ?, 'USER', 'ACTIVE')";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            statement.setString(1, username);
            if (email == null || email.isBlank()) statement.setNull(2, java.sql.Types.VARCHAR); else statement.setString(2, email);
            statement.setString(3, displayName);
            statement.setString(4, PasswordHasher.hash(password));
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("MySQL did not return the new user ID.");
                return new UserPrincipal(keys.getLong(1), username, displayName, "USER");
            }
        } catch (SQLException exception) {
            if ("23000".equals(exception.getSQLState())) throw new AppException("Tên đăng nhập hoặc email đã được sử dụng.");
            throw exception;
        }
    }

    public UserPrincipal authenticate(String identifier, String password, boolean adminOnly) throws SQLException {
        String sql = "SELECT user_id, username, display_name, account_type, status, password_hash FROM users "
                + "WHERE (LOWER(username) = LOWER(?) OR LOWER(email) = LOWER(?)) AND account_type = ? LIMIT 1";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, identifier);
            statement.setString(2, identifier);
            statement.setString(3, adminOnly ? "ADMIN" : "USER");
            try (ResultSet result = statement.executeQuery()) {
                if (!result.next() || !"ACTIVE".equals(result.getString("status"))
                        || !PasswordHasher.verify(password, result.getString("password_hash"))) return null;
                return new UserPrincipal(result.getLong("user_id"), result.getString("username"),
                        result.getString("display_name"), result.getString("account_type"));
            }
        }
    }

    public boolean isDisabledAccount(String identifier) throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT 1 FROM users WHERE account_type='USER' AND status='DISABLED' "
                        + "AND (LOWER(username)=LOWER(?) OR LOWER(email)=LOWER(?)) LIMIT 1")) {
            statement.setString(1, identifier); statement.setString(2, identifier);
            try (ResultSet result = statement.executeQuery()) { return result.next(); }
        }
    }

    public List<Map<String, Object>> listUsers(String search) throws SQLException {
        String filter = search == null ? "" : search.trim();
        String sql = "SELECT user_id, username, email, display_name, status, created_at FROM users "
                + "WHERE account_type='USER' AND status<>'DELETED' AND (? = '' OR LOWER(username) LIKE LOWER(?) OR LOWER(display_name) LIKE LOWER(?) OR LOWER(email) LIKE LOWER(?)) "
                + "ORDER BY user_id DESC LIMIT 1000";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, filter);
            statement.setString(2, "%" + filter + "%");
            statement.setString(3, "%" + filter + "%");
            statement.setString(4, "%" + filter + "%");
            try (ResultSet result = statement.executeQuery()) {
                List<Map<String, Object>> rows = new ArrayList<>();
                while (result.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("userId", result.getLong("user_id"));
                    row.put("username", result.getString("username"));
                    row.put("email", result.getString("email"));
                    row.put("displayName", result.getString("display_name"));
                    row.put("status", result.getString("status"));
                    row.put("createdAt", result.getTimestamp("created_at"));
                    rows.add(row);
                }
                return rows;
            }
        }
    }

    public void updateProfile(long userId, String displayName, String email) throws SQLException, AppException {
        if (displayName == null || displayName.isBlank() || displayName.length() > 100) throw new AppException("Tên hiển thị phải từ 1 đến 100 ký tự.");
        String sql = "UPDATE users SET display_name=?, email=? WHERE user_id=? AND account_type='USER' AND status<>'DELETED'";
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, displayName.trim());
            if (email == null || email.isBlank()) statement.setNull(2, java.sql.Types.VARCHAR); else statement.setString(2, email.trim());
            statement.setLong(3, userId);
            statement.executeUpdate();
        } catch (SQLException exception) {
            if ("23000".equals(exception.getSQLState())) throw new AppException("Email đã được sử dụng.");
            throw exception;
        }
    }

    public void resetPassword(long userId, String newPassword) throws SQLException, AppException {
        if (newPassword == null || newPassword.length() < 8 || newPassword.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new AppException("Mật khẩu cần ít nhất 8 ký tự và tối đa 72 byte UTF-8.");
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE users SET password_hash=? WHERE user_id=? AND account_type='USER' AND status<>'DELETED'")) {
            statement.setString(1, PasswordHasher.hash(newPassword));
            statement.setLong(2, userId);
            if (statement.executeUpdate() != 1) throw new AppException("Không tìm thấy tài khoản cần đặt lại mật khẩu.");
        }
    }

    public void changeAdminPassword(String username, String currentPassword, String newPassword)
            throws SQLException, AppException {
        validatePassword(newPassword);
        try (Connection connection = Database.open()) {
            connection.setAutoCommit(false);
            try {
                long userId;
                String passwordHash;
                try (PreparedStatement statement = connection.prepareStatement(
                        "SELECT user_id,password_hash FROM users WHERE username=? AND account_type='ADMIN' AND status='ACTIVE' FOR UPDATE")) {
                    statement.setString(1, username);
                    try (ResultSet result = statement.executeQuery()) {
                        if (!result.next()) throw new AppException("Không tìm thấy tài khoản Admin đang hoạt động.");
                        userId = result.getLong("user_id");
                        passwordHash = result.getString("password_hash");
                    }
                }
                if (!PasswordHasher.verify(currentPassword, passwordHash))
                    throw new AppException("Mật khẩu Admin hiện tại không chính xác.");
                try (PreparedStatement statement = connection.prepareStatement(
                        "UPDATE users SET password_hash=? WHERE user_id=? AND account_type='ADMIN'")) {
                    statement.setString(1, PasswordHasher.hash(newPassword));
                    statement.setLong(2, userId);
                    statement.executeUpdate();
                }
                connection.commit();
            } catch (SQLException | AppException exception) {
                connection.rollback();
                throw exception;
            } finally {
                connection.setAutoCommit(true);
            }
        }
    }

    public void deleteUser(long userId) throws SQLException, AppException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "UPDATE users SET status='DELETED', email=NULL WHERE user_id=? AND account_type='USER' AND status<>'DELETED'")) {
            statement.setLong(1, userId);
            if (statement.executeUpdate() != 1) throw new AppException("Không tìm thấy tài khoản cần xóa.");
        }
    }

    public long countRegisteredUsers() throws SQLException {
        try (Connection connection = Database.open(); PreparedStatement statement = connection.prepareStatement(
                "SELECT COUNT(*) FROM users WHERE account_type='USER' AND status<>'DELETED'"); ResultSet result = statement.executeQuery()) {
            result.next(); return result.getLong(1);
        }
    }

    private static void validateRegistration(String username, String email, String displayName, String password) throws AppException {
        if (username == null || !USERNAME.matcher(username).matches()) throw new AppException("Tên đăng nhập cần 3–50 ký tự: chữ, số, dấu chấm, gạch dưới hoặc gạch nối.");
        if (displayName == null || displayName.isBlank() || displayName.length() > 100) throw new AppException("Tên hiển thị phải từ 1 đến 100 ký tự.");
        if (email != null && !email.isBlank() && (email.length() > 254 || !email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")))
            throw new AppException("Email không hợp lệ.");
        validatePassword(password);
    }

    private static void validatePassword(String password) throws AppException {
        if (password == null || password.length() < 8 || password.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 72)
            throw new AppException("Mật khẩu cần ít nhất 8 ký tự và tối đa 72 byte UTF-8.");
    }
}
