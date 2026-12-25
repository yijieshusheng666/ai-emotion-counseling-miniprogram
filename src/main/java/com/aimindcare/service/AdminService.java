package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.*;
import com.aimindcare.repository.*;
import com.aimindcare.security.PasswordHasher;
import com.aimindcare.security.Principal;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
public class AdminService {
    private static final Set<String> ACCOUNT_ROLES = Set.of(
            "COUNSELOR", "CENTER_ADMIN", "CRISIS_SPECIALIST", "SYSTEM_ADMIN");
    private static final Set<String> COUNSELOR_STATUSES = Set.of(
            "ACTIVE", "PENDING", "REJECTED", "SUSPENDED");
    private static final Set<String> TEMPLATE_STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");

    private final OrganizationRepository organizationRepository;
    private final CounselorRepository counselorRepository;
    private final AccountRepository accountRepository;
    private final AppointmentRepository appointmentRepository;
    private final AuditLogRepository auditLogRepository;
    private final ContentTemplateRepository templateRepository;
    private final RiskKeywordRepository keywordRepository;
    private final AuditService auditService;
    private final AppProperties properties;

    public AdminService(OrganizationRepository organizationRepository, CounselorRepository counselorRepository,
                        AccountRepository accountRepository, AppointmentRepository appointmentRepository,
                        AuditLogRepository auditLogRepository, ContentTemplateRepository templateRepository,
                        RiskKeywordRepository keywordRepository, AuditService auditService,
                        AppProperties properties) {
        this.organizationRepository = organizationRepository;
        this.counselorRepository = counselorRepository;
        this.accountRepository = accountRepository;
        this.appointmentRepository = appointmentRepository;
        this.auditLogRepository = auditLogRepository;
        this.templateRepository = templateRepository;
        this.keywordRepository = keywordRepository;
        this.auditService = auditService;
        this.properties = properties;
    }

    public List<View> organizations() {
        List<View> views = new ArrayList<>();
        for (Organization organization : organizationRepository.findAllByOrderByIdAsc()) {
            views.add(View.of("id", organization.getId(), "name", organization.getName(),
                    "status", organization.getStatus()));
        }
        return views;
    }

    @Transactional
    public Organization createOrganization(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty() || value.length() > 100) {
            throw BusinessException.badRequest("机构名称需为 1 到 100 个字符");
        }
        Organization organization = new Organization();
        organization.setName(value);
        organization.setStatus("ACTIVE");
        Organization saved = organizationRepository.save(organization);
        auditService.log("ORG_CREATE", "organization", saved.getId(), value);
        return saved;
    }

    public List<View> counselors() {
        List<View> views = new ArrayList<>();
        for (Counselor counselor : counselorRepository.findAllByOrderByIdAsc()) {
            views.add(counselorAdminView(counselor));
        }
        return views;
    }

    public View counselorAdminView(Counselor counselor) {
        long pending = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "PENDING");
        long confirmed = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "CONFIRMED");
        long completed = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "COMPLETED");
        long rejected = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "REJECTED");
        long cancelled = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "CANCELLED");
        long noShow = appointmentRepository.countByCounselorIdAndStatus(counselor.getId(), "NO_SHOW");

        double avgResponseHours = 0;
        int responded = 0;
        long responseMillis = 0;
        for (Appointment appointment : appointmentRepository.findByCounselorIdOrderByCreatedAtDesc(counselor.getId())) {
            if (appointment.getRespondedAt() != null) {
                responded++;
                responseMillis += Duration.between(appointment.getCreatedAt(), appointment.getRespondedAt()).toMillis();
            }
        }
        if (responded > 0) {
            avgResponseHours = Math.round((responseMillis / responded / 3_600_000.0) * 10.0) / 10.0;
        }

        return View.of(
                "id", counselor.getId(),
                "name", counselor.getName(),
                "orgId", counselor.getOrgId(),
                "title", counselor.getTitle(),
                "expertise", CounselorService.splitCsv(counselor.getExpertise()),
                "methods", CounselorService.splitCsv(counselor.getMethods()),
                "intro", counselor.getIntro(),
                "training", counselor.getTraining(),
                "approach", counselor.getApproach(),
                "status", counselor.getStatus(),
                "stats", View.of(
                        "total", appointmentRepository.countByCounselorId(counselor.getId()),
                        "pending", pending,
                        "confirmed", confirmed,
                        "completed", completed,
                        "rejected", rejected,
                        "cancelled", cancelled,
                        "noShow", noShow,
                        "avgResponseHours", avgResponseHours));
    }

    @Transactional
    public Counselor createCounselor(Long orgId, String name, String title, String expertise,
                                     String methods, String intro, String training, String approach) {
        if (orgId == null || !organizationRepository.existsById(orgId)) {
            throw BusinessException.badRequest("请选择有效机构");
        }
        if (name == null || name.isBlank() || name.length() > 50) {
            throw BusinessException.badRequest("咨询师姓名需为 1 到 50 个字符");
        }
        if (title == null || title.isBlank() || title.length() > 100) {
            throw BusinessException.badRequest("请填写咨询师资质/职称");
        }
        Counselor counselor = new Counselor();
        counselor.setName(name.trim());
        counselor.setOrgId(orgId);
        counselor.setTitle(title.trim());
        counselor.setExpertise(expertise == null ? null : expertise.trim());
        counselor.setMethods(methods == null ? null : methods.trim());
        counselor.setIntro(intro == null ? null : intro.trim());
        counselor.setTraining(training == null ? null : training.trim());
        counselor.setApproach(approach == null ? null : approach.trim());
        counselor.setStatus("PENDING");
        Counselor saved = counselorRepository.save(counselor);
        auditService.log("COUNSELOR_CREATE", "counselor", saved.getId(),
                "提交资质审核：" + counselor.getName());
        return saved;
    }

    @Transactional
    public Counselor updateCounselorStatus(Long id, String status) {
        if (status == null || !COUNSELOR_STATUSES.contains(status)) {
            throw BusinessException.badRequest("咨询师状态不在允许范围内");
        }
        Counselor counselor = counselorRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("咨询师不存在"));
        counselor.setStatus(status);
        counselorRepository.save(counselor);
        auditService.log("COUNSELOR_STATUS", "counselor", id, status);
        return counselor;
    }

    public List<View> accounts() {
        List<View> views = new ArrayList<>();
        for (Account account : accountRepository.findAllByOrderByIdAsc()) {
            views.add(View.of(
                    "id", account.getId(),
                    "username", account.getUsername(),
                    "role", account.getRole(),
                    "displayName", account.getDisplayName(),
                    "counselorId", account.getCounselorId(),
                    "orgId", account.getOrgId(),
                    "status", account.getStatus()));
        }
        return views;
    }

    @Transactional
    public Account createAccount(String username, String password, String role, Long counselorId,
                                 Long orgId, String displayName) {
        String name = username == null ? "" : username.trim();
        if (!name.matches("^[A-Za-z0-9_]{4,40}$")) {
            throw BusinessException.badRequest("账号需为 4 到 40 位字母、数字或下划线");
        }
        if (accountRepository.findByUsername(name).isPresent()) {
            throw BusinessException.conflict("账号已存在");
        }
        if (password == null || password.length() < 8 || password.length() > 64) {
            throw BusinessException.badRequest("密码需为 8 到 64 个字符");
        }
        if (role == null || !ACCOUNT_ROLES.contains(role)) {
            throw BusinessException.badRequest("账号角色不在允许范围内");
        }
        if ("COUNSELOR".equals(role) && counselorId == null) {
            throw BusinessException.badRequest("咨询师账号必须关联咨询师");
        }
        if (counselorId != null && !counselorRepository.existsById(counselorId)) {
            throw BusinessException.badRequest("关联咨询师不存在");
        }
        Account account = new Account();
        account.setUsername(name);
        account.setPasswordHash(PasswordHasher.hash(password));
        account.setRole(role);
        account.setCounselorId(counselorId);
        account.setOrgId(orgId);
        account.setDisplayName(displayName == null || displayName.isBlank() ? name : displayName.trim());
        account.setStatus("ACTIVE");
        Account saved = accountRepository.save(account);
        auditService.log("ACCOUNT_CREATE", "account", saved.getId(), name + " / " + role);
        return saved;
    }

    public View auditLogs(int page, int size) {
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        Page<AuditLog> result = auditLogRepository
                .findAllByOrderByCreatedAtDesc(PageRequest.of(safePage, safeSize));
        List<View> items = new ArrayList<>();
        for (AuditLog log : result.getContent()) {
            items.add(View.of(
                    "id", log.getId(),
                    "actorType", log.getActorType(),
                    "actorName", log.getActorName(),
                    "userId", log.getUserId(),
                    "action", log.getAction(),
                    "targetType", log.getTargetType(),
                    "targetId", log.getTargetId(),
                    "detail", log.getDetail(),
                    "createdAt", TimeUtil.fmt(log.getCreatedAt())));
        }
        return View.of("page", safePage, "size", safeSize, "total", result.getTotalElements(),
                "items", items);
    }

    public List<View> templates() {
        List<View> views = new ArrayList<>();
        for (ContentTemplate template : templateRepository.findAllByOrderByTypeAscCodeAsc()) {
            views.add(View.of(
                    "id", template.getId(),
                    "type", template.getType(),
                    "code", template.getCode(),
                    "content", template.getContent(),
                    "status", template.getStatus(),
                    "updatedAt", TimeUtil.fmt(template.getUpdatedAt())));
        }
        return views;
    }

    @Transactional
    public ContentTemplate updateTemplateStatus(Long id, String status) {
        if (status == null || !TEMPLATE_STATUSES.contains(status)) {
            throw BusinessException.badRequest("模板状态不在允许范围内");
        }
        ContentTemplate template = templateRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("模板不存在"));
        template.setStatus(status);
        template.setUpdatedAt(TimeUtil.now());
        templateRepository.save(template);
        auditService.log("TEMPLATE_REVIEW", "content_template", id, template.getCode() + " / " + status);
        return template;
    }

    public List<View> riskKeywords() {
        List<View> views = new ArrayList<>();
        for (RiskKeyword keyword : keywordRepository.findAllByOrderByLevelAscKeywordAsc()) {
            views.add(View.of("id", keyword.getId(), "keyword", keyword.getKeyword(),
                    "level", keyword.getLevel(), "enabled", keyword.isEnabled(),
                    "createdAt", TimeUtil.fmt(keyword.getCreatedAt())));
        }
        return views;
    }

    @Transactional
    public RiskKeyword createKeyword(String keyword, String level) {
        String value = keyword == null ? "" : keyword.trim();
        if (value.isEmpty() || value.length() > 60) {
            throw BusinessException.badRequest("关键词需为 1 到 60 个字符");
        }
        if (!"HIGH".equals(level) && !"MEDIUM".equals(level)) {
            throw BusinessException.badRequest("关键词等级需为 HIGH 或 MEDIUM");
        }
        RiskKeyword entity = keywordRepository.findByKeywordAndLevel(value, level).orElseGet(RiskKeyword::new);
        entity.setKeyword(value);
        entity.setLevel(level);
        entity.setEnabled(true);
        if (entity.getId() == null) {
            entity.setCreatedAt(TimeUtil.now());
        }
        RiskKeyword saved = keywordRepository.save(entity);
        auditService.log("RISK_KEYWORD_ADD", "risk_keyword", saved.getId(), value + " / " + level);
        return saved;
    }

    @Transactional
    public RiskKeyword toggleKeyword(Long id, boolean enabled) {
        RiskKeyword keyword = keywordRepository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("关键词不存在"));
        keyword.setEnabled(enabled);
        keywordRepository.save(keyword);
        auditService.log("RISK_KEYWORD_TOGGLE", "risk_keyword", id, enabled ? "启用" : "停用");
        return keyword;
    }

    public View config() {
        AppProperties.Crisis crisis = properties.getCrisis();
        AppProperties.Appointment appointment = properties.getAppointment();
        return View.of(
                "crisis", View.of(
                        "hotline", crisis.getHotline(),
                        "campusAddress", crisis.getCampusAddress(),
                        "campusPhone", crisis.getCampusPhone(),
                        "emergency", crisis.getEmergency()),
                "appointment", View.of(
                        "acceptTimeoutHours", appointment.getAcceptTimeoutHours(),
                        "autoCancelHours", appointment.getAutoCancelHours(),
                        "cancelFreeHours", appointment.getCancelFreeHours(),
                        "lateCancelLimit", appointment.getLateCancelLimit(),
                        "lateCancelWindowDays", appointment.getLateCancelWindowDays(),
                        "restrictionDays", appointment.getRestrictionDays()),
                "reminderHours", properties.getReminder().getHoursBefore(),
                "noteUserVisible", properties.getNote().isUserSummaryVisible());
    }

    /** 供风险看板聚合使用（FR-06-02）。 */
    public View appointmentStats() {
        return View.of(
                "total", appointmentRepository.count(),
                "pending", countAll("PENDING"),
                "confirmed", countAll("CONFIRMED"),
                "completed", countAll("COMPLETED"),
                "cancelled", countAll("CANCELLED"),
                "rejected", countAll("REJECTED"),
                "noShow", countAll("NO_SHOW"),
                "generatedAt", TimeUtil.fmt(TimeUtil.now()));
    }

    private long countAll(String status) {
        return appointmentRepository.findByStatus(status).size();
    }
}
