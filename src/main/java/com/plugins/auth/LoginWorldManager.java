package com.plugins.auth;

import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.WorldCreator;
import org.bukkit.WorldType;
import org.bukkit.entity.Player;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.ChunkGenerator.BiomeGrid;
import org.bukkit.generator.ChunkGenerator.ChunkData;
import org.bukkit.plugin.java.JavaPlugin;

import java.sql.SQLException;
import java.util.Random;
import java.util.UUID;

/**
 * ClassName: LoginWorldManager
 * Package: com.plugins.auth
 * Description: 登录虚空世界管理类，负责创建空世界、传送和保存玩家最后游玩位置。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/8 22:20
 * @Version 1.0
 */
public final class LoginWorldManager {
    private final JavaPlugin plugin;
    private final AuthConfig config;
    private final DatabaseManager database;

    private World loginWorld;

    public LoginWorldManager(JavaPlugin plugin, AuthConfig config, DatabaseManager database) {
        this.plugin = plugin;
        this.config = config;
        this.database = database;
    }

    public void initialize() {
        if (!config.loginWorldEnabled()) {
            return;
        }

        World world = Bukkit.getWorld(config.loginWorldName());
        if (world == null) {
            world = new WorldCreator(config.loginWorldName())
                    .generator(new EmptyChunkGenerator())
                    .generateStructures(false)
                    .environment(World.Environment.NORMAL)
                    .type(WorldType.NORMAL)
                    .createWorld();
        }

        if (world == null) {
            throw new IllegalStateException("无法创建登录虚空世界: " + config.loginWorldName());
        }

        loginWorld = world;
        loginWorld.setDifficulty(Difficulty.PEACEFUL);
        loginWorld.setSpawnLocation(
                (int) Math.floor(config.loginX()),
                (int) Math.floor(config.loginY()),
                (int) Math.floor(config.loginZ())
        );
        setBooleanRule(loginWorld, false, "doMobSpawning", "spawn_mobs", "spawnMobs");
        setBooleanRule(loginWorld, false, "doWeatherCycle", "advance_weather", "advanceWeather");
        setBooleanRule(loginWorld, false, "doDaylightCycle", "advance_time", "advanceTime");
        setBooleanRule(loginWorld, false, "doFireTick", "do_fire_tick", "fire_tick");
        setBooleanRule(loginWorld, true, "keepInventory", "keep_inventory");
        loginWorld.setSpawnFlags(false, false);
        loginWorld.setStorm(false);
        loginWorld.setThundering(false);
        loginWorld.setTime(6000);
        loginWorld.setAutoSave(false);
        loginWorld.setKeepSpawnInMemory(true);
        ensureSafePlatform();

        plugin.getLogger().info("登录虚空世界已就绪: " + loginWorld.getName());
    }

    public boolean isEnabled() {
        return loginWorld != null;
    }

    public World loginWorld() {
        return loginWorld;
    }

    public boolean isVoidWorld(World world) {
        return world != null && loginWorld != null && world.getName().equals(loginWorld.getName());
    }

    public boolean isInVoid(Player player) {
        return isVoidWorld(player.getWorld());
    }

    public Location voidLocation() {
        if (loginWorld == null) {
            return null;
        }
        return new Location(
                loginWorld,
                config.loginX(),
                config.loginY(),
                config.loginZ()
        );
    }

    public boolean teleportToVoid(Player player) {
        Location location = voidLocation();
        if (location == null) {
            return false;
        }
        return player.teleport(location);
    }

    public Location returnLocation(Player player, SavedLocation saved) {
        if (saved != null) {
            World world = Bukkit.getWorld(saved.world());
            if (world != null && !isVoidWorld(world)) {
                return new Location(
                        world,
                        saved.x(),
                        saved.y(),
                        saved.z(),
                        saved.yaw(),
                        saved.pitch()
                );
            }
        }

        if (!isInVoid(player)) {
            return player.getLocation().clone();
        }

        World mainWorld = Bukkit.getWorlds().isEmpty()
                ? null
                : Bukkit.getWorlds().get(0);

        return mainWorld == null ? null : mainWorld.getSpawnLocation();
    }

    public void saveLocation(Player player) {
        if (isInVoid(player)) {
            return;
        }

        Location location = player.getLocation().clone();
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                database.saveLastLocation(
                        player.getUniqueId(),
                        new SavedLocation(
                                location.getWorld().getName(),
                                location.getX(),
                                location.getY(),
                                location.getZ(),
                                location.getYaw(),
                                location.getPitch()
                        )
                );
            } catch (SQLException e) {
                plugin.getLogger().warning("保存最后位置失败: " + e.getMessage());
            }
        });
    }

    public void saveLocation(UUID uuid, Location location) {
        if (location == null || location.getWorld() == null || isVoidWorld(location.getWorld())) {
            return;
        }

        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            try {
                database.saveLastLocation(
                        uuid,
                        new SavedLocation(
                                location.getWorld().getName(),
                                location.getX(),
                                location.getY(),
                                location.getZ(),
                                location.getYaw(),
                                location.getPitch()
                        )
                );
            } catch (SQLException e) {
                plugin.getLogger().warning("保存最后位置失败: " + e.getMessage());
            }
        });
    }

    /**
     * 26.1 起 Spigot 的 GameRule 常量名改成了 Mojang 名称，例如
     * DO_MOB_SPAWNING 变成 SPAWN_MOBS。按 GameRule.getName() 查找，
     * 同时兼容 Paper 1.21.x 和 Spigot/Paper 26.x。
     */
    private void setBooleanRule(World world, boolean value, String... aliases) {
        for (GameRule<?> rule : GameRule.values()) {
            String name = normalizeRuleName(rule.getName());
            for (String alias : aliases) {
                if (!name.equals(normalizeRuleName(alias))) {
                    continue;
                }

                if (rule.getType() == Boolean.class) {
                    @SuppressWarnings("unchecked")
                    GameRule<Boolean> booleanRule = (GameRule<Boolean>) rule;
                    world.setGameRule(booleanRule, value);
                }
                return;
            }
        }
    }

    private static String normalizeRuleName(String name) {
        return name.replace("_", "").toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * Essentials 的 teleport-safety 会拒绝传送到没有方块的位置。
     * 在出生点下方放一圈隐形屏障，既保持视觉上的虚空，又让传送判定为安全。
     */
    private void ensureSafePlatform() {
        int centerX = (int) Math.floor(config.loginX());
        int centerY = (int) Math.floor(config.loginY()) - 1;
        int centerZ = (int) Math.floor(config.loginZ());

        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Block block = loginWorld.getBlockAt(
                        centerX + dx,
                        centerY,
                        centerZ + dz
                );
                if (block.getType() != Material.BARRIER) {
                    block.setType(Material.BARRIER, false);
                }
            }
        }
    }

    private static final class EmptyChunkGenerator extends ChunkGenerator {
        @Override
        public ChunkData generateChunkData(
                World world,
                Random random,
                int chunkX,
                int chunkZ,
                BiomeGrid biome
        ) {
            return createChunkData(world);
        }
    }
}
