package com.masabomair.medicinereminder.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Fires at reminder time: shows the notification and sets tomorrow's alarm. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val r = Reminder.fromIntent(intent) ?: return
        val isSnooze = intent.getBooleanExtra(EXTRA_SNOOZE, false)
        // Ignore alarms for medicines that were deleted or switched off meanwhile.
        val isTest = r.medId == AlarmScheduler.TEST_ID
        if (!isTest && !AlarmScheduler.isStillScheduled(context, r)) return
        // Settles earlier doses first and plans the missed check for this one.
        AlarmScheduler.checkMissed(context)
        PendingReminders.add(context, r)
        Notifier.show(context, r)
        if (!isSnooze && !isTest) AlarmScheduler.schedule(context, r)
    }

    companion object {
        const val EXTRA_SNOOZE = "snooze"
    }
}

/** Runs when an unanswered dose has run out of time. */
class MissedCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.checkMissed(context)
    }
}

/** Handles the Taken / Snooze buttons on the notification. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val r = Reminder.fromIntent(intent) ?: return
        if (intent.action == ACTION_SNOOZE) {
            ReminderActions.snooze(context, r)
        } else {
            ReminderActions.taken(context, r)
        }
    }

    companion object {
        const val ACTION_TAKEN = "com.masabomair.medicinereminder.TAKEN"
        const val ACTION_SNOOZE = "com.masabomair.medicinereminder.SNOOZE"
    }
}

/** Alarms are cleared on reboot / app update / clock change, so set them again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmScheduler.rescheduleAll(context)
    }
}
