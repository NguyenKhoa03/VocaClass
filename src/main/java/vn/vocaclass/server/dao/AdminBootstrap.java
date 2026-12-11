package vn.vocaclass.server.dao;

import vn.vocaclass.server.AppConfig;
import vn.vocaclass.server.PasswordHasher;

import java.sql.PreparedStatement;
import java.sql.ResultSet;

/** Ensures a local server-admin account exists. Password is stored only as BCrypt. */
public final class AdminBootstrap {
    private AdminBootstrap() { }

    public static void ensure() throws Exception {
        String username = AppConfig.value("ADMIN_USERNAME", "admin");
        String password = AppConfig.value("ADMIN_PASSWORD", "123");
        if ("ChangeMe-Local-Only".equals(password)) password = "123";
        try (var connection = Database.open()) {
            try (PreparedStatement lookup = connection.prepareStatement(
                    "SELECT user_id,password_hash,status FROM users WHERE username=? AND account_type='ADMIN' LIMIT 1")) {
                lookup.setString(1, username);
                try (ResultSet result = lookup.executeQuery()) {
                    if (result.next()) {
                        // A previous build created this exact bootstrap account. Upgrade only that
                        // known temporary credential; never replace a password chosen by the user.
                        if ("ACTIVE".equals(result.getString("status"))
                                && PasswordHasher.verify("ChangeMe-Local-Only", result.getString("password_hash"))) {
                            try (PreparedStatement update = connection.prepareStatement(
                                    "UPDATE users SET password_hash=? WHERE user_id=? AND account_type='ADMIN'")) {
                                update.setString(1, PasswordHasher.hash(password));
                                update.setLong(2, result.getLong("user_id"));
                                update.executeUpdate();
                            }
                        }
                        return;
                    }
                }
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO users(username,email,display_name,password_hash,account_type,status) VALUES(?,NULL,'VocaClass Admin',?,'ADMIN','ACTIVE')")) {
                insert.setString(1, username);
                insert.setString(2, PasswordHasher.hash(password));
                insert.executeUpdate();
            }
        }
    }
}
