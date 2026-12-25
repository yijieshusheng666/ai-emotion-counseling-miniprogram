package com.aimindcare.repository;

import com.aimindcare.entity.EmotionTag;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface EmotionTagRepository extends JpaRepository<EmotionTag, Long> {
    List<EmotionTag> findBySessionIdInOrderByIdDesc(Collection<Long> sessionIds);

    List<EmotionTag> findBySessionId(Long sessionId);

    long countBySessionId(Long sessionId);

    long countByRiskLevelAndCreatedAtAfter(String riskLevel, LocalDateTime after);

    void deleteBySessionIdIn(Collection<Long> sessionIds);
}
