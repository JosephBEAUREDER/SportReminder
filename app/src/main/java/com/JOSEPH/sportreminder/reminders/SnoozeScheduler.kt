package com.JOSEPH.sportreminder.reminders

import android.content.Context
import java.time.LocalDateTime
import java.time.ZoneId

// Report manuel d'un rappel pour un exercice précis à une date/heure choisie par l'utilisateur
// (voir NotificationActionScreen, écran ouvert en tapant une notification de rappel). Un
// mécanisme distinct des rappels hebdomadaires récurrents (AlarmScheduler) et de la chaîne
// d'escalade à délai fixe (EscalationScheduler) : ici l'instant est arbitraire et choisi une
// fois. Annule d'abord toute chaîne d'escalade en cours pour ne jamais avoir deux alarmes en
// attente pour le même exercice.
object SnoozeScheduler {
    fun scheduleAt(context: Context, exerciseId: Long, triggerAt: LocalDateTime) {
        EscalationScheduler.cancel(context)
        val millis = triggerAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Niveau 1 (LEGER) : redémarre la chaîne d'escalade complète à partir de zéro à l'heure
        // choisie, comme le ferait un rappel hebdomadaire normal (voir EscalationAlarmReceiver).
        EscalationScheduler.scheduleLevelAt(context, exerciseId, level = 1, triggerAtMillis = millis)
    }
}
