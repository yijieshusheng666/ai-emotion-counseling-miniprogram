package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.Counselor;
import com.aimindcare.entity.ScheduleSlot;
import com.aimindcare.repository.CounselorRepository;
import com.aimindcare.repository.ScheduleSlotRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class CounselorService {
    private final CounselorRepository counselorRepository;
    private final ScheduleSlotRepository slotRepository;

    public CounselorService(CounselorRepository counselorRepository, ScheduleSlotRepository slotRepository) {
        this.counselorRepository = counselorRepository;
        this.slotRepository = slotRepository;
    }

    public List<View> list(String expertise, LocalDate availableDate) {
        LocalDateTime now = TimeUtil.now();
        LocalDateTime weekEnd = now.plusDays(7);
        List<View> views = new ArrayList<>();
        for (Counselor counselor : counselorRepository.findByStatusOrderByIdAsc("ACTIVE")) {
            if (expertise != null && !expertise.isBlank()
                    && !containsCsv(counselor.getExpertise(), expertise.trim())) {
                continue;
            }
            List<ScheduleSlot> slots = slotRepository
                    .findByCounselorIdAndStartAtAfterOrderByStartAtAsc(counselor.getId(), now);
            ScheduleSlot next = null;
            for (ScheduleSlot slot : slots) {
                if (isAvailable(slot) && (availableDate == null || slot.getStartAt().toLocalDate().equals(availableDate))) {
                    next = slot;
                    break;
                }
            }
            if (availableDate != null && next == null) {
                continue;
            }
            long availableCount = slotRepository.countAvailable(counselor.getId(), now, weekEnd);
            views.add(View.of(
                    "id", counselor.getId(),
                    "name", counselor.getName(),
                    "title", counselor.getTitle(),
                    "expertise", splitCsv(counselor.getExpertise()),
                    "methods", splitCsv(counselor.getMethods()),
                    "avatarText", counselor.getName() == null || counselor.getName().isEmpty()
                            ? "?" : counselor.getName().substring(0, 1),
                    "availableCount", availableCount,
                    "nextSlot", next == null ? null : View.of(
                            "id", next.getId(),
                            "date", TimeUtil.fmtDate(next.getStartAt().toLocalDate()),
                            "start", TimeUtil.fmtTime(next.getStartAt()),
                            "end", TimeUtil.fmtTime(next.getEndAt()))));
        }
        return views;
    }

    public View detail(Long id) {
        Counselor counselor = counselorRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("咨询师不存在"));
        if (!"ACTIVE".equals(counselor.getStatus())) {
            throw BusinessException.notFound("咨询师暂不可预约");
        }
        LocalDateTime now = TimeUtil.now();
        List<View> slots = new ArrayList<>();
        for (ScheduleSlot slot : slotRepository.findByCounselorIdAndStartAtAfterOrderByStartAtAsc(id, now)) {
            if (!isAvailable(slot)) {
                continue;
            }
            slots.add(View.of(
                    "id", slot.getId(),
                    "date", TimeUtil.fmtDate(slot.getStartAt().toLocalDate()),
                    "start", TimeUtil.fmtTime(slot.getStartAt()),
                    "end", TimeUtil.fmtTime(slot.getEndAt()),
                    "capacity", slot.getCapacity(),
                    "booked", slot.getBooked(),
                    "status", slot.getStatus()));
        }
        return View.of(
                "id", counselor.getId(),
                "name", counselor.getName(),
                "title", counselor.getTitle(),
                "expertise", splitCsv(counselor.getExpertise()),
                "methods", splitCsv(counselor.getMethods()),
                "intro", counselor.getIntro(),
                "training", counselor.getTraining(),
                "approach", counselor.getApproach(),
                "avatarText", counselor.getName() == null || counselor.getName().isEmpty()
                        ? "?" : counselor.getName().substring(0, 1),
                "slots", slots);
    }

    private boolean isAvailable(ScheduleSlot slot) {
        return "OPEN".equals(slot.getStatus()) && slot.getBooked() < slot.getCapacity()
                && slot.getStartAt().isAfter(TimeUtil.now());
    }

    private boolean containsCsv(String csv, String value) {
        for (String item : splitCsv(csv)) {
            if (item.equals(value)) {
                return true;
            }
        }
        return false;
    }

    public static List<String> splitCsv(String csv) {
        if (csv == null || csv.isBlank()) {
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (String item : csv.split(",")) {
            if (!item.isBlank()) {
                values.add(item.trim());
            }
        }
        return values;
    }
}
