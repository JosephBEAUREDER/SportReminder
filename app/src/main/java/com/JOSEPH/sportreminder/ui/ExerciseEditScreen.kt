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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// exerciseId == null : création d'un nouvel exercice. Sinon, édition de l'exercice existant
// (nom, fréquence/semaine, durée de session), avec possibilité de le supprimer.
@Composable
fun ExerciseEditScreen(
    exerciseId: Long?,
    onSaved: () -> Unit,
    onDeleted: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var existing by remember { mutableStateOf<Exercise?>(null) }
    var loaded by remember { mutableStateOf(exerciseId == null) }
    var nom by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var objectifHebdo by remember { mutableStateOf("3") }
    var dureeMinutes by remember { mutableStateOf("5") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(exerciseId) {
        if (exerciseId != null) {
            val exercise = withContext(Dispatchers.IO) { AppDatabase.get(context).getExercise(exerciseId) }
            existing = exercise
            exercise?.let {
                nom = it.nom
                description = it.description
                objectifHebdo = it.objectifHebdo.toString()
                dureeMinutes = it.dureeMinutes.toString()
            }
            loaded = true
        }
    }

    fun save() {
        val objectif = objectifHebdo.toIntOrNull()
        val duree = dureeMinutes.toIntOrNull()
        if (nom.isBlank()) {
            errorMessage = "Le nom est obligatoire."
            return
        }
        if (objectif == null || objectif < 0 || objectif > 7) {
            errorMessage = "La fréquence doit être un nombre entre 0 et 7."
            return
        }
        if (duree == null || duree <= 0) {
            errorMessage = "La durée doit être un nombre de minutes positif."
            return
        }
        errorMessage = null

        scope.launch {
            withContext(Dispatchers.IO) {
                val db = AppDatabase.get(context)
                val current = existing
                if (current != null) {
                    db.updateExercise(
                        current.copy(nom = nom.trim(), description = description.trim(), objectifHebdo = objectif, dureeMinutes = duree)
                    )
                } else {
                    db.insertExercise(nom.trim(), description.trim(), objectif, duree)
                }
            }
            onSaved()
        }
    }

    fun delete() {
        val current = existing ?: return
        scope.launch {
            withContext(Dispatchers.IO) { AppDatabase.get(context).deleteExercise(current.id) }
            onDeleted()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        TextButton(onClick = onBack) { Text("← Retour") }
        Spacer(Modifier.height(8.dp))
        Text(
            if (existing != null) "Modifier l'exercice" else "Nouvel exercice",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(24.dp))

        if (!loaded) {
            Text("Chargement...", color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            OutlinedTextField(
                value = nom,
                onValueChange = { nom = it },
                label = { Text("Nom de l'exercice") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = objectifHebdo,
                onValueChange = { objectifHebdo = it.filter { c -> c.isDigit() } },
                label = { Text("Fréquence par semaine") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = dureeMinutes,
                onValueChange = { dureeMinutes = it.filter { c -> c.isDigit() } },
                label = { Text("Durée d'une session (minutes)") },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optionnel)") },
                modifier = Modifier.fillMaxWidth()
            )

            errorMessage?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }

            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = { save() }) { Text("Enregistrer") }
                if (existing != null) {
                    OutlinedButton(onClick = { delete() }) { Text("Supprimer") }
                }
            }
        }
    }
}
