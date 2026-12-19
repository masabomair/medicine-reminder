package com.masabomair.medicinereminder.alarm

import android.content.Context
import android.content.SharedPreferences
import com.masabomair.medicinereminder.data.HistoryLog
import org.json.JSONArray

/**
 * Reminders that have rung but were not answered yet (no Taken / Snooze).
 * The alarm popup and the "Due now" list in the app read from here.
 */
object PendingReminders {
    private const val PREFS = "pending"
    private const val KEY = "items"
    private const val MISSED_AFTER_MS = 3 * 60 * 60 * 1000L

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
        val now = System.currentTimeMillis()
        val existing = all(context).find { it.key == r.key }
        val firedAt = if (existing != null && existing.firedAt > 0 && now - existing.firedAt < MISSED_AFTER_MS) {
            existing.firedAt // still the same dose (e.g. it rang again)
        } else {
            // The previous dose at this time was never answered: it was missed.
            if (existing != null) HistoryLog.record(context, existing, HistoryLog.MISSED)
            now
        }
        save(context, all(context).filterNot { it.key == r.key } + r.copy(firedAt = firedAt))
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

/** What Taken / Snooze do, wherever they are tapped (notification, popup, app). */
object ReminderActions {
    fun taken(context: Context, r: Reminder) {
        HistoryLog.record(context, PendingReminders.find(context, r) ?: r, HistoryLog.TAKEN)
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
