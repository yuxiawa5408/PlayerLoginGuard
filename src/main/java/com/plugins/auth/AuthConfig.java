package com.plugins.auth;

import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;

/**
 * ClassName: AuthConfig
 * Package: com.plugins.auth
 * Description: 登录系统配置读取类，负责加载 auth.yml 中的数据库、限流和超时配置。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class AuthConfig {
    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final boolean useSSL;
    private final boolean allowPublicKeyRetrieval;
    private final int poolSize;
    private final int connectionTimeoutMs;
    private final int timeoutSeconds;
    private final int promptIntervalSeconds;
    private final int bcryptCost;
    private final int maxLoginAttempts;
    private final int lockoutSeconds;
    private final int loginCooldownSeconds;
    private final int registerCooldownSeconds;
    private final int auditRetentionDays;
    private final int auditCleanupIntervalMinutes;
    private final String language;
    private final boolean loginWorldEnabled;
    private final String loginWorldName;
    private final double loginX;
    private final double loginY;
    private final double loginZ;

    private AuthConfig(
            String host,
            int port,
            String database,
            String username,
            String password,
            boolean useSSL,
            boolean allowPublicKeyRetrieval,
            int poolSize,
            int connectionTimeoutMs,
            int timeoutSeconds,
            int promptIntervalSeconds,
            int bcryptCost,
            int maxLoginAttempts,
            int lockoutSeconds,
            int loginCooldownSeconds,
            int registerCooldownSeconds,
            int auditRetentionDays,
            int auditCleanupIntervalMinutes,
            String language,
            boolean loginWorldEnabled,
            String loginWorldName,
            double loginX,
            double loginY,
            double loginZ
    ) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.password = password;
        this.useSSL = useSSL;
        this.allowPublicKeyRetrieval = allowPublicKeyRetrieval;
        this.poolSize = poolSize;
        this.connectionTimeoutMs = connectionTimeoutMs;
        this.timeoutSeconds = timeoutSeconds;
        this.promptIntervalSeconds = promptIntervalSeconds;
        this.bcryptCost = bcryptCost;
        this.maxLoginAttempts = maxLoginAttempts;
        this.lockoutSeconds = lockoutSeconds;
        this.loginCooldownSeconds = loginCooldownSeconds;
        this.registerCooldownSeconds = registerCooldownSeconds;
        this.auditRetentionDays = auditRetentionDays;
        this.auditCleanupIntervalMinutes = auditCleanupIntervalMinutes;
        this.language = language;
        this.loginWorldEnabled = loginWorldEnabled;
        this.loginWorldName = loginWorldName;
        this.loginX = loginX;
        this.loginY = loginY;
        this.loginZ = loginZ;
    }

    public static AuthConfig load(JavaPlugin plugin) {
        File file = new File(plugin.getDataFolder(), "auth.yml");

        if (!file.exists()) {
            plugin.saveResource("auth.yml", false);
        }

        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);

        String host = config.getString("mysql.host", "127.0.0.1");
        int port = config.getInt("mysql.port", 3306);
        String database = config.getString("mysql.database", "minecraft");
        String username = config.getString("mysql.username", "root");
        String password = config.getString("mysql.password", "change_me");
        boolean useSSL = config.getBoolean("mysql.useSSL", false);
        boolean allowPublicKeyRetrieval = config.getBoolean("mysql.allowPublicKeyRetrieval", true);
        int poolSize = Math.max(2, config.getInt("mysql.pool-size", 10));
        int connectionTimeoutMs = Math.max(1000, config.getInt("mysql.connection-timeout-ms", 5000));

        int timeoutSeconds = Math.max(10, config.getInt("auth.timeout-seconds", 60));
        int promptIntervalSeconds = Math.max(1, config.getInt("auth.prompt-interval-seconds", 5));
        int bcryptCost = Math.min(14, Math.max(10, config.getInt("auth.bcrypt-cost", 12)));
        int maxLoginAttempts = Math.max(1, config.getInt("auth.max-login-attempts", 5));
        int lockoutSeconds = Math.max(10, config.getInt("auth.lockout-seconds", 300));
        int loginCooldownSeconds = Math.max(0, config.getInt("auth.login-cooldown-seconds", 1));
        int registerCooldownSeconds = Math.max(0, config.getInt("auth.register-cooldown-seconds", 60));
        int auditRetentionDays = Math.max(0, config.getInt("auth.audit-retention-days", 30));
        int auditCleanupIntervalMinutes = Math.max(10, config.getInt("auth.audit-cleanup-interval-minutes", 360));
        String language = config.getString("auth.language", "zh");
        boolean loginWorldEnabled = config.getBoolean("login-world.enabled", true);
        String loginWorldName = config.getString("login-world.world-name", "PlayerLoginGuard_Void");
        double loginX = config.getDouble("login-world.x", 0.5D);
        double loginY = config.getDouble("login-world.y", 64.0D);
        double loginZ = config.getDouble("login-world.z", 0.5D);

        plugin.getLogger().warning("========================================");
        plugin.getLogger().warning("请配置 MySQL 登录信息：plugins/" + plugin.getName() + "/auth.yml");
        plugin.getLogger().warning("需要填写 mysql.host、port、database、username、password");
        plugin.getLogger().info("当前数据库：" + host + ":" + port + "/" + database + "，用户：" + username);
        if ("change_me".equals(password)) {
            plugin.getLogger().warning("检测到默认密码 change_me，请立即修改！");
        }
        plugin.getLogger().warning("========================================");

        return new AuthConfig(
                host,
                port,
                database,
                username,
                password,
                useSSL,
                allowPublicKeyRetrieval,
                poolSize,
                connectionTimeoutMs,
                timeoutSeconds,
                promptIntervalSeconds,
                bcryptCost,
                maxLoginAttempts,
                lockoutSeconds,
                loginCooldownSeconds,
                registerCooldownSeconds,
                auditRetentionDays,
                auditCleanupIntervalMinutes,
                language,
                loginWorldEnabled,
                loginWorldName,
                loginX,
                loginY,
                loginZ
        );
    }

    public String jdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useSSL=" + useSSL
                + "&allowPublicKeyRetrieval=" + allowPublicKeyRetrieval
                + "&characterEncoding=utf8"
                + "&serverTimezone=Asia/Shanghai"
                + "&connectTimeout=" + connectionTimeoutMs
                + "&socketTimeout=" + connectionTimeoutMs;
    }

    public String serverJdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/"
                + "?useSSL=" + useSSL
                + "&allowPublicKeyRetrieval=" + allowPublicKeyRetrieval
                + "&characterEncoding=utf8"
                + "&serverTimezone=Asia/Shanghai"
                + "&connectTimeout=" + connectionTimeoutMs
                + "&socketTimeout=" + connectionTimeoutMs;
    }

    public String database() {
        return database;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public int poolSize() {
        return poolSize;
    }

    public int connectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    public int timeoutSeconds() {
        return timeoutSeconds;
    }

    public int promptIntervalSeconds() {
        return promptIntervalSeconds;
    }

    public int bcryptCost() {
        return bcryptCost;
    }

    public int maxLoginAttempts() {
        return maxLoginAttempts;
    }

    public int lockoutSeconds() {
        return lockoutSeconds;
    }

    public int loginCooldownSeconds() {
        return loginCooldownSeconds;
    }

    public int registerCooldownSeconds() {
        return registerCooldownSeconds;
    }

    public int auditRetentionDays() {
        return auditRetentionDays;
    }

    public int auditCleanupIntervalMinutes() {
        return auditCleanupIntervalMinutes;
    }

    public String language() {
        return language;
    }

    public boolean loginWorldEnabled() {
        return loginWorldEnabled;
    }

    public String loginWorldName() {
        return loginWorldName;
    }

    public double loginX() {
        return loginX;
    }

    public double loginY() {
        return loginY;
    }

    public double loginZ() {
        return loginZ;
    }
}
