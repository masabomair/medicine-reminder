package com.masabomair.medicinereminder.alarm

import android.content.Context

/** Remembers, per reminder, which doses are dealt with and until when it is snoozed. */
object DoseLedger {
    private const val ACCOUNTED = "a|"
    private const val SNOOZED = "s|"

    private fun prefs(context: Context) = context.getSharedPreferences("doses", Context.MODE_PRIVATE)

    fun accountedUntil(context: Context, r: Reminder): Long? =
        prefs(context).getLong(ACCOUNTED + r.key, -1L).takeIf { it >= 0 }

    fun setAccounted(context: Context, r: Reminder, until: Long) {
        prefs(context).edit().putLong(ACCOUNTED + r.key, until).commit()
    }

    fun snoozedUntil(context: Context, r: Reminder): Long =
        prefs(context).getLong(SNOOZED + r.key, 0L)

    fun setSnoozed(context: Context, r: Reminder, until: Long) {
        prefs(context).edit().putLong(SNOOZED + r.key, until).commit()
    }

    /** Forget reminders that no longer exist. */
    fun retainOnly(context: Context, keys: Set<String>) {
        val edit = prefs(context).edit()
        prefs(context).all.keys.filter { it.drop(2) !in keys }.forEach { edit.remove(it) }
        edit.commit()
    }
}
