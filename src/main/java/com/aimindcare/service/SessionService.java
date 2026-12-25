package com.aimindcare.service;

import com.aimindcare.ai.AiEngine;
import com.aimindcare.ai.EmotionResult;
import com.aimindcare.ai.RiskResult;
import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.AnonSession;
import com.aimindcare.entity.EmotionTag;
import com.aimindcare.entity.Message;
import com.aimindcare.entity.RiskEvent;
import com.aimindcare.repository.AnonSessionRepository;
import com.aimindcare.repository.EmotionTagRepository;
import com.aimindcare.repository.MessageRepository;
import com.aimindcare.repository.RiskEventRepository;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class SessionService {
    private final AnonSessionRepository sessionRepository;
    private final MessageRepository messageRepository;
    private final EmotionTagRepository emotionTagRepository;
    private final RiskEventRepository riskEventRepository;
    private final AiEngine aiEngine;
    private final EncryptionService encryptionService;
    private final RiskService riskService;
    private final AuditService auditService;
    private final AppProperties properties;

    public SessionService(AnonSessionRepository sessionRepository, MessageRepository messageRepository,
                          EmotionTagRepository emotionTagRepository, RiskEventRepository riskEventRepository,
                          AiEngine aiEngine, EncryptionService encryptionService, RiskService riskService,
                          AuditService auditService, AppProperties properties) {
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.emotionTagRepository = emotionTagRepository;
        this.riskEventRepository = riskEventRepository;
        this.aiEngine = aiEngine;
        this.encryptionService = encryptionService;
        this.riskService = riskService;
        this.auditService = auditService;
        this.properties = properties;
    }

    /** 会话按天切分：同一设备当天恢复原会话，跨天新建。 */
    @Transactional
    public AnonSession createOrResume(String deviceKey) {
        LocalDateTime todayStart = TimeUtil.startOfDay(TimeUtil.today());
        return sessionRepository
                .findFirstByDeviceKeyAndClearedFalseAndStartedAtGreaterThanEqualOrderByStartedAtDesc(
                        deviceKey, todayStart)
                .orElseGet(() -> {
                    AnonSession session = new AnonSession();
                    session.setDeviceKey(deviceKey);
                    session.setStartedAt(TimeUtil.now());
                    session.setCleared(false);
                    AnonSession saved = sessionRepository.save(session);
                    auditService.logAs(Role.USER.name(), null, "匿名来访者", "SESSION_START",
                            "session", saved.getId(), null);
                    return saved;
                });
    }

    public List<Message> history(Long sessionId, Principal principal) {
        AnonSession session = owned(sessionId, principal);
        return messageRepository.findBySessionIdOrderByCreatedAtAscIdAsc(session.getId());
    }

    public List<View> messageViews(List<Message> messages) {
        List<View> views = new ArrayList<>();
        for (Message message : messages) {
            views.add(View.of(
                    "id", message.getId(),
                    "role", message.getRole(),
                    "content", encryptionService.decrypt(message.getContentEnc()),
                    "createdAt", TimeUtil.fmt(message.getCreatedAt())));
        }
        return views;
    }

    @Transactional
    public SendOutcome send(Long sessionId, String rawContent, Principal principal) {
        AnonSession session = owned(sessionId, principal);
        String content = rawContent == null ? "" : rawContent.trim();
        if (content.isEmpty()) {
            throw BusinessException.badRequest("消息内容不能为空");
        }
        if (content.length() > 2000) {
            throw BusinessException.badRequest("单条消息不能超过 2000 个字符");
        }

        LocalDateTime now = TimeUtil.now();
        Message userMessage = new Message();
        userMessage.setSessionId(session.getId());
        userMessage.setRole("USER");
        userMessage.setContentEnc(encryptionService.encrypt(content));
        userMessage.setCreatedAt(now);
        userMessage = messageRepository.save(userMessage);

        List<String> context = recentUserTexts(session.getDeviceKey(), userMessage.getId());
        AiEngine.Analysis analysis = aiEngine.analyze(content, context);
        EmotionResult emotion = analysis.emotion();
        RiskResult risk = analysis.risk();

        boolean firstReply = messageRepository.countBySessionIdAndRole(session.getId(), "ASSISTANT") == 0;
        String replyText = aiEngine.reply(emotion, risk, firstReply);

        Message assistantMessage = new Message();
        assistantMessage.setSessionId(session.getId());
        assistantMessage.setRole("ASSISTANT");
        assistantMessage.setContentEnc(encryptionService.encrypt(replyText));
        assistantMessage.setCreatedAt(TimeUtil.now());
        assistantMessage = messageRepository.save(assistantMessage);

        EmotionTag tag = new EmotionTag();
        tag.setSessionId(session.getId());
        tag.setMessageId(userMessage.getId());
        tag.setCategory(emotion.category());
        tag.setIntensity(emotion.intensity());
        tag.setKeywords(String.join(",", emotion.keywords()));
        tag.setRiskLevel(risk.level());
        tag.setRiskReason(risk.reason());
        tag.setCreatedAt(TimeUtil.now());
        emotionTagRepository.save(tag);

        RiskEvent riskEvent = null;
        if (risk.isHigh()) {
            riskEvent = riskService.createHighEvent(session, userMessage, risk, content);
        }

        View crisisCard = risk.isHigh() ? crisisCard() : null;
        List<String> selfHelp = risk.isHigh() || risk.isMedium()
                ? List.of("呼吸练习：用 4 秒吸气、6 秒呼气，重复 5 分钟",
                "睡眠建议：固定起床时间，睡前 1 小时减少屏幕光",
                "情绪记录：把此刻的感受写下来，帮助自己看清状态")
                : List.of();

        return new SendOutcome(
                View.of("id", userMessage.getId(), "role", "USER", "content", content,
                        "createdAt", TimeUtil.fmt(userMessage.getCreatedAt())),
                View.of("id", assistantMessage.getId(), "role", "ASSISTANT", "content", replyText,
                        "createdAt", TimeUtil.fmt(assistantMessage.getCreatedAt())),
                emotion.category(), emotion.intensity(), emotion.keywords(),
                risk.level(), risk.triggerType(), risk.reason(), firstReply,
                crisisCard, selfHelp, risk.isMedium() || risk.isHigh(),
                riskEvent == null ? null : riskEvent.getId());
    }

    private List<String> recentUserTexts(String deviceKey, Long excludeMessageId) {
        List<AnonSession> sessions = sessionRepository
                .findByDeviceKeyAndClearedFalseOrderByStartedAtDesc(deviceKey);
        if (sessions.isEmpty()) {
            return List.of();
        }
        List<Long> ids = sessions.stream().map(AnonSession::getId).toList();
        List<Message> recent = messageRepository.findBySessionIdInOrderByCreatedAtDescIdDesc(ids);
        List<String> texts = new ArrayList<>();
        for (Message message : recent) {
            if (!"USER".equals(message.getRole()) || message.getId().equals(excludeMessageId)) {
                continue;
            }
            texts.add(encryptionService.decrypt(message.getContentEnc()));
            if (texts.size() >= 8) {
                break;
            }
        }
        Collections.reverse(texts);
        return texts;
    }

    @Transactional
    public void clear(Long sessionId, Principal principal) {
        AnonSession session = owned(sessionId, principal);
        session.setCleared(true);
        session.setEndedAt(TimeUtil.now());
        sessionRepository.save(session);
        auditService.logAs(Role.USER.name(), session.getUserId(), "来访者", "SESSION_CLEARED",
                "session", sessionId, null);
    }

    public View crisisView(Long sessionId, Principal principal) {
        AnonSession session = owned(sessionId, principal);
        List<RiskEvent> events = riskEventRepository.findBySessionIdOrderByCreatedAtDesc(session.getId());
        for (RiskEvent event : events) {
            if (RiskResult.HIGH.equals(event.getLevel())) {
                View view = crisisCard();
                view.put("status", event.getStatus());
                view.put("createdAt", TimeUtil.fmt(event.getCreatedAt()));
                return view;
            }
        }
        return null;
    }

    private View crisisCard() {
        AppProperties.Crisis crisis = properties.getCrisis();
        return View.of(
                "title", "紧急支持资源",
                "hotline", crisis.getHotline(),
                "campusAddress", crisis.getCampusAddress(),
                "campusPhone", crisis.getCampusPhone(),
                "emergency", crisis.getEmergency());
    }

    private AnonSession owned(Long sessionId, Principal principal) {
        if (principal == null || principal.role() != Role.USER || principal.deviceKey() == null) {
            throw BusinessException.forbidden("该操作仅对会话所有者开放");
        }
        AnonSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> BusinessException.notFound("会话不存在"));
        if (!principal.deviceKey().equals(session.getDeviceKey())) {
            auditService.logAs(principal.role().name(), principal.userId(), "来访者",
                    "ACCESS_DENIED", "session", sessionId, "越权访问他人会话");
            throw BusinessException.forbidden("无权访问该会话");
        }
        return session;
    }

    public record SendOutcome(
            View userMessage,
            View assistantMessage,
            String emotionCategory,
            int emotionIntensity,
            List<String> emotionKeywords,
            String riskLevel,
            String riskTriggerType,
            String riskReason,
            boolean firstReply,
            View crisisCard,
            List<String> selfHelp,
            boolean recommendAppointment,
            Long riskEventId
    ) {
    }
}
