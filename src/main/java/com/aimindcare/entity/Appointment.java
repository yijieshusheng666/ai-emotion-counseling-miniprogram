package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "appointment", indexes = {
        @Index(name = "idx_appointment_user", columnList = "user_id"),
        @Index(name = "idx_appointment_counselor", columnList = "counselor_id"),
        @Index(name = "idx_appointment_status_time", columnList = "status,created_at")
})
@Getter
@Setter
@NoArgsConstructor
public class Appointment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 用户申请删除数据后置空，保留匿名统计 */
    @Column(name = "user_id")
    private Long userId;

    @Column(name = "counselor_id", nullable = false)
    private Long counselorId;

    @Column(name = "slot_id", nullable = false)
    private Long slotId;

    /** 简要诉求，不超过 200 字 */
    @Column(length = 500)
    private String demand;

    /** PENDING / CONFIRMED / COMPLETED / CANCELLED / REJECTED / NO_SHOW */
    @Column(nullable = false, length = 20)
    private String status;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "responded_at")
    private LocalDateTime respondedAt;

    /** 拒绝原因：时段冲突 / 超出擅长范围 / 需转介其他咨询师 */
    @Column(name = "reject_reason", length = 300)
    private String rejectReason;

    @Column(name = "cancel_reason", length = 300)
    private String cancelReason;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    /** 咨询开始前 24 小时内取消记为一次迟到取消 */
    @Column(name = "late_cancel", nullable = false)
    private boolean lateCancel = false;
}
