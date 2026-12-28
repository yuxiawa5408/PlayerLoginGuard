package com.plugins.auth;

import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * ClassName: AuthCommand
 * Package: com.plugins.auth
 * Description: 玩家账户命令执行器，处理 /register、/login 和 /resetpwd。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class AuthCommand implements CommandExecutor, TabCompleter {
    private final AuthManager auth;
    private final Messages messages;

    public AuthCommand(AuthManager auth, Messages messages) {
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
        if (!(sender instanceof Player player)) {
            messages.send(sender, "auth.only-player");
            return true;
        }

        String name = command.getName().toLowerCase(Locale.ROOT);

        switch (name) {
            case "login" -> {
                if (auth.isLoggedIn(player)) {
                    messages.send(player, "login.already");
                    return true;
                }

                if (args.length != 1) {
                    messages.send(player, "login.usage");
                    return true;
                }

                auth.login(player, args[0], message -> player.sendMessage(message));
            }

            case "register" -> {
                if (args.length != 2) {
                    messages.send(player, "register.usage");
                    return true;
                }

                auth.register(player, args[0], args[1], message -> player.sendMessage(message));
            }

            case "resetpwd" -> {
                if (args.length != 3) {
                    messages.send(player, "reset.usage");
                    return true;
                }

                auth.resetPassword(
                        player,
                        args[0],
                        args[1],
                        args[2],
                        message -> player.sendMessage(message)
                );
            }

            default -> {
                return false;
            }
        }

        return true;
    }

    @Override
    public List<String> onTabComplete(
            CommandSender sender,
            Command command,
            String alias,
            String[] args
    ) {
        return Collections.emptyList();
    }
}
