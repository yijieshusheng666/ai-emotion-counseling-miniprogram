package com.aimindcare.repository;

import com.aimindcare.entity.AnonSession;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface AnonSessionRepository extends JpaRepository<AnonSession, Long> {
    Optional<AnonSession> findFirstByDeviceKeyAndClearedFalseAndStartedAtGreaterThanEqualOrderByStartedAtDesc(
            String deviceKey, LocalDateTime from);

    List<AnonSession> findByDeviceKeyAndClearedFalseOrderByStartedAtDesc(String deviceKey);

    List<AnonSession> findByDeviceKey(String deviceKey);

    List<AnonSession> findByUserIdAndClearedFalse(Long userId);

    List<AnonSession> findByUserId(Long userId);
}
