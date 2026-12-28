package com.plugins.test;

import com.plugins.auth.AuthAdminCommand;
import com.plugins.auth.AuthCommand;
import com.plugins.auth.AuthConfig;
import com.plugins.auth.AuthListener;
import com.plugins.auth.AuthManager;
import com.plugins.auth.DatabaseManager;
import com.plugins.auth.LegacyChatListener;
import com.plugins.auth.LoginWorldManager;
import com.plugins.auth.Messages;
import com.plugins.auth.PaperChatListener;
import com.plugins.listener.MyListener;
import com.plugins.listener.Speed;
import com.plugins.listener.item;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.ScoreboardManager;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * ClassName: Plugins
 * Package: com.plugins.test
 * Description: 插件主类，负责初始化原有功能、登录账户系统、命令和事件监听器。
 *
 * @Author 雨汐Lur
 * @Create 2026/1/30 15:36
 * @Version 1.0
 */
public final class Plugins extends JavaPlugin {

    public final Logger logger = getLogger();

    private HashMap<UUID, PlayerSettings> playerSettings = new HashMap<>();

    private AuthManager authManager;
    private DatabaseManager databaseManager;
    private ItemClearManager itemClearManager;
    private UpdateChecker updateChecker;

    private class PlayerSettings {
        boolean memoryEnabled = true;
        boolean soundEnabled = true;
        boolean speedEnabled = true;
    }

    @Override
    public void onEnable() {
        // Plugin startup logic
        logger.info("插件已被加载！");
        var pluginManager = Bukkit.getPluginManager();
        pluginManager.registerEvents(new MyListener(this),this);
        pluginManager.registerEvents(new Speed(this),this);
        pluginManager.registerEvents(new item(this),this);

        getCommand("fun").setExecutor(new FunCommand(this));

        itemClearManager = new ItemClearManager(this);
        itemClearManager.start();

        updateChecker = new UpdateChecker(this);
        updateChecker.start();

        var clearLagCommand = getCommand("clearlag");
        if (clearLagCommand != null) {
            ClearLagCommand executor = new ClearLagCommand(itemClearManager);
            clearLagCommand.setExecutor(executor);
            clearLagCommand.setTabCompleter(executor);
        }

        initAuth();

        new BukkitRunnable() {
            public void run() {
                for (Player player : Bukkit.getOnlinePlayers()) {
                    if (isMemoryEnabled(player.getUniqueId())) {
                        updateScoreboard(player);
                    } else {
                        player.setScoreboard(Bukkit.getScoreboardManager().getNewScoreboard());
                    }
                }
            }
        }.runTaskTimer(this, 0, 1);
    }

    private void migrateLegacyConfigs() {
        File newFolder = getDataFolder();
        File legacyFolder = new File(newFolder.getParentFile(), "plugins");

        if (legacyFolder.equals(newFolder)) {
            return;
        }

        if (!newFolder.exists() && !newFolder.mkdirs()) {
            getLogger().warning("无法创建配置目录：" + newFolder.getAbsolutePath());
            return;
        }

        for (String fileName : new String[]{"auth.yml", "messages.yml", "messages_en.yml"}) {
            File oldFile = new File(legacyFolder, fileName);
            File newFile = new File(newFolder, fileName);

            if (!oldFile.isFile() || newFile.exists()) {
                continue;
            }

            try {
                Files.copy(
                        oldFile.toPath(),
                        newFile.toPath(),
                        StandardCopyOption.COPY_ATTRIBUTES
                );
                getLogger().info("已从旧配置目录迁移 " + fileName);
            } catch (IOException e) {
                getLogger().warning("迁移配置失败 " + fileName + ": " + e.getMessage());
            }
        }
    }

    private void initAuth() {
        migrateLegacyConfigs();
        AuthConfig authConfig = AuthConfig.load(this);
        databaseManager = new DatabaseManager(authConfig);

        try {
            databaseManager.connect();
        } catch (Exception e) {
            getLogger().severe("MySQL 连接失败，登录系统无法启动！");
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        Messages messages = new Messages(this, authConfig);
        LoginWorldManager loginWorld = new LoginWorldManager(this, authConfig, databaseManager);

        try {
            loginWorld.initialize();
        } catch (Exception e) {
            getLogger().severe("创建登录虚空世界失败，登录系统无法启动！");
            e.printStackTrace();
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        authManager = new AuthManager(this, authConfig, databaseManager, messages, loginWorld);
        getServer().getPluginManager().registerEvents(
                new AuthListener(this, authManager, messages),
                this
        );

        if (classExists("io.papermc.paper.event.player.AsyncChatEvent")) {
            getServer().getPluginManager().registerEvents(
                    new PaperChatListener(this, authManager, messages),
                    this
            );
        } else {
            getServer().getPluginManager().registerEvents(
                    new LegacyChatListener(this, authManager, messages),
                    this
            );
        }

        AuthCommand authCommand = new AuthCommand(authManager, messages);

        for (String commandName : new String[]{"login", "register", "resetpwd"}) {
            var command = getCommand(commandName);
            if (command != null) {
                command.setExecutor(authCommand);
                command.setTabCompleter(authCommand);
            }
        }

        AuthAdminCommand adminCommand = new AuthAdminCommand(authManager, messages);
        var admin = getCommand("authadmin");
        if (admin != null) {
            admin.setExecutor(adminCommand);
            admin.setTabCompleter(adminCommand);
        }

        authManager.startAuditCleanup();

        // 如果插件被重载，在线玩家不会自动走 PlayerJoinEvent，需要重新冻结。
        authManager.handleExistingPlayers();

        getLogger().info("登录账户系统已启动。");
    }

    private boolean classExists(String className) {
        try {
            Class.forName(className);
            return true;
        } catch (ClassNotFoundException e) {
            return false;
        }
    }

    private void updateScoreboard(Player player) {
        ScoreboardManager manager = Bukkit.getScoreboardManager();
        Scoreboard board = manager.getNewScoreboard();

        Objective obj = board.registerNewObjective("memory", "dummy", "§e§l内存使用率");
        obj.setDisplaySlot(DisplaySlot.SIDEBAR);

        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory() / 1048576;
        long usedMemory = (runtime.totalMemory() - runtime.freeMemory()) / 1048576;
        int usagePercent = (int) ((usedMemory * 100) / maxMemory);

        String color;
        if (usagePercent < 60) {
            color = "§a";
        } else if (usagePercent < 80) {
            color = "§e";
        } else {
            color = "§c";
        }

        obj.getScore("§7================ ").setScore(7);
        obj.getScore("§f最大内存:").setScore(6);
        obj.getScore("  §a" + maxMemory + " MB").setScore(5);
        obj.getScore("§f已用内存:").setScore(4);
        obj.getScore("  " + color + usedMemory + " MB").setScore(3);
        obj.getScore("§f使用率: " + color + usagePercent + "%").setScore(2);
        obj.getScore("§7================").setScore(1);

        player.setScoreboard(board);
    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
        if (updateChecker != null) {
            updateChecker.shutdown();
        }
        if (itemClearManager != null) {
            itemClearManager.shutdown();
        }
        if (authManager != null) {
            authManager.shutdown();
        }
        if (databaseManager != null) {
            databaseManager.close();
        }
        System.out.println("插件已被卸载！");
    }

    private PlayerSettings getPlayerSettings(UUID playerId) {
        if (!playerSettings.containsKey(playerId)) {
            playerSettings.put(playerId, new PlayerSettings());
        }
        return playerSettings.get(playerId);
    }

    public boolean isMemoryEnabled(UUID playerId) {
        return getPlayerSettings(playerId).memoryEnabled;
    }

    public boolean isSoundEnabled(UUID playerId) {
        return getPlayerSettings(playerId).soundEnabled;
    }

    public boolean isSpeedEnabled(UUID playerId) {
        return getPlayerSettings(playerId).speedEnabled;
    }

    public boolean isJoinEnabled() {
        return true;
    }

    public void setMemoryEnabled(UUID playerId, boolean enabled) {
        getPlayerSettings(playerId).memoryEnabled = enabled;
    }

    public void setSoundEnabled(UUID playerId, boolean enabled) {
        getPlayerSettings(playerId).soundEnabled = enabled;
    }

    public void setSpeedEnabled(UUID playerId, boolean enabled) {
        getPlayerSettings(playerId).speedEnabled = enabled;
    }

    public void removePlayerSettings(UUID playerId) {
        playerSettings.remove(playerId);
    }

}
