package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val DAY_LABELS = listOf("L", "M", "M", "J", "V", "S", "D") // lundi..dimanche

private data class ExerciseWeekRow(val exercise: Exercise, val doneDayIndices: Set<Int>)

@Composable
fun HomeScreen(onOpenExercise: (Long) -> Unit, onOpenReminders: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var quotaRows by remember { mutableStateOf<List<ExerciseWeekRow>>(emptyList()) }
    var gainageLecture by remember { mutableStateOf<Exercise?>(null) }
    var gainageDoneToday by remember { mutableStateOf(false) }

    suspend fun reload() {
        val db = AppDatabase.get(context)
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)

        val (rows, gainage) = withContext(Dispatchers.IO) {
            val exercises = db.getExercises(activeOnly = true)
            val quota = exercises.filter { it.objectifHebdo > 0 }.map { exercise ->
                val doneDays = db.getExerciseLogEpochDays(exercise.id, weekStart, weekEnd)
                    .map { epochDay -> (epochDay - weekStart.toEpochDay()).toInt() }
                    .toSet()
                ExerciseWeekRow(exercise, doneDays)
            }
            val horsQuota = exercises.firstOrNull { it.objectifHebdo == 0 }
            quota to horsQuota
        }
        quotaRows = rows
        gainageLecture = gainage
        gainageDoneToday = gainage?.let {
            withContext(Dispatchers.IO) { db.hasExerciseLogForDate(it.id, LocalDate.now().toEpochDay()) }
        } ?: false
    }

    // Recharge à chaque entrée sur l'écran (y compris retour depuis le détail/minuteur).
    LaunchedEffect(Unit) { reload() }

    Column(modifier = Modifier.fillMaxSize().padding(24.dp)) {
        Text("Cette semaine", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(quotaRows) { row ->
                ExerciseRow(row, onClick = { onOpenExercise(row.exercise.id) })
            }
            gainageLecture?.let { exercise ->
                item {
                    GainageLectureCard(
                        doneToday = gainageDoneToday,
                        onLog = {
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    AppDatabase.get(context).logExerciseCompleted(exercise.id)
                                }
                                reload()
                            }
                        }
                    )
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        TextButton(onClick = onOpenReminders) {
            Text("Réglages des rappels")
        }
    }
}

@Composable
private fun ExerciseRow(row: ExerciseWeekRow, onClick: () -> Unit) {
    val achieved = row.doneDayIndices.size >= row.exercise.objectifHebdo
    Card(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Column(Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(row.exercise.nom, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (achieved) Text("👑", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (dayIndex in 0..6) {
                    val done = row.doneDayIndices.contains(dayIndex)
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(
                                    if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(DAY_LABELS[dayIndex], style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun GainageLectureCard(doneToday: Boolean, onLog: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp)) {
            Text("Gainage lecture", style = MaterialTheme.typography.titleMedium)
            Text(
                if (doneToday) "Hors quota — déjà loggé aujourd'hui ✓" else "Hors quota — logue une session",
                style = MaterialTheme.typography.bodySmall
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onLog) { Text("10 min") }
                OutlinedButton(onClick = onLog) { Text("20 min") }
                OutlinedButton(onClick = onLog) { Text("30 min") }
            }
        }
    }
}
