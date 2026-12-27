package com.masabomair.medicinereminder.alarm

import android.content.Context
import android.content.SharedPreferences
import com.masabomair.medicinereminder.data.HistoryLog
import org.json.JSONArray
import java.time.ZoneId

/**
 * Reminders that have rung but were not answered yet (no Taken / Snooze).
 * The alarm popup and the "Due now" list in the app read from here.
 */
object PendingReminders {
    private const val PREFS = "pending"
    private const val KEY = "items"

    fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun all(context: Context): List<Reminder> {
        val raw = prefs(context).getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { Reminder.fromJson(arr.getJSONObject(it)) }
        }.getOrDefault(emptyList())
    }

    fun add(context: Context, r: Reminder) {
        put(context, r.copy(firedAt = System.currentTimeMillis(), missed = false))
    }

    /** Store [r] as it is, replacing an older dose of the same reminder. */
    fun put(context: Context, r: Reminder) {
        save(context, all(context).filterNot { it.key == r.key } + r)
    }

    fun find(context: Context, r: Reminder): Reminder? = all(context).find { it.key == r.key }

    fun remove(context: Context, r: Reminder) {
        save(context, all(context).filterNot { it.key == r.key })
    }

    /** Called on sign-out: forget every unanswered reminder on this phone. */
    fun clearAll(context: Context) {
        all(context).forEach { Notifier.dismiss(context, it) }
        save(context, emptyList())
    }

    /** Drop due reminders for medicines that were deleted or switched off. */
    fun retainOnly(context: Context, keys: Set<String>) {
        val current = all(context)
        val kept = current.filter { it.key in keys || it.medId == AlarmScheduler.TEST_ID }
        if (kept.size != current.size) save(context, kept)
    }

    private fun save(context: Context, list: List<Reminder>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toJson()) }
        prefs(context).edit().putString(KEY, arr.toString()).apply()
    }
}

/** What Taken / Skip / Snooze do, wherever they are tapped (notification, popup, app). */
object ReminderActions {
    fun taken(context: Context, r: Reminder) = answer(context, r, HistoryLog.TAKEN)

    /** The user chose not to take this dose, so it is neither taken nor missed. */
    fun skip(context: Context, r: Reminder) = answer(context, r, HistoryLog.SKIPPED)

    private fun answer(context: Context, r: Reminder, action: String) {
        val dose = PendingReminders.find(context, r) ?: r
        HistoryLog.record(context, dose, action)
        if (r.medId != AlarmScheduler.TEST_ID) {
            val reference = if (dose.firedAt > 0) dose.firedAt else System.currentTimeMillis()
            val due = DoseRules.lastDue(r.time, reference, ZoneId.systemDefault())
            val before = DoseLedger.accountedUntil(context, r) ?: 0L
            DoseLedger.setAccounted(context, r, maxOf(before, due))
        }
        clear(context, r)
    }

    fun snooze(context: Context, r: Reminder) {
        HistoryLog.record(context, PendingReminders.find(context, r) ?: r, HistoryLog.SNOOZED)
        clear(context, r)
        AlarmScheduler.snooze(context, r)
    }

    private fun clear(context: Context, r: Reminder) {
        Notifier.dismiss(context, r)
        PendingReminders.remove(context, r)
    }
}
