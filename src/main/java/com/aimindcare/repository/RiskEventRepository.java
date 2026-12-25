package com.aimindcare.repository;

import com.aimindcare.entity.RiskEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface RiskEventRepository extends JpaRepository<RiskEvent, Long> {
    List<RiskEvent> findAllByOrderByCreatedAtDesc();

    List<RiskEvent> findByStatusOrderByCreatedAtAsc(String status);

    List<RiskEvent> findByStatusAndCreatedAtBefore(String status, LocalDateTime before);

    List<RiskEvent> findBySessionIdOrderByCreatedAtDesc(Long sessionId);

    List<RiskEvent> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByStatus(String status);

    long countByLevel(String level);

    long countByUserId(Long userId);
}
