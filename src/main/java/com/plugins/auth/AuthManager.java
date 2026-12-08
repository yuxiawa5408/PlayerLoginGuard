package com.plugins.auth;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.util.Vector;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;
import org.mindrot.jbcrypt.BCrypt;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * ClassName: AuthManager
 * Package: com.plugins.auth
 * Description: 登录状态管理核心，负责注册、登录、重置密码、冻结、提示、限流和审计。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class AuthManager {
    private final JavaPlugin plugin;
    private final AuthConfig config;
    private final DatabaseManager database;
    private final Messages messages;
    private final LoginWorldManager loginWorld;

    private final Map<UUID, AccountRecord> accounts = new ConcurrentHashMap<>();
    private final Set<UUID> loggedIn = ConcurrentHashMap.newKeySet();
    private final Map<UUID, Tasks> tasks = new ConcurrentHashMap<>();
    private final Map<UUID, PlayerSnapshot> snapshots = new ConcurrentHashMap<>();
    private final Map<UUID, Location> freezeLocations = new ConcurrentHashMap<>();
    private final Map<UUID, Location> returnLocations = new ConcurrentHashMap<>();
    private final Map<UUID, SavedLocation> savedLocations = new ConcurrentHashMap<>();
    private final Map<UUID, LoginAttemptState> loginAttempts = new ConcurrentHashMap<>();
    private final Map<UUID, Long> loginCooldowns = new ConcurrentHashMap<>();
    private final Map<UUID, Long> registerCooldowns = new ConcurrentHashMap<>();
    private final Map<String, Long> ipRegisterCooldowns = new ConcurrentHashMap<>();
    private BukkitTask auditCleanupTask;

    public AuthManager(
            JavaPlugin plugin,
            AuthConfig config,
            DatabaseManager database,
            Messages messages,
            LoginWorldManager loginWorld
    ) {
        this.plugin = plugin;
        this.config = config;
        this.database = database;
        this.messages = messages;
        this.loginWorld = loginWorld;
    }

    public void preload(UUID uuid) throws SQLException {
        AccountRecord account = database.load(uuid);

        if (account == null) {
            accounts.remove(uuid);
        } else {
            accounts.put(uuid, account);
        }

        SavedLocation saved = database.loadLastLocation(uuid);
        if (saved == null) {
            savedLocations.remove(uuid);
        } else {
            savedLocations.put(uuid, saved);
        }
    }

    public boolean isRegistered(UUID uuid) {
        return accounts.containsKey(uuid);
    }

    public boolean isLoggedIn(Player player) {
        return loggedIn.contains(player.getUniqueId());
    }

    public boolean isLoginWorld(Location location) {
        return location != null && loginWorld.isVoidWorld(location.getWorld());
    }

    public void handleJoin(Player player) {
        UUID uuid = player.getUniqueId();
        loggedIn.remove(uuid);
        removeLegacyAuthBook(player);

        snapshots.computeIfAbsent(uuid, ignored -> new PlayerSnapshot(
                player.getWalkSpeed(),
                player.getFlySpeed(),
                player.getAllowFlight(),
                player.isInvulnerable()
        ));

        Location returnLocation = loginWorld.returnLocation(player, savedLocations.get(uuid));
        if (returnLocation != null) {
            returnLocations.put(uuid, returnLocation);
        }

        if (loginWorld.isEnabled() && !loginWorld.teleportToVoid(player)) {
            plugin.getLogger().warning("无法将玩家 " + player.getName() + " 传送到登录虚空世界");
        }

        player.setInvulnerable(true);
        player.setGravity(false);
        player.setWalkSpeed(0.0F);
        player.setFlySpeed(0.0F);
        player.setFlying(false);
        player.setAllowFlight(false);
        player.setSprinting(false);
        player.setVelocity(new Vector(0, 0, 0));
        player.setFallDistance(0.0F);
        freezeLocations.put(uuid, player.getLocation().clone());

        showLoginTitle(player);
        sendPrompt(player);
        startTasks(player);
    }

    /**
     * 插件重载后，在线玩家也必须重新进入登录流程，不能因为重载绕过认证。
     */
    public void handleExistingPlayers() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            try {
                preload(player.getUniqueId());
            } catch (SQLException e) {
                plugin.getLogger().warning("重载后读取玩家账户失败 "
                        + player.getName() + ": " + e.getMessage());
            }
            handleJoin(player);
        }
    }

    private void startTasks(Player player) {
        UUID uuid = player.getUniqueId();
        cancelTasks(uuid);

        long promptTicks = Math.max(20L, config.promptIntervalSeconds() * 20L);
        long timeoutTicks = Math.max(20L, config.timeoutSeconds() * 20L);

        BukkitTask promptTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || isLoggedIn(player)) {
                return;
            }
            sendPrompt(player);
        }, 0L, promptTicks);

        BukkitTask timeoutTask = Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline() && !isLoggedIn(player)) {
                player.kickPlayer(messages.get(
                        "auth.timeout-kick",
                        "seconds", String.valueOf(config.timeoutSeconds())
                ));
            }
        }, timeoutTicks);

        BukkitTask freezeTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (!player.isOnline() || isLoggedIn(player)) {
                return;
            }

            Location lock = freezeLocations.get(uuid);
            if (lock != null) {
                player.setVelocity(new Vector(0, 0, 0));
                player.teleport(lock);
            }
        }, 0L, 1L);

        tasks.put(uuid, new Tasks(promptTask, timeoutTask, freezeTask));
    }

    private void sendPrompt(Player player) {
        boolean registered = accounts.containsKey(player.getUniqueId());

        messages.send(player, "prompt.header");
        messages.send(
                player,
                registered ? "prompt.registered-title" : "prompt.unregistered-title"
        );

        if (registered) {
            messages.send(player, "prompt.login");
            messages.send(player, "prompt.reset");
        } else {
            messages.send(player, "prompt.register");
            messages.send(player, "prompt.login");
        }

        messages.send(player, "prompt.timeout", "seconds", String.valueOf(config.timeoutSeconds()));
        messages.send(player, "prompt.footer");
    }

    private void showLoginTitle(Player player) {
        boolean registered = accounts.containsKey(player.getUniqueId());
        String title = messages.get(
                registered ? "title.registered" : "title.unregistered"
        );
        String subtitle = messages.get(
                registered ? "title.registered-subtitle" : "title.unregistered-subtitle"
        );

        // 登录前一直显示，只有状态变化时才替换。
        player.sendTitle(title, subtitle, 0, 20 * 60 * 60, 0);
    }

    private void showSuccessTitle(Player player) {
        player.sendTitle(
                messages.get("title.login-success"),
                messages.get("title.login-success-subtitle"),
                0,
                40,
                10
        );

        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            if (player.isOnline()) {
                player.resetTitle();
            }
        }, 50L);
    }

    public void register(Player player, String password, String confirm, Consumer<String> callback) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        if (loggedIn.contains(uuid)) {
            callback.accept(messages.get("login.already"));
            return;
        }

        if (accounts.containsKey(uuid)) {
            callback.accept(messages.get("register.already"));
            return;
        }

        if (!password.equals(confirm)) {
            callback.accept(messages.get("register.mismatch"));
            return;
        }

        if (password.length() < 6 || password.length() > 64) {
            callback.accept(messages.get("register.too-short"));
            return;
        }

        Long uuidCooldown = registerCooldowns.get(uuid);
        if (uuidCooldown != null && uuidCooldown > now) {
            callback.accept(messages.get(
                    "register.cooldown",
                    "seconds", String.valueOf(secondsLeft(uuidCooldown, now))
            ));
            return;
        }

        String ip = player.getAddress() == null
                ? "unknown"
                : player.getAddress().getAddress().getHostAddress();
        Long ipCooldown = ipRegisterCooldowns.get(ip);
        if (ipCooldown != null && ipCooldown > now) {
            callback.accept(messages.get(
                    "register.ip-cooldown",
                    "seconds", String.valueOf(secondsLeft(ipCooldown, now))
            ));
            return;
        }

        String username = player.getName();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String message;
            String auditDetail;
            boolean success = false;

            try {
                String hash = BCrypt.hashpw(password, BCrypt.gensalt(config.bcryptCost()));
                success = database.register(uuid, username, hash);

                if (success) {
                    accounts.put(uuid, new AccountRecord(uuid, username, hash));
                    message = messages.get("register.success");
                    auditDetail = "success";
                } else {
                    message = messages.get("register.duplicate");
                    auditDetail = "duplicate";
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("注册失败: " + e.getMessage());
                message = messages.get("register.failed");
                auditDetail = "failed";
            }

            audit(uuid, username, "REGISTER", auditDetail, ip);
            boolean finalSuccess = success;
            String finalMessage = message;

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (finalSuccess) {
                    long until = System.currentTimeMillis() + config.registerCooldownSeconds() * 1000L;
                    registerCooldowns.put(uuid, until);
                    ipRegisterCooldowns.put(ip, until);

                    // 注册成功不自动登录：刷新 60 秒倒计时，并把大字切换成登录提示。
                    startTasks(player);
                    showLoginTitle(player);
                }
                callback.accept(finalMessage);
            });
        });
    }

    public void login(Player player, String password, Consumer<String> callback) {
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();

        if (loggedIn.contains(uuid)) {
            callback.accept(messages.get("login.already"));
            return;
        }

        Long cooldown = loginCooldowns.get(uuid);
        if (cooldown != null && cooldown > now) {
            callback.accept(messages.get(
                    "login.cooldown",
                    "seconds", String.valueOf(secondsLeft(cooldown, now))
            ));
            return;
        }

        LoginAttemptState state = loginAttempts.computeIfAbsent(uuid, ignored -> new LoginAttemptState());
        if (state.lockedUntil > now) {
            callback.accept(messages.get(
                    "login.locked",
                    "seconds", String.valueOf(secondsLeft(state.lockedUntil, now))
            ));
            return;
        }

        AccountRecord account = accounts.get(uuid);

        if (account == null) {
            callback.accept(messages.get("login.no-account"));
            return;
        }

        loginCooldowns.put(uuid, now + config.loginCooldownSeconds() * 1000L);

        String username = player.getName();
        String ip = player.getAddress() == null
                ? "unknown"
                : player.getAddress().getAddress().getHostAddress();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            boolean ok = BCrypt.checkpw(password, account.passwordHash());

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (ok) {
                    loginAttempts.remove(uuid);
                    loginCooldowns.remove(uuid);
                    completeLogin(player);
                    audit(uuid, username, "LOGIN", "success", ip);
                    callback.accept(messages.get("login.success"));
                    return;
                }

                state.failures++;
                audit(uuid, username, "LOGIN", "wrong-password", ip);

                if (state.failures >= config.maxLoginAttempts()) {
                    state.failures = 0;
                    state.lockedUntil = System.currentTimeMillis() + config.lockoutSeconds() * 1000L;
                    plugin.getLogger().warning("玩家 " + username
                            + " 登录失败次数过多，已锁定 " + config.lockoutSeconds() + " 秒");
                    audit(uuid, username, "LOGIN", "locked", ip);
                    callback.accept(messages.get(
                            "login.locked",
                            "seconds", String.valueOf(config.lockoutSeconds())
                    ));
                } else {
                    int remaining = config.maxLoginAttempts() - state.failures;
                    callback.accept(messages.get(
                            "login.remaining",
                            "remaining", String.valueOf(remaining)
                    ));
                }
            });
        });
    }

    private void completeLogin(Player player) {
        UUID uuid = player.getUniqueId();

        loggedIn.add(uuid);
        cancelTasks(uuid);
        freezeLocations.remove(uuid);
        removeLegacyAuthBook(player);

        Location returnLocation = returnLocations.remove(uuid);
        if (returnLocation == null) {
            returnLocation = loginWorld.returnLocation(player, savedLocations.get(uuid));
        }

        if (returnLocation != null && !player.teleport(returnLocation)) {
            plugin.getLogger().warning("无法将玩家 " + player.getName() + " 传送回最后位置");
            if (!Bukkit.getWorlds().isEmpty()) {
                player.teleport(Bukkit.getWorlds().get(0).getSpawnLocation());
            }
        }

        restorePlayerState(player);

        if (returnLocation != null) {
            loginWorld.saveLocation(uuid, returnLocation);
        }

        showSuccessTitle(player);

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                database.updateLastLogin(uuid);
            } catch (SQLException e) {
                plugin.getLogger().warning("更新最后登录时间失败: " + e.getMessage());
            }
        });
    }

    /**
     * 清理旧版本“账户操作书”，避免旧物品继续停留在玩家背包里。
     */
    private void removeLegacyAuthBook(Player player) {
        ItemStack[] contents = player.getInventory().getContents();

        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];

            if (item == null || item.getType() != Material.WRITABLE_BOOK) {
                continue;
            }

            ItemMeta meta = item.getItemMeta();
            if (meta != null
                    && meta.hasDisplayName()
                    && ChatColor.stripColor(meta.getDisplayName()).contains("账户操作书")) {
                player.getInventory().setItem(i, null);
            }
        }
    }

    private void restorePlayerState(Player player) {
        PlayerSnapshot snapshot = snapshots.remove(player.getUniqueId());
        boolean canFly = player.getGameMode() == GameMode.CREATIVE
                || player.getGameMode() == GameMode.SPECTATOR;

        if (snapshot == null) {
            player.setInvulnerable(player.getGameMode() == GameMode.SPECTATOR);
            player.setGravity(true);
            player.setWalkSpeed(0.2F);
            player.setFlySpeed(0.1F);
            player.setFlying(false);
            player.setAllowFlight(canFly);
            player.setFallDistance(0.0F);
            player.setNoDamageTicks(0);
            return;
        }

        float walkSpeed = snapshot.walkSpeed();
        float flySpeed = snapshot.flySpeed();

        if (walkSpeed <= 0.0F) {
            walkSpeed = 0.2F;
            plugin.getLogger().warning("玩家 " + player.getName()
                    + " 登录时行走速度为 0，已恢复为默认值");
        }

        if (flySpeed <= 0.0F) {
            flySpeed = 0.1F;
        }

        // 创造模式本身就有伤害免疫，不能把 invulnerable 标志也保留下来。
        // 否则玩家从创造切回生存后仍然永久无敌，摔落伤害会消失。
        player.setInvulnerable(player.getGameMode() == GameMode.SPECTATOR);
        player.setGravity(true);
        player.setWalkSpeed(walkSpeed);
        player.setFlySpeed(flySpeed);
        player.setFlying(false);
        player.setAllowFlight(snapshot.allowFlight() || canFly);
        player.setFallDistance(0.0F);
        player.setNoDamageTicks(0);
    }

    public void resetPassword(
            Player player,
            String target,
            String oldPassword,
            String newPassword,
            Consumer<String> callback
    ) {
        UUID uuid = player.getUniqueId();

        if (!loggedIn.contains(uuid)) {
            callback.accept(messages.get("reset.not-logged-in"));
            return;
        }

        boolean self = target.equalsIgnoreCase(player.getName())
                || target.equalsIgnoreCase(player.getUniqueId().toString());

        if (!self) {
            callback.accept(messages.get("reset.only-self"));
            return;
        }

        if (newPassword.length() < 6 || newPassword.length() > 64) {
            callback.accept(messages.get("reset.too-short"));
            return;
        }

        AccountRecord account = accounts.get(uuid);

        if (account == null) {
            callback.accept(messages.get("reset.no-account"));
            return;
        }

        String username = player.getName();
        String ip = player.getAddress() == null
                ? "unknown"
                : player.getAddress().getAddress().getHostAddress();

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String message;
            String auditDetail;
            boolean resetSuccess = false;

            try {
                if (!BCrypt.checkpw(oldPassword, account.passwordHash())) {
                    message = messages.get("reset.old-wrong");
                    auditDetail = "old-password-wrong";
                } else {
                    String newHash = BCrypt.hashpw(newPassword, BCrypt.gensalt(config.bcryptCost()));
                    database.updatePassword(uuid, newHash);
                    accounts.put(uuid, new AccountRecord(uuid, account.username(), newHash));
                    message = messages.get("reset.success");
                    auditDetail = "success";
                    resetSuccess = true;
                }
            } catch (SQLException e) {
                plugin.getLogger().severe("重置密码失败: " + e.getMessage());
                message = messages.get("reset.failed");
                auditDetail = "failed";
            }

            audit(uuid, username, "RESET_PASSWORD", auditDetail, ip);
            boolean finalResetSuccess = resetSuccess;
            String finalMessage = message;

            Bukkit.getScheduler().runTask(plugin, () -> {
                if (finalResetSuccess) {
                    handleJoin(player);
                }
                callback.accept(finalMessage);
            });
        });
    }

    public AccountRecord findAccount(String name) throws SQLException {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            AccountRecord cached = accounts.get(online.getUniqueId());
            if (cached != null) {
                return cached;
            }
        }

        return database.loadByName(name);
    }

    public void adminResetPassword(AccountRecord account, String newPassword, Consumer<String> callback) {
        if (newPassword.length() < 6 || newPassword.length() > 64) {
            callback.accept(messages.get("reset.too-short"));
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String message;
            boolean success = false;

            try {
                String newHash = BCrypt.hashpw(newPassword, BCrypt.gensalt(config.bcryptCost()));
                database.updatePassword(account.uuid(), newHash);
                accounts.put(account.uuid(), new AccountRecord(
                        account.uuid(),
                        account.username(),
                        newHash
                ));
                message = messages.get("admin.reset-success", "player", account.username());
                success = true;
            } catch (SQLException e) {
                plugin.getLogger().severe("管理员重置密码失败: " + e.getMessage());
                message = messages.get("reset.failed");
            }

            audit(
                    account.uuid(),
                    account.username(),
                    "ADMIN_RESET_PASSWORD",
                    success ? "success" : "failed",
                    null
            );

            String finalMessage = message;
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(account.uuid());
                if (online != null) {
                    handleJoin(online);
                }
                callback.accept(finalMessage);
            });
        });
    }

    public void adminUnregister(AccountRecord account, Consumer<String> callback) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            String message;
            boolean success = false;

            try {
                database.deleteAccount(account.uuid());
                accounts.remove(account.uuid());
                message = messages.get("admin.unregister-success", "player", account.username());
                success = true;
            } catch (SQLException e) {
                plugin.getLogger().severe("管理员注销账号失败: " + e.getMessage());
                message = messages.get("reset.failed");
            }

            audit(
                    account.uuid(),
                    account.username(),
                    "ADMIN_UNREGISTER",
                    success ? "success" : "failed",
                    null
            );

            String finalMessage = message;
            Bukkit.getScheduler().runTask(plugin, () -> {
                Player online = Bukkit.getPlayer(account.uuid());
                if (online != null) {
                    handleJoin(online);
                }
                callback.accept(finalMessage);
            });
        });
    }

    private void audit(UUID uuid, String username, String action, String detail, String ip) {
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                database.logAudit(uuid, username, action, detail, ip);
            } catch (SQLException e) {
                plugin.getLogger().warning("写入审计日志失败: " + e.getMessage());
            }
        });
    }

    public void recentAudit(int limit, Consumer<List<AuditRecord>> callback) {
        int safeLimit = Math.max(1, Math.min(50, limit));

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            List<AuditRecord> result;
            try {
                result = database.recentAudit(safeLimit);
            } catch (SQLException e) {
                plugin.getLogger().warning("读取审计日志失败: " + e.getMessage());
                result = List.of();
            }

            List<AuditRecord> finalResult = result;
            Bukkit.getScheduler().runTask(plugin, () -> callback.accept(finalResult));
        });
    }

    public void startAuditCleanup() {
        if (config.auditRetentionDays() <= 0) {
            return;
        }

        long periodTicks = Math.max(10L, config.auditCleanupIntervalMinutes()) * 60L * 20L;
        long initialTicks = 60L * 20L;

        auditCleanupTask = Bukkit.getScheduler().runTaskTimerAsynchronously(plugin, () -> {
            try {
                int deleted = database.deleteOldAudit(config.auditRetentionDays());
                if (deleted > 0) {
                    plugin.getLogger().info("已清理 " + deleted + " 条过期审计日志");
                }
            } catch (SQLException e) {
                plugin.getLogger().warning("清理审计日志失败: " + e.getMessage());
            }
        }, initialTicks, periodTicks);
    }

    public void reloadMessages() {
        messages.reload();
    }

    public String status() {
        String schema;
        try {
            schema = "v" + database.schemaVersion();
        } catch (SQLException e) {
            schema = "unknown";
        }

        return "在线玩家=" + Bukkit.getOnlinePlayers().size()
                + ", 已登录=" + loggedIn.size()
                + ", schema=" + schema
                + ", 数据库连接池[" + database.poolStatus() + "]";
    }

    public void handleQuit(Player player) {
        UUID uuid = player.getUniqueId();

        if (loggedIn.contains(uuid)) {
            loginWorld.saveLocation(player);
        }

        cancelTasks(uuid);
        loggedIn.remove(uuid);
        accounts.remove(uuid);
        snapshots.remove(uuid);
        freezeLocations.remove(uuid);
        returnLocations.remove(uuid);
        savedLocations.remove(uuid);
        loginCooldowns.remove(uuid);
    }

    public void shutdown() {
        if (auditCleanupTask != null) {
            auditCleanupTask.cancel();
            auditCleanupTask = null;
        }

        for (UUID uuid : List.copyOf(tasks.keySet())) {
            cancelTasks(uuid);
        }

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (loggedIn.contains(player.getUniqueId())) {
                loginWorld.saveLocation(player);
            } else {
                restorePlayerState(player);
            }
        }

        loggedIn.clear();
        accounts.clear();
        snapshots.clear();
        freezeLocations.clear();
        returnLocations.clear();
        savedLocations.clear();
        loginAttempts.clear();
        loginCooldowns.clear();
        registerCooldowns.clear();
        ipRegisterCooldowns.clear();
    }

    private void cancelTasks(UUID uuid) {
        Tasks task = tasks.remove(uuid);

        if (task != null) {
            task.promptTask().cancel();
            task.timeoutTask().cancel();
            task.freezeTask().cancel();
        }
    }

    private static long secondsLeft(long until, long now) {
        return Math.max(1L, (until - now + 999L) / 1000L);
    }

    private record Tasks(
            BukkitTask promptTask,
            BukkitTask timeoutTask,
            BukkitTask freezeTask
    ) {
    }

    private record PlayerSnapshot(
            float walkSpeed,
            float flySpeed,
            boolean allowFlight,
            boolean invulnerable
    ) {
    }

    private static final class LoginAttemptState {
        private int failures;
        private long lockedUntil;
    }
}
