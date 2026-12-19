package com.masabomair.medicinereminder.alarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.masabomair.medicinereminder.MainActivity
import com.masabomair.medicinereminder.R

object Notifier {
    private const val CHANNEL_ID = "medicine_reminders"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(
            CHANNEL_ID, "Medicine reminders", NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Reminds you when it is time to take a medicine"
            enableVibration(true)
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    @SuppressLint("MissingPermission")
    fun show(context: Context, r: Reminder) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        createChannel(context)
        val id = r.notificationId

        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val taken = actionIntent(context, r, ActionReceiver.ACTION_TAKEN)
        val snooze = actionIntent(context, r, ActionReceiver.ACTION_SNOOZE)

        val details = listOf(r.dosage, r.note).filter { it.isNotBlank() }.joinToString(" · ")

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_pill)
            .setContentTitle("Time for ${r.name}")
            .setContentText(details.ifBlank { "Tap Taken when you've had it" })
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(open)
            .addAction(0, "Taken", taken)
            .addAction(0, "Snooze $SNOOZE_MINUTES min", snooze)
            .build()

        NotificationManagerCompat.from(context).notify(id, notification)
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
