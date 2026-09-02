package com.JOSEPH.sportreminder.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

// Palette synthwave "digital purple" partagée par tout l'écran.
val SynthNeonCyan = Color(0xFF00F6FF)
val SynthNeonMagenta = Color(0xFFFF2E97)
val SynthNeonPurple = Color(0xFFB026FF)
val SynthNeonYellow = Color(0xFFFFD300)
val SynthNeonOrange = Color(0xFFFF6B35)
val SynthNeonGreen = Color(0xFF39FF14)
val SynthNeonBlue = Color(0xFF3B82F6)

val SynthBackground = Color(0xFF0D0221)
val SynthSurface = Color(0xFF1A0B2E)
val SynthSurfaceVariant = Color(0xFF2A1550)
val SynthOnBackground = Color(0xFFF3E8FF)
val SynthMuted = Color(0xFF8B7BB8)

// Une couleur par jour de la semaine (lundi..dimanche), toujours dans le même ordre : chaque
// exercice affiche 7 points dans ces couleurs, pleins si la séance de ce jour est validée.
val DAY_DOT_COLORS = listOf(
    SynthNeonCyan, SynthNeonMagenta, SynthNeonPurple, SynthNeonYellow,
    SynthNeonOrange, SynthNeonGreen, SynthNeonBlue
)

private val SynthwaveColorScheme = darkColorScheme(
    primary = SynthNeonMagenta,
    onPrimary = Color.Black,
    primaryContainer = SynthNeonPurple,
    onPrimaryContainer = Color.White,
    secondary = SynthNeonCyan,
    onSecondary = Color.Black,
    tertiary = SynthNeonPurple,
    onTertiary = Color.White,
    background = SynthBackground,
    onBackground = SynthOnBackground,
    surface = SynthSurface,
    onSurface = SynthOnBackground,
    surfaceVariant = SynthSurfaceVariant,
    onSurfaceVariant = SynthMuted,
    outline = SynthNeonPurple,
    error = SynthNeonOrange,
    onError = Color.Black
)

@Composable
fun SportReminderTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SynthwaveColorScheme, content = content)
}
