package com.aimindcare.service;

import com.aimindcare.entity.Appointment;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AppointmentRulesTest {

    @Test
    void cancellingWithin24HoursIsLate() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 6, 10, 0);
        assertTrue(AppointmentRules.isLateCancel(now.plusHours(2), now, 24));
        assertTrue(AppointmentRules.isLateCancel(now.plusHours(23), now, 24));
        assertFalse(AppointmentRules.isLateCancel(now.plusHours(30), now, 24));
    }

    @Test
    void thirdLateCancelRestrictsForSevenDays() {
        LocalDateTime third = LocalDateTime.of(2026, 12, 6, 10, 0);
        Appointment a = appointment("CANCELLED", third.minusDays(1));
        Appointment b = appointment("CANCELLED", third.minusDays(2));
        Appointment c = appointment("CANCELLED", third);
        LocalDateTime end = AppointmentRules.restrictionEndByLateCancels(List.of(c, b, a), 3, 7);
        assertEquals(third.plusDays(7), end);
        assertTrue(AppointmentRules.isRestricted(end, third.plusDays(1)));
        assertFalse(AppointmentRules.isRestricted(end, third.plusDays(8)));
    }

    @Test
    void twoNoShowsRestrictForSevenDays() {
        LocalDateTime second = LocalDateTime.of(2026, 12, 6, 10, 0);
        LocalDateTime end = AppointmentRules.restrictionEndByNoShows(
                List.of(second, second.minusDays(3)), 2, 7);
        assertEquals(second.plusDays(7), end);
    }

    @Test
    void fewerThanLimitDoesNotRestrict() {
        assertNull(AppointmentRules.restrictionEndByLateCancels(
                List.of(appointment("CANCELLED", LocalDateTime.now())), 3, 7));
        assertNull(AppointmentRules.restrictionEndByNoShows(
                List.of(LocalDateTime.now()), 2, 7));
    }

    private Appointment appointment(String status, LocalDateTime cancelledAt) {
        Appointment appointment = new Appointment();
        appointment.setStatus(status);
        appointment.setCancelledAt(cancelledAt);
        return appointment;
    }
}
