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
import com.JOSEPH.sportreminder.ui.MainActivity

private const val CHANNEL_ID = "sport_reminders"

// Un seul ID : chaque niveau d'escalade remplace la notification précédente au lieu de
// s'empiler à côté.
private const val EXERCISE_NOTIFICATION_ID = 1001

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
}
