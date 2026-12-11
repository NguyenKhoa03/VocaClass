package vn.vocaclass.server.dao;

import vn.vocaclass.server.AppConfig;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Properties;

public final class Database {
    private Database() { }

    public static Connection open() throws SQLException {
        String host = AppConfig.value("DB_HOST", "localhost");
        int port = AppConfig.integer("DB_PORT", 3306, 1, 65535);
        String database = AppConfig.value("DB_NAME", "vocaclass_db");
        String url = "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useUnicode=true&characterEncoding=utf8&serverTimezone=UTC&connectTimeout=5000&socketTimeout=15000";
        Properties properties = new Properties();
        properties.setProperty("user", AppConfig.value("DB_USERNAME", "root"));
        properties.setProperty("password", AppConfig.value("DB_PASSWORD", ""));
        properties.setProperty("useSSL", "false");
        return DriverManager.getConnection(url, properties);
    }

    public static boolean isAvailable() {
        try (Connection ignored = open()) { return true; }
        catch (SQLException exception) { return false; }
    }
}
