package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.RiskEvent;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import com.aimindcare.service.AuditService;
import com.aimindcare.service.RiskService;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@RestController
@RequestMapping("/api/risk-events")
public class RiskController {
    private final RiskService riskService;
    private final AuditService auditService;

    public RiskController(RiskService riskService, AuditService auditService) {
        this.riskService = riskService;
        this.auditService = auditService;
    }

    @GetMapping
    public ApiResponse<Object> list(@RequestParam(required = false) String level,
                                    @RequestParam(required = false) String status,
                                    @RequestParam(required = false) LocalDate from,
                                    @RequestParam(required = false) LocalDate to) {
        Principal principal = AuthContext.get();
        if (principal.role() != Role.CRISIS_SPECIALIST && principal.role() != Role.CENTER_ADMIN
                && principal.role() != Role.SYSTEM_ADMIN) {
            throw com.aimindcare.common.BusinessException.forbidden("当前角色无权查看风险事件");
        }
        LocalDateTime fromTime = from == null ? null : TimeUtil.startOfDay(from);
        LocalDateTime toTime = to == null ? null : TimeUtil.startOfDay(to.plusDays(1));
        List<RiskEvent> events = riskService.list(level, status, fromTime, toTime);
        boolean includeSnippet = principal.role() == Role.CRISIS_SPECIALIST;
        List<ApiResponse.View> items = new ArrayList<>();
        for (RiskEvent event : events) {
            items.add(riskService.eventView(event, includeSnippet));
        }
        auditService.logView("RISK_EVENTS_VIEW", "risk_event_list", principal.role().name());
        return ApiResponse.ok(ApiResponse.view(
                "items", items,
                "stats", riskService.stats(),
                "snippetVisible", includeSnippet));
    }

    @PostMapping("/{id}/actions")
    public ApiResponse<Object> action(@PathVariable Long id, @RequestBody ActionRequest request) {
        var action = riskService.act(id, request.action(), request.note(), AuthContext.get());
        return ApiResponse.ok(ApiResponse.view(
                "id", action.getId(),
                "eventId", action.getEventId(),
                "action", action.getAction(),
                "note", action.getNote(),
                "createdAt", TimeUtil.fmt(action.getCreatedAt())));
    }

    public record ActionRequest(String action, String note) {
    }
}
