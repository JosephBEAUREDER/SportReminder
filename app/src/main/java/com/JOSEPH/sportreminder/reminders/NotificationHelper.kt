package com.JOSEPH.sportreminder.reminders

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.JOSEPH.sportreminder.ui.EXTRA_OPEN_DUE_TODAY
import com.JOSEPH.sportreminder.ui.EXTRA_OPEN_SCHEDULE_SESSION
import com.JOSEPH.sportreminder.ui.MainActivity
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private const val CHANNEL_ID = "sport_reminder"

// Un seul ID pour les 3 notifications du flux : chacune remplace la précédente, pour toujours
// n'avoir qu'une seule notification "état de la séance" à la fois (voir point 4 du cahier des
// charges : toujours dans l'un des deux états, jamais les deux en même temps).
private const val NOTIFICATION_ID = 2101

private val SESSION_DATE_FORMAT = DateTimeFormatter.ofPattern("dd/MM 'à' HH:mm")

// Phrases pré-enregistrées des relances une fois l'heure de la séance programmée atteinte (voir
// SessionReminderAlarmReceiver), tant qu'aucun exercice n'a été démarré : le ton insiste sur le
// fait de commencer petit plutôt que sur un exercice donné.
private val SESSION_DUE_PHRASES = listOf(
    "Allez fait tes exos, commence par de la petite cheville oklm et tkt.",
    "Allez, essaye de commencer par 2 minutes de ton exo préféré.",
    "Allez, tu seras content de l'avoir fait dans 3 minutes.",
    "Juste 2 minutes pour démarrer, le reste suit tout seul.",
    "Pas besoin de tout faire d'un coup, juste de commencer.",
    "3 minutes maintenant, et c'est fait pour la journée.",
    "Ton futur toi te remercie déjà d'avoir commencé.",
    "Allez, un seul exo, même vite fait, ça compte.",
    "Le plus dur c'est de commencer. Vas-y, juste 2 minutes."
)

object NotificationHelper {

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Rappels de sport",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Programme ta prochaine séance et rappelle-la tant qu'elle n'est pas commencée"
        }
        manager.createNotificationChannel(channel)
    }

    // Tant qu'aucune séance n'est programmée (voir SessionPromptScheduler). Tap -> écran de
    // programmation (ScheduleSessionScreen).
    fun showSchedulePromptNotification(context: Context) {
        show(
            context,
            title = "Programme ta prochaine séance",
            text = "Choisis une date et une heure pour ta prochaine séance de sport.",
            ongoing = false,
            openScheduleSession = true,
            openDueToday = false
        )
    }

    // Notification persistante tant que l'heure de la séance programmée n'est pas atteinte (voir
    // ScheduleSessionScreen) : "ongoing" pour ne pas pouvoir être balayée du centre de
    // notifications par erreur.
    fun showSessionScheduledNotification(context: Context, at: LocalDateTime) {
        show(
            context,
            title = "Prochaine séance programmée",
            text = "Le ${at.format(SESSION_DATE_FORMAT)}.",
            ongoing = true,
            openScheduleSession = false,
            openDueToday = false
        )
    }

    // Relance toutes les 10 min une fois l'heure programmée atteinte (voir
    // SessionReminderAlarmReceiver), tant qu'aucun exercice n'a été démarré. Tap -> panneau
    // "À faire aujourd'hui" de l'accueil.
    fun showSessionDueNotification(context: Context) {
        show(
            context,
            title = "C'est l'heure de ta séance !",
            text = SESSION_DUE_PHRASES.random(),
            ongoing = true,
            openScheduleSession = false,
            openDueToday = true
        )
    }

    // Un exercice vient d'être démarré (voir TimerScreen) : efface la notification en cours,
    // quel que soit son état (programmée ou relance active).
    fun cancelSessionNotification(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.cancel(NOTIFICATION_ID)
    }

    private fun show(
        context: Context,
        title: String,
        text: String,
        ongoing: Boolean,
        openScheduleSession: Boolean,
        openDueToday: Boolean
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (openScheduleSession) putExtra(EXTRA_OPEN_SCHEDULE_SESSION, true)
            if (openDueToday) putExtra(EXTRA_OPEN_DUE_TODAY, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(ongoing)
            .setAutoCancel(!ongoing)
            .setContentIntent(contentIntent)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, notification)
    }
}
