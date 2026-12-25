package com.aimindcare.repository;

import com.aimindcare.entity.ScheduleSlot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ScheduleSlotRepository extends JpaRepository<ScheduleSlot, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from ScheduleSlot s where s.id = :id")
    Optional<ScheduleSlot> findForUpdate(@Param("id") Long id);

    List<ScheduleSlot> findByCounselorIdAndStartAtAfterOrderByStartAtAsc(Long counselorId, LocalDateTime after);

    List<ScheduleSlot> findByCounselorIdAndStartAtBetweenOrderByStartAtAsc(
            Long counselorId, LocalDateTime from, LocalDateTime to);

    @Query("select count(s) from ScheduleSlot s where s.counselorId = :cid and s.status = 'OPEN' " +
            "and s.booked < s.capacity and s.startAt >= :from and s.startAt < :to")
    long countAvailable(@Param("cid") Long counselorId, @Param("from") LocalDateTime from,
                        @Param("to") LocalDateTime to);

    @Query("select s from ScheduleSlot s where s.counselorId = :cid and s.status <> 'CLOSED' " +
            "and s.startAt < :end and s.endAt > :start")
    List<ScheduleSlot> findOverlapping(@Param("cid") Long counselorId, @Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end);
}
