package com.JOSEPH.sportreminder.reminders

import android.content.Context
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// Choisit l'exercice à notifier : parmi les exercices actifs et soumis à quota (objectifHebdo
// > 0, ce qui exclut le gainage lecture), celui avec le plus petit ratio (fait cette semaine /
// objectifHebdo). En cas d'égalité, départage par `priorite` (plus petit = prioritaire —
// chevilles avant triceps, encodé dans le seed). Si tous les exercices ont atteint leur
// objectif (ratio >= 1 partout), renvoie null : pas de notif ce jour.
object ExerciseSelector {

    fun pickDueExercise(context: Context): Exercise? {
        val db = AppDatabase.get(context)
        val today = LocalDate.now()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val weekEnd = weekStart.plusDays(6)

        val candidates = db.getExercises(activeOnly = true).filter { it.objectifHebdo > 0 }
        if (candidates.isEmpty()) return null

        var best: Exercise? = null
        var bestRatio = Double.MAX_VALUE
        for (exercise in candidates) {
            val doneCount = db.getExerciseLogEpochDays(exercise.id, weekStart, weekEnd).size
            val ratio = doneCount.toDouble() / exercise.objectifHebdo
            if (ratio < bestRatio || (ratio == bestRatio && best != null && exercise.priorite < best!!.priorite)) {
                bestRatio = ratio
                best = exercise
            }
        }

        return if (bestRatio >= 1.0) null else best
    }
}

// Marque l'exercice `exerciseId` comme fait aujourd'hui (si pas déjà fait) et annule la chaîne
// de relances en cours. Partagé entre le bouton "Fait" de l'écran Détail et la fin du minuteur.
suspend fun markExerciseCompletedIfNeeded(context: Context, exerciseId: Long) = withContext(Dispatchers.IO) {
    AppDatabase.get(context).logExerciseCompleted(exerciseId)
    EscalationScheduler.cancel(context)
}
