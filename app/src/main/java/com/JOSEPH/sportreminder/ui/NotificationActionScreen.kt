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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.reminders.SnoozeScheduler
import com.JOSEPH.sportreminder.ui.components.WheelPicker
import com.JOSEPH.sportreminder.ui.theme.SynthBackground
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthNeonMagenta
import java.time.LocalDate
import java.time.LocalDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SNOOZE_DATE_OPTIONS = listOf("Aujourd'hui", "Demain", "Après-demain")
private val SNOOZE_HOUR_OPTIONS = (0..23).map { it.toString().padStart(2, '0') }
private val SNOOZE_MINUTE_OPTIONS = (0..59).map { it.toString().padStart(2, '0') }

// Écran ouvert en tapant une notification de rappel de sport ("Do your sport !!!") : soit
// filer directement au panneau "À faire aujourd'hui" (voir HomeScreen/DueTodayPanel), soit
// reporter ce rappel précis à une date/heure choisie via 3 molettes (voir SnoozeScheduler).
@Composable
fun NotificationActionScreen(
    exerciseId: Long,
    onGoToDueToday: () -> Unit,
    onSnoozeConfirmed: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exerciseName by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(exerciseId) {
        exerciseName = withContext(Dispatchers.IO) { AppDatabase.get(context).getExercise(exerciseId)?.nom }
    }

    val defaultTarget = remember { LocalDateTime.now().plusHours(1) }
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
            "C'EST L'HEURE !",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Black,
            letterSpacing = 1.sp,
            color = SynthNeonCyan
        )
        Spacer(Modifier.height(4.dp))
        Text(
            exerciseName ?: "…",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.height(28.dp))

        Button(onClick = onGoToDueToday, modifier = Modifier.fillMaxWidth()) {
            Text("📋 À faire aujourd'hui")
        }

        Spacer(Modifier.height(36.dp))
        Text(
            "Ou reporte ce rappel à :",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            WheelPicker(
                values = SNOOZE_DATE_OPTIONS,
                selectedIndex = dateIndex,
                onSelectedIndexChange = { dateIndex = it },
                modifier = Modifier.weight(2f)
            )
            WheelPicker(
                values = SNOOZE_HOUR_OPTIONS,
                selectedIndex = hourIndex,
                onSelectedIndexChange = { hourIndex = it },
                modifier = Modifier.weight(1f)
            )
            WheelPicker(
                values = SNOOZE_MINUTE_OPTIONS,
                selectedIndex = minuteIndex,
                onSelectedIndexChange = { minuteIndex = it },
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(Modifier.height(24.dp))
        Button(
            onClick = {
                scope.launch {
                    val targetDate = when (dateIndex) {
                        0 -> LocalDate.now()
                        1 -> LocalDate.now().plusDays(1)
                        else -> LocalDate.now().plusDays(2)
                    }
                    val triggerAt = targetDate.atTime(hourIndex, minuteIndex)
                    withContext(Dispatchers.IO) { SnoozeScheduler.scheduleAt(context, exerciseId, triggerAt) }
                    onSnoozeConfirmed()
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Confirmer le report", color = SynthNeonMagenta)
        }
    }
}
