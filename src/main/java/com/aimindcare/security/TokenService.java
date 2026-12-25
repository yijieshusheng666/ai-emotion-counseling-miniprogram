package com.aimindcare.security;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 轻量会话令牌服务。令牌仅保存于服务端内存，服务重启后需重新建立会话；
 * 生产部署可替换为 Redis 实现（文档技术选型建议中的缓存用途）。
 */
@Service
public class TokenService {
    private final Map<String, Principal> tokens = new ConcurrentHashMap<>();
    private final SecureRandom random = new SecureRandom();

    public String issue(Principal template) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        tokens.put(token, new Principal(token, template.role(), template.deviceKey(), template.userId(),
                template.accountId(), template.counselorId(), template.orgId(), template.displayName(),
                template.username()));
        return token;
    }

    public Principal resolve(String token) {
        return token == null ? null : tokens.get(token);
    }

    public void revoke(String token) {
        if (token != null) {
            tokens.remove(token);
        }
    }

    /** 用户完成身份绑定后，用同一设备重新签发令牌并携带用户标识。 */
    public String reissueForUser(String oldToken, Long userId, Long orgId, String displayName) {
        Principal old = resolve(oldToken);
        String deviceKey = old != null ? old.deviceKey() : null;
        revoke(oldToken);
        return issue(new Principal(null, Role.USER, deviceKey, userId, null, null, orgId, displayName, null));
    }
}
