package com.plugins.auth;

/**
 * ClassName: AuditRecord
 * Package: com.plugins.auth
 * Description: 审计日志数据记录，保存时间、玩家、操作类型、详情和 IP。
 *
 * @Author 雨汐Lur
 * @Create 2026/12/7 20:45
 * @Version 1.0
 */
public record AuditRecord(
        String time,
        String username,
        String action,
        String detail,
        String ip
) {
}
