package com.plugins.test;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Item;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;

/**
 * ClassName: ItemClearManager
 * Package: com.plugins.test
 * Description: 定时清理全服掉落的物品实体，管理员可修改清理间隔。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/28 23:40
 * @Version 1.0
 */
public final class ItemClearManager {
    public static final int DEFAULT_INTERVAL_MINUTES = 15;
    public static final int MIN_INTERVAL_MINUTES = 1;
    public static final int MAX_INTERVAL_MINUTES = 1440;

    private final JavaPlugin plugin;
    private volatile int intervalMinutes;
    private volatile long nextCleanupAt;
    private BukkitTask task;

    public ItemClearManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        plugin.saveDefaultConfig();
        intervalMinutes = clamp(plugin.getConfig().getInt(
                "item-clear.interval-minutes",
                DEFAULT_INTERVAL_MINUTES
        ));
        schedule();
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void schedule() {
        if (task != null) {
            task.cancel();
        }

        long intervalTicks = intervalMinutes * 60L * 20L;
        nextCleanupAt = System.currentTimeMillis() + intervalMinutes * 60_000L;
        task = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::scheduledCleanup,
                intervalTicks,
                intervalTicks
        );

        plugin.getLogger().info("全服掉落物清理已启动，间隔 " + intervalMinutes + " 分钟");
    }

    private void scheduledCleanup() {
        int count = clearAll();
        nextCleanupAt = System.currentTimeMillis() + intervalMinutes * 60_000L;
        plugin.getLogger().info("定时清理全服掉落物完成，共 " + count + " 个");
    }

    /**
     * 立即清理所有已加载世界中的掉落物，并返回清理数量。
     */
    public int clearAll() {
        int count = 0;

        for (World world : Bukkit.getWorlds()) {
            for (Item item : new ArrayList<>(world.getEntitiesByClass(Item.class))) {
                if (item.isValid()) {
                    item.remove();
                    count++;
                }
            }
        }

        return count;
    }

    public int intervalMinutes() {
        return intervalMinutes;
    }

    public long nextCleanupAt() {
        return nextCleanupAt;
    }

    public int setIntervalMinutes(int minutes) {
        int value = clamp(minutes);
        intervalMinutes = value;

        plugin.getConfig().set("item-clear.interval-minutes", value);
        plugin.saveConfig();
        schedule();

        return value;
    }

    public static int clamp(int minutes) {
        return Math.max(MIN_INTERVAL_MINUTES, Math.min(MAX_INTERVAL_MINUTES, minutes));
    }
}
