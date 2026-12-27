package com.masabomair.medicinereminder

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.masabomair.medicinereminder.update.Updater
import com.masabomair.medicinereminder.alarm.AlarmScheduler
import com.masabomair.medicinereminder.alarm.ReminderActions
import com.masabomair.medicinereminder.ui.rememberDueReminders
import android.app.NotificationManager
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.masabomair.medicinereminder.ui.EditScreen
import com.masabomair.medicinereminder.ui.HistoryScreen
import com.masabomair.medicinereminder.ui.ListScreen
import com.masabomair.medicinereminder.ui.MedTheme
import com.masabomair.medicinereminder.ui.SetupNeededScreen
import com.masabomair.medicinereminder.ui.SignInScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MedTheme { App() }
        }
    }
}

@Composable
private fun App(vm: MainViewModel = viewModel()) {
    val activity = LocalContext.current as Activity

    if (vm.updateDialog) UpdateDialog(vm, activity)

    if (!vm.firebaseReady) {
        SetupNeededScreen()
        return
    }

    val user = vm.user
    if (user == null) {
        SignInScreen(
            signingIn = vm.signingIn,
            error = vm.signInError,
            onSignIn = { vm.signIn(activity) },
        )
        return
    }

    AskNotificationPermission()
    var notificationsOn by remember { mutableStateOf(true) }
    var fullScreenOn by remember { mutableStateOf(true) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsOn = NotificationManagerCompat.from(activity).areNotificationsEnabled()
        fullScreenOn = Build.VERSION.SDK_INT < 34 ||
            activity.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        AlarmScheduler.checkMissed(activity)
    }
    val due = rememberDueReminders()

    if (vm.historyOpen) {
        BackHandler { vm.closeHistory() }
        HistoryScreen(
            entries = vm.history,
            loading = vm.historyLoading,
            error = vm.historyError,
            filterMedId = vm.historyFilter,
            onFilter = { vm.historyFilter = it },
            onBack = { vm.closeHistory() },
        )
    } else if (vm.editorOpen) {
        BackHandler { vm.closeEditor() }
        EditScreen(
            medicine = vm.editing,
            onSave = { vm.save(it); vm.closeEditor() },
            onDelete = { vm.delete(it); vm.closeEditor() },
            onBack = { vm.closeEditor() },
            onHistory = { vm.openHistory(it.id) },
        )
    } else {
        ListScreen(
            medicines = vm.medicines,
            loading = vm.loading,
            error = vm.error,
            userLabel = user.email ?: user.displayName ?: "",
            notificationsOn = notificationsOn,
            onOpenNotificationSettings = {
                activity.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, activity.packageName)
                )
            },
            onAdd = { vm.openEditor(null) },
            onEdit = { vm.openEditor(it) },
            onToggle = { med, on -> vm.save(med.copy(enabled = on)) },
            onSignOut = { vm.signOut(activity) },
            versionLabel = "Version ${Updater.currentVersion}",
            onTest = {
                vm.testReminder()
                val msg = if (notificationsOn) {
                    "Test alarm in 5 seconds. Lock your phone to see it."
                } else {
                    "Notifications are off. Turn them on to hear reminders."
                }
                Toast.makeText(activity, msg, Toast.LENGTH_LONG).show()
            },
            onCheckUpdates = { vm.checkForUpdate(manual = true) },
            due = due,
            onTaken = { ReminderActions.taken(activity, it) },
            onSnooze = { ReminderActions.snooze(activity, it) },
            onSkip = { ReminderActions.skip(activity, it) },
            fullScreenOn = fullScreenOn,
            onHistory = { vm.openHistory(null) },
            onOpenFullScreenSettings = {
                if (Build.VERSION.SDK_INT >= 34) {
                    activity.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT,
                            Uri.parse("package:${activity.packageName}"),
                        )
                    )
                }
            },
        )
    }
}

@Composable
private fun AskNotificationPermission() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
}

@Composable
private fun UpdateDialog(vm: MainViewModel, activity: Activity) {
    val release = vm.update
    val progress = vm.updateProgress
    val file = vm.updateFile
    val message = vm.updateMessage

    if (release == null) {
        AlertDialog(
            onDismissRequest = { vm.closeUpdateDialog() },
            title = { Text("Updates") },
            text = { Text(message ?: "") },
            confirmButton = { TextButton(onClick = { vm.closeUpdateDialog() }) { Text("OK") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (progress == null) vm.closeUpdateDialog() },
        title = { Text("Update available") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                when {
                    file != null -> Text(
                        "Version ${release.version} is ready. Tap Install, then confirm on the next screen. " +
                            "Your medicines and reminders stay as they are."
                    )
                    progress != null -> {
                        Text("Downloading version ${release.version}…")
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    else -> Text(
                        "Version ${release.version} is available. You have ${Updater.currentVersion}."
                    )
                }
                if (message != null) {
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            when {
                file != null -> TextButton(onClick = { vm.installUpdate(activity) }) { Text("Install") }
                progress != null -> {}
                else -> TextButton(onClick = { vm.downloadUpdate() }) { Text("Update") }
            }
        },
        dismissButton = {
            if (progress == null) {
                TextButton(onClick = { vm.closeUpdateDialog() }) { Text("Later") }
            }
        },
    )
}
