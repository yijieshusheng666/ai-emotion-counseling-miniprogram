package com.aimindcare.repository;

import com.aimindcare.entity.RiskKeyword;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface RiskKeywordRepository extends JpaRepository<RiskKeyword, Long> {
    List<RiskKeyword> findByEnabledTrue();

    List<RiskKeyword> findAllByOrderByLevelAscKeywordAsc();

    Optional<RiskKeyword> findByKeywordAndLevel(String keyword, String level);
}
