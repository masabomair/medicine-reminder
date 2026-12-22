package com.masabomair.medicinereminder.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class DoseRulesTest {
    private val zone = ZoneId.of("Asia/Karachi")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private fun check(time: String, accounted: String, now: String, snoozed: String? = null) =
        DoseRules.check(time, at(accounted), snoozed?.let { at(it) } ?: 0L, at(now), zone)

    @Test fun notMissedBeforeThreeHours() {
        val r = check("08:00", "2026-12-21T08:00", "2026-12-22T10:59")
        assertEquals(emptyList<Long>(), r.missed)
        assertEquals(at("2026-12-22T11:00"), r.openDeadline)
    }

    @Test fun missedAtThreeHours() {
        val r = check("08:00", "2026-12-21T08:00", "2026-12-22T11:00")
        assertEquals(listOf(at("2026-12-22T08:00")), r.missed)
        assertNull(r.openDeadline)
    }

    @Test fun answeredDoseIsNotMissed() {
        assertEquals(emptyList<Long>(), check("08:00", "2026-12-22T08:00", "2026-12-22T20:00").missed)
    }

    @Test fun doseBeforeMedicineWasAddedIsNotMissed() {
        assertEquals(emptyList<Long>(), check("08:00", "2026-12-22T09:00", "2026-12-22T20:00").missed)
    }

    @Test fun snoozeRestartsTheThreeHours() {
        val snooze = "2026-12-22T10:10"
        assertEquals(0, check("08:00", "2026-12-21T08:00", "2026-12-22T13:09", snooze).missed.size)
        assertEquals(1, check("08:00", "2026-12-21T08:00", "2026-12-22T13:10", snooze).missed.size)
    }

    @Test fun phoneOffForDaysRecordsEachDose() {
        assertEquals(
            listOf(at("2026-12-20T08:00"), at("2026-12-21T08:00"), at("2026-12-22T08:00")),
            check("08:00", "2026-12-19T08:00", "2026-12-22T12:00").missed,
        )
    }

    @Test fun eightPmToMidnightNeverMissed() {
        for (t in listOf("20:00", "22:30", "23:59", "00:00")) {
            val r = check(t, "2026-12-19T12:00", "2026-12-22T19:00")
            assertEquals(t, emptyList<Long>(), r.missed)
            assertNull(t, r.openDeadline)
        }
    }

    @Test fun justOutsideTheNightWindowCanBeMissed() {
        assertEquals(1, check("19:59", "2026-12-21T12:00", "2026-12-22T00:00").missed.size)
        assertEquals(1, check("00:01", "2026-12-21T12:00", "2026-12-22T04:00").missed.size)
    }

    @Test fun lastDueCrossesMidnight() {
        assertEquals(at("2026-12-21T23:55"), DoseRules.lastDue("23:55", at("2026-12-22T00:05"), zone))
    }
}
