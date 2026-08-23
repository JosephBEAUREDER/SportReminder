package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.MotivationLevel
import java.time.LocalDate
import java.time.LocalDateTime

// Heure limite pour les relances répétées de niveau 3 (pas pour la première escalade niveau
// 2→3, qui a lieu quelle que soit l'heure).
private const val REPEAT_CUTOFF_HOUR = 21

// Chaîne de relances pour UN exercice précis : niveau 2 à +30 min du rappel initial, niveau 3
// à +60 min de plus, puis niveau 3 répété toutes les heures jusqu'à REPEAT_CUTOFF_HOUR max ce
// jour-là. À chaque déclenchement, vérifie d'abord si cet exercice est déjà marqué fait
// aujourd'hui : si oui, n'affiche rien et ne reprogramme rien (la chaîne s'arrête).
class EscalationAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val exerciseId = intent.getLongExtra(EscalationScheduler.EXTRA_EXERCISE_ID, -1L)
        val level = intent.getIntExtra(EscalationScheduler.EXTRA_LEVEL, 2)
        if (exerciseId < 0) return

        val db = AppDatabase.get(context)
        val today = LocalDate.now().toEpochDay()
        if (db.hasExerciseLogForDate(exerciseId, today)) return // déjà fait : chaîne arrêtée

        val exercise = db.getExercise(exerciseId) ?: return
        val niveau = if (level >= 3) MotivationLevel.CASH else MotivationLevel.INSISTANT
        NotificationHelper.showExerciseNotification(context, exercise, niveau)

        if (level < 3) {
            EscalationScheduler.scheduleLevel(context, exerciseId, level = 3, delayMinutes = 60)
            return
        }

        // Niveau 3 : on continue en boucle toutes les heures, seulement si la prochaine
        // relance resterait avant l'heure limite ce jour-là.
        val nextTrigger = LocalDateTime.now().plusHours(1)
        val cutoff = LocalDate.now().atTime(REPEAT_CUTOFF_HOUR, 0)
        if (nextTrigger.isBefore(cutoff)) {
            EscalationScheduler.scheduleLevel(context, exerciseId, level = 3, delayMinutes = 60)
        }
    }
}
