package com.plugins.test;

import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ClassName: ClearLagCommand
 * Package: com.plugins.test
 * Description: /clearlag 命令，管理员可立即清理掉落物、查看状态和修改自动清理间隔。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/28 23:40
 * @Version 1.0
 */
public final class ClearLagCommand implements CommandExecutor, TabCompleter {
    private final ItemClearManager manager;

    public ClearLagCommand(ItemClearManager manager) {
        this.manager = manager;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!sender.hasPermission("auth.admin")) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用这个命令");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("status")) {
            long remaining = Math.max(0L, manager.nextCleanupAt() - System.currentTimeMillis());
            String next = remaining <= 0L
                    ? "即将清理"
                    : "约 " + ((remaining + 59_999L) / 60_000L) + " 分钟后";

            sender.sendMessage(ChatColor.GOLD + "===== 全服掉落物清理 =====");
            sender.sendMessage(ChatColor.YELLOW + "当前间隔: "
                    + ChatColor.GREEN + manager.intervalMinutes() + " 分钟");
            sender.sendMessage(ChatColor.YELLOW + "下次清理: " + ChatColor.GREEN + next);
            sender.sendMessage(ChatColor.YELLOW + "可用命令:");
            sender.sendMessage(ChatColor.GRAY + "/clearlag now");
            sender.sendMessage(ChatColor.GRAY + "/clearlag interval <分钟>");
            return true;
        }

        if (args[0].equalsIgnoreCase("now")) {
            if (args.length != 1) {
                sender.sendMessage(ChatColor.RED + "用法: /clearlag now");
                return true;
            }

            int count = manager.clearAll();
            sender.sendMessage(ChatColor.GREEN + "已清理全服掉落物，共 " + count + " 个");
            return true;
        }

        if (args[0].equalsIgnoreCase("interval")) {
            if (args.length != 2) {
                sender.sendMessage(ChatColor.RED + "用法: /clearlag interval <分钟>");
                return true;
            }

            int minutes;
            try {
                minutes = Integer.parseInt(args[1]);
            } catch (NumberFormatException e) {
                sender.sendMessage(ChatColor.RED + "间隔必须是整数分钟");
                return true;
            }

            if (minutes < ItemClearManager.MIN_INTERVAL_MINUTES
                    || minutes > ItemClearManager.MAX_INTERVAL_MINUTES) {
                sender.sendMessage(ChatColor.RED + "间隔必须在 "
                        + ItemClearManager.MIN_INTERVAL_MINUTES + " 到 "
                        + ItemClearManager.MAX_INTERVAL_MINUTES + " 分钟之间");
                return true;
            }

            int value = manager.setIntervalMinutes(minutes);
            sender.sendMessage(ChatColor.GREEN + "全服掉落物清理间隔已设置为 "
                    + value + " 分钟，并已保存");
            return true;
        }

        sender.sendMessage(ChatColor.RED + "用法: /clearlag <status|now|interval <分钟>>");
        return true;
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {
        if (!sender.hasPermission("auth.admin")) {
            return List.of();
        }

        if (args.length == 1) {
            List<String> result = new ArrayList<>();
            for (String sub : List.of("status", "now", "interval")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    result.add(sub);
                }
            }
            return result;
        }

        if (args.length == 2 && args[0].equalsIgnoreCase("interval")) {
            return List.of("15");
        }

        return List.of();
    }
}
