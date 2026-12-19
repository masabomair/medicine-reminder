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
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationsOn = NotificationManagerCompat.from(activity).areNotificationsEnabled()
    }

    if (vm.editorOpen) {
        BackHandler { vm.closeEditor() }
        EditScreen(
            medicine = vm.editing,
            onSave = { vm.save(it); vm.closeEditor() },
            onDelete = { vm.delete(it); vm.closeEditor() },
            onBack = { vm.closeEditor() },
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
