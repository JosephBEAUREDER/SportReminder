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
import com.JOSEPH.sportreminder.reminders.DailyKickoffScheduler
import com.JOSEPH.sportreminder.reminders.markExerciseCompletedIfNeeded
import com.JOSEPH.sportreminder.ui.theme.SportReminderTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home?openDue={openDue}"
private const val ROUTE_TIMER = "timer/{exerciseId}"
private const val ROUTE_TIMER_FREE = "timer_free/{minutes}"
private const val ROUTE_REMINDERS = "reminders"
private const val ROUTE_ENCOURAGEMENTS = "encouragements"
private const val ROUTE_EXERCISE_DETAIL = "exercise_detail/{exerciseId}"
private const val ROUTE_EXERCISE_NEW = "exercise_edit"
private const val ROUTE_EXERCISE_EDIT = "exercise_edit/{exerciseId}"
private const val ROUTE_NOTIFICATION_ACTION = "notification_action/{exerciseId}"
private const val ROUTE_DAILY_KICKOFF_ACTION = "daily_kickoff_action"

private fun exerciseDetailRoute(exerciseId: Long) = "exercise_detail/$exerciseId"
private fun exerciseEditRoute(exerciseId: Long) = "exercise_edit/$exerciseId"
private fun timerRoute(exerciseId: Long) = "timer/$exerciseId"
private fun timerFreeRoute(minutes: Int) = "timer_free/$minutes"
private fun homeRoute(openDue: Boolean = false) = "home?openDue=$openDue"
private fun notificationActionRoute(exerciseId: Long) = "notification_action/$exerciseId"

// Extra posée par NotificationHelper sur l'intent d'ouverture, pour amener sur l'écran
// "notification_action" (voir NotificationActionScreen) au lieu de l'accueil quand on tape une
// notification de rappel de sport.
const val EXTRA_OPEN_EXERCISE_ID = "open_exercise_id"

// Extra posée sur l'intent d'ouverture du rappel générique 15h-17h et de ses relances (voir
// DailyKickoffScheduler/KickoffEscalationScheduler), pour amener sur DailyKickoffActionScreen.
const val EXTRA_OPEN_KICKOFF = "open_kickoff"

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
        // silencieusement : aucun rappel (ni ceux de RemindersScreen, ni le rappel générique
        // 15h-17h) ne se déclenche jamais, sans erreur visible. On la redemande à chaque
        // lancement tant qu'elle n'est pas accordée plutôt que de compter sur l'utilisateur pour
        // aller la chercher dans Réglages des rappels.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !AlarmScheduler.canScheduleExactAlarms(this)) {
            startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
        }

        lifecycleScope.launch(Dispatchers.IO) {
            AlarmScheduler.rescheduleAll(this@MainActivity)
            DailyKickoffScheduler.ensureScheduled(this@MainActivity)
        }

        val openExerciseId = intent.getLongExtra(EXTRA_OPEN_EXERCISE_ID, -1L)
        val openKickoff = intent.getBooleanExtra(EXTRA_OPEN_KICKOFF, false)

        setContent {
            SportReminderTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val navController = rememberNavController()
                    val scope = rememberCoroutineScope()
                    val context = LocalContext.current
                    NavHost(
                        navController = navController,
                        startDestination = when {
                            openExerciseId >= 0 -> notificationActionRoute(openExerciseId)
                            openKickoff -> ROUTE_DAILY_KICKOFF_ACTION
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
                                onOpenReminders = { navController.navigate(ROUTE_REMINDERS) },
                                onOpenEncouragements = { navController.navigate(ROUTE_ENCOURAGEMENTS) },
                                onStartSession = { exerciseId -> navController.navigate(timerRoute(exerciseId)) },
                                onStartFreeSession = { minutes -> navController.navigate(timerFreeRoute(minutes)) },
                                startWithDuePanelOpen = openDue
                            )
                        }
                        composable(
                            ROUTE_NOTIFICATION_ACTION,
                            arguments = listOf(navArgument("exerciseId") { type = NavType.LongType })
                        ) { backStackEntry ->
                            val exerciseId = backStackEntry.arguments?.getLong("exerciseId") ?: -1L
                            // Écran ouvert en tapant une notification de rappel : on repart d'un
                            // back stack propre vers l'accueil quel que soit le choix, revenir en
                            // arrière sur cet écran n'aurait pas de sens.
                            NotificationActionScreen(
                                exerciseId = exerciseId,
                                onGoToDueToday = {
                                    navController.navigate(homeRoute(openDue = true)) { popUpTo(0) { inclusive = true } }
                                },
                                onSnoozeConfirmed = {
                                    navController.navigate(homeRoute()) { popUpTo(0) { inclusive = true } }
                                }
                            )
                        }
                        composable(ROUTE_DAILY_KICKOFF_ACTION) {
                            // Écran ouvert en tapant le rappel générique 15h-17h ou une de ses
                            // relances (voir DailyKickoffActionScreen) : même logique de back
                            // stack propre que pour ROUTE_NOTIFICATION_ACTION.
                            DailyKickoffActionScreen(
                                onGoToDueToday = {
                                    navController.navigate(homeRoute(openDue = true)) { popUpTo(0) { inclusive = true } }
                                },
                                onSnoozeConfirmed = {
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
                        composable(ROUTE_REMINDERS) {
                            RemindersScreen(onBack = { navController.popBackStack() })
                        }
                        composable(ROUTE_ENCOURAGEMENTS) {
                            EncouragementsScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
