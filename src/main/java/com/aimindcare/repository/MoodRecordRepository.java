package com.aimindcare.repository;

import com.aimindcare.entity.MoodRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface MoodRecordRepository extends JpaRepository<MoodRecord, Long> {
    List<MoodRecord> findByUserIdOrderByRecordedAtDesc(Long userId);

    List<MoodRecord> findByUserIdAndRecordedAtAfterOrderByRecordedAtAsc(Long userId, LocalDateTime after);

    List<MoodRecord> findByUserIdAndRecordedAtBetweenOrderByRecordedAtAsc(
            Long userId, LocalDateTime from, LocalDateTime to);

    long countByUserId(Long userId);

    void deleteByUserId(Long userId);
}
