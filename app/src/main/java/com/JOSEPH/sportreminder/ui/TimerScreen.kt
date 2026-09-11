package com.JOSEPH.sportreminder.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.JOSEPH.sportreminder.audio.AmbientClipPlayer
import com.JOSEPH.sportreminder.audio.ClipPool
import com.JOSEPH.sportreminder.audio.SessionEndPlayer
import com.JOSEPH.sportreminder.audio.TimerMusicPlayer
import com.JOSEPH.sportreminder.data.AppDatabase
import com.JOSEPH.sportreminder.data.Encouragement
import com.JOSEPH.sportreminder.reminders.NotificationHelper
import com.JOSEPH.sportreminder.reminders.SessionPromptScheduler
import com.JOSEPH.sportreminder.reminders.SessionReminderScheduler
import com.JOSEPH.sportreminder.reminders.SessionScheduleState
import com.JOSEPH.sportreminder.timer.TickerOwner
import com.JOSEPH.sportreminder.timer.TimerOverlayService
import com.JOSEPH.sportreminder.timer.TimerSessionState
import com.JOSEPH.sportreminder.timer.formatTimerDuration
import com.JOSEPH.sportreminder.ui.theme.SynthBackground
import com.JOSEPH.sportreminder.ui.theme.SynthNeonCyan
import com.JOSEPH.sportreminder.ui.theme.SynthNeonMagenta
import com.JOSEPH.sportreminder.ui.theme.SynthNeonYellow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val ENCOURAGEMENT_INTERVAL_MS = 120_000L
private const val ENCOURAGEMENT_DISPLAY_MS = 10_000L

// `exerciseId` null = séance libre ("Pour le kiff" depuis l'accueil, voir HomeScreen) : pas
// d'exercice en base, `durationMinutesOverride` fixe alors la durée et rien n'est loggé à la
// fin (`onDone` ne fait que fermer l'écran côté MainActivity, sans marquer d'exercice fait).
@Composable
fun TimerScreen(
    exerciseId: Long?,
    onDone: () -> Unit,
    onBack: () -> Unit,
    durationMinutesOverride: Int? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var exerciseName by remember { mutableStateOf<String?>(null) }
    var initialTotalSeconds by remember { mutableStateOf((durationMinutesOverride ?: 5) * 60) }
    var hasMusic by remember { mutableStateOf(false) }
    var encouragements by remember { mutableStateOf<List<Encouragement>>(emptyList()) }
    var currentEncouragement by remember { mutableStateOf<String?>(null) }

    val remainingSeconds by TimerSessionState.remainingSeconds.collectAsState()
    val isRunning by TimerSessionState.isRunning.collectAsState()
    val musicMuted by TimerSessionState.musicMuted.collectAsState()
    val tickerOwner by TimerSessionState.tickerOwner.collectAsState()
    var started by remember { mutableStateOf(false) }

    LaunchedEffect(exerciseId, durationMinutesOverride) {
        val db = AppDatabase.get(context)
        if (exerciseId != null) {
            val loaded = withContext(Dispatchers.IO) { db.getExercise(exerciseId) }
            exerciseName = loaded?.nom
            initialTotalSeconds = (loaded?.dureeMinutes ?: 5) * 60
        } else {
            exerciseName = null
            initialTotalSeconds = (durationMinutesOverride ?: 5) * 60
        }
        TimerSessionState.reset(initialTotalSeconds, exerciseId, exerciseName)
        encouragements = withContext(Dispatchers.IO) { db.getEncouragements() }
        hasMusic = withContext(Dispatchers.IO) { TimerMusicPlayer.hasMusic(context) }
        ClipPool.syncTtsClips(context) // best-effort, silencieux si hors-ligne
    }

    fun markSessionDone() {
        TimerSessionState.isRunning.value = false
        SessionEndPlayer.play(context)
        onDone()
    }

    var showOverlayPermissionHint by remember { mutableStateOf(false) }

    // Réduit l'app en bandeau par-dessus les autres (voir TimerOverlayService) : nécessite la
    // permission "Afficher par-dessus les autres applications", demandée ici si absente plutôt
    // que d'échouer silencieusement.
    fun onShrinkClicked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(context)) {
            showOverlayPermissionHint = true
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
            )
            return
        }
        TimerOverlayService.start(context)
        (context as? Activity)?.moveTaskToBack(true)
    }

    // Un seul décompte actif à la fois : tant que le bandeau réduit (voir feature 4 /
    // TimerOverlayService) n'a pas pris la main (tickerOwner == SERVICE), c'est cet écran qui
    // fait tourner la boucle.
    LaunchedEffect(isRunning, tickerOwner) {
        while (isRunning && tickerOwner == TickerOwner.ACTIVITY && (TimerSessionState.remainingSeconds.value ?: 0) > 0) {
            delay(1000)
            TimerSessionState.tickDown()
        }
        if (isRunning && tickerOwner == TickerOwner.ACTIVITY && (TimerSessionState.remainingSeconds.value ?: 0) <= 0) {
            markSessionDone()
        }
    }

    // Musique de fond synthwave, calée sur l'état du minuteur (voir TimerMusicPlayer : silence
    // si l'utilisateur n'a déposé aucun fichier dans le dossier musique de l'app).
    LaunchedEffect(isRunning) {
        if (isRunning) TimerMusicPlayer.start(context) else TimerMusicPlayer.pause()
    }
    // Clips ambiants "Meanwhile" + quicknotes lues à voix haute, par-dessus la musique (voir
    // AmbientClipPlayer), toutes les 2-3 minutes tant que le minuteur tourne.
    LaunchedEffect(isRunning) {
        if (isRunning) AmbientClipPlayer.start(context, scope) else AmbientClipPlayer.stop()
    }
    DisposableEffect(Unit) {
        onDispose {
            TimerMusicPlayer.stopAndRelease()
            AmbientClipPlayer.stop()
            TimerSessionState.clear()
        }
    }

    // Affiche un mot d'encouragement aléatoire ~10 secondes, environ toutes les 2 minutes,
    // tant que le minuteur tourne. Redémarre le cycle à chaque pause/reprise.
    LaunchedEffect(isRunning, encouragements) {
        if (!isRunning || encouragements.isEmpty()) {
            currentEncouragement = null
            return@LaunchedEffect
        }
        while (true) {
            delay(ENCOURAGEMENT_INTERVAL_MS)
            currentEncouragement = encouragements.random().text
            delay(ENCOURAGEMENT_DISPLAY_MS)
            currentEncouragement = null
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SynthBackground)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                // L'espacement avec le bord haut de l'écran est maintenant géré par le
                // safeDrawingPadding() posé sur la Surface racine (voir MainActivity) ; ce
                // padding vertical ne sert plus qu'à aérer visuellement la rangée elle-même.
                // Taille de police explicite car TextButton utilise labelLarge (~14sp) par
                // défaut, ce qui rendait "←"/"⤵" minuscules.
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TextButton(onClick = onBack) { Text("←", fontSize = 28.sp, color = SynthNeonCyan) }
                TextButton(onClick = { onShrinkClicked() }) { Text("⤵", fontSize = 28.sp, color = SynthNeonCyan) }
            }
            if (showOverlayPermissionHint) {
                Text(
                    "Autorise \"Afficher par-dessus les autres applis\" puis retape sur ⤵.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    (exerciseName ?: "SÉANCE LIBRE").uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    color = SynthNeonCyan,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(24.dp))

                Text(
                    formatTimerDuration(remainingSeconds ?: 0),
                    fontSize = 96.sp,
                    fontWeight = FontWeight.Black,
                    color = SynthNeonMagenta,
                    style = MaterialTheme.typography.displayLarge.copy(
                        shadow = Shadow(color = SynthNeonMagenta, blurRadius = 40f)
                    )
                )
                Spacer(Modifier.height(32.dp))

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Button(onClick = {
                        val wasRunning = isRunning
                        TimerSessionState.isRunning.value = !isRunning
                        if (!wasRunning) {
                            started = true
                            // Une séance démarre (exercice ou "Pour le kiff") : on quitte l'état
                            // "séance programmée" (voir SessionScheduleState), on arrête les
                            // relances actives et la prochaine notification "programme ta
                            // séance" ne reprendra que demain 10h (voir point 4 du cahier des
                            // charges / SessionPromptScheduler).
                            scope.launch {
                                withContext(Dispatchers.IO) {
                                    SessionReminderScheduler.cancel(context)
                                    SessionScheduleState.clear(context)
                                    NotificationHelper.cancelSessionNotification(context)
                                    SessionPromptScheduler.scheduleTomorrowAt10(context)
                                }
                            }
                        }
                    }) {
                        Text(if (isRunning) "Pause" else if (started) "Reprendre" else "Démarrer")
                    }
                    Spacer(Modifier.height(16.dp))
                    OutlinedButton(onClick = {
                        TimerSessionState.isRunning.value = false
                        started = false
                        TimerSessionState.remainingSeconds.value = initialTotalSeconds
                    }) { Text("Réinitialiser") }
                }

                if (hasMusic) {
                    Spacer(Modifier.height(20.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        TextButton(onClick = { TimerMusicPlayer.seekForward() }) {
                            Text("+5 min", color = SynthNeonCyan)
                        }
                        TextButton(onClick = {
                            TimerSessionState.musicMuted.value = TimerMusicPlayer.toggleMute()
                        }) {
                            Text(if (musicMuted) "🔇 Son coupé" else "🔊 Son actif", color = SynthNeonCyan)
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))
                TextButton(onClick = { markSessionDone() }) {
                    Text(if (exerciseId != null) "Marquer comme fait" else "Terminer", color = SynthNeonCyan)
                }
            }
        }

        AnimatedVisibility(
            visible = currentEncouragement != null,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
        ) {
            currentEncouragement?.let { message ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(SynthBackground.copy(alpha = 0.92f))
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        message,
                        fontSize = 40.sp,
                        fontWeight = FontWeight.Black,
                        textAlign = TextAlign.Center,
                        color = SynthNeonYellow,
                        style = MaterialTheme.typography.headlineLarge.copy(
                            shadow = Shadow(color = SynthNeonMagenta, blurRadius = 50f)
                        )
                    )
                }
            }
        }
    }
}
