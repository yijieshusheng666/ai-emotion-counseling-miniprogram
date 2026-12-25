package com.aimindcare.web;

import com.aimindcare.common.ApiResponse;
import com.aimindcare.entity.Account;
import com.aimindcare.entity.Counselor;
import com.aimindcare.entity.Organization;
import com.aimindcare.security.AuthContext;
import com.aimindcare.security.Role;
import com.aimindcare.service.AdminService;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminController {
    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/organizations")
    public ApiResponse<Object> organizations() {
        AuthContext.require(Role.CENTER_ADMIN, Role.SYSTEM_ADMIN);
        return ApiResponse.ok(adminService.organizations());
    }

    @PostMapping("/organizations")
    public ApiResponse<Object> createOrganization(@RequestBody OrganizationRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        Organization organization = adminService.createOrganization(request.name());
        return ApiResponse.ok(ApiResponse.view("id", organization.getId(), "name", organization.getName(),
                "status", organization.getStatus()));
    }

    @GetMapping("/counselors")
    public ApiResponse<Object> counselors() {
        AuthContext.require(Role.CENTER_ADMIN);
        return ApiResponse.ok(adminService.counselors());
    }

    @PostMapping("/counselors")
    public ApiResponse<Object> createCounselor(@RequestBody CounselorRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        Counselor counselor = adminService.createCounselor(request.orgId(), request.name(), request.title(),
                request.expertise(), request.methods(), request.intro(), request.training(), request.approach());
        return ApiResponse.ok(ApiResponse.view("id", counselor.getId(), "name", counselor.getName(),
                "status", counselor.getStatus()));
    }

    @PutMapping("/counselors/{id}/status")
    public ApiResponse<Object> updateCounselorStatus(@PathVariable Long id,
                                                     @RequestBody StatusRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        Counselor counselor = adminService.updateCounselorStatus(id, request.status());
        return ApiResponse.ok(ApiResponse.view("id", counselor.getId(), "name", counselor.getName(),
                "status", counselor.getStatus()));
    }

    @GetMapping("/accounts")
    public ApiResponse<Object> accounts() {
        AuthContext.require(Role.SYSTEM_ADMIN);
        return ApiResponse.ok(adminService.accounts());
    }

    @PostMapping("/accounts")
    public ApiResponse<Object> createAccount(@RequestBody AccountRequest request) {
        AuthContext.require(Role.SYSTEM_ADMIN);
        Account account = adminService.createAccount(request.username(), request.password(),
                request.role(), request.counselorId(), request.orgId(), request.displayName());
        return ApiResponse.ok(ApiResponse.view("id", account.getId(), "username", account.getUsername(),
                "role", account.getRole(), "displayName", account.getDisplayName(),
                "counselorId", account.getCounselorId(), "status", account.getStatus()));
    }

    @GetMapping("/audit-logs")
    public ApiResponse<Object> auditLogs(@RequestParam(defaultValue = "0") int page,
                                         @RequestParam(defaultValue = "20") int size) {
        AuthContext.require(Role.SYSTEM_ADMIN);
        return ApiResponse.ok(adminService.auditLogs(page, size));
    }

    @GetMapping("/templates")
    public ApiResponse<Object> templates() {
        AuthContext.require(Role.CENTER_ADMIN);
        return ApiResponse.ok(adminService.templates());
    }

    @PutMapping("/templates/{id}")
    public ApiResponse<Object> updateTemplate(@PathVariable Long id, @RequestBody StatusRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        var template = adminService.updateTemplateStatus(id, request.status());
        return ApiResponse.ok(ApiResponse.view("id", template.getId(), "code", template.getCode(),
                "status", template.getStatus()));
    }

    @GetMapping("/risk-keywords")
    public ApiResponse<Object> riskKeywords() {
        AuthContext.require(Role.CENTER_ADMIN);
        return ApiResponse.ok(adminService.riskKeywords());
    }

    @PostMapping("/risk-keywords")
    public ApiResponse<Object> createKeyword(@RequestBody KeywordRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        var keyword = adminService.createKeyword(request.keyword(), request.level());
        return ApiResponse.ok(ApiResponse.view("id", keyword.getId(), "keyword", keyword.getKeyword(),
                "level", keyword.getLevel(), "enabled", keyword.isEnabled()));
    }

    @PutMapping("/risk-keywords/{id}")
    public ApiResponse<Object> toggleKeyword(@PathVariable Long id, @RequestBody ToggleRequest request) {
        AuthContext.require(Role.CENTER_ADMIN);
        var keyword = adminService.toggleKeyword(id, Boolean.TRUE.equals(request.enabled()));
        return ApiResponse.ok(ApiResponse.view("id", keyword.getId(), "keyword", keyword.getKeyword(),
                "level", keyword.getLevel(), "enabled", keyword.isEnabled()));
    }

    @GetMapping("/config")
    public ApiResponse<Object> config() {
        AuthContext.require(Role.SYSTEM_ADMIN);
        return ApiResponse.ok(adminService.config());
    }

    @GetMapping("/stats")
    public ApiResponse<Object> stats() {
        AuthContext.require(Role.CENTER_ADMIN, Role.SYSTEM_ADMIN);
        return ApiResponse.ok(adminService.appointmentStats());
    }

    public record OrganizationRequest(String name) {
    }

    public record CounselorRequest(Long orgId, String name, String title, String expertise, String methods,
                                   String intro, String training, String approach) {
    }

    public record StatusRequest(String status) {
    }

    public record AccountRequest(String username, String password, String role, Long counselorId, Long orgId,
                                 String displayName) {
    }

    public record KeywordRequest(String keyword, String level) {
    }

    public record ToggleRequest(Boolean enabled) {
    }
}
