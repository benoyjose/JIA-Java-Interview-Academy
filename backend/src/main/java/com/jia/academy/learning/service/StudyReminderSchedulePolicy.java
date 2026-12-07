package com.jia.academy.learning.service;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Objects;
import java.util.Optional;

/** Pure, deterministic daily reminder scheduling in the learner's configured timezone. */
public final class StudyReminderSchedulePolicy {
    private StudyReminderSchedulePolicy() {}

    public record Preferences(boolean enabled, LocalTime reminderTime,
                              LocalTime quietStart, LocalTime quietEnd) {
        public Preferences {
            Objects.requireNonNull(reminderTime, "reminderTime");
            if ((quietStart == null) != (quietEnd == null)) {
                throw new IllegalArgumentException("Quiet start and end must be configured together");
            }
            if (quietStart != null && quietStart.equals(quietEnd)) {
                throw new IllegalArgumentException("Quiet start and end must differ");
            }
        }
    }

    public static Optional<ZonedDateTime> nextOccurrence(Preferences preferences, ZonedDateTime now) {
        Objects.requireNonNull(preferences, "preferences");
        Objects.requireNonNull(now, "now");
        if (!preferences.enabled()) return Optional.empty();

        ZoneId zone = now.getZone();
        ZonedDateTime candidate = atLocalTime(now.toLocalDate(), preferences.reminderTime(), zone);
        if (!candidate.isAfter(now)) {
            candidate = atLocalTime(now.toLocalDate().plusDays(1), preferences.reminderTime(), zone);
        }

        LocalTime start = preferences.quietStart();
        LocalTime end = preferences.quietEnd();
        if (start != null && isQuiet(candidate.toLocalTime(), start, end)) {
            LocalDate endDate = start.isBefore(end) || candidate.toLocalTime().isBefore(start)
                    ? candidate.toLocalDate() : candidate.toLocalDate().plusDays(1);
            candidate = atLocalTime(endDate, end, zone);
            if (!candidate.isAfter(now)) {
                candidate = atLocalTime(endDate.plusDays(1), end, zone);
            }
        }
        return Optional.of(candidate);
    }

    private static ZonedDateTime atLocalTime(LocalDate date, LocalTime time, ZoneId zone) {
        // ZonedDateTime resolves DST gaps to the first valid local time and uses the
        // earlier offset for overlaps, keeping scheduling deterministic.
        return date.atTime(time).atZone(zone);
    }

    private static boolean isQuiet(LocalTime value, LocalTime start, LocalTime end) {
        return start.isBefore(end)
                ? !value.isBefore(start) && value.isBefore(end)
                : !value.isBefore(start) || value.isBefore(end);
    }
}