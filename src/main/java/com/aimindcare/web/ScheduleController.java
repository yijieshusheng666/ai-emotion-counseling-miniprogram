package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.entity.ScheduleSlot;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.ScheduleService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/counselor/schedules")
public class ScheduleController {
    private final ScheduleService scheduleService;

    public ScheduleController(ScheduleService scheduleService) {
        this.scheduleService = scheduleService;
    }

    @GetMapping
    public ApiResponse<Object> list(@RequestParam(required = false) Long counselorId) {
        return ApiResponse.ok(scheduleService.list(counselorId, AuthContext.get()));
    }

    @PostMapping
    public ApiResponse<Object> create(@RequestBody SlotRequest request) {
        ScheduleSlot slot = scheduleService.create(request.counselorId(), request.startAt(),
                request.endAt(), request.capacity(), AuthContext.get());
        return ApiResponse.ok(ApiResponse.view(
                "id", slot.getId(),
                "counselorId", slot.getCounselorId(),
                "startAt", com.aimindcare.common.TimeUtil.fmt(slot.getStartAt()),
                "endAt", com.aimindcare.common.TimeUtil.fmt(slot.getEndAt()),
                "capacity", slot.getCapacity(),
                "booked", slot.getBooked(),
                "status", slot.getStatus()));
    }

    public record SlotRequest(Long counselorId, LocalDateTime startAt, LocalDateTime endAt,
                              Integer capacity) {
    }
}
