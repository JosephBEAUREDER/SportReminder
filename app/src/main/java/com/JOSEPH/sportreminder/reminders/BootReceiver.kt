package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Les alarmes AlarmManager sont perdues au redémarrage du téléphone : on les reprogramme
// toutes ici à partir de ce qui est enregistré en base.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        AlarmScheduler.rescheduleAll(context)
        DailyKickoffScheduler.ensureScheduled(context)
    }
}
