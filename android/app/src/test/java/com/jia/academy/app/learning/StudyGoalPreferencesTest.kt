package com.jia.academy.app.learning

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyGoalPreferencesTest {
    @Test
    fun parsesAndSerializesDailyAndWeeklyGoalsWithoutLosingReminderSettings() {
        val original = StudyGoalPreferences(
            enabled = true,
            timezone = "Asia/Kolkata",
            reminderTime = "20:30",
            quietStart = "22:00",
            quietEnd = "07:00",
            dailyGoalMinutes = 45,
            weeklyGoalDays = 5
        )
        val restored = StudyGoalPreferences.fromJson(original.toJson())

        assertEquals(original, restored)
        val updated = restored.withGoals(90, 6)
        assertEquals(90, updated.dailyGoalMinutes)
        assertEquals(6, updated.weeklyGoalDays)
        assertTrue(updated.enabled)
        assertEquals("Asia/Kolkata", updated.timezone)
        assertEquals("22:00", updated.quietStart)
        assertEquals("07:00", updated.quietEnd)
    }

    @Test
    fun missingFieldsUseServerCompatibleDefaults() {
        val preferences = StudyGoalPreferences.fromJson(JSONObject())

        assertFalse(preferences.enabled)
        assertEquals("UTC", preferences.timezone)
        assertEquals(30, preferences.dailyGoalMinutes)
        assertEquals(5, preferences.weeklyGoalDays)
    }

    @Test
    fun rejectsInvalidReminderTimezoneAndWallClockValues() {
        assertThrows(IllegalArgumentException::class.java) {
            StudyGoalPreferences(timezone = "PST").validateReminderSettings()
        }
        assertThrows(IllegalArgumentException::class.java) {
            StudyGoalPreferences(reminderTime = "25:00").validateReminderSettings()
        }
        assertThrows(IllegalArgumentException::class.java) {
            StudyGoalPreferences(quietStart = "22:00").validateReminderSettings()
        }
        assertThrows(IllegalArgumentException::class.java) {
            StudyGoalPreferences(quietStart = "22:00", quietEnd = "22:00").validateReminderSettings()
        }
    }

    @Test
    fun acceptsValidOvernightReminderWindow() {
        val preferences = StudyGoalPreferences(
            timezone = "Asia/Kolkata", reminderTime = "20:30", quietStart = "22:00", quietEnd = "07:00"
        )
        assertEquals(preferences, preferences.validateReminderSettings())
    }

    @Test
    fun rejectsGoalsOutsideServerValidationBounds() {
        val current = StudyGoalPreferences()
        assertEquals(0, current.withGoals(0, 5).dailyGoalMinutes)
        assertThrows(IllegalArgumentException::class.java) { current.withGoals(-1, 5) }
        assertThrows(IllegalArgumentException::class.java) { current.withGoals(241, 5) }
        assertThrows(IllegalArgumentException::class.java) { current.withGoals(30, 0) }
        assertThrows(IllegalArgumentException::class.java) { current.withGoals(30, 8) }
    }
}
