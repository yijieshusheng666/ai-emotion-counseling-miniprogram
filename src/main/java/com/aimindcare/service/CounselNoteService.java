package com.aimindcare.service;

import com.aimindcare.common.ApiResponse.View;
import com.aimindcare.common.BusinessException;
import com.aimindcare.common.TimeUtil;
import com.aimindcare.config.AppProperties;
import com.aimindcare.entity.Appointment;
import com.aimindcare.entity.CounselNote;
import com.aimindcare.repository.AppointmentRepository;
import com.aimindcare.repository.CounselNoteRepository;
import com.aimindcare.security.Principal;
import com.aimindcare.security.Role;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class CounselNoteService {
    private final CounselNoteRepository repository;
    private final AppointmentRepository appointmentRepository;
    private final EncryptionService encryptionService;
    private final AuditService auditService;
    private final AppProperties properties;

    public CounselNoteService(CounselNoteRepository repository, AppointmentRepository appointmentRepository,
                              EncryptionService encryptionService, AuditService auditService,
                              AppProperties properties) {
        this.repository = repository;
        this.appointmentRepository = appointmentRepository;
        this.encryptionService = encryptionService;
        this.auditService = auditService;
        this.properties = properties;
    }

    @Transactional
    public View create(Principal principal, Long appointmentId, String summary) {
        if (principal == null || principal.role() != Role.COUNSELOR || principal.counselorId() == null) {
            throw BusinessException.forbidden("该操作仅对咨询师开放");
        }
        Appointment appointment = appointmentRepository.findById(appointmentId)
                .orElseThrow(() -> BusinessException.notFound("预约不存在"));
        if (!principal.counselorId().equals(appointment.getCounselorId())) {
            throw BusinessException.forbidden("只能为本人名下的预约录入纪要");
        }
        if (!"COMPLETED".equals(appointment.getStatus())) {
            throw BusinessException.conflict("咨询完成后才可录入纪要");
        }
        String text = summary == null ? "" : summary.trim();
        if (text.isEmpty()) {
            throw BusinessException.badRequest("纪要内容不能为空");
        }
        if (text.length() > 2000) {
            throw BusinessException.badRequest("纪要内容不能超过 2000 个字符");
        }
        CounselNote note = repository.findByAppointmentId(appointmentId).orElseGet(CounselNote::new);
        note.setAppointmentId(appointmentId);
        note.setCounselorId(principal.counselorId());
        note.setSummaryEnc(encryptionService.encrypt(text));
        note.setCreatedAt(TimeUtil.now());
        CounselNote saved = repository.save(note);
        auditService.log("COUNSEL_NOTE_SAVE", "counsel_note", saved.getId(),
                "appointment=" + appointmentId);
        return view(saved, text);
    }

    public View get(Principal principal, Long appointmentId) {
        CounselNote note = repository.findByAppointmentId(appointmentId)
                .orElseThrow(() -> BusinessException.notFound("该预约暂无咨询纪要"));
        Appointment appointment = appointmentRepository.findById(note.getAppointmentId())
                .orElseThrow(() -> BusinessException.notFound("预约不存在"));
        boolean isUser = principal != null && principal.isUser() && principal.userId() != null
                && principal.userId().equals(appointment.getUserId());
        boolean isCounselor = principal != null && principal.role() == Role.COUNSELOR
                && principal.counselorId() != null && principal.counselorId().equals(note.getCounselorId());
        if (!isUser && !isCounselor) {
            auditService.log("COUNSEL_NOTE_DENIED", "counsel_note", note.getId(), "无权查看纪要");
            throw BusinessException.forbidden("无权查看该咨询纪要");
        }
        if (isUser && !properties.getNote().isUserSummaryVisible()) {
            throw BusinessException.forbidden("按机构配置，纪要摘要暂不向本人开放");
        }
        auditService.logView("COUNSEL_NOTE_VIEW", "counsel_note", note.getId());
        View view = view(note, encryptionService.decrypt(note.getSummaryEnc()));
        view.put("appointmentId", appointmentId);
        return view;
    }

    public List<View> listMine(Principal principal) {
        if (principal == null || principal.role() != Role.COUNSELOR || principal.counselorId() == null) {
            throw BusinessException.forbidden("该操作仅对咨询师开放");
        }
        List<View> views = new ArrayList<>();
        for (CounselNote note : repository.findByCounselorIdOrderByCreatedAtDesc(principal.counselorId())) {
            views.add(view(note, encryptionService.decrypt(note.getSummaryEnc())));
        }
        return views;
    }

    private View view(CounselNote note, String summary) {
        return View.of(
                "id", note.getId(),
                "appointmentId", note.getAppointmentId(),
                "counselorId", note.getCounselorId(),
                "summary", summary,
                "createdAt", TimeUtil.fmt(note.getCreatedAt()));
    }
}
