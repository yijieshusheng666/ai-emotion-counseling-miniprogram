package com.aimindcare.security;

/**
 * 令牌载荷：用户标识、设备标识与机构，不含角色明文（角色仅保存在服务端会话映射中）。
 */
public record Principal(
        String token,
        Role role,
        String deviceKey,
        Long userId,
        Long accountId,
        Long counselorId,
        Long orgId,
        String displayName,
        String username
) {
    public boolean isUser() {
        return role == Role.USER;
    }

    public boolean isStaff() {
        return role != Role.USER;
    }
}
