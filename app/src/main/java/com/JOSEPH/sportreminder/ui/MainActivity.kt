package com.JOSEPH.sportreminder.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.JOSEPH.sportreminder.reminders.AlarmScheduler
import com.JOSEPH.sportreminder.reminders.SessionCoordinator
import com.JOSEPH.sportreminder.reminders.markExerciseCompletedIfNeeded
import com.JOSEPH.sportreminder.timer.TimerOverlayService
import com.JOSEPH.sportreminder.timer.TimerSessionState
import com.JOSEPH.sportreminder.ui.theme.SportReminderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home?openDue={openDue}"
private const val ROUTE_TIMER = "timer/{exerciseId}"
private const val ROUTE_TIMER_FREE = "timer_free/{minutes}"
private const val ROUTE_ENCOURAGEMENTS = "encouragements"
private const val ROUTE_EXERCISE_DETAIL = "exercise_detail/{exerciseId}"
private const val ROUTE_EXERCISE_NEW = "exercise_edit"
private const val ROUTE_EXERCISE_EDIT = "exercise_edit/{exerciseId}"
private const val ROUTE_SCHEDULE_SESSION = "schedule_session"

private fun exerciseDetailRoute(exerciseId: Long) = "exercise_detail/$exerciseId"
private fun exerciseEditRoute(exerciseId: Long) = "exercise_edit/$exerciseId"
private fun timerRoute(exerciseId: Long) = "timer/$exerciseId"
private fun timerFreeRoute(minutes: Int) = "timer_free/$minutes"
private fun homeRoute(openDue: Boolean = false) = "home?openDue=$openDue"

// Extra posée par NotificationHelper sur l'intent d'ouverture de la notification "Programme ta
// séance" (voir SessionPromptScheduler), pour amener directement sur ScheduleSessionScreen.
const val EXTRA_OPEN_SCHEDULE_SESSION = "open_schedule_session"

// Extra posée par NotificationHelper sur l'intent d'ouverture des relances une fois l'heure de
// la séance programmée atteinte (voir SessionReminderScheduler), pour amener directement sur le
// panneau "À faire aujourd'hui" de l'accueil.
const val EXTRA_OPEN_DUE_TODAY = "open_due_today"

class MainActivity : ComponentActivity() {

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* pas grave si refusé, les rappels ne s'afficheront juste pas */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        // Sans cette autorisation (Android 12+), AlarmManager.setExactAndAllowWhileIdle échoue
        // silencieusement : aucun rappel de séance ne se déclenche jamais, sans erreur visible.
        // On la redemande à chaque lancement tant qu'elle n'est pas accordée.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.canScheduleExactAlarms(this)) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }

        lifecycleScope.launch(Dispatchers.IO) {
            SessionCoordinator.ensureScheduled(this@MainActivity)
        }

        val openScheduleSession = intent.getBooleanExtra(EXTRA_OPEN_SCHEDULE_SESSION, false)
        val openDueToday = intent.getBooleanExtra(EXTRA_OPEN_DUE_TODAY, false)

        setContent {
            SportReminderTheme {
                // safeDrawingPadding() : targetSdk 35+ impose l'edge-to-edge (le contenu dessine
                // par défaut sous la barre de statut et la barre de navigation système), d'où le
                // titre qui débordait en haut et le picker wheel coupé en bas de "À faire
                // aujourd'hui" avant ce correctif. Posé une seule fois ici plutôt que sur chaque
                // écran, sauf les Dialog (fenêtre système séparée, voir DueTodayPanel).
                Surface(
                    modifier = Modifier.fillMaxSize().safeDrawingPadding(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val navController = rememberNavController()
                    val scope = rememberCoroutineScope()
                    val context = LocalContext.current
                    NavHost(
                        navController = navController,
                        startDestination = when {
                            openScheduleSession -> ROUTE_SCHEDULE_SESSION
                            openDueToday -> homeRoute(openDue = true)
                            else -> homeRoute()
                        }
                    ) {
                        composable(
                            ROUTE_HOME,
                            arguments = listOf(navArgument("openDue") { type = NavType.BoolType; defaultValue = false })
                        ) { backStackEntry ->
                            val openDue = backStackEntry.arguments?.getBoolean("openDue") ?: false
                            HomeScreen(
                                onOpenExercise = { exerciseId -> navController.navigate(exerciseDetailRoute(exerciseId)) },
                                onAddExercise = { navController.navigate(ROUTE_EXERCISE_NEW) },
                                onOpenEncouragements = { navController.navigate(ROUTE_ENCOURAGEMENTS) },
                                onStartSession = { exerciseId -> navController.navigate(timerRoute(exerciseId)) },
                                onStartFreeSession = { minutes -> navController.navigate(timerFreeRoute(minutes)) },
                                startWithDuePanelOpen = openDue
                            )
                        }
                        composable(ROUTE_SCHEDULE_SESSION) {
                            // Écran ouvert en tapant la notification "Programme ta séance" (voir
                            // SessionPromptScheduler) : on repart d'un back stack propre vers
                            // l'accueil une fois confirmé, revenir en arrière ici n'aurait pas de
                            // sens.
                            ScheduleSessionScreen(
                                onConfirmed = {
                                    navController.navigate(homeRoute()) { popUpTo(0) { inclusive = true } }
                                }
                            )
                        }
                        composable(
                            ROUTE_EXERCISE_DETAIL,
                            arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
                            ExerciseDetailScreen(
                                exerciseId = exerciseId,
                                onStartTimer = { id -> navController.navigate(timerRoute(id)) },
                                onMarkDone = { navController.popBackStack() },
                                onEdit = { id -> navController.navigate(exerciseEditRoute(id)) },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_EXERCISE_NEW) {
                            ExerciseEditScreen(
                                exerciseId = null,
                                onSaved = { navController.popBackStack() },
                                onDeleted = { navController.popBackStack() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(
                            ROUTE_EXERCISE_EDIT,
                            arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
                            ExerciseEditScreen(
                                exerciseId = exerciseId,
                                onSaved = { navController.popBackStack() },
                                onDeleted = {
                                    // Retire aussi l'écran Détail (maintenant obsolète) de la pile.
                                    navController.popBackStack(ROUTE_HOME, inclusive = false)
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(
                            ROUTE_TIMER,
                            arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
                            // Le minuteur lui-même est inchangé : ce callback (externe à
                            // TimerScreen) marque en plus l'exercice comme fait et annule la
                            // chaîne de relances, pour ne pas avoir à re-taper "Fait" sur
                            // l'écran Détail après coup.
                            TimerScreen(
                                exerciseId = exerciseId,
                                onDone = {
                                    scope.launch {
                                        markExerciseCompletedIfNeeded(context, exerciseId)
                                        navController.popBackStack()
                                    }
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(
                            ROUTE_TIMER_FREE,
                            arguments = listOf(navArgument("minutes") { type = NavType.IntType })
                        ) { backStackEntry ->
                            val minutes = backStackEntry.arguments?.getInt("minutes") ?: 10
                            // Séance libre ("Pour le kiff", voir HomeScreen) : pas d'exercice à
                            // logguer, onDone se contente de fermer l'écran.
                            TimerScreen(
                                exerciseId = null,
                                durationMinutesOverride = minutes,
                                onDone = { navController.popBackStack() },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable(ROUTE_ENCOURAGEMENTS) {
                            EncouragementsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    // Couvre la fermeture de l'app pendant une séance de minuteur (bouton Accueil, geste "swipe
    // up", changement d'app) sans passer par le bouton "⤵" explicite de TimerScreen : si une
    // séance est en cours (TimerScreen pas quitté, voir TimerSessionState) et que la permission
    // "Afficher par-dessus les autres applications" est déjà accordée, on bascule automatiquement
    // sur le bandeau réduit plutôt que de perdre le décompte de vue. Best-effort silencieux si la
    // permission manque : on ne peut pas la redemander depuis un onStop() (pas de UI à ce moment).
    override fun onStop() {
        super.onStop()
        if (TimerSessionState.remainingSeconds.value != null &&
            !TimerOverlayService.isRunning() &&
            Settings.canDrawOverlays(this)
        ) {
            TimerOverlayService.start(this)
        }
    }
}
