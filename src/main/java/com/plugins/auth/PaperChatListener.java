package com.plugins.auth;

import io.papermc.paper.event.player.AsyncChatEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.plugin.java.JavaPlugin;

public final class PaperChatListener implements Listener {
    private final JavaPlugin plugin;
    private final AuthManager auth;
    private final Messages messages;

    public PaperChatListener(JavaPlugin plugin, AuthManager auth, Messages messages) {
        this.plugin = plugin;
        this.auth = auth;
        this.messages = messages;
    }

    @EventHandler
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();

        if (auth.isLoggedIn(player)) {
            return;
        }

        event.setCancelled(true);
        Bukkit.getScheduler().runTask(plugin, () ->
                messages.send(player, "auth.not-logged-in"));
    }
}
