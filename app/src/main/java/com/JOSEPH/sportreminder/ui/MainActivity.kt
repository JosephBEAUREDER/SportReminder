package com.JOSEPH.sportreminder.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.JOSEPH.sportreminder.reminders.markExerciseCompletedIfNeeded
import kotlinx.coroutines.launch

private const val ROUTE_HOME = "home"
private const val ROUTE_TIMER = "timer/{exerciseId}"
private const val ROUTE_REMINDERS = "reminders"
private const val ROUTE_EXERCISE_DETAIL = "exercise_detail/{exerciseId}"

private fun exerciseDetailRoute(exerciseId: Long) = "exercise_detail/$exerciseId"
private fun timerRoute(exerciseId: Long) = "timer/$exerciseId"

// Extra posée par NotificationHelper sur l'intent d'ouverture, pour amener directement sur
// l'écran Détail de l'exercice notifié au lieu de l'accueil quand on tape la notification.
const val EXTRA_OPEN_EXERCISE_ID = "open_exercise_id"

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

        val openExerciseId = intent.getLongExtra(EXTRA_OPEN_EXERCISE_ID, -1L)

        setContent {
            MaterialTheme {
                Surface(modifier = Modifier) {
                    val navController = rememberNavController()
                    val scope = rememberCoroutineScope()
                    val context = LocalContext.current
                    NavHost(
                        navController = navController,
                        startDestination = if (openExerciseId >= 0) exerciseDetailRoute(openExerciseId) else ROUTE_HOME
                    ) {
                        composable(ROUTE_HOME) {
                            HomeScreen(
                                onOpenExercise = { exerciseId -> navController.navigate(exerciseDetailRoute(exerciseId)) },
                                onOpenReminders = { navController.navigate(ROUTE_REMINDERS) }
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
                            TimerScreen(onDone = {
                                scope.launch {
                                    markExerciseCompletedIfNeeded(context, exerciseId)
                                    navController.popBackStack()
                                }
                            })
                        }
                        composable(ROUTE_REMINDERS) {
                            RemindersScreen(onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }
    }
}
