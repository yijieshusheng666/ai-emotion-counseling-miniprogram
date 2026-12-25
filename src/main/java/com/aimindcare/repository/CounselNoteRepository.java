package com.aimindcare.repository;

import com.aimindcare.entity.CounselNote;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CounselNoteRepository extends JpaRepository<CounselNote, Long> {
    Optional<CounselNote> findByAppointmentId(Long appointmentId);

    List<CounselNote> findByCounselorIdOrderByCreatedAtDesc(Long counselorId);

    void deleteByAppointmentId(Long appointmentId);
}
