package com.plugins.auth;

/**
 * ClassName: SavedLocation
 * Package: com.plugins.auth
 * Description: 玩家最后一次正常游玩位置的数据记录，避免将登录虚空位置保存为返回点。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/8 22:20
 * @Version 1.0
 */
public record SavedLocation(
        String world,
        double x,
        double y,
        double z,
        float yaw,
        float pitch
) {
}
