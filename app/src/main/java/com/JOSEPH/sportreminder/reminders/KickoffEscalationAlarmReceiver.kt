package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Relance toutes les 10 minutes après un report du rappel générique (voir
// DailyKickoffActionScreen/KickoffEscalationScheduler), tant que l'utilisateur n'a démarré aucune
// séance aujourd'hui. S'arrête d'elle-même dès que c'est le cas (pas de reprogrammation).
class KickoffEscalationAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (DailyActivityTracker.hasStartedToday(context)) return
        NotificationHelper.showKickoffFollowupNotification(context)
        KickoffEscalationScheduler.scheduleInMinutes(context)
    }
}
