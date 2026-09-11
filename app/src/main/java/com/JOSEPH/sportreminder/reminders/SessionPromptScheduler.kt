package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

private val PROMPT_HOURS = listOf(8, 10, 12, 14, 16, 18, 20, 22)
private const val REQUEST_CODE = 900_201

// Rappel "programme ta séance" (voir NotificationHelper.showSchedulePromptNotification) tant
// qu'aucune séance n'est programmée (voir SessionScheduleState) : un créneau toutes les 2h entre
// 8h et 22h, relancé indéfiniment tant que l'utilisateur ne programme pas sa prochaine séance
// (voir ScheduleSessionScreen). S'arrête dès qu'une séance est programmée (SessionReminderScheduler
// prend le relai) et reprend spécifiquement au créneau de 10h le lendemain d'une séance démarrée
// (voir scheduleTomorrowAt10, appelé depuis TimerScreen), pas au créneau normal du jour même.
object SessionPromptScheduler {

    // Idempotent : ne (re)programme que si aucune alarme n'est déjà en attente et qu'aucune
    // séance n'est actuellement programmée — à appeler au démarrage de l'app et au boot (voir
    // SessionCoordinator).
    fun ensureScheduled(context: Context) {
        if (SessionScheduleState.isScheduled(context)) return
        if (!AlarmScheduler.canScheduleExactAlarms(context)) return
        val existing = PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent(context),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (existing != null) return
        scheduleAt(context, nextSlotAfter(LocalDateTime.now()))
    }

    // Prochain créneau (8h/10h/.../22h) strictement après `from` : aujourd'hui si un créneau
    // reste dans la fenêtre, sinon demain 8h.
    fun nextSlotAfter(from: LocalDateTime): LocalDateTime {
        val today = from.toLocalDate()
        for (hour in PROMPT_HOURS) {
            val candidate = today.atTime(hour, 0)
            if (candidate.isAfter(from)) return candidate
        }
        return today.plusDays(1).atTime(PROMPT_HOURS.first(), 0)
    }

    // Reprise spécifique le lendemain à 10h d'une séance démarrée (voir TimerScreen) : pas de
    // reprise au créneau normal du jour même, pour ne pas spammer juste après une séance.
    fun scheduleTomorrowAt10(context: Context) {
        scheduleAt(context, LocalDate.now().plusDays(1).atTime(10, 0))
    }

    fun scheduleAt(context: Context, triggerAt: LocalDateTime) {
        if (!AlarmScheduler.canScheduleExactAlarms(context)) return
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context))
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context))
    }

    private fun intent(context: Context) = Intent(context, SessionPromptAlarmReceiver::class.java)

    private fun pendingIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST_CODE, intent(context),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}
