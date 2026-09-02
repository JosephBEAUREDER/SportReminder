package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import com.JOSEPH.sportreminder.reminders.markExerciseCompletedIfNeeded
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun ExerciseDetailScreen(
    exerciseId: Long,
    onStartTimer: (Long) -> Unit,
    onMarkDone: () -> Unit,
    onEdit: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exercise by remember { mutableStateOf<Exercise?>(null) }
    var doneToday by remember { mutableStateOf(false) }

    LaunchedEffect(exerciseId) {
        val db = AppDatabase.get(context)
        exercise = withContext(Dispatchers.IO) { db.getExercise(exerciseId) }
        doneToday = withContext(Dispatchers.IO) {
            db.hasExerciseLogForDate(exerciseId, LocalDate.now().toEpochDay())
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TextButton(onClick = onBack) { Text("← Retour") }
        Spacer(Modifier.height(24.dp))

        val current = exercise
        if (current == null) {
            Text("Chargement...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(
                current.nom,
                style = MaterialTheme.typography.headlineLarge,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(8.dp))
            Text(
                "${current.objectifHebdo}x / semaine · ${current.dureeMinutes} min",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (current.description.isNotBlank()) {
                Spacer(Modifier.height(16.dp))
                Text(
                    current.description,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.Center
                )
            }
            Spacer(Modifier.height(32.dp))

            if (doneToday) {
                Text("Déjà marqué comme fait aujourd'hui ✓", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
            }

            Button(onClick = { onStartTimer(current.id) }) { Text("Démarrer le minuteur") }
            Spacer(Modifier.height(16.dp))
            OutlinedButton(onClick = {
                scope.launch {
                    markExerciseCompletedIfNeeded(context, current.id)
                    onMarkDone()
                }
            }) { Text("Fait") }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = { onEdit(current.id) }) { Text("Modifier") }
        }
    }
}
