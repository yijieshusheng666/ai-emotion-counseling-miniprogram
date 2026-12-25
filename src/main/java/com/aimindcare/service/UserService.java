package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.*;
import com.aimindcare.repository.*;
import com.aimindcare.security.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final AnonSessionRepository sessionRepository;
    private final MessageRepository messageRepository;
    private final EmotionTagRepository emotionTagRepository;
    private final MoodRecordRepository moodRepository;
    private final AppointmentRepository appointmentRepository;
    private final ScheduleSlotRepository slotRepository;
    private final CounselNoteRepository noteRepository;
    private final RiskEventRepository riskEventRepository;
    private final ConsentRepository consentRepository;
    private final NotificationRepository notificationRepository;
    private final EncryptionService encryptionService;
    private final AuditService auditService;

    public UserService(UserRepository userRepository, AnonSessionRepository sessionRepository,
                       MessageRepository messageRepository, EmotionTagRepository emotionTagRepository,
                       MoodRecordRepository moodRepository, AppointmentRepository appointmentRepository,
                       ScheduleSlotRepository slotRepository, CounselNoteRepository noteRepository,
                       RiskEventRepository riskEventRepository, ConsentRepository consentRepository,
                       NotificationRepository notificationRepository, EncryptionService encryptionService,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.emotionTagRepository = emotionTagRepository;
        this.moodRepository = moodRepository;
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.noteRepository = noteRepository;
        this.riskEventRepository = riskEventRepository;
        this.consentRepository = consentRepository;
        this.notificationRepository = notificationRepository;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
    }

    public View me(Principal principal) {
        if (principal == null) {
            throw BusinessException.unauthorized("请先建立会话或登录");
        }
        if (!principal.isUser()) {
            return View.of(
                    "role", principal.role().name(),
                    "accountId", principal.accountId(),
                    "username", principal.username(),
                    "displayName", principal.displayName(),
                    "counselorId", principal.counselorId(),
                    "orgId", principal.orgId());
        }
        if (principal.userId() == null) {
            return View.of(
                    "role", "USER",
                    "bound", false,
                    "nickname", "匿名来访者",
                    "userId", null);
        }
        User user = userRepository.findById(principal.userId())
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));
        return View.of(
                "role", "USER",
                "bound", "ACTIVE".equals(user.getStatus()),
                "userId", user.getId(),
                "nickname", user.getNickname(),
                "realName", user.getRealNameEnc() == null ? null
                        : encryptionService.decrypt(user.getRealNameEnc()),
                "phone", user.getPhoneEnc() == null ? null : encryptionService.decrypt(user.getPhoneEnc()),
                "orgId", user.getOrgId(),
                "status", user.getStatus());
    }

    public View exportData(Principal principal) {
        User user = requireBound(principal);
        List<AnonSession> sessions = sessionRepository.findByUserId(user.getId());
        List<View> sessionViews = new ArrayList<>();
        for (AnonSession session : sessions) {
            List<Message> messages = messageRepository.findBySessionIdOrderByCreatedAtAscIdAsc(session.getId());
            List<View> messageViews = new ArrayList<>();
            for (Message message : messages) {
                messageViews.add(View.of(
                        "role", message.getRole(),
                        "content", encryptionService.decrypt(message.getContentEnc()),
                        "createdAt", TimeUtil.fmt(message.getCreatedAt())));
            }
            sessionViews.add(View.of(
                    "id", session.getId(),
                    "startedAt", TimeUtil.fmt(session.getStartedAt()),
                    "endedAt", TimeUtil.fmt(session.getEndedAt()),
                    "cleared", session.isCleared(),
                    "messages", messageViews));
        }
        List<View> moodViews = new ArrayList<>();
        for (MoodRecord mood : moodRepository.findByUserIdOrderByRecordedAtDesc(user.getId())) {
            moodViews.add(View.of("score", mood.getScore(), "tags", mood.getTags(),
                    "note", encryptionService.decrypt(mood.getNote()),
                    "recordedAt", TimeUtil.fmt(mood.getRecordedAt())));
        }
        List<View> appointmentViews = new ArrayList<>();
        for (Appointment appointment : appointmentRepository.findByUserIdOrderByCreatedAtDesc(user.getId())) {
            appointmentViews.add(View.of(
                    "id", appointment.getId(),
                    "status", appointment.getStatus(),
                    "demand", appointment.getDemand(),
                    "createdAt", TimeUtil.fmt(appointment.getCreatedAt()),
                    "rejectReason", appointment.getRejectReason(),
                    "cancelReason", appointment.getCancelReason()));
        }
        auditService.log("DATA_EXPORT", "user", user.getId(), "导出本人数据");
        return View.of(
                "generatedAt", TimeUtil.fmt(TimeUtil.now()),
                "profile", me(principal),
                "sessions", sessionViews,
                "moods", moodViews,
                "appointments", appointmentViews,
                "consents", new ConsentServiceView(consentRepository.findByUserId(user.getId())).views());
    }

    /**
     * 删除全部对话与记录：七日内完成的要求由本方法即时完成；
     * 风险事件保留去标识化的等级与计数，审计日志按文档要求保留且不记录内容。
     */
    @Transactional
    public View deleteAll(Principal principal) {
        if (principal == null || !principal.isUser()) {
            throw BusinessException.forbidden("请先建立会话后再申请删除数据");
        }
        User user = principal.userId() == null ? null
                : userRepository.findById(principal.userId()).orElse(null);
        List<AnonSession> sessions = new ArrayList<>();
        if (user != null) {
            sessions.addAll(sessionRepository.findByUserId(user.getId()));
        }
        if (principal.deviceKey() != null) {
            Set<Long> existing = new HashSet<>();
            for (AnonSession session : sessions) {
                existing.add(session.getId());
            }
            for (AnonSession session : sessionRepository.findByDeviceKey(principal.deviceKey())) {
                if (!existing.contains(session.getId())) {
                    sessions.add(session);
                }
            }
        }
        List<Long> sessionIds = sessions.stream().map(AnonSession::getId).toList();
        long messageCount = sessionIds.isEmpty() ? 0 : messageRepository.countBySessionIdIn(sessionIds);
        long tagCount = sessionIds.isEmpty() ? 0 : emotionTagRepository.findBySessionIdInOrderByIdDesc(sessionIds).size();
        long moodCount = user == null ? 0 : moodRepository.countByUserId(user.getId());
        if (!sessionIds.isEmpty()) {
            messageRepository.deleteBySessionIdIn(sessionIds);
            emotionTagRepository.deleteBySessionIdIn(sessionIds);
        }
        sessionRepository.deleteAll(sessions);
        if (user != null) {
            moodRepository.deleteAll(moodRepository.findByUserIdOrderByRecordedAtDesc(user.getId()));
            consentRepository.deleteAll(consentRepository.findByUserId(user.getId()));
            notificationRepository.deleteByRecipientTypeAndRecipientId("USER", user.getId());
        }

        // 未关联实名档案的匿名会话也可能产生风险事件，一并去标识化
        Set<Long> handledEvents = new HashSet<>();
        for (Long sessionId : sessionIds) {
            for (RiskEvent event : riskEventRepository.findBySessionIdOrderByCreatedAtDesc(sessionId)) {
                if (handledEvents.add(event.getId())) {
                    event.setUserId(null);
                    event.setSnippetEnc(null);
                    event.setReason(null);
                    riskEventRepository.save(event);
                }
            }
        }

        List<Appointment> appointments = user == null ? List.of()
                : appointmentRepository.findByUserIdOrderByCreatedAtDesc(user.getId());
        for (Appointment appointment : appointments) {
            noteRepository.deleteByAppointmentId(appointment.getId());
            if ("PENDING".equals(appointment.getStatus()) || "CONFIRMED".equals(appointment.getStatus())) {
                slotRepository.findById(appointment.getSlotId()).ifPresent(slot -> {
                    slot.setBooked(Math.max(0, slot.getBooked() - 1));
                    if ("FULL".equals(slot.getStatus())) {
                        slot.setStatus("OPEN");
                    }
                    slotRepository.save(slot);
                });
                appointment.setStatus("CANCELLED");
                appointment.setCancelReason("用户申请删除全部数据");
                appointment.setCancelledAt(TimeUtil.now());
            }
            appointment.setDemand(null);
            appointment.setUserId(null);
            appointmentRepository.save(appointment);
        }

        if (user != null) {
            for (RiskEvent event : riskEventRepository.findByUserIdOrderByCreatedAtDesc(user.getId())) {
                event.setUserId(null);
                event.setSnippetEnc(null);
                event.setReason(null);
                riskEventRepository.save(event);
            }
        }

        auditService.logAs("USER", user == null ? null : user.getId(),
                user == null ? "匿名访客" : user.getNickname(), "DATA_DELETE", "user",
                user == null ? "anonymous" : user.getId(),
                "删除会话 " + sessions.size() + " 个、消息 " + messageCount + " 条、情绪记录 " + moodCount
                        + " 条；风险事件去标识化保留");
        if (user != null) {
            user.setOpenid("deleted:" + UUID.randomUUID());
            user.setNickname("已删除用户");
            user.setPhoneEnc(null);
            user.setRealNameEnc(null);
            user.setStatus("DELETED");
            userRepository.save(user);
        }

        return View.of(
                "completed", true,
                "sessionsDeleted", sessions.size(),
                "messagesDeleted", messageCount,
                "emotionTagsDeleted", tagCount,
                "moodsDeleted", moodCount,
                "appointmentsAnonymized", appointments.size(),
                "note", "全部对话与个人记录已删除；风险事件仅保留去标识化的等级与计数。");
    }

    private User requireBound(Principal principal) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再使用该功能");
        }
        return userRepository.findById(principal.userId())
                .orElseThrow(() -> BusinessException.notFound("用户不存在"));
    }

    private static final class ConsentServiceView {
        private final List<Consent> consents;

        private ConsentServiceView(List<Consent> consents) {
            this.consents = consents;
        }

        private List<View> views() {
            List<View> list = new ArrayList<>();
            for (Consent consent : consents) {
                list.add(View.of("counselorId", consent.getCounselorId(), "scope", consent.getScope(),
                        "granted", consent.isGranted(), "updatedAt", TimeUtil.fmt(consent.getUpdatedAt())));
            }
            return list;
        }
    }
}
