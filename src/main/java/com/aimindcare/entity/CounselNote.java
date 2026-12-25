package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "counsel_note", uniqueConstraints = {
        @UniqueConstraint(name = "uk_note_appointment", columnNames = "appointment_id")
})
@Getter
@Setter
@NoArgsConstructor
public class CounselNote {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "appointment_id", nullable = false)
    private Long appointmentId;

    @Column(name = "counselor_id", nullable = false)
    private Long counselorId;

    @Column(name = "summary_enc", nullable = false, length = 8000)
    private String summaryEnc;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
