package com.aimindcare.service;

import com.aimindcare.ai.RiskResult;
import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.*;
import com.aimindcare.repository.AccountRepository;
import com.aimindcare.repository.EmotionTagRepository;
import com.aimindcare.repository.RiskActionRepository;
import com.aimindcare.repository.RiskEventRepository;
import com.aimindcare.repository.UserRepository;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class RiskService {
    public static final String PENDING = "PENDING";
    public static final String IN_PROGRESS = "IN_PROGRESS";
    public static final String CLOSED = "CLOSED";
    public static final String REFERRED = "REFERRED";

    public static final Set<String> ACTIONS = Set.of(
            "电话联系", "安排紧急面询", "转介校外机构", "上报院系", "记录为误报");

    private final RiskEventRepository eventRepository;
    private final RiskActionRepository actionRepository;
    private final NotificationService notificationService;
    private final UserRepository userRepository;
    private final AccountRepository accountRepository;
    private final EmotionTagRepository emotionTagRepository;
    private final EncryptionService encryptionService;
    private final AuditService auditService;

    public RiskService(RiskEventRepository eventRepository, RiskActionRepository actionRepository,
                       NotificationService notificationService, UserRepository userRepository,
                       AccountRepository accountRepository, EmotionTagRepository emotionTagRepository,
                       EncryptionService encryptionService, AuditService auditService) {
        this.eventRepository = eventRepository;
        this.actionRepository = actionRepository;
        this.notificationService = notificationService;
        this.userRepository = userRepository;
        this.accountRepository = accountRepository;
        this.emotionTagRepository = emotionTagRepository;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
    }

    @Transactional
    public RiskEvent createHighEvent(AnonSession session, Message triggerMessage, RiskResult risk,
                                     String content) {
        RiskEvent event = new RiskEvent();
        event.setSessionId(session.getId());
        event.setUserId(session.getUserId());
        event.setLevel(RiskResult.HIGH);
        event.setTriggerType(risk.triggerType());
        event.setSnippetEnc(encryptionService.encrypt(content));
        event.setStatus(PENDING);
        event.setReason(risk.reason());
        event.setCreatedAt(TimeUtil.now());
        RiskEvent saved = eventRepository.save(event);

        String alias = sessionAlias(session.getDeviceKey());
        String contentText = "会话 " + alias + " 在 " + TimeUtil.fmt(saved.getCreatedAt())
                + " 触发高危预警（" + (RiskResult.RULE.equals(risk.triggerType()) ? "规则命中" : "语义判定")
                + "）。请在 15 分钟内首次响应。";
        notificationService.notifyRole("CRISIS_SPECIALIST", "RISK_EVENT", "新的高危风险事件",
                contentText, "RISK_EVENT", saved.getId());
        if (accountRepository.findByRoleAndStatus("CRISIS_SPECIALIST", "ACTIVE").isEmpty()) {
            notificationService.notifyRole("CENTER_ADMIN", "RISK_EVENT", "新的高危风险事件",
                    contentText, "RISK_EVENT", saved.getId());
        }
        auditService.logAs("AI", null, "AI 陪伴引擎", "RISK_EVENT_CREATED", "risk_event", saved.getId(),
                risk.level() + " / " + risk.triggerType() + " / " + risk.reason());
        return saved;
    }

    public static String sessionAlias(String deviceKey) {
        String hash = EncryptionService.sha256Hex(deviceKey == null ? "unknown" : deviceKey);
        return "匿名-" + hash.substring(0, 8);
    }

    public List<RiskEvent> list(String level, String status, LocalDateTime from, LocalDateTime to) {
        List<RiskEvent> events = eventRepository.findAllByOrderByCreatedAtDesc();
        List<RiskEvent> filtered = new ArrayList<>();
        for (RiskEvent event : events) {
            if (level != null && !level.isBlank() && !level.equals(event.getLevel())) {
                continue;
            }
            if (status != null && !status.isBlank() && !status.equals(event.getStatus())) {
                continue;
            }
            if (from != null && event.getCreatedAt().isBefore(from)) {
                continue;
            }
            if (to != null && event.getCreatedAt().isAfter(to)) {
                continue;
            }
            filtered.add(event);
        }
        filtered.sort(Comparator.comparingInt((RiskEvent e) -> levelWeight(e.getLevel()))
                .thenComparing(RiskEvent::getCreatedAt).reversed());
        return filtered;
    }

    private int levelWeight(String level) {
        return switch (level) {
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            default -> 1;
        };
    }

    @Transactional
    public RiskAction act(Long eventId, String action, String note, Principal principal) {
        if (principal == null || !(principal.role() == Role.CRISIS_SPECIALIST
                || principal.role() == Role.CENTER_ADMIN)) {
            throw BusinessException.forbidden("仅危机干预专员或中心管理员可提交处置记录");
        }
        if (!ACTIONS.contains(action)) {
            throw BusinessException.badRequest("处置动作不在允许范围内");
        }
        if (note == null || note.isBlank()) {
            throw BusinessException.badRequest("请填写简要处置记录");
        }
        RiskEvent event = eventRepository.findById(eventId)
                .orElseThrow(() -> BusinessException.notFound("风险事件不存在"));

        RiskAction record = new RiskAction();
        record.setEventId(event.getId());
        record.setAction(action);
        record.setNote(note.trim());
        record.setOperatorId(principal.accountId());
        record.setCreatedAt(TimeUtil.now());
        actionRepository.save(record);

        if (event.getHandlerId() == null) {
            event.setHandlerId(principal.accountId());
        }
        if ("记录为误报".equals(action)) {
            event.setStatus(CLOSED);
        } else if ("转介校外机构".equals(action)) {
            event.setStatus(REFERRED);
        } else if (!CLOSED.equals(event.getStatus()) && !REFERRED.equals(event.getStatus())) {
            event.setStatus(IN_PROGRESS);
        }
        eventRepository.save(event);
        auditService.log("RISK_EVENT_ACTION", "risk_event", event.getId(),
                action + "：" + note.trim());
        return record;
    }

    /** 未在 15 分钟内响应的事件升级提醒至中心管理员。 */
    @Transactional
    public void escalateOverdue() {
        LocalDateTime deadline = TimeUtil.now().minusMinutes(15);
        for (RiskEvent event : eventRepository.findByStatusAndCreatedAtBefore(PENDING, deadline)) {
            notificationService.notifyRole("CENTER_ADMIN", "RISK_ESCALATION", "风险事件超时未响应",
                    "风险事件 #" + event.getId() + " 已超过 15 分钟未响应，请关注。",
                    "RISK_EVENT", event.getId());
        }
    }

    public long countPending() {
        return eventRepository.countByStatus(PENDING);
    }

    public Map<String, Long> stats() {
        return Map.of(
                "pending", eventRepository.countByStatus(PENDING),
                "inProgress", eventRepository.countByStatus(IN_PROGRESS),
                "closed", eventRepository.countByStatus(CLOSED),
                "referred", eventRepository.countByStatus(REFERRED),
                "high", eventRepository.countByLevel(RiskResult.HIGH),
                "medium", eventRepository.countByLevel(RiskResult.MEDIUM),
                "mediumThisWeek", emotionTagRepository.countByRiskLevelAndCreatedAtAfter(
                        RiskResult.MEDIUM, TimeUtil.now().minusDays(7)));
    }

    public List<RiskAction> actions(Long eventId) {
        return actionRepository.findByEventIdOrderByCreatedAtAsc(eventId);
    }

    public View eventView(RiskEvent event, boolean includeSnippet) {
        User user = event.getUserId() == null ? null
                : userRepository.findById(event.getUserId()).orElse(null);
        View view = View.of(
                "id", event.getId(),
                "level", event.getLevel(),
                "triggerType", event.getTriggerType(),
                "snippet", includeSnippet ? encryptionService.decrypt(event.getSnippetEnc()) : null,
                "snippetVisible", includeSnippet,
                "status", event.getStatus(),
                "createdAt", TimeUtil.fmt(event.getCreatedAt()),
                "reason", event.getReason(),
                "anonymousAlias", "session-" + event.getSessionId(),
                "userName", user == null ? "匿名来访者" : user.getNickname(),
                "realName", user == null || user.getRealNameEnc() == null ? null
                        : encryptionService.decrypt(user.getRealNameEnc()),
                "phone", user == null || user.getPhoneEnc() == null ? null
                        : encryptionService.decrypt(user.getPhoneEnc()),
                "historyCount", event.getUserId() == null ? 0 : eventRepository.countByUserId(event.getUserId()));
        List<View> actionViews = new ArrayList<>();
        for (RiskAction action : actions(event.getId())) {
            actionViews.add(View.of(
                    "id", action.getId(),
                    "action", action.getAction(),
                    "note", action.getNote(),
                    "operatorId", action.getOperatorId(),
                    "createdAt", TimeUtil.fmt(action.getCreatedAt())));
        }
        view.put("actions", actionViews);
        return view;
    }

    public List<RiskEvent> forUser(Long userId) {
        return userId == null ? List.of() : eventRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
