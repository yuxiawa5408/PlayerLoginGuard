package com.plugins.auth;

import org.bukkit.ChatColor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * ClassName: Messages
 * Package: com.plugins.auth
 * Description: 提示消息管理类，负责加载 messages.yml 和 messages_en.yml 并替换占位符。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public final class Messages {
    private final JavaPlugin plugin;
    private final File file;
    private final String resourceName;
    private YamlConfiguration config;
    private YamlConfiguration defaults;

    public Messages(JavaPlugin plugin, AuthConfig authConfig) {
        this.plugin = plugin;

        String language = authConfig.language().toLowerCase(Locale.ROOT);
        String resource = language.equals("zh") || language.equals("zh_cn")
                ? "messages.yml"
                : "messages_" + language + ".yml";

        try (InputStream ignored = plugin.getResource(resource)) {
            if (ignored == null) {
                resource = "messages.yml";
            }
        } catch (Exception e) {
            resource = "messages.yml";
        }

        this.resourceName = resource;
        this.file = new File(plugin.getDataFolder(), resource);

        if (!file.exists()) {
            plugin.saveResource(resource, false);
        }

        reload();
    }

    public void reload() {
        YamlConfiguration loaded = YamlConfiguration.loadConfiguration(file);

        try (InputStream stream = plugin.getResource(resourceName)) {
            if (stream != null) {
                defaults = YamlConfiguration.loadConfiguration(
                        new InputStreamReader(stream, StandardCharsets.UTF_8)
                );
                loaded.setDefaults(defaults);
            }
        } catch (Exception e) {
            plugin.getLogger().warning("读取默认提示文件失败: " + e.getMessage());
        }

        config = loaded;
    }

    public String get(String key, String... replacements) {
        String text = config.getString(key);
        if (text == null && defaults != null) {
            text = defaults.getString(key);
        }
        if (text == null) {
            text = "&cMissing message: " + key;
        }

        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = text.replace("{" + replacements[i] + "}", replacements[i + 1]);
        }

        return ChatColor.translateAlternateColorCodes('&', text);
    }

    public void send(CommandSender sender, String key, String... replacements) {
        String text = get(key, replacements);

        for (String line : text.split("\\n")) {
            sender.sendMessage(line);
        }
    }

    public JavaPlugin plugin() {
        return plugin;
    }
}
