package com.aimindcare.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDateTime;

@Entity
@Table(name = "message", indexes = {
        @Index(name = "idx_message_session", columnList = "session_id")
})
@Getter
@Setter
@NoArgsConstructor
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    /** USER / ASSISTANT */
    @Column(nullable = false, length = 20)
    private String role;

    @Column(name = "content_enc", nullable = false, length = 8000)
    private String contentEnc;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;
}
