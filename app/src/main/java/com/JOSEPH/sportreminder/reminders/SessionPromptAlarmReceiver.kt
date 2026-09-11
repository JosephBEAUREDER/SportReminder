package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import java.time.LocalDateTime

// Déclenché toutes les 2h (8h-22h, voir SessionPromptScheduler) tant qu'aucune séance n'est
// programmée. Se reprogramme toujours pour le créneau suivant : la chaîne ne s'arrête que quand
// l'utilisateur programme une séance (voir ScheduleSessionScreen).
class SessionPromptAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (SessionScheduleState.isScheduled(context)) return // déjà programmée entre-temps
        NotificationHelper.showSchedulePromptNotification(context)
        SessionPromptScheduler.scheduleAt(context, SessionPromptScheduler.nextSlotAfter(LocalDateTime.now()))
    }
}
