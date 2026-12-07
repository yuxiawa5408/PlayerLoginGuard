package com.plugins.auth;

import java.util.UUID;

/**
 * ClassName: AccountRecord
 * Package: com.plugins.auth
 * Description: 玩家账户数据记录，保存 UUID、用户名和 BCrypt 密码哈希。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public record AccountRecord(
        UUID uuid,
        String username,
        String passwordHash
) {
}
