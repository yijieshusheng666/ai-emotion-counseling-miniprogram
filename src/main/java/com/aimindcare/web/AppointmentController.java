package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.security.AuthContext;
import com.aimindcare.service.AppointmentService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/appointments")
public class AppointmentController {
    private final AppointmentService appointmentService;

    public AppointmentController(AppointmentService appointmentService) {
        this.appointmentService = appointmentService;
    }

    @PostMapping
    public ApiResponse<Object> create(@RequestBody CreateRequest request) {
        return ApiResponse.ok(appointmentService.create(AuthContext.get(), request.counselorId(),
                request.slotId(), request.demand()));
    }

    @GetMapping
    public ApiResponse<Object> list() {
        return ApiResponse.ok(appointmentService.list(AuthContext.get()));
    }

    @GetMapping("/{id}")
    public ApiResponse<Object> detail(@PathVariable Long id) {
        return ApiResponse.ok(appointmentService.detail(id, AuthContext.get()));
    }

    @PutMapping("/{id}/accept")
    public ApiResponse<Object> accept(@PathVariable Long id) {
        return ApiResponse.ok(appointmentService.accept(id, AuthContext.get()));
    }

    @PutMapping("/{id}/reject")
    public ApiResponse<Object> reject(@PathVariable Long id, @RequestBody RejectRequest request) {
        return ApiResponse.ok(appointmentService.reject(id, request.reason(), AuthContext.get()));
    }

    @PutMapping("/{id}/complete")
    public ApiResponse<Object> complete(@PathVariable Long id) {
        return ApiResponse.ok(appointmentService.complete(id, AuthContext.get()));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Object> cancel(@PathVariable Long id,
                                      @RequestParam(required = false) String reason) {
        return ApiResponse.ok(appointmentService.cancel(id, reason, AuthContext.get()));
    }

    @GetMapping("/{id}/profile")
    public ApiResponse<Object> profile(@PathVariable Long id) {
        return ApiResponse.ok(appointmentService.profile(id, AuthContext.get()));
    }

    public record CreateRequest(Long counselorId, Long slotId, String demand) {
    }

    public record RejectRequest(String reason) {
    }
}
