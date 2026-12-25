package com.aimindcare.repository;

import com.aimindcare.entity.Consent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ConsentRepository extends JpaRepository<Consent, Long> {
    Optional<Consent> findByUserIdAndCounselorIdAndScope(Long userId, Long counselorId, String scope);

    List<Consent> findByUserId(Long userId);

    boolean existsByUserIdAndCounselorIdAndScopeAndGrantedTrue(Long userId, Long counselorId, String scope);

    void deleteByUserId(Long userId);
}
