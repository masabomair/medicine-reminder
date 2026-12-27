package com.masabomair.medicinereminder

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masabomair.medicinereminder.alarm.ReminderActions
import com.masabomair.medicinereminder.ui.DueReminderCard
import com.masabomair.medicinereminder.ui.MedTheme
import com.masabomair.medicinereminder.ui.rememberDueReminders

/**
 * Full-screen "time for your medicine" popup. Opens over the lock screen when a
 * reminder rings, or when the notification is tapped.
 */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        enableEdgeToEdge()
        setContent {
            MedTheme {
                val due = rememberDueReminders().filterNot { it.missed }
                // Nothing left to answer: close the popup.
                LaunchedEffect(due.isEmpty()) {
                    if (due.isEmpty()) finish()
                }
                Scaffold { padding ->
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item {
                            Spacer(Modifier.height(32.dp))
                            Text("💊", style = MaterialTheme.typography.displayLarge)
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "Time for your medicine",
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        items(due, key = { it.key }) { r ->
                            DueReminderCard(
                                r = r,
                                large = true,
                                onTaken = { ReminderActions.taken(this@AlarmActivity, r) },
                                onSnooze = { ReminderActions.snooze(this@AlarmActivity, r) },
                                onSkip = { ReminderActions.skip(this@AlarmActivity, r) },
                            )
                        }
                        item {
                            TextButton(onClick = { finish() }) { Text("Close (remind me in the app)") }
                            Spacer(Modifier.height(24.dp))
                        }
                    }
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }
}
