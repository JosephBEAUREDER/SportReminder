package com.JOSEPH.sportreminder.reminders

import android.content.Context
import java.time.LocalDate

// Retient si l'utilisateur a démarré une séance de minuteur aujourd'hui (exercice ou séance libre
// "Pour le kiff", voir TimerScreen), indépendamment du fait qu'un exercice ait été loggué comme
// fait. Sert uniquement à arrêter le spam de relances du rappel générique 15h-17h (voir
// DailyKickoffScheduler/KickoffEscalationScheduler) : contrairement à la chaîne d'escalade par
// exercice (EscalationScheduler), qui s'arrête seulement quand l'exercice est marqué fait, ce
// rappel-ci doit s'arrêter dès que l'utilisateur s'est mis en mouvement, pas seulement à la fin.
object DailyActivityTracker {
    private const val PREFS_NAME = "daily_activity"
    private const val KEY_STARTED_EPOCH_DAY = "started_epoch_day"

    fun markStartedToday(context: Context) {
        prefs(context).edit().putLong(KEY_STARTED_EPOCH_DAY, LocalDate.now().toEpochDay()).apply()
    }

    fun hasStartedToday(context: Context): Boolean =
        prefs(context).getLong(KEY_STARTED_EPOCH_DAY, -1L) == LocalDate.now().toEpochDay()

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
