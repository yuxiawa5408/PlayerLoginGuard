package com.plugins.auth;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * ClassName: AuthAdminCommand
 * Package: com.plugins.auth
 * Description: 管理员账户命令执行器，处理状态查询、重置密码、注销、审计和重载。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class AuthAdminCommand implements CommandExecutor, TabCompleter {
    private final AuthManager auth;
    private final Messages messages;

    public AuthAdminCommand(AuthManager auth, Messages messages) {
        this.auth = auth;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(
            CommandSender sender,
            Command command,
            String label,
            String[] args
    ) {
        if (!sender.hasPermission("auth.admin")) {
            messages.send(sender, "auth.no-permission");
            return true;
        }

        if (args.length == 0) {
            messages.send(sender, "admin.usage");
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "status" -> messages.send(sender, "admin.status", "status", auth.status());

            case "reset" -> {
                if (args.length != 3) {
                    messages.send(sender, "admin.reset-usage");
                    return true;
                }

                AccountRecord account = findAccount(sender, args[1]);
                if (account == null) {
                    return true;
                }

                auth.adminResetPassword(account, args[2], sender::sendMessage);
            }

            case "unregister" -> {
                if (args.length != 2) {
                    messages.send(sender, "admin.unregister-usage");
                    return true;
                }

                AccountRecord account = findAccount(sender, args[1]);
                if (account == null) {
                    return true;
                }

                auth.adminUnregister(account, sender::sendMessage);
            }

            case "audit" -> {
                if (args.length > 2) {
                    messages.send(sender, "admin.audit-usage");
                    return true;
                }

                int limit = 10;
                if (args.length == 2) {
                    try {
                        limit = Integer.parseInt(args[1]);
                    } catch (NumberFormatException e) {
                        messages.send(sender, "admin.audit-usage");
                        return true;
                    }
                }

                int finalLimit = Math.max(1, Math.min(50, limit));
                auth.recentAudit(finalLimit, records -> {
                    if (records.isEmpty()) {
                        messages.send(sender, "admin.audit-empty");
                        return;
                    }

                    messages.send(sender, "admin.audit-header", "count", String.valueOf(records.size()));
                    for (AuditRecord record : records) {
                        messages.send(sender, "admin.audit-line",
                                "time", record.time(),
                                "player", record.username(),
                                "action", record.action(),
                                "detail", record.detail() == null ? "-" : record.detail(),
                                "ip", record.ip() == null ? "-" : record.ip()
                        );
                    }
                });
            }

            case "reload" -> {
                auth.reloadMessages();
                messages.send(sender, "admin.reload-success");
            }

            default -> messages.send(sender, "auth.unknown-command");
        }

        return true;
    }

    private AccountRecord findAccount(CommandSender sender, String name) {
        try {
            AccountRecord account = auth.findAccount(name);
            if (account == null) {
                messages.send(sender, "auth.player-not-found", "player", name);
            }
            return account;
        } catch (SQLException e) {
            messages.send(sender, "auth.database-query-failed");
            return null;
        }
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
            for (String sub : List.of("status", "reset", "unregister", "audit", "reload")) {
                if (sub.startsWith(args[0].toLowerCase(Locale.ROOT))) {
                    result.add(sub);
                }
            }
            return result;
        }

        if (args.length == 2
                && (args[0].equalsIgnoreCase("reset")
                || args[0].equalsIgnoreCase("unregister"))) {
            List<String> result = new ArrayList<>();
            for (Player player : Bukkit.getOnlinePlayers()) {
                if (player.getName().toLowerCase(Locale.ROOT)
                        .startsWith(args[1].toLowerCase(Locale.ROOT))) {
                    result.add(player.getName());
                }
            }
            return result;
        }

        return List.of();
    }
}
