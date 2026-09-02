package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

// Une seule chaîne de relances active à la fois (un seul exercice notifié à la fois, voir
// ExerciseSelector) : requestCode fixe, donc reprogrammer remplace toujours l'alarme en
// attente plutôt que d'en empiler une nouvelle.
private const val REQUEST_CODE = 900_001

object EscalationScheduler {
    const val EXTRA_EXERCISE_ID = "exercise_id"
    const val EXTRA_LEVEL = "escalation_level"

    fun scheduleLevel(context: Context, exerciseId: Long, level: Int, delayMinutes: Long) {
        scheduleLevelAt(context, exerciseId, level, System.currentTimeMillis() + delayMinutes * 60_000L)
    }

    // Variante à instant absolu, utilisée par SnoozeScheduler pour reporter la notification
    // d'un exercice précis à une date/heure choisie par l'utilisateur (voir
    // NotificationActionScreen) plutôt qu'à un délai relatif fixe.
    fun scheduleLevelAt(context: Context, exerciseId: Long, level: Int, triggerAtMillis: Long) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(AlarmManager::class.java) ?: return
            if (!manager.canScheduleExactAlarms()) return
        }
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pendingIntent(context, exerciseId, level))
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        // exerciseId/level n'importent pas pour l'annulation : seul le requestCode (fixe)
        // détermine quel PendingIntent est visé.
        manager.cancel(pendingIntent(context, 0L, 0))
    }

    private fun pendingIntent(context: Context, exerciseId: Long, level: Int): PendingIntent {
        val intent = Intent(context, EscalationAlarmReceiver::class.java).apply {
            putExtra(EXTRA_EXERCISE_ID, exerciseId)
            putExtra(EXTRA_LEVEL, level)
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
