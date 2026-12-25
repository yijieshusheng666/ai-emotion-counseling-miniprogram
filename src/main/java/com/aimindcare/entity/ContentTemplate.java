package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * AI 回复模板与引导话题（FR-07-02）。发布前需审核，仅 APPROVED 内容对外生效。
 */
@Entity
@Table(name = "content_template", uniqueConstraints = {
        @UniqueConstraint(name = "uk_template_code", columnNames = "code")
})
@Getter
@Setter
@NoArgsConstructor
public class ContentTemplate {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** REPLY / TOPIC */
    @Column(nullable = false, length = 20)
    private String type;

    /** 模板编码，如 REPLY_ANXIETY、TOPIC_SLEEP */
    @Column(nullable = false, length = 60)
    private String code;

    @Column(nullable = false, length = 2000)
    private String content;

    /** PENDING / APPROVED / REJECTED */
    @Column(nullable = false, length = 20)
    private String status = "PENDING";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
