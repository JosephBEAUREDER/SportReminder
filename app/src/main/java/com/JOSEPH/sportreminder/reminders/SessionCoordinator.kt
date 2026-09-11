package com.JOSEPH.sportreminder.reminders

import android.content.Context
import java.time.LocalDateTime

// Point d'entrée unique pour retrouver le bon état des notifications sport après un redémarrage
// de l'app ou du téléphone (voir MainActivity/BootReceiver) : les alarmes AlarmManager ne
// survivent pas à un reboot, il faut donc les reprogrammer à partir de SessionScheduleState, qui
// lui persiste en SharedPreferences.
object SessionCoordinator {
    fun ensureScheduled(context: Context) {
        val scheduledAt = SessionScheduleState.scheduledAt(context)
        when {
            scheduledAt == null -> SessionPromptScheduler.ensureScheduled(context)
            scheduledAt.isAfter(LocalDateTime.now()) -> SessionReminderScheduler.scheduleAt(context, scheduledAt)
            else -> {
                // L'heure programmée est déjà passée (redémarrage pendant la fenêtre de
                // relance) : relance tout de suite la chaîne toutes les 10 min plutôt que
                // d'attendre un déclenchement déjà dans le passé.
                SessionReminderScheduler.scheduleInMinutes(context, minutes = 0)
            }
        }
    }
}
