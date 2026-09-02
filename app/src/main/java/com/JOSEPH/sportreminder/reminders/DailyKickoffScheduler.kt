package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.random.Random

private const val WINDOW_START_HOUR = 15
private const val WINDOW_END_HOUR = 17
private const val REQUEST_CODE = 900_101

// Rappel générique quotidien "pense à faire tes exercices", indépendant des rappels par exercice
// configurés dans RemindersScreen (voir AlarmScheduler) : toujours actif, pas de réglage
// utilisateur, un seul déclenchement par jour à une heure aléatoire dans la fenêtre 15h-17h.
// Auto-reprogrammé pour le lendemain à chaque déclenchement (voir DailyKickoffAlarmReceiver) et
// au démarrage du téléphone (voir BootReceiver). Si l'utilisateur reporte cette notification
// (voir DailyKickoffActionScreen), la suite est prise en charge par KickoffEscalationScheduler,
// pas par ce scheduler-ci.
object DailyKickoffScheduler {

    // Idempotent : ne (re)programme que si aucune alarme n'est déjà en attente, pour ne pas
    // retirer un nouvel horaire aléatoire à chaque lancement de l'app.
    fun ensureScheduled(context: Context) {
        if (!AlarmScheduler.canScheduleExactAlarms(context)) return
        val existing = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent(context),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) return
        scheduleAt(context, nextOccurrence())
    }

    // Appelé par DailyKickoffAlarmReceiver juste après avoir affiché (ou non) la notif du jour :
    // toujours reprogrammer pour demain, que l'utilisateur ait déjà bougé aujourd'hui ou non.
    fun rescheduleForTomorrow(context: Context) {
        if (!AlarmScheduler.canScheduleExactAlarms(context)) return
        scheduleAt(context, randomTimeInWindow(LocalDate.now().plusDays(1)))
    }

    private fun scheduleAt(context: Context, triggerAt: LocalDateTime) {
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context))
    }

    private fun randomTimeInWindow(date: LocalDate): LocalDateTime {
        val maxOffsetMinutes = (WINDOW_END_HOUR - WINDOW_START_HOUR) * 60
        return date.atTime(WINDOW_START_HOUR, 0).plusMinutes(Random.nextInt(maxOffsetMinutes).toLong())
    }

    // Prochain instant dans la fenêtre 15h-17h : aujourd'hui si la fenêtre n'est pas encore
    // passée (en repartant de maintenant si on est déjà dedans, pour ne jamais tirer un horaire
    // déjà dans le passé), sinon demain.
    private fun nextOccurrence(now: LocalDateTime = LocalDateTime.now()): LocalDateTime {
        val today = now.toLocalDate()
        val windowStart = today.atTime(WINDOW_START_HOUR, 0)
        val windowEnd = today.atTime(WINDOW_END_HOUR, 0)
        val effectiveStart = if (now.isAfter(windowStart)) now else windowStart
        if (effectiveStart.isBefore(windowEnd)) {
            val maxOffsetMinutes = Duration.between(effectiveStart, windowEnd).toMinutes().toInt().coerceAtLeast(1)
            return effectiveStart.plusMinutes(Random.nextInt(maxOffsetMinutes).toLong())
        }
        return randomTimeInWindow(today.plusDays(1))
    }

    private fun intent(context: Context) = Intent(context, DailyKickoffAlarmReceiver::class.java)

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, intent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
