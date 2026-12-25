package com.aimindcare.repository;

import com.aimindcare.entity.Counselor;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CounselorRepository extends JpaRepository<Counselor, Long> {
    List<Counselor> findByStatusOrderByIdAsc(String status);

    List<Counselor> findAllByOrderByIdAsc();
}
