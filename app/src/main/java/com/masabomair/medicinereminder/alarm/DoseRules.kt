package com.masabomair.medicinereminder.alarm

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Decides which doses were missed. No Android code here, so it can be unit tested. */
object DoseRules {
    const val MISSED_AFTER_MS = 3 * 60 * 60 * 1000L
    private const val DAY_MS = 24 * 60 * 60 * 1000L
    private const val MAX_LOOK_BACK_DAYS = 30L
    private val NIGHT_START: LocalTime = LocalTime.of(20, 0)

    /**
     * @param missed due times of doses whose time to answer has run out, oldest first
     * @param openDeadline when the current unanswered dose becomes missed, or null if there is none
     */
    data class Result(val missed: List<Long>, val openDeadline: Long?)

    /** Doses due from 8 PM up to and including 12 AM never count as missed. */
    fun canBeMissed(time: LocalTime): Boolean =
        time < NIGHT_START && time != LocalTime.MIDNIGHT

    /**
     * @param accountedUntil doses due at or before this moment are already dealt with
     * @param snoozedUntil when a snoozed dose rings again (0 if none); the 3 hours restart from there
     */
    fun check(time: String, accountedUntil: Long, snoozedUntil: Long, now: Long, zone: ZoneId): Result {
        val t = parse(time)
        if (t == null || !canBeMissed(t)) return Result(emptyList(), null)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        var day = maxOf(
            Instant.ofEpochMilli(accountedUntil).atZone(zone).toLocalDate(),
            today.minusDays(MAX_LOOK_BACK_DAYS),
        )
        val missed = mutableListOf<Long>()
        var open: Long? = null
        while (!day.isAfter(today)) {
            val due = day.atTime(t).atZone(zone).toInstant().toEpochMilli()
            day = day.plusDays(1)
            if (due <= accountedUntil || due > now) continue
            val from = if (snoozedUntil >= due && snoozedUntil < due + DAY_MS) snoozedUntil else due
            val deadline = from + MISSED_AFTER_MS
            if (deadline <= now) missed += due else open = deadline
        }
        return Result(missed, open)
    }

    /** The latest moment at or before [reference] when a dose at [time] was due. */
    fun lastDue(time: String, reference: Long, zone: ZoneId): Long {
        val t = parse(time) ?: return reference
        val day = Instant.ofEpochMilli(reference).atZone(zone).toLocalDate()
        val due = day.atTime(t).atZone(zone).toInstant().toEpochMilli()
        return if (due <= reference) due
        else day.minusDays(1).atTime(t).atZone(zone).toInstant().toEpochMilli()
    }

    private fun parse(time: String): LocalTime? = runCatching { LocalTime.parse(time) }.getOrNull()
}
