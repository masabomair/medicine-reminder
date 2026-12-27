package com.masabomair.medicinereminder.ui

import android.content.SharedPreferences
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.masabomair.medicinereminder.alarm.AlarmScheduler
import com.masabomair.medicinereminder.alarm.PendingReminders
import com.masabomair.medicinereminder.alarm.Reminder
import com.masabomair.medicinereminder.alarm.SNOOZE_MINUTES

/** Live list of reminders that rang and are still waiting for Taken / Snooze. */
@Composable
fun rememberDueReminders(): List<Reminder> {
    val context = LocalContext.current.applicationContext
    var due by remember { mutableStateOf(PendingReminders.all(context)) }
    DisposableEffect(context) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            due = PendingReminders.all(context)
        }
        val prefs = PendingReminders.prefs(context)
        prefs.registerOnSharedPreferenceChangeListener(listener)
        due = PendingReminders.all(context)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return due
}

@Composable
fun DueReminderCard(
    r: Reminder,
    onTaken: () -> Unit,
    onSnooze: () -> Unit,
    onSkip: () -> Unit,
    large: Boolean = false,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier.padding(if (large) 24.dp else 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            val timeLabel = if (r.medId == AlarmScheduler.TEST_ID) "Test" else displayTime(r.time)
            Text(
                if (r.missed) "Missed · $timeLabel" else "Due · $timeLabel",
                style = MaterialTheme.typography.labelLarge,
            )
            Text(
                r.name,
                style = if (large) MaterialTheme.typography.headlineMedium
                else MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            if (r.dosage.isNotBlank()) {
                Text(r.dosage, style = MaterialTheme.typography.bodyLarge)
            }
            if (r.note.isNotBlank()) {
                Text(r.note, style = MaterialTheme.typography.bodyMedium)
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val h = if (large) 56.dp else 48.dp
                Button(onClick = onTaken, modifier = Modifier.weight(1f).height(h)) {
                    Text("Taken")
                }
                if (!r.missed) {
                    OutlinedButton(onClick = onSnooze, modifier = Modifier.weight(1f).height(h)) {
                        Text("Snooze $SNOOZE_MINUTES min")
                    }
                }
            }
            TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                Text("Skip this dose", color = MaterialTheme.colorScheme.onTertiaryContainer)
            }
        }
    }
}
