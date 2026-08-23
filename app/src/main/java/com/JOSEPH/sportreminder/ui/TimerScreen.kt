package com.JOSEPH.sportreminder.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@Composable
fun TimerScreen(onDone: () -> Unit) {
    var durationMinutes by remember { mutableStateOf(30) }
    var remainingSeconds by remember { mutableStateOf(durationMinutes * 60) }
    var isRunning by remember { mutableStateOf(false) }
    var started by remember { mutableStateOf(false) }

    fun markSessionDone() {
        isRunning = false
        onDone()
    }

    LaunchedEffect(isRunning) {
        while (isRunning && remainingSeconds > 0) {
            delay(1000)
            remainingSeconds -= 1
        }
        if (isRunning && remainingSeconds <= 0) {
            markSessionDone()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(formatTime(remainingSeconds), style = MaterialTheme.typography.displayLarge)
        Spacer(Modifier.height(24.dp))

        if (!started) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = {
                    if (durationMinutes > 5) {
                        durationMinutes -= 5
                        remainingSeconds = durationMinutes * 60
                    }
                }) { Text("-5") }
                Spacer(Modifier.height(0.dp))
                Text("  $durationMinutes min  ", style = MaterialTheme.typography.titleMedium)
                OutlinedButton(onClick = {
                    durationMinutes += 5
                    remainingSeconds = durationMinutes * 60
                }) { Text("+5") }
            }
            Spacer(Modifier.height(24.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Button(onClick = {
                isRunning = !isRunning
                if (isRunning) started = true
            }) {
                Text(if (isRunning) "Pause" else if (started) "Reprendre" else "Démarrer")
            }
            OutlinedButton(onClick = {
                isRunning = false
                started = false
                remainingSeconds = durationMinutes * 60
            }) { Text("Réinitialiser") }
        }

        Spacer(Modifier.height(24.dp))
        TextButton(onClick = { markSessionDone() }) {
            Text("Marquer comme fait")
        }
    }
}

private fun formatTime(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%02d:%02d".format(minutes, seconds)
}
