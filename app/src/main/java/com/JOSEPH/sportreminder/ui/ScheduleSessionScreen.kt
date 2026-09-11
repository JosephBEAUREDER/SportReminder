package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.JOSEPH.sportreminder.reminders.NotificationHelper
import com.JOSEPH.sportreminder.reminders.SessionPromptScheduler
import com.JOSEPH.sportreminder.reminders.SessionReminderScheduler
import com.JOSEPH.sportreminder.reminders.SessionScheduleState
import com.JOSEPH.sportreminder.ui.components.WheelPicker
import com.JOSEPH.sportreminder.ui.theme.SynthBackground
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthNeonMagenta
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SCHEDULE_DATE_OPTIONS = listOf("Aujourd'hui", "Demain", "Après-demain")
private val SCHEDULE_HOUR_OPTIONS = (0..23).map { it.toString().padStart(2, '0') }
private val SCHEDULE_MINUTE_OPTIONS = (0..59).map { it.toString().padStart(2, '0') }

// Écran ouvert en tapant la notification "Programme ta séance" (voir
// NotificationHelper.showSchedulePromptNotification/SessionPromptScheduler) : choix d'une
// date/heure pour la prochaine séance via 3 molettes. La confirmation programme la chaîne de
// relances (voir SessionReminderScheduler), affiche la notification persistante "Prochaine
// séance programmée" et arrête les relances "programme ta séance" (voir SessionScheduleState).
@Composable
fun ScheduleSessionScreen(onConfirmed: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val defaultTarget = remember { LocalDateTime.now().plusHours(2) }
    var dateIndex by remember { mutableStateOf(0) }
    var hourIndex by remember { mutableStateOf(defaultTarget.hour) }
    var minuteIndex by remember { mutableStateOf(defaultTarget.minute) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SynthBackground)
            .padding(24.dp)
    ) {
        Text(
            "PROGRAMME TA SÉANCE",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = SynthNeonCyan
        )
        Spacer(Modifier.height(4.dp))
        Text(
            "Choisis une date et une heure pour ta prochaine séance.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(36.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WheelPicker(
                values = SCHEDULE_DATE_OPTIONS,
                selectedIndex = dateIndex,
                onSelectedIndexChange = { dateIndex = it },
                modifier = Modifier.weight(2f)
            )
            WheelPicker(
                values = SCHEDULE_HOUR_OPTIONS,
                selectedIndex = hourIndex,
                onSelectedIndexChange = { hourIndex = it },
                modifier = Modifier.weight(1f)
            )
            WheelPicker(
                values = SCHEDULE_MINUTE_OPTIONS,
                selectedIndex = minuteIndex,
                onSelectedIndexChange = { minuteIndex = it },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(32.dp))
        Button(
            onClick = {
                scope.launch {
                    val targetDate = when (dateIndex) {
                        0 -> LocalDate.now()
                        1 -> LocalDate.now().plusDays(1)
                        else -> LocalDate.now().plusDays(2)
                    }
                    val triggerAt = targetDate.atTime(hourIndex, minuteIndex)
                    withContext(Dispatchers.IO) {
                        SessionScheduleState.set(context, triggerAt)
                        SessionPromptScheduler.cancel(context)
                        SessionReminderScheduler.scheduleAt(context, triggerAt)
                        NotificationHelper.showSessionScheduledNotification(context, triggerAt)
                    }
                    onConfirmed()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Programmer cette séance", color = SynthNeonMagenta)
        }
    }
}
