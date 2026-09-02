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
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Exercise
import com.JOSEPH.sportreminder.data.MotivationLevel
import com.JOSEPH.sportreminder.ui.EXTRA_OPEN_EXERCISE_ID
import com.JOSEPH.sportreminder.ui.EXTRA_OPEN_KICKOFF
import com.JOSEPH.sportreminder.ui.MainActivity

private const val CHANNEL_ID = "sport_reminders"

// Un seul ID : chaque niveau d'escalade remplace la notification précédente au lieu de
// s'empiler à côté.
private const val EXERCISE_NOTIFICATION_ID = 1001

// Rappel générique 15h-17h (voir DailyKickoffScheduler) + ses relances toutes les 10 min après
// report (voir KickoffEscalationScheduler) : même ID pour que chaque relance remplace la
// précédente au lieu de s'empiler.
private const val KICKOFF_NOTIFICATION_ID = 1002

// Phrases des relances après un report du rappel générique (voir KickoffEscalationScheduler) :
// distinctes des motivation_phrase en base, qui sont liées à un exercice précis. Le ton insiste
// sur le fait de commencer petit plutôt que sur un exercice donné.
private val KICKOFF_MOTIVATION_PHRASES = listOf(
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
            description = "Notifications pour te rappeler de faire ton exercice"
        }
        manager.createNotificationChannel(channel)
    }

    fun showExerciseNotification(context: Context, exercise: Exercise, niveau: MotivationLevel) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val phrase = AppDatabase.get(context).getRandomMotivationPhrase(exercise.id, niveau.dbValue)
            ?: "C'est l'heure de : ${exercise.nom} !"
        val title = when (niveau) {
            MotivationLevel.LEGER -> "${exercise.nom} : c'est l'heure !"
            MotivationLevel.INSISTANT -> "Toujours pas fait \"${exercise.nom}\" ?"
            MotivationLevel.CASH -> "Sérieusement..."
        }

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_EXERCISE_ID, exercise.id)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            EXERCISE_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(phrase)
            .setStyle(NotificationCompat.BigTextStyle().bigText(phrase))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(EXERCISE_NOTIFICATION_ID, notification)
    }

    // Premier rappel générique du jour (voir DailyKickoffScheduler), pas lié à un exercice
    // précis. Tap → DailyKickoffActionScreen (accès direct à "À faire aujourd'hui" ou report).
    fun showKickoffNotification(context: Context) {
        showKickoffStyleNotification(
            context,
            title = "C'est l'heure de faire tes exercices !",
            text = "Une petite fenêtre entre 15h et 17h pour t'y mettre."
        )
    }

    // Relance après report (voir KickoffEscalationScheduler), toutes les 10 min tant que
    // l'utilisateur n'a démarré aucune séance aujourd'hui.
    fun showKickoffFollowupNotification(context: Context) {
        showKickoffStyleNotification(
            context,
            title = "Toujours pas commencé ?",
            text = KICKOFF_MOTIVATION_PHRASES.random()
        )
    }

    private fun showKickoffStyleNotification(context: Context, title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        ensureChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_KICKOFF, true)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            KICKOFF_NOTIFICATION_ID,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.notify(KICKOFF_NOTIFICATION_ID, notification)
    }
}
