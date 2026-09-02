package com.JOSEPH.sportreminder.reminders

import android.content.Context
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Choisit le ou les exercices à proposer (notification, bouton "Commencer une séance" et panneau
// "À faire aujourd'hui" de l'accueil), parmi les exercices actifs soumis à quota (objectifHebdo
// > 0, ce qui exclut le gainage lecture) :
//
// 1. Un exercice déjà fait aujourd'hui n'est jamais reproposé le même jour.
// 2. Un exercice dont l'objectif hebdo est déjà atteint cette semaine n'est plus proposé.
// 3. Sauf urgence (voir isUrgent ci-dessous), on laisse un jour de repos : un exercice fait hier
//    n'est pas reproposé aujourd'hui.
// 4. Parmi les exercices restants, on calcule un rythme théorique linéaire sur la semaine
//    (objectifHebdo * jour_de_la_semaine / 7) et on compare au nombre de séances déjà faites :
//    plus l'écart (retard) est grand, plus l'exercice est prioritaire. Ex : objectif 3x/semaine,
//    on est jeudi (jour 4/7) → rythme attendu ≈ 1.7 séance, donc un exercice pas encore fait
//    ressort nettement en retard et sera proposé.
// 5. Égalité de retard : départage par `priorite` (plus petit = prioritaire).
object ExerciseSelector {

    private data class DueCandidate(val exercise: Exercise, val behindScore: Double)

    private fun computeDueCandidates(context: Context, referenceDate: LocalDate): List<DueCandidate> {
        val db = AppDatabase.get(context)
        val weekStart = referenceDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)
        val dayIndex = referenceDate.dayOfWeek.value // 1 (lundi) .. 7 (dimanche)
        val daysLeftInWeek = 8 - dayIndex // jours restants dans la semaine, aujourd'hui inclus

        val candidates = db.getExercises(activeOnly = true).filter { it.objectifHebdo > 0 }
        val result = mutableListOf<DueCandidate>()

        for (exercise in candidates) {
            if (db.hasExerciseLogForDate(exercise.id, referenceDate.toEpochDay())) continue // déjà fait aujourd'hui

            val doneCount = db.getExerciseLogEpochDays(exercise.id, weekStart, weekEnd).size
            if (doneCount >= exercise.objectifHebdo) continue // objectif déjà atteint cette semaine

            val doneYesterday = db.hasExerciseLogForDate(exercise.id, referenceDate.minusDays(1).toEpochDay())
            val remainingNeeded = exercise.objectifHebdo - doneCount
            // Urgent = plus aucune marge pour respecter le jour de repos et atteindre l'objectif
            // avant la fin de la semaine (ex: objectif 3, on est déjà à 1 avant samedi/dimanche).
            val isUrgent = remainingNeeded >= daysLeftInWeek
            if (doneYesterday && !isUrgent) continue

            val expectedByToday = exercise.objectifHebdo * dayIndex / 7.0
            val behindScore = expectedByToday - doneCount
            result.add(DueCandidate(exercise, behindScore))
        }
        return result
    }

    // Un seul exercice : le plus en retard (utilisé par les notifications et le bouton
    // "Commencer une séance").
    fun pickDueExercise(context: Context, referenceDate: LocalDate = LocalDate.now()): Exercise? =
        pickDueExercises(context, referenceDate).firstOrNull()

    // Tous les exercices en retard aujourd'hui, du plus urgent au moins urgent (utilisé par le
    // panneau "À faire aujourd'hui" pour proposer un programme équilibré sur la journée).
    fun pickDueExercises(context: Context, referenceDate: LocalDate = LocalDate.now()): List<Exercise> {
        return computeDueCandidates(context, referenceDate)
            .sortedWith(compareByDescending<DueCandidate> { it.behindScore }.thenBy { it.exercise.priorite })
            .map { it.exercise }
    }
}

// Marque l'exercice `exerciseId` comme fait aujourd'hui (si pas déjà fait) et annule la chaîne
// de relances en cours. Partagé entre le bouton "Fait" de l'écran Détail et la fin du minuteur.
suspend fun markExerciseCompletedIfNeeded(context: Context, exerciseId: Long) = withContext(Dispatchers.IO) {
    AppDatabase.get(context).logExerciseCompleted(exerciseId)
    EscalationScheduler.cancel(context)
}
