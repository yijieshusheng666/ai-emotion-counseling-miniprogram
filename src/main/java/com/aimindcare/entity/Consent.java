package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "consent", uniqueConstraints = {
        @UniqueConstraint(name = "uk_consent", columnNames = {"user_id", "counselor_id", "scope"})
})
@Getter
@Setter
@NoArgsConstructor
public class Consent {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "counselor_id", nullable = false)
    private Long counselorId;

    @Column(nullable = false, length = 50)
    private String scope = "profile";

    @Column(nullable = false)
    private boolean granted = false;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
