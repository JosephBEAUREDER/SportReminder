package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.MotivationLevel

// Déclenché par AlarmManager à l'heure d'un rappel. Choisit l'exercice le plus en retard sur
// son objectif hebdo (voir ExerciseSelector), affiche la notification de niveau 1 pour cet
// exercice et amorce la chaîne de relances (voir EscalationScheduler/EscalationAlarmReceiver),
// puis reprogramme l'occurrence hebdomadaire suivante de ce rappel (AlarmManager ne propose
// pas d'équivalent "repeating" exact).
class ReminderAlarmReceiver : BroadcastReceiver() {

    companion object {
        const val EXTRA_REMINDER_ID = "reminder_id"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val reminderId = intent.getLongExtra(EXTRA_REMINDER_ID, -1L)
        if (reminderId < 0) return

        val exercise = ExerciseSelector.pickDueExercise(context)
        if (exercise != null) {
            NotificationHelper.showExerciseNotification(context, exercise, MotivationLevel.LEGER)
            EscalationScheduler.scheduleLevel(context, exercise.id, level = 2, delayMinutes = 30)
        }
        // Si tous les exercices ont atteint leur objectif hebdo, exercise est null : on reste
        // silencieux et on ne lance pas de chaîne.

        val reminder = AppDatabase.get(context).getReminders().find { it.id == reminderId }
        if (reminder != null) AlarmScheduler.schedule(context, reminder)
    }
}
