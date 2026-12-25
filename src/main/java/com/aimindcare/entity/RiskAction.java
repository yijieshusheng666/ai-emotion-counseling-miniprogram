package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "risk_action", indexes = {
        @Index(name = "idx_action_event", columnList = "event_id")
})
@Getter
@Setter
@NoArgsConstructor
public class RiskAction {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "event_id", nullable = false)
    private Long eventId;

    /** 电话联系 / 安排紧急面询 / 转介校外机构 / 上报院系 / 记录为误报 */
    @Column(nullable = false, length = 50)
    private String action;

    @Column(length = 2000)
    private String note;

    @Column(name = "operator_id", nullable = false)
    private Long operatorId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
