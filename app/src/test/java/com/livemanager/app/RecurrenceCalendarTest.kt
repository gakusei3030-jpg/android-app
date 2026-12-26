package com.livemanager.app

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecurrenceCalendarTest {
    @Test fun weeklyDefaultsToStartWeekdayInsteadOfRepeatingEveryDay() {
        val start = LocalDate.of(2026, 12, 26) // Saturday
        assertTrue(recurrenceIsDue(start, start, null, "weekly", 1, emptySet()))
        assertFalse(recurrenceIsDue(start.plusDays(1), start, null, "weekly", 1, emptySet()))
        assertTrue(recurrenceIsDue(start.plusWeeks(1), start, null, "weekly", 1, emptySet()))
    }

    @Test fun everyOtherWeekUsesTheSameWeekday() {
        val start = LocalDate.of(2026, 12, 26)
        assertFalse(recurrenceIsDue(start.plusWeeks(1), start, null, "every_n_weeks", 2, emptySet()))
        assertTrue(recurrenceIsDue(start.plusWeeks(2), start, null, "every_n_weeks", 2, emptySet()))
    }

    @Test fun monthlyRecurrenceClampsToLastDayOfShorterMonths() {
        val start = LocalDate.of(2027, 1, 31)
        assertTrue(recurrenceIsDue(LocalDate.of(2027, 2, 28), start, null, "monthly", 1, emptySet()))
        assertFalse(recurrenceIsDue(LocalDate.of(2027, 2, 27), start, null, "monthly", 1, emptySet()))
        assertTrue(recurrenceIsDue(LocalDate.of(2027, 3, 31), start, null, "monthly", 1, emptySet()))
    }

    @Test fun everyOtherMonthAndEndDateAreRespected() {
        val start = LocalDate.of(2027, 1, 31)
        assertFalse(recurrenceIsDue(LocalDate.of(2027, 2, 28), start, null, "every_n_months", 2, emptySet()))
        assertTrue(recurrenceIsDue(LocalDate.of(2027, 3, 31), start, null, "every_n_months", 2, emptySet()))
        assertFalse(recurrenceIsDue(LocalDate.of(2027, 4, 30), start, LocalDate.of(2027, 3, 31), "monthly", 1, emptySet()))
    }

    @Test fun workdaysExcludeWeekendByDefault() {
        val start = LocalDate.of(2026, 12, 25) // Friday
        assertTrue(recurrenceIsDue(start, start, null, "workdays", 1, emptySet()))
        assertFalse(recurrenceIsDue(start.plusDays(1), start, null, "workdays", 1, emptySet()))
        assertTrue(recurrenceIsDue(start.plusDays(3), start, null, "workdays", 1, emptySet()))
    }
}
