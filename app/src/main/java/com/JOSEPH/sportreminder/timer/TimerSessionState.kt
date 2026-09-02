package com.JOSEPH.sportreminder.timer

import kotlinx.coroutines.flow.MutableStateFlow

// Qui fait tourner la boucle de décompte en ce moment : l'écran (TimerScreen, cas normal) ou le
// service d'overlay (TimerOverlayService, quand l'app est réduite en bandeau, voir feature 4).
// Un seul propriétaire à la fois pour ne jamais décompter deux fois par seconde.
enum class TickerOwner { ACTIVITY, SERVICE }

// État de la séance de minuteur en cours, partagé entre TimerScreen (dans l'Activity) et
// TimerOverlayService (bandeau par-dessus les autres apps) : les deux composent sur le même
// State/StateFlow au lieu d'avoir chacun leur propre décompte, pour rester synchronisés quand on
// réduit puis rouvre l'app pendant une séance.
object TimerSessionState {
    val remainingSeconds = MutableStateFlow<Int?>(null)
    val isRunning = MutableStateFlow(false)
    val exerciseId = MutableStateFlow<Long?>(null) // null = séance libre ("Pour le kiff")
    val exerciseName = MutableStateFlow<String?>(null)
    val musicMuted = MutableStateFlow(false)
    val tickerOwner = MutableStateFlow(TickerOwner.ACTIVITY)

    fun reset(totalSeconds: Int, id: Long?, name: String?) {
        remainingSeconds.value = totalSeconds
        exerciseId.value = id
        exerciseName.value = name
        isRunning.value = false
        musicMuted.value = false
        tickerOwner.value = TickerOwner.ACTIVITY
    }

    // Décrémente d'une seconde ; ne fait rien si déjà à zéro (l'appelant est responsable de
    // détecter la fin et d'arrêter la boucle/le service).
    fun tickDown() {
        val current = remainingSeconds.value ?: return
        if (current > 0) remainingSeconds.value = current - 1
    }

    fun clear() {
        remainingSeconds.value = null
        isRunning.value = false
        exerciseId.value = null
        exerciseName.value = null
        musicMuted.value = false
        tickerOwner.value = TickerOwner.ACTIVITY
    }
}

// Partagé entre TimerScreen (Activity) et TimerOverlayService (bandeau réduit), pour un affichage
// identique du décompte des deux côtés.
fun formatTimerDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
