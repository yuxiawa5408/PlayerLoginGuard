package com.plugins.auth;

public record AuditRecord(
        String time,
        String username,
        String action,
        String detail,
        String ip
) {
}
