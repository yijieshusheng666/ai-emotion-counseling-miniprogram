package com.aimindcare.service;

import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.AuditLog;
import com.aimindcare.repository.AuditLogRepository;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Principal;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class AuditService {
    private final AuditLogRepository repository;
    private final Map<String, LocalDateTime> viewDedupe = new ConcurrentHashMap<>();

    public AuditService(AuditLogRepository repository) {
        this.repository = repository;
    }

    public void log(String action, String targetType, Object targetId, String detail) {
        Principal p = AuthContext.peek();
        logAs(p == null ? null : p.role().name(), p == null ? null : p.userId(),
                p == null ? null : p.displayName(), action, targetType, targetId, detail);
    }

    public void logAs(String actorType, Long actorId, String actorName,
                      String action, String targetType, Object targetId, String detail) {
        AuditLog log = new AuditLog();
        log.setActorType(actorType);
        log.setUserId(actorId);
        log.setActorName(actorName);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId == null ? null : String.valueOf(targetId));
        log.setDetail(detail != null && detail.length() > 900 ? detail.substring(0, 900) : detail);
        log.setCreatedAt(TimeUtil.now());
        repository.save(log);
    }

    /** 记录敏感数据查看；同一操作者对同一目标十分钟内仅记一次，避免轮询造成日志噪音。 */
    public void logView(String action, String targetType, Object targetId) {
        Principal p = AuthContext.peek();
        String actor = p == null ? "anonymous" : String.valueOf(p.userId());
        String key = actor + "|" + action + "|" + targetType + "|" + targetId;
        LocalDateTime now = TimeUtil.now();
        LocalDateTime last = viewDedupe.get(key);
        if (last != null && last.plusMinutes(10).isAfter(now)) {
            return;
        }
        viewDedupe.put(key, now);
        if (viewDedupe.size() > 5000) {
            viewDedupe.clear();
        }
        log(action, targetType, targetId, null);
    }

    public List<AuditLog> recent(int limit) {
        return repository.findAllByOrderByCreatedAtDesc(org.springframework.data.domain.PageRequest.of(0, limit))
                .getContent();
    }
}
