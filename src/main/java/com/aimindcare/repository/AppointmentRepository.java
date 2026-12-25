package com.aimindcare.repository;

import com.aimindcare.entity.Appointment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    List<Appointment> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<Appointment> findByCounselorIdOrderByCreatedAtDesc(Long counselorId);

    List<Appointment> findAllByOrderByCreatedAtDesc();

    List<Appointment> findByStatusAndCreatedAtBefore(String status, LocalDateTime before);

    List<Appointment> findByStatus(String status);

    List<Appointment> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, String status);

    List<Appointment> findByCounselorIdAndStatus(Long counselorId, String status);

    boolean existsByUserIdAndSlotIdAndStatusIn(Long userId, Long slotId, Collection<String> statuses);

    List<Appointment> findByUserIdAndLateCancelTrueAndCancelledAtAfterOrderByCancelledAtDesc(
            Long userId, LocalDateTime after);

    long countByUserIdAndStatus(Long userId, String status);

    long countByCounselorIdAndStatus(Long counselorId, String status);

    long countByCounselorId(Long counselorId);

    @Query("select a from Appointment a, com.aimindcare.entity.ScheduleSlot s " +
            "where a.slotId = s.id and a.status = 'CONFIRMED' and s.startAt between :from and :to")
    List<Appointment> findConfirmedStartingBetween(@Param("from") LocalDateTime from,
                                                   @Param("to") LocalDateTime to);

    @Query("select a from Appointment a, com.aimindcare.entity.ScheduleSlot s " +
            "where a.slotId = s.id and a.status = 'CONFIRMED' and s.endAt < :before")
    List<Appointment> findConfirmedEndedBefore(@Param("before") LocalDateTime before);
}
