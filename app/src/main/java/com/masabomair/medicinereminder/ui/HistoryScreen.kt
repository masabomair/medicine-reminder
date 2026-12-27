package com.masabomair.medicinereminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.masabomair.medicinereminder.data.HistoryEntry
import com.masabomair.medicinereminder.data.HistoryLog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private fun dayLabel(date: String): String {
    val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return date
    val today = LocalDate.now()
    return when (d) {
        today -> "Today"
        today.minusDays(1) -> "Yesterday"
        else -> d.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy"))
    }
}

private fun clockOf(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

/** Minutes between when the dose was due and when it was taken. */
private fun minutesLate(e: HistoryEntry): Long? {
    val due = runCatching { LocalDate.parse(e.date).atTime(LocalTime.parse(e.scheduledTime)) }.getOrNull()
        ?: return null
    val at = Instant.ofEpochMilli(e.at).atZone(ZoneId.systemDefault()).toLocalDateTime()
    return java.time.Duration.between(due, at).toMinutes()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    entries: List<HistoryEntry>,
    loading: Boolean,
    error: String?,
    filterMedId: String?,
    onFilter: (String?) -> Unit,
    onBack: () -> Unit,
) {
    // Medicines that appear in the history, newest name wins.
    val medicines = entries.groupBy { it.medId }.map { (id, list) -> id to list.first().name }
        .sortedBy { it.second.lowercase() }
    val shown = if (filterMedId == null) entries else entries.filter { it.medId == filterMedId }

    // Last 30 days summary (snoozes don't count; a snoozed dose ends as taken, skipped or missed).
    val since = LocalDate.now().minusDays(30).toString()
    val recent = shown.filter { it.date >= since }
    val taken = recent.count { it.action == HistoryLog.TAKEN }
    val missed = recent.count { it.action == HistoryLog.MISSED }
    val skipped = recent.count { it.action == HistoryLog.SKIPPED }
    val total = taken + missed + skipped
    val onTime = recent.count { it.action == HistoryLog.TAKEN && (minutesLate(it) ?: 0) <= 30 }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("History") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 32.dp),
        ) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Last 30 days", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Stat(
                                if (total == 0) "–" else "${taken * 100 / total}%",
                                "taken",
                            )
                            Stat("$onTime", "on time")
                            Stat("$missed", "missed")
                            Stat("$skipped", "skipped")
                        }
                    }
                }
            }

            if (medicines.size > 1) {
                item {
                    LazyRow(
                        modifier = Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        item {
                            FilterChip(
                                selected = filterMedId == null,
                                onClick = { onFilter(null) },
                                label = { Text("All") },
                            )
                        }
                        items(medicines, key = { it.first }) { (id, name) ->
                            FilterChip(
                                selected = filterMedId == id,
                                onClick = { onFilter(id) },
                                label = { Text(name) },
                            )
                        }
                    }
                }
            }

            if (error != null) {
                item {
                    Text(
                        "Can't load history: $error",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(top = 16.dp),
                    )
                }
            }

            when {
                loading && entries.isEmpty() -> item {
                    Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                shown.isEmpty() -> item {
                    Text(
                        "No history yet.\nTaken, snoozed, skipped and missed doses are saved here.",
                        modifier = Modifier.fillMaxWidth().padding(top = 48.dp),
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                else -> shown.groupBy { it.date }.toSortedMap(compareByDescending { it }).forEach { (date, dayEntries) ->
                    item(key = "h-$date") {
                        Text(
                            dayLabel(date),
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 20.dp, bottom = 4.dp),
                        )
                    }
                    items(dayEntries.sortedByDescending { it.at }, key = { it.id }) { e ->
                        HistoryRow(e)
                        HorizontalDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun HistoryRow(e: HistoryEntry) {
    val late = minutesLate(e)
    val (label, color) = when (e.action) {
        HistoryLog.TAKEN -> if (late != null && late > 30) {
            "Taken late" to Color(0xFFB26A00)
        } else {
            "Taken" to Color(0xFF2E7D32)
        }
        HistoryLog.SKIPPED -> "Skipped" to MaterialTheme.colorScheme.onSurfaceVariant
        HistoryLog.SNOOZED -> "Snoozed" to MaterialTheme.colorScheme.onSurfaceVariant
        HistoryLog.MISSED -> "Missed" to MaterialTheme.colorScheme.error
        else -> e.action to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            if (e.action == HistoryLog.MISSED) "–" else clockOf(e.at),
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.width(76.dp),
        )
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                listOf(e.dosage, "due ${displayTime(e.scheduledTime)}").filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(label, style = MaterialTheme.typography.labelLarge, color = color)
    }
}
