package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.entity.Consent;
import com.aimindcare.entity.Counselor;
import com.aimindcare.repository.ConsentRepository;
import com.aimindcare.repository.CounselorRepository;
import com.aimindcare.security.Principal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class ConsentService {
    private final ConsentRepository repository;
    private final CounselorRepository counselorRepository;
    private final AuditService auditService;

    public ConsentService(ConsentRepository repository, CounselorRepository counselorRepository,
                          AuditService auditService) {
        this.repository = repository;
        this.counselorRepository = counselorRepository;
        this.auditService = auditService;
    }

    @Transactional
    public View update(Principal principal, Long counselorId, String scope, boolean granted) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            throw BusinessException.forbidden("请先完成身份绑定后再管理授权");
        }
        if (counselorId == null) {
            throw BusinessException.badRequest("请指定咨询师");
        }
        String scopeValue = scope == null || scope.isBlank() ? "profile" : scope.trim();
        if (!"profile".equals(scopeValue)) {
            throw BusinessException.badRequest("不支持的授权范围");
        }
        Counselor counselor = counselorRepository.findById(counselorId)
                .orElseThrow(() -> BusinessException.notFound("咨询师不存在"));
        Consent consent = repository.findByUserIdAndCounselorIdAndScope(
                        principal.userId(), counselorId, scopeValue)
                .orElseGet(Consent::new);
        consent.setUserId(principal.userId());
        consent.setCounselorId(counselorId);
        consent.setScope(scopeValue);
        consent.setGranted(granted);
        consent.setUpdatedAt(TimeUtil.now());
        Consent saved = repository.save(consent);
        auditService.log(granted ? "CONSENT_GRANT" : "CONSENT_REVOKE", "consent", saved.getId(),
                "counselor=" + counselor.getName() + "，scope=" + scopeValue);
        return View.of(
                "id", saved.getId(),
                "counselorId", counselorId,
                "counselorName", counselor.getName(),
                "scope", saved.getScope(),
                "granted", saved.isGranted(),
                "updatedAt", TimeUtil.fmt(saved.getUpdatedAt()));
    }

    public List<View> list(Principal principal) {
        if (principal == null || !principal.isUser() || principal.userId() == null) {
            return List.of();
        }
        List<View> views = new ArrayList<>();
        for (Consent consent : repository.findByUserId(principal.userId())) {
            Counselor counselor = counselorRepository.findById(consent.getCounselorId()).orElse(null);
            views.add(View.of(
                    "id", consent.getId(),
                    "counselorId", consent.getCounselorId(),
                    "counselorName", counselor == null ? "未知咨询师" : counselor.getName(),
                    "scope", consent.getScope(),
                    "granted", consent.isGranted(),
                    "updatedAt", TimeUtil.fmt(consent.getUpdatedAt())));
        }
        return views;
    }
}
