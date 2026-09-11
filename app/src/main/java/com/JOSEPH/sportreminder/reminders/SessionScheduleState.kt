package com.JOSEPH.sportreminder.reminders

import android.content.Context
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// État global (un seul booléen) du flux de notifications sport : soit aucune séance n'est
// programmée (voir SessionPromptScheduler, rappels "programme ta séance"), soit une séance est
// programmée à une date/heure précise (voir SessionReminderScheduler, relances toutes les 10 min
// une fois l'heure atteinte) jusqu'à ce qu'un exercice soit démarré (voir TimerScreen). Un seul
// instant programmé à la fois, persistant aux redémarrages via SharedPreferences — contrairement
// aux alarmes AlarmManager, qui elles ne survivent pas à un reboot (voir BootReceiver/
// SessionCoordinator).
object SessionScheduleState {
    private const val PREFS_NAME = "session_schedule"
    private const val KEY_SCHEDULED_AT_MILLIS = "scheduled_at_millis"

    fun scheduledAt(context: Context): LocalDateTime? {
        val millis = prefs(context).getLong(KEY_SCHEDULED_AT_MILLIS, -1L)
        if (millis < 0) return null
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneId.systemDefault())
    }

    fun isScheduled(context: Context): Boolean = scheduledAt(context) != null

    fun set(context: Context, at: LocalDateTime) {
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        prefs(context).edit().putLong(KEY_SCHEDULED_AT_MILLIS, millis).apply()
    }

    fun clear(context: Context) {
        prefs(context).edit().remove(KEY_SCHEDULED_AT_MILLIS).apply()
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
}
