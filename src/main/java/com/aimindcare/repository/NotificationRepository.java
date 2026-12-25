package com.aimindcare.repository;

import com.aimindcare.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    List<Notification> findByRecipientTypeAndRecipientIdOrderByCreatedAtDesc(String recipientType, Long recipientId);

    long countByRecipientTypeAndRecipientIdAndReadFlagFalse(String recipientType, Long recipientId);

    boolean existsByRecipientTypeAndRecipientIdAndTypeAndRelatedTypeAndRelatedId(
            String recipientType, Long recipientId, String type, String relatedType, Long relatedId);

    void deleteByRecipientTypeAndRecipientId(String recipientType, Long recipientId);
}
