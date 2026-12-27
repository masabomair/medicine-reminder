package com.masabomair.medicinereminder.ui

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masabomair.medicinereminder.alarm.Reminder
import com.masabomair.medicinereminder.data.Medicine
import java.time.LocalTime
import java.util.Locale
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** "20:30" -> "8:30 PM" (or "20:30" on 24h phones) */
fun displayTime(time: String): String =
    runCatching {
        LocalTime.parse(time).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    }.getOrDefault(time)

// ---------------------------------------------------------------- Setup / Sign in

@Composable
fun SetupNeededScreen() {
    CenteredMessage(
        title = "Setup needed",
        body = "This build was made without the Firebase config file. " +
            "Install the latest release from GitHub.",
    )
}

@Composable
fun SignInScreen(signingIn: Boolean, error: String?, onSignIn: () -> Unit) {
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("💊", style = MaterialTheme.typography.displayLarge)
            Spacer(Modifier.height(16.dp))
            Text(
                "Medicine Reminder",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "Sign in to keep your medicines safe in the cloud.",
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(32.dp))
            Button(
                onClick = onSignIn,
                enabled = !signingIn,
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                if (signingIn) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else {
                    Text("Sign in with Google")
                }
            }
            if (error != null) {
                Spacer(Modifier.height(16.dp))
                Text(error, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
        }
    }
}

// ---------------------------------------------------------------- List

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListScreen(
    medicines: List<Medicine>,
    loading: Boolean,
    error: String?,
    userLabel: String,
    notificationsOn: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (Medicine) -> Unit,
    onToggle: (Medicine, Boolean) -> Unit,
    onSignOut: () -> Unit,
    versionLabel: String,
    onTest: () -> Unit,
    onCheckUpdates: () -> Unit,
    due: List<Reminder>,
    onTaken: (Reminder) -> Unit,
    onSnooze: (Reminder) -> Unit,
    onSkip: (Reminder) -> Unit,
    fullScreenOn: Boolean,
    onOpenFullScreenSettings: () -> Unit,
    onHistory: () -> Unit,
) {
    var confirmSignOut by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("My Medicines") },
                actions = {
                    IconButton(onClick = onHistory) {
                        Icon(Icons.Filled.DateRange, contentDescription = "History")
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "More")
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text("History") },
                                onClick = { menuOpen = false; onHistory() },
                            )
                            DropdownMenuItem(
                                text = { Text("Test alarm") },
                                onClick = { menuOpen = false; onTest() },
                            )
                            DropdownMenuItem(
                                text = { Text("Check for updates") },
                                onClick = { menuOpen = false; onCheckUpdates() },
                            )
                            DropdownMenuItem(
                                text = { Text("Sign out") },
                                onClick = { menuOpen = false; confirmSignOut = true },
                            )
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Add medicine") },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!notificationsOn) {
                item {
                    Banner(
                        text = "Notifications are off, so reminders can't show. Tap to turn them on.",
                        onClick = onOpenNotificationSettings,
                    )
                }
            }
            if (!fullScreenOn) {
                item {
                    Banner(
                        text = "Allow full-screen reminders so the alarm pops up on your lock screen. Tap to allow.",
                        onClick = onOpenFullScreenSettings,
                    )
                }
            }
            if (error != null) {
                item { Banner(text = "Can't reach the cloud: $error", onClick = null) }
            }
            if (due.isNotEmpty()) {
                item {
                    Text(
                        "Due now",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(due, key = { "due-" + it.key }) { r ->
                    DueReminderCard(
                        r = r,
                        onTaken = { onTaken(r) },
                        onSnooze = { onSnooze(r) },
                        onSkip = { onSkip(r) },
                    )
                }
                item {
                    Text(
                        "My medicines",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
            when {
                loading && medicines.isEmpty() -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                medicines.isEmpty() -> item {
                    Text(
                        "No medicines yet.\nTap \"Add medicine\" to set your first reminder.",
                        modifier = Modifier.fillMaxWidth().padding(top = 64.dp),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> items(medicines, key = { it.id }) { med ->
                    MedicineCard(med, onClick = { onEdit(med) }, onToggle = { onToggle(med, it) })
                }
            }
            item {
                Text(
                    listOf(
                        if (userLabel.isNotBlank()) "Signed in as $userLabel" else "",
                        versionLabel,
                    ).filter { it.isNotBlank() }.joinToString("\n"),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text("Sign out?") },
            text = { Text("Reminders on this phone will stop until you sign in again.") },
            confirmButton = {
                TextButton(onClick = { confirmSignOut = false; onSignOut() }) { Text("Sign out") }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun MedicineCard(med: Medicine, onClick: () -> Unit, onToggle: (Boolean) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (med.enabled) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceVariant,
        ),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(med.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (med.dosage.isNotBlank()) {
                    Text(med.dosage, style = MaterialTheme.typography.bodyLarge)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "⏰ " + med.times.joinToString("  ·  ") { displayTime(it) },
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (med.note.isNotBlank()) {
                    Text(
                        med.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Switch(checked = med.enabled, onCheckedChange = onToggle)
        }
    }
}

@Composable
private fun Banner(text: String, onClick: (() -> Unit)?) {
    Card(
        modifier = Modifier.fillMaxWidth().then(
            if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
        ),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
    ) {
        Text(
            text,
            modifier = Modifier.padding(16.dp),
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
    }
}

// ---------------------------------------------------------------- Add / Edit

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun EditScreen(
    medicine: Medicine?,
    onSave: (Medicine) -> Unit,
    onDelete: (Medicine) -> Unit,
    onBack: () -> Unit,
    onHistory: (Medicine) -> Unit,
) {
    val isNew = medicine == null
    var name by rememberSaveable { mutableStateOf(medicine?.name ?: "") }
    var dosage by rememberSaveable { mutableStateOf(medicine?.dosage ?: "") }
    var note by rememberSaveable { mutableStateOf(medicine?.note ?: "") }
    var timesText by rememberSaveable { mutableStateOf(medicine?.times?.joinToString(",") ?: "") }
    val times = timesText.split(",").filter { it.isNotBlank() }.distinct().sorted()

    var showPicker by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var triedSave by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (isNew) "Add medicine" else "Edit medicine") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!isNew) {
                        IconButton(onClick = { confirmDelete = true }) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete")
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Medicine name") },
                placeholder = { Text("e.g. Panadol") },
                singleLine = true,
                isError = triedSave && name.isBlank(),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = dosage,
                onValueChange = { dosage = it },
                label = { Text("Dosage") },
                placeholder = { Text("e.g. 1 tablet, 500 mg") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                placeholder = { Text("e.g. after food") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Reminder times (every day)", style = MaterialTheme.typography.titleMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                times.forEach { t ->
                    InputChip(
                        selected = true,
                        onClick = { timesText = (times - t).joinToString(",") },
                        label = { Text(displayTime(t)) },
                        trailingIcon = {
                            Icon(Icons.Filled.Close, contentDescription = "Remove", Modifier.size(18.dp))
                        },
                    )
                }
            }
            OutlinedButton(onClick = { showPicker = true }) {
                Icon(Icons.Filled.Add, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text("Add time")
            }
            if (triedSave && times.isEmpty()) {
                Text("Add at least one time.", color = MaterialTheme.colorScheme.error)
            }

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    triedSave = true
                    if (name.isNotBlank() && times.isNotEmpty()) {
                        onSave(
                            Medicine(
                                id = medicine?.id ?: "",
                                name = name.trim(),
                                dosage = dosage.trim(),
                                note = note.trim(),
                                times = times,
                                enabled = medicine?.enabled ?: true,
                            )
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Save")
            }
            if (medicine != null) {
                OutlinedButton(
                    onClick = { onHistory(medicine) },
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) {
                    Text("View history")
                }
            }
        }
    }

    if (showPicker) {
        TimePickerDialog(
            onDismiss = { showPicker = false },
            onConfirm = { h, m ->
                showPicker = false
                timesText = (times + String.format(Locale.US, "%02d:%02d", h, m)).joinToString(",")
            },
        )
    }

    if (confirmDelete && medicine != null) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete ${medicine.name}?") },
            text = { Text("Its reminders will stop.") },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete(medicine) }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Cancel") }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerDialog(onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = 8,
        initialMinute = 0,
        is24Hour = DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a time") },
        text = { TimePicker(state = state) },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CenteredMessage(title: String, body: String) {
    Scaffold { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(8.dp))
            Text(body, textAlign = TextAlign.Center)
        }
    }
}
