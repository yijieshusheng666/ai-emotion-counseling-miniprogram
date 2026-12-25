package com.aimindcare.repository;

import com.aimindcare.entity.ContentTemplate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContentTemplateRepository extends JpaRepository<ContentTemplate, Long> {
    List<ContentTemplate> findByTypeAndStatusOrderByCodeAsc(String type, String status);

    List<ContentTemplate> findAllByOrderByTypeAscCodeAsc();

    Optional<ContentTemplate> findByCode(String code);
}
