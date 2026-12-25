package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.ScheduleSlot;
import com.aimindcare.repository.ScheduleSlotRepository;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class ScheduleService {
    private final ScheduleSlotRepository slotRepository;
    private final AuditService auditService;

    public ScheduleService(ScheduleSlotRepository slotRepository, AuditService auditService) {
        this.slotRepository = slotRepository;
        this.auditService = auditService;
    }

    public List<View> list(Long counselorId, Principal principal) {
        Long target = resolveCounselorId(counselorId, principal, false);
        LocalDateTime now = TimeUtil.now();
        List<ScheduleSlot> slots = slotRepository
                .findByCounselorIdAndStartAtBetweenOrderByStartAtAsc(target, now, now.plusDays(35));
        List<View> views = new ArrayList<>();
        for (ScheduleSlot slot : slots) {
            views.add(View.of(
                    "id", slot.getId(),
                    "counselorId", slot.getCounselorId(),
                    "startAt", TimeUtil.fmt(slot.getStartAt()),
                    "endAt", TimeUtil.fmt(slot.getEndAt()),
                    "date", TimeUtil.fmtDate(slot.getStartAt().toLocalDate()),
                    "start", TimeUtil.fmtTime(slot.getStartAt()),
                    "end", TimeUtil.fmtTime(slot.getEndAt()),
                    "capacity", slot.getCapacity(),
                    "booked", slot.getBooked(),
                    "status", slot.getStatus()));
        }
        return views;
    }

    @Transactional
    public ScheduleSlot create(Long counselorId, LocalDateTime startAt, LocalDateTime endAt,
                               Integer capacity, Principal principal) {
        Long target = resolveCounselorId(counselorId, principal, true);
        if (startAt == null || endAt == null) {
            throw BusinessException.badRequest("请填写时段开始与结束时间");
        }
        if (!startAt.isBefore(endAt)) {
            throw BusinessException.badRequest("结束时间需晚于开始时间");
        }
        if (startAt.isBefore(TimeUtil.now())) {
            throw BusinessException.badRequest("不能新增已过去的时段");
        }
        if (endAt.isAfter(startAt.plusHours(6))) {
            throw BusinessException.badRequest("单个时段时长不能超过 6 小时");
        }
        int cap = capacity == null ? 1 : capacity;
        if (cap < 1 || cap > 10) {
            throw BusinessException.badRequest("容量需在 1 到 10 之间");
        }
        if (!slotRepository.findOverlapping(target, startAt, endAt).isEmpty()) {
            throw BusinessException.conflict("该时间段与已有排班重叠");
        }
        ScheduleSlot slot = new ScheduleSlot();
        slot.setCounselorId(target);
        slot.setStartAt(startAt);
        slot.setEndAt(endAt);
        slot.setCapacity(cap);
        slot.setBooked(0);
        slot.setStatus("OPEN");
        ScheduleSlot saved = slotRepository.save(slot);
        auditService.log("SCHEDULE_CREATE", "schedule_slot", saved.getId(),
                TimeUtil.fmt(startAt) + " - " + TimeUtil.fmtTime(endAt) + "，容量 " + cap);
        return saved;
    }

    private Long resolveCounselorId(Long requested, Principal principal, boolean write) {
        if (principal == null) {
            throw BusinessException.forbidden("无权访问排班");
        }
        if (principal.role() == Role.COUNSELOR) {
            if (principal.counselorId() == null) {
                throw BusinessException.forbidden("咨询师账号未关联排班身份");
            }
            if (requested != null && !requested.equals(principal.counselorId())) {
                throw BusinessException.forbidden("只能维护本人排班");
            }
            return principal.counselorId();
        }
        if (principal.role() == Role.CENTER_ADMIN) {
            if (requested == null) {
                throw BusinessException.badRequest("请指定咨询师");
            }
            return requested;
        }
        throw BusinessException.forbidden(write ? "无权维护排班" : "无权查看排班");
    }
}
