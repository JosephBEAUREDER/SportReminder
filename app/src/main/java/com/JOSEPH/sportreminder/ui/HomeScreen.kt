package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import com.JOSEPH.sportreminder.reminders.ExerciseSelector
import com.JOSEPH.sportreminder.ui.components.WheelPicker
import com.JOSEPH.sportreminder.ui.theme.DAY_DOT_COLORS
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthNeonMagenta
import com.JOSEPH.sportreminder.ui.theme.SynthSurface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

private val DAY_LABELS = listOf("L", "M", "M", "J", "V", "S", "D") // lundi..dimanche

private data class ExerciseWeekRow(val exercise: Exercise, val doneDayIndices: Set<Int>)

@Composable
fun HomeScreen(
    onOpenExercise: (Long) -> Unit,
    onAddExercise: () -> Unit,
    onOpenEncouragements: () -> Unit,
    onStartSession: (Long) -> Unit,
    onStartFreeSession: (Int) -> Unit,
    startWithDuePanelOpen: Boolean = false
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var quotaRows by remember { mutableStateOf<List<ExerciseWeekRow>>(emptyList()) }
    var gainageLecture by remember { mutableStateOf<Exercise?>(null) }
    var gainageDoneToday by remember { mutableStateOf(false) }
    var proposedExercise by remember { mutableStateOf<Exercise?>(null) }
    var dueTodayExercises by remember { mutableStateOf<List<Exercise>>(emptyList()) }
    // rememberSaveable : survit à la navigation vers le minuteur et retour, pour que le panneau
    // se réaffiche automatiquement à la fin d'une séance lancée depuis lui.
    var showDuePanel by rememberSaveable { mutableStateOf(startWithDuePanelOpen) }

    suspend fun reload() {
        val db = AppDatabase.get(context)
        val weekStart = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)

        val (rows, gainage, dueToday) = withContext(Dispatchers.IO) {
            val exercises = db.getExercises(activeOnly = true)
            val quota = exercises.filter { it.objectifHebdo > 0 }.map { exercise ->
                val doneDays = db.getExerciseLogEpochDays(exercise.id, weekStart, weekEnd)
                    .map { epochDay -> (epochDay - weekStart.toEpochDay()).toInt() }
                    .toSet()
                ExerciseWeekRow(exercise, doneDays)
            }
            val horsQuota = exercises.firstOrNull { it.objectifHebdo == 0 }
            val due = ExerciseSelector.pickDueExercises(context)
            Triple(quota, horsQuota, due)
        }
        quotaRows = rows
        gainageLecture = gainage
        dueTodayExercises = dueToday
        proposedExercise = dueToday.firstOrNull()
        gainageDoneToday = gainage?.let {
            withContext(Dispatchers.IO) { db.hasExerciseLogForDate(it.id, LocalDate.now().toEpochDay()) }
        } ?: false
    }

    // Recharge à chaque entrée sur l'écran (y compris retour depuis le détail/minuteur).
    LaunchedEffect(Unit) { reload() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(24.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "SPORT REMINDER",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp,
                color = MaterialTheme.colorScheme.secondary
            )
            IconButton(onClick = onAddExercise) {
                Text(
                    "+",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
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

        Spacer(Modifier.height(12.dp))

        TodayPanelButton(count = dueTodayExercises.size, onClick = { showDuePanel = true })

        Spacer(Modifier.height(12.dp))

        val proposed = proposedExercise
        if (proposed != null) {
            StartSessionButton(exercise = proposed, onClick = { onStartSession(proposed.id) })
        } else {
            Text(
                "Rien à proposer pour l'instant ✨ objectifs de la semaine en bonne voie.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
        }

        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = onOpenEncouragements) { Text("Mots d'encouragement") }
        }
    }

    if (showDuePanel) {
        DueTodayPanel(
            exercises = dueTodayExercises,
            onStart = onStartSession,
            onStartFreeSession = onStartFreeSession,
            onClose = { showDuePanel = false }
        )
    }
}

@Composable
private fun TodayPanelButton(count: Int, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SynthSurface)
            .border(1.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            if (count > 0) "📋 À FAIRE AUJOURD'HUI ($count)" else "📋 À FAIRE AUJOURD'HUI",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun DueTodayPanel(
    exercises: List<Exercise>,
    onStart: (Long) -> Unit,
    onStartFreeSession: (Int) -> Unit,
    onClose: () -> Unit
) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        // safeDrawingPadding() : un Dialog ouvre sa propre fenêtre système, pas couverte par le
        // safeDrawingPadding() posé sur la Surface racine de MainActivity — sans lui, le picker
        // "Pour le kiff" tout en bas de cette liste se retrouvait coupé par la barre de
        // navigation/geste du bas.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .background(MaterialTheme.colorScheme.background)
                .padding(24.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "À FAIRE AUJOURD'HUI",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Black,
                    letterSpacing = 1.sp,
                    color = MaterialTheme.colorScheme.secondary
                )
                TextButton(onClick = onClose) { Text("Fermer") }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "Pour rester équilibré sur tes objectifs de la semaine, dans cet ordre :",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(16.dp))

            // Une seule LazyColumn pour tout le contenu (liste + "Pour le kiff") : avant, "Pour le
            // kiff" était fixé après une Box(weight(1f)) non scrollable indépendamment, et
            // débordait en bas de l'écran sans aucun moyen de l'atteindre. Ici tout scrolle
            // ensemble, "Pour le kiff" restant toujours atteignable en bas.
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                // Marge en bas de "Pour le kiff" (dernier item), sinon il colle au bord de l'écran.
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (exercises.isEmpty()) {
                    item {
                        Text(
                            "Tout est fait pour aujourd'hui ! 🎉",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    itemsIndexed(exercises) { index, exercise ->
                        DueTodayRow(rank = index + 1, exercise = exercise, onClick = { onStart(exercise.id) })
                    }
                }
                item {
                    Spacer(Modifier.height(6.dp))
                    ForLeKiffSection(onStart = onStartFreeSession)
                }
            }
        }
    }
}

private val FOR_LE_KIFF_MINUTES = (1..90).map { it.toString() }
private const val FOR_LE_KIFF_DEFAULT_MINUTES = 10

// Timer libre indépendant de tout exercice — juste une envie de bouger, sans logguer ni objectif
// hebdo. Toujours affiché en bas du panneau "À faire aujourd'hui", même quand tout est déjà fait.
@Composable
private fun ForLeKiffSection(onStart: (Int) -> Unit) {
    var selectedMinutesIndex by remember {
        mutableStateOf(FOR_LE_KIFF_MINUTES.indexOf(FOR_LE_KIFF_DEFAULT_MINUTES.toString()))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(SynthSurface)
            .padding(12.dp)
    ) {
        Text(
            "POUR LE KIFF",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            WheelPicker(
                values = FOR_LE_KIFF_MINUTES,
                selectedIndex = selectedMinutesIndex,
                onSelectedIndexChange = { selectedMinutesIndex = it },
                modifier = Modifier.width(80.dp)
            )
            Text("minutes", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .shadow(10.dp, CircleShape, ambientColor = SynthNeonMagenta, spotColor = SynthNeonCyan)
                    .clip(CircleShape)
                    .background(
                        androidx.compose.ui.graphics.Brush.horizontalGradient(
                            listOf(SynthNeonMagenta, MaterialTheme.colorScheme.tertiary, SynthNeonCyan)
                        )
                    )
                    .clickable(onClick = { onStart(FOR_LE_KIFF_MINUTES[selectedMinutesIndex].toInt()) }),
                contentAlignment = Alignment.Center
            ) {
                Text("▶", style = MaterialTheme.typography.titleLarge, color = Color.Black)
            }
        }
    }
}

@Composable
private fun DueTodayRow(rank: Int, exercise: Exercise, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SynthSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "$rank. ${exercise.nom}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    "${exercise.objectifHebdo}x / semaine · ${exercise.dureeMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text("▶", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun ExerciseRow(row: ExerciseWeekRow, onClick: () -> Unit) {
    val achieved = row.doneDayIndices.size >= row.exercise.objectifHebdo
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = SynthSurface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    row.exercise.nom,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                if (achieved) Text("👑", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (dayIndex in 0..6) {
                    val done = row.doneDayIndices.contains(dayIndex)
                    val color = DAY_DOT_COLORS[dayIndex]
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .then(
                                    if (done) Modifier.shadow(8.dp, CircleShape, ambientColor = color, spotColor = color)
                                    else Modifier
                                )
                                .clip(CircleShape)
                                .background(if (done) color else Color.Transparent)
                                .border(1.5.dp, color.copy(alpha = if (done) 0f else 0.55f), CircleShape)
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(DAY_LABELS[dayIndex], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun GainageLectureCard(doneToday: Boolean, onLog: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = SynthSurface)
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("Gainage lecture", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(
                if (doneToday) "Hors quota — déjà loggé aujourd'hui ✓" else "Hors quota — logue une session",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

@Composable
private fun StartSessionButton(exercise: Exercise, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = SynthNeonMagenta, spotColor = SynthNeonCyan)
            .clip(RoundedCornerShape(18.dp))
            .background(
                androidx.compose.ui.graphics.Brush.horizontalGradient(
                    listOf(SynthNeonMagenta, MaterialTheme.colorScheme.tertiary, SynthNeonCyan)
                )
            )
            .clickable(onClick = onClick)
            .padding(vertical = 18.dp, horizontal = 16.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "▶ COMMENCER UNE SÉANCE",
                style = MaterialTheme.typography.labelMedium,
                color = Color.Black,
                letterSpacing = 1.sp
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "${exercise.nom} · ${exercise.dureeMinutes} min",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = Color.Black,
                textAlign = TextAlign.Center
            )
        }
    }
}
