package com.plugins.auth;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import com.zaxxer.hikari.HikariPoolMXBean;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * ClassName: DatabaseManager
 * Package: com.plugins.auth
 * Description: MySQL 数据库管理类，负责 HikariCP 连接池、建表、账户和审计数据操作。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class DatabaseManager {
    private static final Pattern SAFE_DATABASE_NAME = Pattern.compile("[A-Za-z0-9_]+");
    private static final int SCHEMA_VERSION = 3;

    private static final String CREATE_SCHEMA_TABLE = """
            CREATE TABLE IF NOT EXISTS auth_schema (
                id TINYINT NOT NULL PRIMARY KEY,
                version INT NOT NULL
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
            """;

    private static final String CREATE_TABLE = """
            CREATE TABLE IF NOT EXISTS mc_accounts (
                uuid CHAR(36) NOT NULL PRIMARY KEY,
                username VARCHAR(16) NOT NULL,
                password_hash VARCHAR(255) NOT NULL,
                created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                last_login TIMESTAMP NULL DEFAULT NULL,
                INDEX idx_username (username)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
            """;

    private static final String CREATE_AUDIT_TABLE = """
            CREATE TABLE IF NOT EXISTS auth_audit (
                id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
                uuid CHAR(36) NULL,
                username VARCHAR(16) NOT NULL,
                action VARCHAR(32) NOT NULL,
                detail VARCHAR(255) NULL,
                ip VARCHAR(45) NULL,
                created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                INDEX idx_audit_created (created_at),
                INDEX idx_audit_username (username)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
            """;

    private static final String CREATE_LAST_LOCATION_TABLE = """
            CREATE TABLE IF NOT EXISTS mc_last_locations (
                uuid CHAR(36) NOT NULL PRIMARY KEY,
                world VARCHAR(64) NOT NULL,
                x DOUBLE NOT NULL,
                y DOUBLE NOT NULL,
                z DOUBLE NOT NULL,
                yaw FLOAT NOT NULL,
                pitch FLOAT NOT NULL,
                updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
            """;

    private final AuthConfig config;
    private HikariDataSource dataSource;

    public DatabaseManager(AuthConfig config) {
        this.config = config;
    }

    public void connect() throws Exception {
        Class.forName("com.mysql.cj.jdbc.Driver");

        String database = config.database();
        if (!SAFE_DATABASE_NAME.matcher(database).matches()) {
            throw new IllegalArgumentException("auth.yml 中的 mysql.database 只能包含字母、数字和下划线");
        }

        try (Connection connection = DriverManager.getConnection(
                config.serverJdbcUrl(),
                config.username(),
                config.password()
        );
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(
                    "CREATE DATABASE IF NOT EXISTS `" + database
                            + "` CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
            );
        }

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setPoolName("MinecraftAuthPool");
        hikariConfig.setJdbcUrl(config.jdbcUrl());
        hikariConfig.setUsername(config.username());
        hikariConfig.setPassword(config.password());
        hikariConfig.setDriverClassName("com.mysql.cj.jdbc.Driver");
        hikariConfig.setMaximumPoolSize(config.poolSize());
        hikariConfig.setMinimumIdle(Math.min(2, config.poolSize()));
        hikariConfig.setConnectionTimeout(config.connectionTimeoutMs());
        hikariConfig.setValidationTimeout(Math.min(5000, config.connectionTimeoutMs()));
        hikariConfig.setIdleTimeout(600_000L);
        hikariConfig.setMaxLifetime(1_800_000L);

        dataSource = new HikariDataSource(hikariConfig);

        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.executeUpdate(CREATE_SCHEMA_TABLE);
            statement.executeUpdate(
                    "INSERT IGNORE INTO auth_schema (id, version) VALUES (1, 0)"
            );
            statement.executeUpdate(CREATE_TABLE);
            statement.executeUpdate(CREATE_AUDIT_TABLE);
            statement.executeUpdate(CREATE_LAST_LOCATION_TABLE);
            statement.executeUpdate(
                    "UPDATE auth_schema SET version = " + SCHEMA_VERSION + " WHERE id = 1"
            );
        } catch (Exception e) {
            close();
            throw e;
        }
    }

    public Connection open() throws SQLException {
        if (dataSource == null) {
            throw new SQLException("数据库连接池尚未初始化");
        }
        return dataSource.getConnection();
    }

    public AccountRecord load(UUID uuid) throws SQLException {
        String sql = "SELECT username, password_hash FROM mc_accounts WHERE uuid = ?";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                return new AccountRecord(
                        uuid,
                        rs.getString("username"),
                        rs.getString("password_hash")
                );
            }
        }
    }

    public AccountRecord loadByName(String username) throws SQLException {
        String sql = """
                SELECT uuid, username, password_hash
                FROM mc_accounts
                WHERE username = ?
                ORDER BY last_login DESC, created_at DESC
                LIMIT 1
                """;

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, username);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                return new AccountRecord(
                        UUID.fromString(rs.getString("uuid")),
                        rs.getString("username"),
                        rs.getString("password_hash")
                );
            }
        }
    }

    public boolean register(UUID uuid, String username, String passwordHash) throws SQLException {
        String sql = "INSERT INTO mc_accounts (uuid, username, password_hash) VALUES (?, ?, ?)";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, username);
            ps.setString(3, passwordHash);
            ps.executeUpdate();
            return true;
        } catch (SQLException e) {
            if ("23000".equals(e.getSQLState())) {
                return false;
            }
            throw e;
        }
    }

    public void updatePassword(UUID uuid, String newHash) throws SQLException {
        String sql = "UPDATE mc_accounts SET password_hash = ? WHERE uuid = ?";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, newHash);
            ps.setString(2, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void updateLastLogin(UUID uuid) throws SQLException {
        String sql = "UPDATE mc_accounts SET last_login = CURRENT_TIMESTAMP WHERE uuid = ?";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void deleteAccount(UUID uuid) throws SQLException {
        String sql = "DELETE FROM mc_accounts WHERE uuid = ?";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.executeUpdate();
        }
    }

    public void logAudit(
            UUID uuid,
            String username,
            String action,
            String detail,
            String ip
    ) throws SQLException {
        String sql = """
                INSERT INTO auth_audit (uuid, username, action, detail, ip)
                VALUES (?, ?, ?, ?, ?)
                """;

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid == null ? null : uuid.toString());
            ps.setString(2, username);
            ps.setString(3, action);
            ps.setString(4, detail);
            ps.setString(5, ip);
            ps.executeUpdate();
        }
    }

    public List<AuditRecord> recentAudit(int limit) throws SQLException {
        String sql = """
                SELECT username, action, detail, ip, created_at
                FROM auth_audit
                ORDER BY id DESC
                LIMIT ?
                """;

        List<AuditRecord> result = new ArrayList<>();

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, limit);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    String time = rs.getTimestamp("created_at")
                            .toLocalDateTime()
                            .format(DateTimeFormatter.ofPattern("MM-dd HH:mm:ss"));

                    result.add(new AuditRecord(
                            time,
                            rs.getString("username"),
                            rs.getString("action"),
                            rs.getString("detail"),
                            rs.getString("ip")
                    ));
                }
            }
        }

        return result;
    }

    public int deleteOldAudit(int retentionDays) throws SQLException {
        String sql = "DELETE FROM auth_audit WHERE created_at < DATE_SUB(NOW(), INTERVAL ? DAY)";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setInt(1, retentionDays);
            return ps.executeUpdate();
        }
    }

    public int schemaVersion() throws SQLException {
        String sql = "SELECT version FROM auth_schema WHERE id = 1";

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt("version") : 0;
        }
    }

    public void saveLastLocation(UUID uuid, SavedLocation location) throws SQLException {
        String sql = """
                INSERT INTO mc_last_locations (uuid, world, x, y, z, yaw, pitch)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    world = VALUES(world),
                    x = VALUES(x),
                    y = VALUES(y),
                    z = VALUES(z),
                    yaw = VALUES(yaw),
                    pitch = VALUES(pitch)
                """;

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, location.world());
            ps.setDouble(3, location.x());
            ps.setDouble(4, location.y());
            ps.setDouble(5, location.z());
            ps.setFloat(6, location.yaw());
            ps.setFloat(7, location.pitch());
            ps.executeUpdate();
        }
    }

    public SavedLocation loadLastLocation(UUID uuid) throws SQLException {
        String sql = """
                SELECT world, x, y, z, yaw, pitch
                FROM mc_last_locations
                WHERE uuid = ?
                LIMIT 1
                """;

        try (Connection connection = open();
             PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, uuid.toString());

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }

                return new SavedLocation(
                        rs.getString("world"),
                        rs.getDouble("x"),
                        rs.getDouble("y"),
                        rs.getDouble("z"),
                        rs.getFloat("yaw"),
                        rs.getFloat("pitch")
                );
            }
        }
    }

    public String poolStatus() {
        if (dataSource == null) {
            return "未连接";
        }

        HikariPoolMXBean pool = dataSource.getHikariPoolMXBean();
        if (pool == null) {
            return "连接池未启动";
        }

        return "active=" + pool.getActiveConnections()
                + ", idle=" + pool.getIdleConnections()
                + ", total=" + pool.getTotalConnections()
                + ", waiting=" + pool.getThreadsAwaitingConnection();
    }

    public void close() {
        if (dataSource != null) {
            dataSource.close();
            dataSource = null;
        }
    }
}
