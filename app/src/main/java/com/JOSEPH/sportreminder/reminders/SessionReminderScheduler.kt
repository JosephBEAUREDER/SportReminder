package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import java.time.ZoneId

private const val REQUEST_CODE = 900_202
private const val REPEAT_MINUTES = 10L

// Alarme de la séance programmée (voir SessionScheduleState/ScheduleSessionScreen) : un seul
// déclenchement à l'heure choisie, puis relance toutes les 10 min (voir
// SessionReminderAlarmReceiver) tant qu'aucun exercice n'a été démarré.
object SessionReminderScheduler {

    fun scheduleAt(context: Context, triggerAt: LocalDateTime) {
        if (!AlarmScheduler.canScheduleExactAlarms(context)) return
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context))
    }

    fun scheduleInMinutes(context: Context, minutes: Long = REPEAT_MINUTES) {
        scheduleAt(context, LocalDateTime.now().plusMinutes(minutes))
    }

    fun cancel(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context))
    }

    private fun pendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, SessionReminderAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
