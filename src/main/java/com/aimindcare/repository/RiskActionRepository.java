package com.aimindcare.repository;

import com.aimindcare.entity.RiskAction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface RiskActionRepository extends JpaRepository<RiskAction, Long> {
    List<RiskAction> findByEventIdOrderByCreatedAtAsc(Long eventId);
}
