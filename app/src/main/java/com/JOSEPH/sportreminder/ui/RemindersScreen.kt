package com.JOSEPH.sportreminder.ui

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Reminder
import com.JOSEPH.sportreminder.reminders.AlarmScheduler
import com.JOSEPH.sportreminder.reminders.dayBit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val DAY_LABELS = listOf("L", "M", "M", "J", "V", "S", "D") // lundi..dimanche

@Composable
fun RemindersScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reminders by remember { mutableStateOf<List<Reminder>>(emptyList()) }
    var showAddDialog by remember { mutableStateOf(false) }
    var exactAlarmAllowed by remember { mutableStateOf(true) }

    fun reload() {
        scope.launch {
            reminders = withContext(Dispatchers.IO) { AppDatabase.get(context).getReminders() }
            exactAlarmAllowed = AlarmScheduler.canScheduleExactAlarms(context)
        }
    }

    LaunchedEffect(Unit) { reload() }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        TextButton(onClick = onBack) { Text("← Retour") }
        Spacer(Modifier.height(8.dp))
        Text("Rappels", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        if (!exactAlarmAllowed) {
            Card(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
                Column(Modifier.padding(16.dp)) {
                    Text("Autorisation nécessaire pour des rappels à l'heure exacte.")
                    Spacer(Modifier.height(8.dp))
                    Button(onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            context.startActivity(
                                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                            )
                        }
                    }) { Text("Ouvrir les réglages") }
                }
            }
        }

        LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(reminders) { reminder ->
                ReminderRow(
                    reminder = reminder,
                    onToggle = { enabled ->
                        scope.launch {
                            val updated = reminder.copy(enabled = enabled)
                            withContext(Dispatchers.IO) {
                                AppDatabase.get(context).updateReminder(updated)
                                if (enabled) AlarmScheduler.schedule(context, updated) else AlarmScheduler.cancel(context, updated.id)
                            }
                            reload()
                        }
                    },
                    onDelete = {
                        scope.launch {
                            withContext(Dispatchers.IO) {
                                AlarmScheduler.cancel(context, reminder.id)
                                AppDatabase.get(context).deleteReminder(reminder.id)
                            }
                            reload()
                        }
                    }
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(onClick = { showAddDialog = true }) { Text("Ajouter un rappel") }
    }

    if (showAddDialog) {
        AddReminderDialog(
            onDismiss = { showAddDialog = false },
            onConfirm = { hour, minute, daysMask ->
                scope.launch {
                    withContext(Dispatchers.IO) {
                        val id = AppDatabase.get(context).insertReminder(
                            Reminder(hour = hour, minute = minute, daysMask = daysMask, enabled = true)
                        )
                        AlarmScheduler.schedule(context, Reminder(id, hour, minute, daysMask, true))
                    }
                    showAddDialog = false
                    reload()
                }
            }
        )
    }
}

@Composable
private fun ReminderRow(reminder: Reminder, onToggle: (Boolean) -> Unit, onDelete: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("%02d:%02d".format(reminder.hour, reminder.minute), style = MaterialTheme.typography.titleMedium)
                Text(daysSummary(reminder.daysMask), style = MaterialTheme.typography.bodySmall)
            }
            Row {
                Switch(checked = reminder.enabled, onCheckedChange = onToggle)
                TextButton(onClick = onDelete) { Text("Suppr.") }
            }
        }
    }
}

private fun daysSummary(daysMask: Int): String {
    val active = (1..7).filter { daysMask and dayBit(it) != 0 }.map { DAY_LABELS[it - 1] }
    return if (active.size == 7) "Tous les jours" else active.joinToString(" ")
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun AddReminderDialog(onDismiss: () -> Unit, onConfirm: (hour: Int, minute: Int, daysMask: Int) -> Unit) {
    val timeState = rememberTimePickerState(initialHour = 18, initialMinute = 0, is24Hour = true)
    var selectedDays by remember { mutableStateOf(setOf(1, 2, 3, 4, 5)) } // lun-ven par défaut

    Dialog(onDismissRequest = onDismiss) {
        Card {
            Column(Modifier.padding(20.dp)) {
                Text("Nouveau rappel", style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(12.dp))
                TimePicker(state = timeState)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    for (isoDay in 1..7) {
                        FilterChip(
                            selected = selectedDays.contains(isoDay),
                            onClick = {
                                selectedDays = if (selectedDays.contains(isoDay)) {
                                    selectedDays - isoDay
                                } else {
                                    selectedDays + isoDay
                                }
                            },
                            label = { Text(DAY_LABELS[isoDay - 1]) }
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = onDismiss) { Text("Annuler") }
                    Spacer(Modifier.height(0.dp))
                    Button(
                        enabled = selectedDays.isNotEmpty(),
                        onClick = {
                            val mask = selectedDays.fold(0) { acc, day -> acc or dayBit(day) }
                            onConfirm(timeState.hour, timeState.minute, mask)
                        }
                    ) { Text("Ajouter") }
                }
            }
        }
    }
}
