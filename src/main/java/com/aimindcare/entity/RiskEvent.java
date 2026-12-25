package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "risk_event", indexes = {
        @Index(name = "idx_risk_status_time", columnList = "status,created_at"),
        @Index(name = "idx_risk_user", columnList = "user_id"),
        @Index(name = "idx_risk_session", columnList = "session_id")
})
@Getter
@Setter
@NoArgsConstructor
public class RiskEvent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "user_id")
    private Long userId;

    /** LOW / MEDIUM / HIGH */
    @Column(nullable = false, length = 20)
    private String level;

    /** RULE / MODEL */
    @Column(name = "trigger_type", nullable = false, length = 20)
    private String triggerType;

    /** 仅触发片段，非完整对话 */
    @Column(name = "snippet_enc", length = 4000)
    private String snippetEnc;

    /** PENDING / IN_PROGRESS / CLOSED / REFERRED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "handler_id")
    private Long handlerId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    /** 判定理由（AC-07 要求可查） */
    @Column(length = 500)
    private String reason;
}
