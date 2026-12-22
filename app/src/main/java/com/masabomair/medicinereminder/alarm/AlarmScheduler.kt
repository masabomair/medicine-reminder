package com.masabomair.medicinereminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.masabomair.medicinereminder.data.HistoryLog
import com.masabomair.medicinereminder.data.Medicine
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

const val SNOOZE_MINUTES = 10

/** One reminder: a medicine at one time of day. Kept on the phone so alarms survive reboot offline. */
data class Reminder(
    val medId: String,
    val time: String,
    val name: String,
    val dosage: String,
    val note: String,
    /** When this reminder rang (epoch millis); 0 if unknown. */
    val firedAt: Long = 0L,
    /** True once the dose was recorded as missed. It can still be marked as taken. */
    val missed: Boolean = false,
) {
    val key: String get() = "$medId|$time"
    val notificationId: Int get() = key.hashCode()

    fun putInto(intent: Intent): Intent = intent
        .putExtra(EXTRA_MED_ID, medId)
        .putExtra(EXTRA_TIME, time)
        .putExtra(EXTRA_NAME, name)
        .putExtra(EXTRA_DOSAGE, dosage)
        .putExtra(EXTRA_NOTE, note)

    fun toJson(): JSONObject = JSONObject()
        .put("medId", medId).put("time", time).put("name", name)
        .put("dosage", dosage).put("note", note).put("firedAt", firedAt).put("missed", missed)

    companion object {
        private const val EXTRA_MED_ID = "medId"
        private const val EXTRA_TIME = "time"
        private const val EXTRA_NAME = "name"
        private const val EXTRA_DOSAGE = "dosage"
        private const val EXTRA_NOTE = "note"

        fun fromIntent(intent: Intent): Reminder? {
            val medId = intent.getStringExtra(EXTRA_MED_ID) ?: return null
            val time = intent.getStringExtra(EXTRA_TIME) ?: return null
            return Reminder(
                medId, time,
                intent.getStringExtra(EXTRA_NAME) ?: "",
                intent.getStringExtra(EXTRA_DOSAGE) ?: "",
                intent.getStringExtra(EXTRA_NOTE) ?: "",
            )
        }

        fun fromJson(o: JSONObject) = Reminder(
            o.getString("medId"), o.getString("time"), o.optString("name"),
            o.optString("dosage"), o.optString("note"), o.optLong("firedAt", 0L),
            o.optBoolean("missed", false),
        )
    }
}

object AlarmScheduler {
    const val TEST_ID = "__test__"
    private const val PREFS = "alarms"
    private const val KEY = "reminders"

    /** Make the phone's alarms match the medicine list from the cloud. */
    fun sync(context: Context, medicines: List<Medicine>) {
        val reminders = medicines
            .filter { it.enabled }
            .flatMap { m -> m.times.distinct().map { Reminder(m.id, it, m.name, m.dosage, m.note) } }
        checkMissed(context) // settle doses of the old list before replacing it
        load(context).forEach { cancel(context, it) }
        reminders.forEach { schedule(context, it) }
        store(context, reminders)
        val keys = reminders.map { it.key }.toSet()
        PendingReminders.retainOnly(context, keys)
        DoseLedger.retainOnly(context, keys)
        checkMissed(context) // start tracking new reminders
    }

    fun rescheduleAll(context: Context) {
        val now = System.currentTimeMillis()
        load(context).forEach {
            schedule(context, it)
            // A snoozed alarm is also lost on reboot.
            val snoozedUntil = DoseLedger.snoozedUntil(context, it)
            if (snoozedUntil > now) setAlarm(context, snoozedUntil, pendingIntent(context, it, snooze = true))
        }
        checkMissed(context)
    }

    /**
     * Record every dose that ran out of time as missed, and set an alarm for the
     * moment the current unanswered dose would become missed.
     */
    fun checkMissed(context: Context) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        load(context).forEach { r ->
            var accounted = DoseLedger.accountedUntil(context, r)
            if (accounted == null) {
                // First time we see this reminder: count from now, or from a dose already waiting.
                val waiting = PendingReminders.find(context, r)?.firedAt ?: 0L
                accounted = if (waiting > 0) DoseRules.lastDue(r.time, waiting, zone) - 1 else now
                DoseLedger.setAccounted(context, r, accounted)
            }
            val result = DoseRules.check(
                r.time, accounted, DoseLedger.snoozedUntil(context, r), now, zone,
            )
            result.missed.forEach { due ->
                HistoryLog.record(context, r.copy(firedAt = due), HistoryLog.MISSED)
            }
            result.missed.lastOrNull()?.let { due ->
                DoseLedger.setAccounted(context, r, due)
                if (result.openDeadline == null) {
                    val missed = r.copy(firedAt = due, missed = true)
                    PendingReminders.put(context, missed)
                    Notifier.showMissed(context, missed)
                }
            }
            result.openDeadline?.let { setAlarm(context, it + 1000L, missedCheckIntent(context, r)) }
        }
        HistoryLog.flush(context)
    }

    private fun missedCheckIntent(context: Context, r: Reminder): PendingIntent =
        PendingIntent.getBroadcast(
            context, 0,
            Intent(context, MissedCheckReceiver::class.java)
                .setData(Uri.parse("medrem://missed/${Uri.encode(r.medId)}/${Uri.encode(r.time)}")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun cancelAll(context: Context) {
        load(context).forEach { cancel(context, it) }
        store(context, emptyList())
        DoseLedger.retainOnly(context, emptySet())
    }

    fun isStillScheduled(context: Context, r: Reminder): Boolean =
        load(context).any { it.medId == r.medId && it.time == r.time }

    fun schedule(context: Context, r: Reminder) {
        setAlarm(context, nextTrigger(r.time), pendingIntent(context, r, snooze = false))
    }

    fun snooze(context: Context, r: Reminder) {
        val at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
        DoseLedger.setSnoozed(context, r, at)
        setAlarm(context, at, pendingIntent(context, r, snooze = true))
        checkMissed(context)
    }

    /** Rings a sample reminder a few seconds from now so the user can hear it. */
    fun scheduleTest(context: Context, seconds: Int = 5) {
        val r = Reminder(TEST_ID, "test", "Test medicine", "1 tablet (this is a test)", "")
        setAlarm(context, System.currentTimeMillis() + seconds * 1000L, pendingIntent(context, r, snooze = false))
    }

    private fun cancel(context: Context, r: Reminder) {
        context.getSystemService(AlarmManager::class.java)
            .cancel(pendingIntent(context, r, snooze = false))
    }

    private fun nextTrigger(time: String): Long {
        val t = runCatching { LocalTime.parse(time) }.getOrDefault(LocalTime.of(8, 0))
        val zone = ZoneId.systemDefault()
        var at = LocalDateTime.of(LocalDate.now(), t).atZone(zone)
        // Skip to tomorrow only if the time has passed.
        if (at.toInstant().toEpochMilli() <= System.currentTimeMillis()) {
            at = at.plusDays(1)
        }
        return at.toInstant().toEpochMilli()
    }

    private fun pendingIntent(context: Context, r: Reminder, snooze: Boolean): PendingIntent {
        val kind = if (snooze) "snooze" else "daily"
        val intent = Intent(context, AlarmReceiver::class.java)
            .setData(Uri.parse("medrem://$kind/${Uri.encode(r.medId)}/${Uri.encode(r.time)}"))
            .putExtra(AlarmReceiver.EXTRA_SNOOZE, snooze)
        r.putInto(intent)
        return PendingIntent.getBroadcast(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun setAlarm(context: Context, at: Long, pi: PendingIntent) {
        val am = context.getSystemService(AlarmManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun load(context: Context): List<Reminder> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { Reminder.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    private fun store(context: Context, reminders: List<Reminder>) {
        val arr = JSONArray()
        reminders.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }
}
