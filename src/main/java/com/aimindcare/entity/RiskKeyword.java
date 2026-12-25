package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "risk_keyword", uniqueConstraints = {
        @UniqueConstraint(name = "uk_risk_keyword", columnNames = {"keyword", "level"})
})
@Getter
@Setter
@NoArgsConstructor
public class RiskKeyword {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 60)
    private String keyword;

    /** HIGH / MEDIUM */
    @Column(nullable = false, length = 20)
    private String level;

    @Column(nullable = false)
    private boolean enabled = true;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
