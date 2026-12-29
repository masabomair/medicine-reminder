package com.masabomair.medicinereminder.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.masabomair.medicinereminder.AlarmActivity
import com.masabomair.medicinereminder.MainActivity
import com.masabomair.medicinereminder.R

object Notifier {
    // Channel sound can't change after creation, so the alarm-sound channel has a new id.
    private const val CHANNEL_ID = "medicine_alarm"
    private const val MISSED_CHANNEL_ID = "medicine_missed"
    private const val OLD_CHANNEL_ID = "medicine_reminders"

    fun createChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.deleteNotificationChannel(OLD_CHANNEL_ID)
        nm.createNotificationChannel(
            NotificationChannel(MISSED_CHANNEL_ID, "Missed medicines", NotificationManager.IMPORTANCE_LOW)
                .apply { description = "Silent note when a medicine was recorded as missed" }
        )
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return

        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val channel = NotificationChannel(
            CHANNEL_ID, "Medicine alarms", NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Rings with your alarm sound when it is time to take a medicine"
            setSound(
                sound,
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 400, 800, 400, 800)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        nm.createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, r: Reminder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        createChannel(context)
        val id = r.notificationId

        // Tapping the notification, or the phone being locked, opens the full-screen popup.
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, AlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val taken = actionIntent(context, r, ActionReceiver.ACTION_TAKEN)
        val snooze = actionIntent(context, r, ActionReceiver.ACTION_SNOOZE)

        val details = listOf(r.dosage, r.note).filter { it.isNotBlank() }.joinToString(" · ")

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle("💊 Time for ${r.name}")
            .setContentText(details.ifBlank { "Tap Taken when you've had it" })
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
            .addAction(0, "Taken", taken)
            // Short labels, so all three fit in the pop-up on narrow phones.
            .addAction(0, "Skip", actionIntent(context, r, ActionReceiver.ACTION_SKIP))
            .addAction(0, "Snooze", snooze)
            .build()
        // Keep ringing until Taken / Snooze / Skip / swipe, or the notification shade is opened.
        notification.flags = notification.flags or Notification.FLAG_INSISTENT

        NotificationManagerCompat.from(context).notify(id, notification)
    }

    /** Replaces the ringing alarm with a silent "Missed" note. */
    @SuppressLint("MissingPermission")
    fun showMissed(context: Context, r: Reminder) {
        dismiss(context, r)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        createChannel(context)
        val open = PendingIntent.getActivity(
            context, r.notificationId,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, MISSED_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle("Missed: ${r.name}")
            .setContentText("If you did take it, tap Taken.")
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Taken", actionIntent(context, r, ActionReceiver.ACTION_TAKEN))
            .addAction(0, "Skip", actionIntent(context, r, ActionReceiver.ACTION_SKIP))
            .build()
        NotificationManagerCompat.from(context).notify(r.notificationId, notification)
    }

    fun dismiss(context: Context, r: Reminder) {
        NotificationManagerCompat.from(context).cancel(r.notificationId)
    }

    private fun actionIntent(context: Context, r: Reminder, action: String): PendingIntent {
        val intent = r.putInto(Intent(context, ActionReceiver::class.java).setAction(action))
        return PendingIntent.getBroadcast(
            context, r.notificationId, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
