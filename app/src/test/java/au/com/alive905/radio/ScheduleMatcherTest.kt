package au.com.alive905.radio

import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.ShowScheduleSlot
import org.junit.Assert.assertNull
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScheduleMatcherTest {

    @Test
    fun formatsVariousTimestampsTo12HourClockWithoutDate() {
        assertEquals("2:35 PM", ScheduleMatcher.formatTo12HourTime("2026-12-10 14:35:00"))
        assertEquals("9:05 AM", ScheduleMatcher.formatTo12HourTime("09:05"))
        assertEquals("12:00 AM", ScheduleMatcher.formatTo12HourTime("00:00"))
        assertEquals("4:00 PM", ScheduleMatcher.formatTo12HourTime("16:00:00"))
    }

    @Test
    fun normalizesTitlesAndStripsDiacritics() {
        assertEquals("luisa caroca lucero", ScheduleMatcher.normalizeTitle("Luísa Caroca-Lucero"))
        assertEquals("6 o clock swill", ScheduleMatcher.normalizeTitle("6 O'Clock Swill!"))
    }

    @Test
    fun computesFutureWeeklyReminderTriggerInSydneyZone() {
        val triggerMs = ScheduleMatcher.nextWeeklyTriggerEpochMs(
            dayName = "Sunday",
            startTime = "16:00",
            leadMinutes = 10L
        )
        assertNotNull(triggerMs)
        assertTrue(triggerMs!! > System.currentTimeMillis())
    }

    @Test
    fun matchesYesterdayShowCrossingMidnightIntoEarlyMorning() {
        val guide = mapOf(
            "Saturday" to listOf(
                ProgramInfo(name = "Late Night Groove", startTime = "22:00", endTime = "01:00")
            ),
            "Sunday" to listOf(
                ProgramInfo(name = "Sunday Dawn", startTime = "06:00", endTime = "09:00")
            )
        )
        val sundayHalfPastMidnight = ZonedDateTime.of(2026, 12, 13, 0, 30, 0, 0, ScheduleMatcher.sydneyZone)
        val matched = ScheduleMatcher.findScheduledOnAirShow(guide, nowSydney = sundayHalfPastMidnight)
        assertEquals("Late Night Groove", matched?.name)
    }

    @Test
    fun computesLocalTimeEquivalentAcrossDstDifference() {
        val brisbaneZone = ZoneId.of("Australia/Brisbane") // UTC+10 year-round (no DST)
        // December is AEDT (UTC+11) in Sydney -> Brisbane is 1 hour behind
        val summerDate = LocalDate.of(2026, 12, 13)
        val summerEq = ScheduleMatcher.formatLocalTimeRangeEquivalent(
            dayName = "Sunday",
            startTime = "18:00",
            endTime = "20:00",
            deviceZone = brisbaneZone,
            referenceSydneyDate = summerDate
        )
        assertEquals("Your time: 5:00 PM – 7:00 PM", summerEq)

        // July is AEST (UTC+10) in Sydney -> matches Brisbane UTC+10 so returns null
        val winterDate = LocalDate.of(2026, 7, 12)
        val winterEq = ScheduleMatcher.formatLocalTimeRangeEquivalent(
            dayName = "Sunday",
            startTime = "18:00",
            endTime = "20:00",
            deviceZone = brisbaneZone,
            referenceSydneyDate = winterDate
        )
        assertNull(winterEq)
    }

    @Test
    fun groupsIdenticalWeekdayAndDailySlotsIntoCompactLabels() {
        val weekdays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday").mapIndexed { idx, day ->
            ShowScheduleSlot(
                day = day,
                startTime = if (idx == 2) "7:00 AM" else "07:00",
                endTime = if (idx == 2) "9:00 AM" else "09:00"
            )
        }
        val groupedWeekdays = ScheduleMatcher.groupScheduleSlots(weekdays)
        assertEquals(1, groupedWeekdays.size)
        assertEquals("Mon–Fri", groupedWeekdays[0].dayRangeLabel)
        assertEquals("Mon–Fri • 7:00 AM – 9:00 AM", groupedWeekdays[0].formattedLabel())

        val allDays = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday").map { day ->
            ShowScheduleSlot(day = day, startTime = "00:00", endTime = "07:00")
        }
        val groupedDaily = ScheduleMatcher.groupScheduleSlots(allDays)
        assertEquals(1, groupedDaily.size)
        assertEquals("Daily • 12:00 AM – 7:00 AM", groupedDaily[0].formattedLabel())
    }

    @Test
    fun groupsMixedConsecutiveRunsAndDistinctTimesCleanly() {
        val mixed = listOf(
            ShowScheduleSlot("Friday", "10:00", "12:00"),
            ShowScheduleSlot("Monday", "10:00", "12:00"),
            ShowScheduleSlot("Wednesday", "10:00", "12:00"),
            ShowScheduleSlot("Tuesday", "10:00", "12:00"),
            ShowScheduleSlot("Saturday", "14:00", "16:00"),
            ShowScheduleSlot("Monday", "18:00", "19:00")
        )
        val grouped = ScheduleMatcher.groupScheduleSlots(mixed)
        assertEquals(
            listOf(
                "Mon–Wed, Fri • 10:00 AM – 12:00 PM",
                "Mon • 6:00 PM – 7:00 PM",
                "Sat • 2:00 PM – 4:00 PM"
            ),
            grouped.map { it.formattedLabel() }
        )
    }

    @Test
    fun shiftsGroupedDayRangeAcrossMidnightInLocalTimezone() {
        val weekdaysMidnight = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday").map { day ->
            ShowScheduleSlot(day = day, startTime = "00:00", endTime = "07:00")
        }
        val grouped = ScheduleMatcher.groupScheduleSlots(weekdaysMidnight).first()
        val brisbaneZone = ZoneId.of("Australia/Brisbane")
        val summerDate = LocalDate.of(2026, 12, 13)
        val eq = ScheduleMatcher.formatLocalTimeRangeEquivalent(
            group = grouped,
            deviceZone = brisbaneZone,
            referenceSydneyDate = summerDate
        )
        assertEquals("Your time: Sun–Thu 11:00 PM – 6:00 AM", eq)
    }

    @Test
    fun computesUpcomingShowCountdownAcrossSameDayMidnightAndRollover() {
        val now = ZonedDateTime.of(2026, 12, 18, 13, 30, 0, 0, ScheduleMatcher.sydneyZone)

        // Same day 14:00 -> 30 minutes (1800s)
        assertEquals(1800L, ScheduleMatcher.secondsUntilUpcomingSydneyTime("14:00", now))
        assertEquals(1800L, ScheduleMatcher.secondsUntilUpcomingSydneyTime("2:00 PM", now))

        // Full ISO-8601 timestamp
        assertEquals(5400L, ScheduleMatcher.secondsUntilUpcomingSydneyTime("2026-12-18T15:00:00+11:00", now))

        // Rollover grace window (started 20s ago before feed updated) -> 0s ("Starting now")
        val justStarted = ZonedDateTime.of(2026, 12, 18, 14, 0, 20, 0, ScheduleMatcher.sydneyZone)
        assertEquals(0L, ScheduleMatcher.secondsUntilUpcomingSydneyTime("14:00", justStarted))

        // Midnight wrap: 23:30 waiting for 00:00 next day -> 30 minutes (1800s)
        val lateNight = ZonedDateTime.of(2026, 12, 18, 23, 30, 0, 0, ScheduleMatcher.sydneyZone)
        assertEquals(1800L, ScheduleMatcher.secondsUntilUpcomingSydneyTime("00:00", lateNight))
    }

    @Test
    fun formatsCountdownTimerCleanly() {
        assertEquals("Starting now", ScheduleMatcher.formatCountdownTimer(0L))
        assertEquals("Starts in 42s", ScheduleMatcher.formatCountdownTimer(42L))
        assertEquals("Starts in 14m 05s", ScheduleMatcher.formatCountdownTimer(14L * 60L + 5L))
        assertEquals("Starts in 2h 03m 09s", ScheduleMatcher.formatCountdownTimer(2L * 3600L + 3L * 60L + 9L))
    }
}
