package com.JOSEPH.sportreminder.reminders

import android.app.AlarmManager
import android.content.Context
import android.os.Build

// Utilitaire partagé par tous les schedulers d'alarmes de séance (voir SessionPromptScheduler/
// SessionReminderScheduler) : vérifie l'autorisation "Alarmes et rappels" (Android 12+), sans
// laquelle AlarmManager.setExactAndAllowWhileIdle échoue silencieusement.
object AlarmScheduler {
    fun canScheduleExactAlarms(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val manager = context.getSystemService(AlarmManager::class.java) ?: return false
        return manager.canScheduleExactAlarms()
    }
}
