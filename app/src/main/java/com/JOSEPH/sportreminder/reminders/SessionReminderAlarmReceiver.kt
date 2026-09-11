package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Déclenché à l'heure de la séance programmée puis toutes les 10 min (voir
// SessionReminderScheduler), tant qu'aucun exercice n'a été démarré (voir
// SessionScheduleState.clear, appelé depuis TimerScreen). S'arrête d'elle-même dès que c'est le
// cas : pas de reprogrammation.
class SessionReminderAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!SessionScheduleState.isScheduled(context)) return // déjà démarré/annulé entre-temps
        NotificationHelper.showSessionDueNotification(context)
        SessionReminderScheduler.scheduleInMinutes(context)
    }
}
