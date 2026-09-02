package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Déclenché par DailyKickoffScheduler à l'heure aléatoire du jour (15h-17h). Si l'utilisateur a
// déjà démarré une séance aujourd'hui (voir DailyActivityTracker), on reste silencieux — pas
// besoin de le relancer. Reprogramme toujours l'occurrence du lendemain.
class DailyKickoffAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!DailyActivityTracker.hasStartedToday(context)) {
            NotificationHelper.showKickoffNotification(context)
        }
        DailyKickoffScheduler.rescheduleForTomorrow(context)
    }
}
