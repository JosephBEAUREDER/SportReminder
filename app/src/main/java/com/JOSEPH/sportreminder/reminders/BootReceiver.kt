package com.JOSEPH.sportreminder.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

// Les alarmes AlarmManager sont perdues au redémarrage du téléphone : on retrouve le bon état
// (voir SessionCoordinator) à partir de ce qui est enregistré en SharedPreferences.
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        SessionCoordinator.ensureScheduled(context)
    }
}
