package com.plugins.test;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ClassName: UpdateChecker
 * Package: com.plugins.test
 * Description: 异步检查 GitHub Releases 是否有新版本，并在控制台输出版本和下载链接。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/28 23:55
 * @Version 1.0
 */
public final class UpdateChecker {
    private static final Pattern TAG_PATTERN =
            Pattern.compile("\"tag_name\"\\s*:\\s*\"([^\"]+)\"");
    private static final Pattern ASSET_PATTERN =
            Pattern.compile("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.jar)\"");
    private static final Pattern HTML_URL_PATTERN =
            Pattern.compile("\"html_url\"\\s*:\\s*\"([^\"]+)\"");

    private final JavaPlugin plugin;
    private final HttpClient client;
    private BukkitTask task;

    public UpdateChecker(JavaPlugin plugin) {
        this.plugin = plugin;
        this.client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
    }

    public void start() {
        if (!plugin.getConfig().getBoolean("update-check.enabled", true)) {
            return;
        }

        long hours = Math.max(1L, plugin.getConfig().getLong("update-check.interval-hours", 6L));
        long periodTicks = hours * 60L * 60L * 20L;

        task = Bukkit.getScheduler().runTaskTimerAsynchronously(
                plugin,
                this::check,
                40L,
                periodTicks
        );
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
            task = null;
        }
    }

    private void check() {
        String repo = plugin.getConfig().getString(
                "update-check.repo",
                "yuxiawa5408/PlayerLoginGuard"
        );
        String currentVersion = plugin.getDescription().getVersion();
        String apiUrl = "https://api.github.com/repos/" + repo + "/releases/latest";

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(apiUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("User-Agent", "PlayerLoginGuard-UpdateChecker")
                    .header("Accept", "application/vnd.github+json")
                    .GET()
                    .build();

            HttpResponse<String> response = client.send(
                    request,
                    HttpResponse.BodyHandlers.ofString()
            );

            if (response.statusCode() != 200) {
                plugin.getLogger().warning("检查更新失败: HTTP " + response.statusCode());
                return;
            }

            String body = response.body();
            Matcher tagMatcher = TAG_PATTERN.matcher(body);
            if (!tagMatcher.find()) {
                return;
            }

            String latestTag = tagMatcher.group(1);
            if (compareVersions(latestTag, currentVersion) <= 0) {
                return;
            }

            String downloadUrl = findDownloadUrl(body);
            plugin.getLogger().info("发现新版本: " + latestTag
                    + "（当前版本: " + currentVersion + "）");
            plugin.getLogger().info("下载链接: " + downloadUrl);
        } catch (Exception e) {
            plugin.getLogger().warning("检查更新失败: " + e.getMessage());
        }
    }

    private String findDownloadUrl(String body) {
        Matcher assetMatcher = ASSET_PATTERN.matcher(body);
        if (assetMatcher.find()) {
            return assetMatcher.group(1);
        }

        Matcher htmlMatcher = HTML_URL_PATTERN.matcher(body);
        if (htmlMatcher.find()) {
            return htmlMatcher.group(1);
        }

        return plugin.getConfig().getString(
                "update-check.download-page",
                "https://github.com/yuxiawa5408/PlayerLoginGuard/releases"
        );
    }

    private static int compareVersions(String left, String right) {
        int[] a = versionParts(left);
        int[] b = versionParts(right);
        int length = Math.max(a.length, b.length);

        for (int i = 0; i < length; i++) {
            int av = i < a.length ? a[i] : 0;
            int bv = i < b.length ? b[i] : 0;
            if (av != bv) {
                return Integer.compare(av, bv);
            }
        }

        return 0;
    }

    private static int[] versionParts(String version) {
        String normalized = version.replaceFirst("^[vV]", "");
        String[] parts = normalized.split("[^0-9]+");
        int[] result = new int[parts.length];

        for (int i = 0; i < parts.length; i++) {
            try {
                result[i] = Integer.parseInt(parts[i]);
            } catch (NumberFormatException ignored) {
                result[i] = 0;
            }
        }

        return result;
    }
}
