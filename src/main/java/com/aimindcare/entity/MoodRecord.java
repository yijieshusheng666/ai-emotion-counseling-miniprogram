package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "mood_record", indexes = {
        @Index(name = "idx_mood_user_time", columnList = "user_id,recorded_at")
})
@Getter
@Setter
@NoArgsConstructor
public class MoodRecord {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    /** 0-100 */
    @Column(nullable = false)
    private Integer score;

    @Column(length = 300)
    private String tags;

    /** 应用层加密后写入（字段名沿用文档定义） */
    @Column(length = 4000)
    private String note;

    @Column(name = "recorded_at", nullable = false)
    private LocalDateTime recordedAt;
}
