package com.masabomair.medicinereminder.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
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
        .put("dosage", dosage).put("note", note)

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
            o.optString("dosage"), o.optString("note"),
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
        load(context).forEach { cancel(context, it) }
        reminders.forEach { schedule(context, it) }
        store(context, reminders)
        PendingReminders.retainOnly(context, reminders.map { it.key }.toSet())
    }

    fun rescheduleAll(context: Context) {
        load(context).forEach { schedule(context, it) }
    }

    fun cancelAll(context: Context) {
        load(context).forEach { cancel(context, it) }
        store(context, emptyList())
    }

    fun isStillScheduled(context: Context, r: Reminder): Boolean =
        load(context).any { it.medId == r.medId && it.time == r.time }

    fun schedule(context: Context, r: Reminder) {
        setAlarm(context, nextTrigger(r.time), pendingIntent(context, r, snooze = false))
    }

    fun snooze(context: Context, r: Reminder) {
        val at = System.currentTimeMillis() + SNOOZE_MINUTES * 60_000L
        setAlarm(context, at, pendingIntent(context, r, snooze = true))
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
        // Skip to tomorrow if the time has passed (or is about to fire right now).
        if (at.toInstant().toEpochMilli() <= System.currentTimeMillis() + 30_000L) {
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
