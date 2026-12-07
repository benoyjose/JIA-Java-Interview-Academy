package com.jia.academy.learning.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import org.junit.jupiter.api.Test;

class StudyReminderSchedulePolicyTest {
    @Test void disabledReminderHasNoOccurrence() {
        var preferences = new StudyReminderSchedulePolicy.Preferences(false, LocalTime.of(8, 0), null, null);
        assertTrue(StudyReminderSchedulePolicy.nextOccurrence(preferences,
                ZonedDateTime.parse("2026-11-24T09:00:00+05:30[Asia/Kolkata]")).isEmpty());
    }

    @Test void daytimeQuietWindowMovesReminderToItsEnd() {
        var preferences = new StudyReminderSchedulePolicy.Preferences(true, LocalTime.of(19, 0),
                LocalTime.of(18, 0), LocalTime.of(20, 0));
        var now = ZonedDateTime.parse("2026-11-24T16:00:00+05:30[Asia/Kolkata]");
        assertEquals(LocalTime.of(20, 0),
                StudyReminderSchedulePolicy.nextOccurrence(preferences, now).orElseThrow().toLocalTime());
    }

    @Test void overnightQuietWindowMovesEarlyReminderToMorningBoundary() {
        var preferences = new StudyReminderSchedulePolicy.Preferences(true, LocalTime.of(7, 0),
                LocalTime.of(22, 0), LocalTime.of(8, 0));
        var now = ZonedDateTime.parse("2026-11-24T06:30:00+05:30[Asia/Kolkata]");
        var next = StudyReminderSchedulePolicy.nextOccurrence(preferences, now).orElseThrow();
        assertEquals(LocalDate.of(2026, 11, 24), next.toLocalDate());
        assertEquals(LocalTime.of(8, 0), next.toLocalTime());
    }

    @Test void daylightSavingGapResolvesToFirstValidLocalTime() {
        var preferences = new StudyReminderSchedulePolicy.Preferences(true, LocalTime.of(2, 30), null, null);
        var now = ZonedDateTime.of(2026, 3, 29, 0, 0, 0, 0, ZoneId.of("Europe/Berlin"));
        var next = StudyReminderSchedulePolicy.nextOccurrence(preferences, now).orElseThrow();
        assertEquals(LocalTime.of(3, 30), next.toLocalTime());
    }

    @Test void rejectsIncompleteOrEmptyQuietWindows() {
        assertThrows(IllegalArgumentException.class, () ->
                new StudyReminderSchedulePolicy.Preferences(true, LocalTime.NOON, LocalTime.of(22, 0), null));
        assertThrows(IllegalArgumentException.class, () ->
                new StudyReminderSchedulePolicy.Preferences(true, LocalTime.NOON, LocalTime.of(8, 0), LocalTime.of(8, 0)));
    }
}