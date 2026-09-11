package com.JOSEPH.sportreminder.timer

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.JOSEPH.sportreminder.audio.AmbientClipPlayer
import com.JOSEPH.sportreminder.audio.SessionEndPlayer
import com.JOSEPH.sportreminder.audio.TimerMusicPlayer
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.ui.MainActivity
import com.JOSEPH.sportreminder.ui.theme.SynthBackground
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthNeonMagenta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val OVERLAY_CHANNEL_ID = "sport_timer_overlay"
private const val OVERLAY_NOTIFICATION_ID = 2001

// Bandeau (~18% du haut de l'écran) affiché par-dessus n'importe quelle autre app pendant une
// séance de minuteur réduite (voir TimerScreen, bouton "⤵") : décompte à gauche, "+5 min" musique
// à droite, tap ailleurs pour revenir dans l'app. Nécessite la permission "Afficher par-dessus
// les autres applications" (SYSTEM_ALERT_WINDOW), vérifiée côté TimerScreen avant l'appel à
// start(). Foreground service (notification persistante à faible priorité) : sans ça, Android
// tue le service quelques secondes après le passage en arrière-plan de l'app.
class TimerOverlayService : Service(), LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var tickJob: Job? = null

    companion object {
        @Volatile private var running = false

        fun isRunning(): Boolean = running

        fun start(context: Context) {
            if (running) return
            ContextCompat.startForegroundService(context, Intent(context, TimerOverlayService::class.java))
        }

        fun stop(context: Context) {
            if (!running) return
            context.stopService(Intent(context, TimerOverlayService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.currentState = Lifecycle.State.CREATED
        running = true

        startForeground(OVERLAY_NOTIFICATION_ID, buildNotification())
        addOverlayView()
        lifecycleRegistry.currentState = Lifecycle.State.RESUMED
        TimerSessionState.tickerOwner.value = TickerOwner.SERVICE
        startTicking()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    // L'utilisateur peut swiper l'app hors des apps récentes pendant que le bandeau est affiché
    // — le service (pas rattaché à cette tâche) doit continuer à tourner, c'est tout l'intérêt
    // du mode réduit : ne rien faire ici plutôt que stopSelf().
    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        tickJob?.cancel()
        removeOverlayView()
        lifecycleRegistry.currentState = Lifecycle.State.DESTROYED
        super.onDestroy()
    }

    private fun startTicking() {
        tickJob = lifecycleScope.launch {
            while (TimerSessionState.tickerOwner.value == TickerOwner.SERVICE) {
                val sessionRunning = TimerSessionState.isRunning.value
                val remaining = TimerSessionState.remainingSeconds.value ?: 0
                when {
                    sessionRunning && remaining > 0 -> {
                        kotlinx.coroutines.delay(1000)
                        TimerSessionState.tickDown()
                    }
                    sessionRunning && remaining <= 0 -> {
                        completeSessionWhileMinimized()
                        return@launch
                    }
                    else -> kotlinx.coroutines.delay(300) // en pause : poll léger
                }
            }
        }
    }

    // Le décompte arrive à zéro pendant que l'utilisateur est ailleurs (bandeau réduit, pas
    // d'écran ouvert pour appeler onDone/markExerciseCompletedIfNeeded normalement) : on logue
    // l'exercice ici directement puis on referme tout, et on prévient par notification puisque
    // l'app n'est pas au premier plan pour montrer le résultat.
    private suspend fun completeSessionWhileMinimized() {
        val exerciseId = TimerSessionState.exerciseId.value
        if (exerciseId != null) {
            withContext(Dispatchers.IO) {
                AppDatabase.get(applicationContext).logExerciseCompleted(exerciseId)
            }
        }
        TimerMusicPlayer.stopAndRelease()
        AmbientClipPlayer.stop()
        SessionEndPlayer.play(applicationContext)
        TimerSessionState.clear()
        notifySessionDone()
        stopSelf()
    }

    private fun notifySessionDone() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val notification = NotificationCompat.Builder(this, OVERLAY_CHANNEL_ID)
            .setContentTitle("Séance terminée 🎉")
            .setContentText("Bien joué !")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        manager.notify(OVERLAY_NOTIFICATION_ID + 1, notification)
    }

    private fun buildNotification(): android.app.Notification {
        ensureChannel()
        return NotificationCompat.Builder(this, OVERLAY_CHANNEL_ID)
            .setContentTitle("Séance sport en cours")
            .setContentText("Minuteur réduit — tape le bandeau pour revenir")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(OVERLAY_CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(OVERLAY_CHANNEL_ID, "Minuteur réduit", NotificationManager.IMPORTANCE_LOW)
        )
    }

    private fun addOverlayView() {
        val wm = getSystemService(WINDOW_SERVICE) as WindowManager
        windowManager = wm

        val overlayType =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE

        // 0.162 = 0.18 * 0.9 (10% de hauteur en moins, demande explicite).
        val bannerHeight = (resources.displayMetrics.heightPixels * 0.162f).toInt()
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            bannerHeight,
            overlayType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP }

        val view = androidx.compose.ui.platform.ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setViewTreeLifecycleOwner(this@TimerOverlayService)
            setViewTreeViewModelStoreOwner(this@TimerOverlayService)
            setViewTreeSavedStateRegistryOwner(this@TimerOverlayService)
            setContent { OverlayBannerContent(onReturnToApp = { returnToApp() }) }
        }
        overlayView = view
        wm.addView(view, params)
    }

    private fun removeOverlayView() {
        try { overlayView?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        overlayView = null
        windowManager = null
    }

    private fun returnToApp() {
        tickJob?.cancel()
        TimerSessionState.tickerOwner.value = TickerOwner.ACTIVITY
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
        }
        startActivity(intent)
        stopSelf()
    }

    @Composable
    private fun OverlayBannerContent(onReturnToApp: () -> Unit) {
        val remainingSeconds by TimerSessionState.remainingSeconds.collectAsState()
        Surface(color = SynthBackground, modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(SynthBackground)
                    .clickable(onClick = onReturnToApp)
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    formatTimerDuration(remainingSeconds ?: 0),
                    color = SynthNeonMagenta,
                    fontWeight = FontWeight.Black,
                    fontSize = 84.sp // 3x la taille précédente (28.sp), demande explicite
                )
                TextButton(onClick = { TimerMusicPlayer.seekForward() }) {
                    Text("+5 min", color = SynthNeonCyan)
                }
            }
        }
    }
}
