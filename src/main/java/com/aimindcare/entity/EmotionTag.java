package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "emotion_tag", indexes = {
        @Index(name = "idx_emotion_session", columnList = "session_id"),
        @Index(name = "idx_emotion_message", columnList = "message_id")
})
@Getter
@Setter
@NoArgsConstructor
public class EmotionTag {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "message_id", nullable = false)
    private Long messageId;

    @Column(nullable = false, length = 30)
    private String category;

    /** 0-100 */
    @Column(nullable = false)
    private Integer intensity;

    @Column(length = 500)
    private String keywords;

    /** LOW / MEDIUM / HIGH，由风险判定写入，供趋势与摘要使用 */
    @Column(name = "risk_level", length = 20)
    private String riskLevel;

    @Column(name = "risk_reason", length = 500)
    private String riskReason;

    /** 用于中危归档与周度风险汇总 */
    @Column(name = "created_at")
    private LocalDateTime createdAt;
}
