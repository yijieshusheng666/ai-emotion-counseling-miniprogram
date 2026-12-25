package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.*;
import com.aimindcare.repository.*;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class AppointmentService {
    public static final String PENDING = "PENDING";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String COMPLETED = "COMPLETED";
    public static final String CANCELLED = "CANCELLED";
    public static final String REJECTED = "REJECTED";
    public static final String NO_SHOW = "NO_SHOW";

    private static final Set<String> REJECT_REASONS = Set.of("时段冲突", "超出擅长范围", "需转介其他咨询师");

    private final AppointmentRepository appointmentRepository;
    private final ScheduleSlotRepository slotRepository;
    private final CounselorRepository counselorRepository;
    private final ConsentRepository consentRepository;
    private final MoodRecordRepository moodRepository;
    private final EmotionTagRepository emotionTagRepository;
    private final AnonSessionRepository sessionRepository;
    private final RiskEventRepository riskEventRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;
    private final CounselorService counselorService;
    private final EncryptionService encryptionService;
    private final AuditService auditService;
    private final AppProperties properties;

    public AppointmentService(AppointmentRepository appointmentRepository,
                              ScheduleSlotRepository slotRepository,
                              CounselorRepository counselorRepository,
                              ConsentRepository consentRepository,
                              MoodRecordRepository moodRepository,
                              EmotionTagRepository emotionTagRepository,
                              AnonSessionRepository sessionRepository,
                              RiskEventRepository riskEventRepository,
                              UserRepository userRepository,
                              NotificationService notificationService,
                              CounselorService counselorService,
                              EncryptionService encryptionService,
                              AuditService auditService,
                              AppProperties properties) {
        this.appointmentRepository = appointmentRepository;
        this.slotRepository = slotRepository;
        this.counselorRepository = counselorRepository;
        this.consentRepository = consentRepository;
        this.moodRepository = moodRepository;
        this.emotionTagRepository = emotionTagRepository;
        this.sessionRepository = sessionRepository;
        this.riskEventRepository = riskEventRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
        this.counselorService = counselorService;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
        this.properties = properties;
    }

    @Transactional
    public View create(Principal principal, Long counselorId, Long slotId, String demand) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再提交预约");
        }
        if (counselorId == null || slotId == null) {
            throw BusinessException.badRequest("请选择咨询师与时段");
        }
        String demandText = demand == null ? "" : demand.trim();
        if (demandText.length() > 200) {
            throw BusinessException.badRequest("简要诉求不能超过 200 个字符");
        }
        checkRestriction(principal.userId());

        Counselor counselor = counselorRepository.findById(counselorId)
                .orElseThrow(() -> BusinessException.notFound("咨询师不存在"));
        if (!"ACTIVE".equals(counselor.getStatus())) {
            throw BusinessException.notFound("咨询师暂不可预约");
        }

        ScheduleSlot slot = slotRepository.findForUpdate(slotId)
                .orElseThrow(() -> BusinessException.notFound("时段不存在"));
        if (!slot.getCounselorId().equals(counselorId)) {
            throw BusinessException.badRequest("时段与咨询师不匹配");
        }
        if (!"OPEN".equals(slot.getStatus()) || slot.getBooked() >= slot.getCapacity()) {
            throw BusinessException.conflict("该时段已约满，请重新选择");
        }
        if (!slot.getStartAt().isAfter(TimeUtil.now())) {
            throw BusinessException.conflict("该时段已开始或已过期，请重新选择");
        }
        if (appointmentRepository.existsByUserIdAndSlotIdAndStatusIn(principal.userId(), slotId,
                Set.of(PENDING, CONFIRMED))) {
            throw BusinessException.conflict("您已预约该时段，请勿重复提交");
        }

        slot.setBooked(slot.getBooked() + 1);
        if (slot.getBooked() >= slot.getCapacity()) {
            slot.setStatus("FULL");
        }
        slotRepository.save(slot);

        Appointment appointment = new Appointment();
        appointment.setUserId(principal.userId());
        appointment.setCounselorId(counselorId);
        appointment.setSlotId(slotId);
        appointment.setDemand(demandText.isEmpty() ? null : demandText);
        appointment.setStatus(PENDING);
        appointment.setCreatedAt(TimeUtil.now());
        Appointment saved = appointmentRepository.save(appointment);

        notificationService.notifyCounselor(counselorId, "APPOINTMENT_NEW", "新的预约待受理",
                "预约 #" + saved.getId() + " 提交于 " + TimeUtil.fmt(saved.getCreatedAt())
                        + "，请在 24 小时内受理或拒绝。",
                "APPOINTMENT", saved.getId());
        auditService.log("APPOINTMENT_CREATE", "appointment", saved.getId(),
                "counselor=" + counselorId + "，slot=" + slotId);
        return appointmentView(saved, true, principal);
    }

    @Transactional
    public View accept(Long appointmentId, Principal principal) {
        Appointment appointment = requireCounselorAppointment(appointmentId, principal);
        if (!PENDING.equals(appointment.getStatus())) {
            throw BusinessException.conflict("该预约当前状态不可受理");
        }
        if (TimeUtil.now().isAfter(appointment.getCreatedAt()
                .plusHours(properties.getAppointment().getAutoCancelHours()))) {
            throw BusinessException.conflict("该预约已超过 48 小时未受理，系统将自动取消");
        }
        appointment.setStatus(CONFIRMED);
        appointment.setRespondedAt(TimeUtil.now());
        appointmentRepository.save(appointment);

        ScheduleSlot slot = slotOf(appointment);
        notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_ACCEPTED", "预约已确认",
                "您与咨询师的咨询将于 " + TimeUtil.fmt(slot.getStartAt()) + " 在 "
                        + properties.getCrisis().getCampusAddress() + " 进行。",
                "APPOINTMENT", appointment.getId());
        auditService.log("APPOINTMENT_ACCEPT", "appointment", appointment.getId(), null);
        return appointmentView(appointment, false, principal);
    }

    @Transactional
    public View reject(Long appointmentId, String reason, Principal principal) {
        Appointment appointment = requireCounselorAppointment(appointmentId, principal);
        if (!PENDING.equals(appointment.getStatus())) {
            throw BusinessException.conflict("该预约当前状态不可拒绝");
        }
        if (reason == null || !REJECT_REASONS.contains(reason.trim())) {
            throw BusinessException.badRequest("请选择拒绝原因");
        }
        String reasonText = reason.trim();
        appointment.setStatus(REJECTED);
        appointment.setRejectReason(reasonText);
        appointment.setRespondedAt(TimeUtil.now());
        appointmentRepository.save(appointment);
        freeSlot(appointment.getSlotId());

        List<View> recommendations = recommendations(appointment.getCounselorId());
        String alternative = recommendations.isEmpty() ? ""
                : "，可考虑预约：" + recommendations.stream().map(v -> (String) v.get("name"))
                .reduce((a, b) -> a + "、" + b).orElse("");
        notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_REJECTED", "预约未被受理",
                "您提交的预约因“" + reasonText + "”未被受理" + alternative + "。",
                "APPOINTMENT", appointment.getId());
        auditService.log("APPOINTMENT_REJECT", "appointment", appointment.getId(), "原因：" + reasonText);

        View view = appointmentView(appointment, false, principal);
        view.put("recommendations", recommendations);
        return view;
    }

    @Transactional
    public View cancel(Long appointmentId, String reason, Principal principal) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> BusinessException.notFound("预约不存在"));
        boolean isUser = principal != null && principal.isUser() && principal.userId() != null
                && principal.userId().equals(appointment.getUserId());
        boolean isCounselor = principal != null && principal.role() == Role.COUNSELOR
                && principal.counselorId() != null
                && principal.counselorId().equals(appointment.getCounselorId());
        if (!isUser && !isCounselor) {
            auditService.logAs(principal == null ? null : principal.role().name(),
                    principal == null ? null : principal.accountId(), "访客",
                    "ACCESS_DENIED", "appointment", appointmentId, "无权取消他人预约");
            throw BusinessException.forbidden("无权取消该预约");
        }
        if (!PENDING.equals(appointment.getStatus()) && !CONFIRMED.equals(appointment.getStatus())) {
            throw BusinessException.conflict("该预约当前状态不可取消");
        }

        ScheduleSlot slot = slotOf(appointment);
        boolean late = false;
        if (isUser) {
            late = AppointmentRules.isLateCancel(slot.getStartAt(), TimeUtil.now(),
                    properties.getAppointment().getCancelFreeHours());
        }
        appointment.setStatus(CANCELLED);
        appointment.setCancelledAt(TimeUtil.now());
        appointment.setCancelReason(reason == null || reason.isBlank()
                ? (isUser ? "来访者取消预约" : "咨询师取消预约") : reason.trim());
        appointment.setLateCancel(late);
        appointmentRepository.save(appointment);
        freeSlot(appointment.getSlotId());

        if (isUser) {
            notificationService.notifyCounselor(appointment.getCounselorId(), "APPOINTMENT_CANCELLED",
                    "预约已取消", "预约 #" + appointment.getId() + " 已由来访者取消。",
                    "APPOINTMENT", appointment.getId());
        } else {
            notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_CANCELLED",
                    "预约已取消", "咨询师取消了预约 #" + appointment.getId() + "，可重新选择其他时段。",
                    "APPOINTMENT", appointment.getId());
        }
        auditService.log("APPOINTMENT_CANCEL", "appointment", appointment.getId(),
                "取消方=" + (isUser ? "来访者" : "咨询师") + "，24小时内=" + late);

        View view = appointmentView(appointment, isCounselor, principal);
        view.put("lateCancel", late);
        LocalDateTime restrictionEnd = late ? computeRestrictionEnd(appointment.getUserId()) : null;
        view.put("restrictionEndsAt", restrictionEnd == null ? null
                : TimeUtil.fmtDate(restrictionEnd.toLocalDate()));
        return view;
    }

    @Transactional
    public View complete(Long appointmentId, Principal principal) {
        Appointment appointment = requireCounselorAppointment(appointmentId, principal);
        if (!CONFIRMED.equals(appointment.getStatus())) {
            throw BusinessException.conflict("仅已确认的预约可标记为完成");
        }
        appointment.setStatus(COMPLETED);
        appointmentRepository.save(appointment);
        notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_COMPLETED", "咨询已完成",
                "本次咨询已标记完成，感谢你的信任。如愿意，可稍后在“我的”查看咨询纪要摘要。",
                "APPOINTMENT", appointment.getId());
        auditService.log("APPOINTMENT_COMPLETE", "appointment", appointment.getId(), null);
        return appointmentView(appointment, false, principal);
    }

    public List<View> list(Principal principal) {
        List<Appointment> appointments;
        boolean includeUser = false;
        if (principal == null) {
            throw BusinessException.unauthorized("请先登录或建立会话");
        }
        if (principal.isUser()) {
            if (principal.userId() == null) {
                return List.of();
            }
            appointments = appointmentRepository.findByUserIdOrderByCreatedAtDesc(principal.userId());
        } else if (principal.role() == Role.COUNSELOR) {
            requireCounselor(principal);
            appointments = appointmentRepository.findByCounselorIdOrderByCreatedAtDesc(principal.counselorId());
            includeUser = true;
        } else if (principal.role() == Role.CENTER_ADMIN) {
            appointments = appointmentRepository.findAllByOrderByCreatedAtDesc();
            includeUser = true;
        } else {
            throw BusinessException.forbidden("当前角色无权查看预约列表");
        }
        List<View> views = new ArrayList<>();
        for (Appointment appointment : appointments) {
            views.add(appointmentView(appointment, includeUser, principal));
        }
        return views;
    }

    public View detail(Long appointmentId, Principal principal) {
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> BusinessException.notFound("预约不存在"));
        boolean allowed;
        if (principal.isUser()) {
            allowed = principal.userId() != null && principal.userId().equals(appointment.getUserId());
        } else if (principal.role() == Role.COUNSELOR) {
            allowed = principal.counselorId() != null
                    && principal.counselorId().equals(appointment.getCounselorId());
        } else {
            allowed = principal.role() == Role.CENTER_ADMIN;
        }
        if (!allowed) {
            auditService.logAs(principal.role().name(), principal.userId(), "访客",
                    "ACCESS_DENIED", "appointment", appointmentId, "无权查看预约详情");
            throw BusinessException.forbidden("无权查看该预约");
        }
        return appointmentView(appointment, !principal.isUser(), principal);
    }

    /**
     * 来访者摘要：未授权时仅返回诉求文本，不返回情绪与风险数据（AC-14）。
     */
    public View profile(Long appointmentId, Principal principal) {
        Appointment appointment = requireCounselorAppointment(appointmentId, principal);
        Counselor counselor = counselorRepository.findById(appointment.getCounselorId()).orElseThrow();
        boolean authorized = consentRepository.existsByUserIdAndCounselorIdAndScopeAndGrantedTrue(
                appointment.getUserId(), appointment.getCounselorId(), "profile");
        if (!authorized) {
            auditService.logView("PROFILE_ACCESS_DENIED", "appointment", appointmentId);
            return View.of(
                    "appointmentId", appointment.getId(),
                    "authorized", false,
                    "demand", appointment.getDemand(),
                    "hint", "来访者尚未授权查看情绪摘要，仅可查看预约时填写的诉求。");
        }

        User user = userRepository.findById(appointment.getUserId()).orElseThrow();
        LocalDateTime from = TimeUtil.now().minusDays(30);
        List<MoodRecord> moods = moodRepository
                .findByUserIdAndRecordedAtBetweenOrderByRecordedAtAsc(user.getId(), from, TimeUtil.now());
        int moodSum = 0;
        int moodMin = Integer.MAX_VALUE;
        int moodMax = Integer.MIN_VALUE;
        int lowDays = 0;
        Map<java.time.LocalDate, Integer> dayAvg = new HashMap<>();
        for (MoodRecord mood : moods) {
            moodSum += mood.getScore();
            moodMin = Math.min(moodMin, mood.getScore());
            moodMax = Math.max(moodMax, mood.getScore());
            dayAvg.merge(mood.getRecordedAt().toLocalDate(), mood.getScore(), (a, b) -> (a + b) / 2);
        }
        for (int avg : dayAvg.values()) {
            if (avg < 40) {
                lowDays++;
            }
        }

        List<AnonSession> sessions = sessionRepository.findByUserIdAndClearedFalse(user.getId());
        List<Long> sessionIds = new ArrayList<>();
        for (AnonSession session : sessions) {
            if (session.getStartedAt().isAfter(from)) {
                sessionIds.add(session.getId());
            }
        }
        Map<String, int[]> tagStats = new HashMap<>();
        if (!sessionIds.isEmpty()) {
            for (EmotionTag tag : emotionTagRepository.findBySessionIdInOrderByIdDesc(sessionIds)) {
                int[] stat = tagStats.computeIfAbsent(tag.getCategory(), k -> new int[]{0, 0});
                stat[0]++;
                stat[1] += tag.getIntensity();
            }
        }
        List<View> frequentTags = new ArrayList<>();
        tagStats.forEach((category, stat) -> frequentTags.add(View.of(
                "category", category, "count", stat[0],
                "avgIntensity", stat[0] == 0 ? 0 : stat[1] / stat[0])));
        frequentTags.sort(Comparator.comparingInt((View v) -> (Integer) v.get("count")).reversed());

        List<View> riskHistory = new ArrayList<>();
        for (RiskEvent event : riskEventRepository.findByUserIdOrderByCreatedAtDesc(user.getId())) {
            riskHistory.add(View.of("level", event.getLevel(), "status", event.getStatus(),
                    "createdAt", TimeUtil.fmt(event.getCreatedAt())));
        }

        auditService.logView("PROFILE_VIEW", "appointment", appointmentId);
        return View.of(
                "appointmentId", appointment.getId(),
                "authorized", true,
                "demand", appointment.getDemand(),
                "counselorName", counselor.getName(),
                "userNickname", user.getNickname(),
                "moodSummary", View.of(
                        "entries", moods.size(),
                        "average", moods.isEmpty() ? null : moodSum / moods.size(),
                        "min", moods.isEmpty() ? null : moodMin,
                        "max", moods.isEmpty() ? null : moodMax,
                        "lowDays", lowDays),
                "frequentTags", frequentTags,
                "riskHistory", riskHistory,
                "priorCounselingCount", appointmentRepository.countByUserIdAndStatus(user.getId(), COMPLETED));
    }

    /** 定时任务：24 小时未受理提醒、48 小时自动取消。 */
    @Transactional
    public void processTimeouts() {
        AppProperties.Appointment cfg = properties.getAppointment();
        LocalDateTime now = TimeUtil.now();
        for (Appointment appointment : appointmentRepository.findByStatusAndCreatedAtBefore(
                PENDING, now.minusHours(cfg.getAutoCancelHours()))) {
            appointment.setStatus(CANCELLED);
            appointment.setCancelledAt(now);
            appointment.setCancelReason("超过 48 小时未受理，系统自动取消");
            appointmentRepository.save(appointment);
            freeSlot(appointment.getSlotId());
            List<View> recommendations = recommendations(appointment.getCounselorId());
            String alternative = recommendations.isEmpty() ? ""
                    : "，可考虑预约：" + recommendations.stream().map(v -> (String) v.get("name"))
                    .reduce((a, b) -> a + "、" + b).orElse("");
            notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_TIMEOUT", "预约已自动取消",
                    "预约 #" + appointment.getId() + " 因咨询师超过 48 小时未受理已自动取消" + alternative + "。",
                    "APPOINTMENT", appointment.getId());
            auditService.log("APPOINTMENT_AUTO_CANCEL", "appointment", appointment.getId(),
                    "超过 48 小时未受理");
        }
        for (Appointment appointment : appointmentRepository.findByStatusAndCreatedAtBefore(
                PENDING, now.minusHours(cfg.getAcceptTimeoutHours()))) {
            if (appointment.getStatus().equals(PENDING)) {
                notificationService.notifyCounselor(appointment.getCounselorId(), "APPOINTMENT_OVERDUE_REMIND",
                        "预约受理即将超时", "预约 #" + appointment.getId() + " 已超过 24 小时未受理，"
                                + "若 48 小时仍未处理将自动取消。",
                        "APPOINTMENT", appointment.getId());
            }
        }
    }

    /** 定时任务：咨询前 24 小时与 2 小时提醒。 */
    @Transactional
    public void sendReminders() {
        LocalDateTime now = TimeUtil.now();
        for (Integer hours : properties.getReminder().getHoursBefore()) {
            LocalDateTime from = now.plusHours(hours);
            LocalDateTime to = from.plusMinutes(1);
            for (Appointment appointment : appointmentRepository.findConfirmedStartingBetween(from, to)) {
                ScheduleSlot slot = slotOf(appointment);
                notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_REMINDER_" + hours,
                        "咨询提醒", "您预约的咨询将于 " + TimeUtil.fmt(slot.getStartAt()) + " 在 "
                                + properties.getCrisis().getCampusAddress() + " 进行。",
                        "APPOINTMENT", appointment.getId());
            }
        }
    }

    /** 定时任务：预约结束 2 小时后仍未完成，标记爽约。 */
    @Transactional
    public void markNoShows() {
        LocalDateTime before = TimeUtil.now().minusHours(2);
        for (Appointment appointment : appointmentRepository.findConfirmedEndedBefore(before)) {
            appointment.setStatus(NO_SHOW);
            appointmentRepository.save(appointment);
            notificationService.notifyUser(appointment.getUserId(), "APPOINTMENT_NO_SHOW", "预约已标记爽约",
                    "预约 #" + appointment.getId() + " 已超过预约时间且未完成，按规则标记为爽约。",
                    "APPOINTMENT", appointment.getId());
            auditService.log("APPOINTMENT_NO_SHOW", "appointment", appointment.getId(), null);
        }
    }

    private void checkRestriction(Long userId) {
        LocalDateTime restrictionEnd = computeRestrictionEnd(userId);
        if (AppointmentRules.isRestricted(restrictionEnd, TimeUtil.now())) {
            throw BusinessException.forbidden("因近期取消或爽约次数达到规则上限，预约权限受限至 "
                    + TimeUtil.fmtDate(restrictionEnd.toLocalDate()) + "，可联系中心管理员申诉。");
        }
    }

    private LocalDateTime computeRestrictionEnd(Long userId) {
        AppProperties.Appointment cfg = properties.getAppointment();
        LocalDateTime windowStart = TimeUtil.now().minusDays(cfg.getLateCancelWindowDays());
        List<Appointment> lateCancels = appointmentRepository
                .findByUserIdAndLateCancelTrueAndCancelledAtAfterOrderByCancelledAtDesc(userId, windowStart);
        LocalDateTime lateEnd = AppointmentRules.restrictionEndByLateCancels(
                lateCancels, cfg.getLateCancelLimit(), cfg.getRestrictionDays());

        // 连续两次爽约：仅统计最近的已结束预约，遇到非爽约即中断
        List<Appointment> history = appointmentRepository.findByUserIdOrderByCreatedAtDesc(userId);
        List<LocalDateTime> noShowEnds = new ArrayList<>();
        LocalDateTime now = TimeUtil.now();
        for (Appointment appointment : history) {
            ScheduleSlot slot = slotRepository.findById(appointment.getSlotId()).orElse(null);
            if (slot == null || slot.getEndAt().isAfter(now)) {
                continue;
            }
            if (NO_SHOW.equals(appointment.getStatus())) {
                noShowEnds.add(slot.getEndAt());
                if (noShowEnds.size() >= 2) {
                    break;
                }
            } else {
                break;
            }
        }
        LocalDateTime noShowEnd = AppointmentRules.restrictionEndByNoShows(noShowEnds, 2, cfg.getRestrictionDays());

        if (lateEnd == null) {
            return noShowEnd;
        }
        if (noShowEnd == null) {
            return lateEnd;
        }
        return lateEnd.isAfter(noShowEnd) ? lateEnd : noShowEnd;
    }

    private List<View> recommendations(Long excludeCounselorId) {
        Counselor counselor = counselorRepository.findById(excludeCounselorId).orElse(null);
        String expertise = null;
        if (counselor != null && counselor.getExpertise() != null && !counselor.getExpertise().isBlank()) {
            expertise = counselor.getExpertise().split(",")[0].trim();
        }
        List<View> result = collectRecommendations(expertise, excludeCounselorId);
        if (result.isEmpty()) {
            // 同领域暂无其他可约咨询师时，回退到全部可约咨询师
            result = collectRecommendations(null, excludeCounselorId);
        }
        return result;
    }

    private List<View> collectRecommendations(String expertise, Long excludeCounselorId) {
        List<View> result = new ArrayList<>();
        for (View view : counselorService.list(expertise, null)) {
            if (!view.get("id").equals(excludeCounselorId) && (Long) view.get("availableCount") > 0) {
                result.add(view);
            }
            if (result.size() >= 3) {
                break;
            }
        }
        return result;
    }

    private void freeSlot(Long slotId) {
        slotRepository.findById(slotId).ifPresent(slot -> {
            slot.setBooked(Math.max(0, slot.getBooked() - 1));
            if ("FULL".equals(slot.getStatus()) && slot.getBooked() < slot.getCapacity()) {
                slot.setStatus("OPEN");
            }
            slotRepository.save(slot);
        });
    }

    private Appointment requireCounselorAppointment(Long appointmentId, Principal principal) {
        if (principal == null || principal.role() != Role.COUNSELOR) {
            throw BusinessException.forbidden("该操作仅对咨询师开放");
        }
        requireCounselor(principal);
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> BusinessException.notFound("预约不存在"));
        if (!principal.counselorId().equals(appointment.getCounselorId())) {
            auditService.logAs(Role.COUNSELOR.name(), principal.accountId(), principal.displayName(),
                    "ACCESS_DENIED", "appointment", appointmentId, "越权访问他人预约");
            throw BusinessException.forbidden("只能处理本人名下的预约");
        }
        return appointment;
    }

    private void requireCounselor(Principal principal) {
        if (principal.counselorId() == null) {
            throw BusinessException.forbidden("咨询师账号未关联排班身份");
        }
    }

    private ScheduleSlot slotOf(Appointment appointment) {
        return slotRepository.findById(appointment.getSlotId())
                .orElseThrow(() -> BusinessException.notFound("预约时段不存在"));
    }

    public View appointmentView(Appointment appointment, boolean includeUser, Principal principal) {
        Counselor counselor = counselorRepository.findById(appointment.getCounselorId()).orElse(null);
        ScheduleSlot slot = slotRepository.findById(appointment.getSlotId()).orElse(null);
        View view = View.of(
                "id", appointment.getId(),
                "status", appointment.getStatus(),
                "demand", appointment.getDemand(),
                "createdAt", TimeUtil.fmt(appointment.getCreatedAt()),
                "respondedAt", TimeUtil.fmt(appointment.getRespondedAt()),
                "rejectReason", appointment.getRejectReason(),
                "cancelReason", appointment.getCancelReason(),
                "cancelledAt", TimeUtil.fmt(appointment.getCancelledAt()),
                "lateCancel", appointment.isLateCancel(),
                "counselorId", appointment.getCounselorId(),
                "counselorName", counselor == null ? null : counselor.getName(),
                "counselorTitle", counselor == null ? null : counselor.getTitle(),
                "slot", slot == null ? null : View.of(
                        "id", slot.getId(),
                        "date", TimeUtil.fmtDate(slot.getStartAt().toLocalDate()),
                        "start", TimeUtil.fmtTime(slot.getStartAt()),
                        "end", TimeUtil.fmtTime(slot.getEndAt()),
                        "startAt", TimeUtil.fmt(slot.getStartAt()),
                        "endAt", TimeUtil.fmt(slot.getEndAt())));
        if (includeUser) {
            User user = userRepository.findById(appointment.getUserId()).orElse(null);
            view.put("userNickname", user == null ? "已注销用户" : user.getNickname());
            view.put("userId", appointment.getUserId());
        }
        if (principal != null && principal.isUser() && principal.userId() != null) {
            view.put("consentGranted", consentRepository.existsByUserIdAndCounselorIdAndScopeAndGrantedTrue(
                    principal.userId(), appointment.getCounselorId(), "profile"));
        }
        return view;
    }
}
