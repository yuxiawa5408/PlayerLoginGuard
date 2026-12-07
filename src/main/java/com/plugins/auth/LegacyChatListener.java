package com.plugins.auth;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * ClassName: LegacyChatListener
 * Package: com.plugins.auth
 * Description: Spigot 兼容聊天监听器，阻止未登录玩家发送聊天消息。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class LegacyChatListener implements Listener {
    private final JavaPlugin plugin;
    private final AuthManager auth;
    private final Messages messages;

    public LegacyChatListener(JavaPlugin plugin, AuthManager auth, Messages messages) {
        this.plugin = plugin;
        this.auth = auth;
        this.messages = messages;
    }

    @EventHandler
    public void onChat(AsyncPlayerChatEvent event) {
        Player player = event.getPlayer();

        if (auth.isLoggedIn(player)) {
            return;
        }

        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () ->
                messages.send(player, "auth.not-logged-in"));
    }
}
