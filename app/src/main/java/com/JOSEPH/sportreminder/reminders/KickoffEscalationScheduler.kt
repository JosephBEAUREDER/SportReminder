package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import java.time.ZoneId

private const val REQUEST_CODE = 900_102
private const val REPEAT_MINUTES = 10L

// Chaîne de relances du rappel générique 15h-17h (voir DailyKickoffScheduler), déclenchée une
// fois que l'utilisateur a choisi de reporter la notification depuis DailyKickoffActionScreen.
// Contrairement à EscalationScheduler (par exercice, cadence 30min/60min/1h, s'arrête seulement
// à l'exercice marqué fait), ici la cadence est fixe (10 min) et la chaîne s'arrête dès que
// l'utilisateur a démarré une séance, pas seulement à sa fin (voir DailyActivityTracker,
// KickoffEscalationAlarmReceiver).
object KickoffEscalationScheduler {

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
        val intent = Intent(context, KickoffEscalationAlarmReceiver::class.java)
        return PendingIntent.getBroadcast(
            context, REQUEST_CODE, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
