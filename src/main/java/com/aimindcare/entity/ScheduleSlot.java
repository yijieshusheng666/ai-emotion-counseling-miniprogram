package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "schedule_slot", indexes = {
        @Index(name = "idx_slot_counselor_time", columnList = "counselor_id,start_at")
})
@Getter
@Setter
@NoArgsConstructor
public class ScheduleSlot {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "counselor_id", nullable = false)
    private Long counselorId;

    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    @Column(name = "end_at", nullable = false)
    private LocalDateTime endAt;

    @Column(nullable = false)
    private Integer capacity = 1;

    @Column(nullable = false)
    private Integer booked = 0;

    /** OPEN / FULL / CLOSED */
    @Column(nullable = false, length = 20)
    private String status = "OPEN";
}
