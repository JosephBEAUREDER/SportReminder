package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Reminder
import java.time.LocalDateTime
import java.time.ZoneId

// Bit correspondant à un DayOfWeek.value (1=lundi..7=dimanche) dans Reminder.daysMask.
fun dayBit(isoDayOfWeek: Int): Int = 1 shl (isoDayOfWeek - 1)

object AlarmScheduler {

    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }

    // Reprogramme tous les rappels actifs — à appeler au démarrage du téléphone et après
    // chaque modification de la liste des rappels.
    fun rescheduleAll(context: Context) {
        val reminders = AppDatabase.get(context).getReminders()
        for (reminder in reminders) {
            if (reminder.enabled) schedule(context, reminder) else cancel(context, reminder.id)
        }
    }

    // Programme la prochaine occurrence (un seul déclenchement — ReminderAlarmReceiver
    // reprogramme lui-même l'occurrence suivante quand l'alarme se déclenche, il n'existe
    // pas d'équivalent "repeating" garanti exact sur AlarmManager).
    fun schedule(context: Context, reminder: Reminder) {
        if (!reminder.enabled || reminder.daysMask == 0) return
        if (!canScheduleExactAlarms(context)) return

        val triggerAt = nextOccurrence(reminder) ?: return
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pendingIntent(context, reminder.id))
    }

    fun cancel(context: Context, reminderId: Long) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        manager.cancel(pendingIntent(context, reminderId))
    }

    // Prochain instant (dans les 8 prochains jours) où `reminder` doit sonner.
    private fun nextOccurrence(reminder: Reminder): LocalDateTime? {
        val now = LocalDateTime.now()
        for (offset in 0..7) {
            val candidateDate = now.toLocalDate().plusDays(offset.toLong())
            if (reminder.daysMask and dayBit(candidateDate.dayOfWeek.value) == 0) continue
            val candidate = candidateDate.atTime(reminder.hour, reminder.minute)
            if (candidate.isAfter(now)) return candidate
        }
        return null
    }

    private fun pendingIntent(context: Context, reminderId: Long): PendingIntent {
        val intent = Intent(context, ReminderAlarmReceiver::class.java).apply {
            putExtra(ReminderAlarmReceiver.EXTRA_REMINDER_ID, reminderId)
        }
        return PendingIntent.getBroadcast(
            context,
            reminderId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
