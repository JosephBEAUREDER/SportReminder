package com.JOSEPH.sportreminder.audio

import android.content.Context
import android.media.MediaPlayer
import java.io.File
import kotlin.random.Random

// Musique de fond synthwave jouée pendant les minuteurs. Le(s) fichier(s) audio ne sont PAS
// embarqués dans l'APK (une longue playlist pèse des dizaines de Mo, ça alourdirait chaque build
// et le dépôt git pour rien) : l'utilisateur les dépose lui-même dans le dossier de stockage
// externe propre à l'app, qui ne nécessite aucune permission (ni READ_MEDIA_AUDIO, ni
// READ_EXTERNAL_STORAGE) car c'est un espace privé à l'app :
//   .../Android/data/com.JOSEPH.sportreminder/files/music/
// Absence de fichier = silence, le minuteur fonctionne normalement sans musique.
object TimerMusicPlayer {
    private var player: MediaPlayer? = null

    // Volume "cible" hors mute manuel : 1f normalement, temporairement abaissé pendant qu'un
    // clip ambiant joue par-dessus (voir AmbientClipPlayer.duck/unduck). Le mute manuel a
    // priorité tant qu'il est actif (voir toggleMute/applyVolume).
    private var targetVolume = 1f
    private var mutedManually = false

    private val AUDIO_EXTENSIONS = listOf(".mp3", ".m4a", ".ogg", ".wav")

    private fun musicFiles(context: Context): List<File> =
        context.getExternalFilesDir("music")
            ?.listFiles { f -> f.isFile && AUDIO_EXTENSIONS.any { ext -> f.name.endsWith(ext, ignoreCase = true) } }
            ?.toList()
            ?: emptyList()

    fun hasMusic(context: Context): Boolean = musicFiles(context).isNotEmpty()

    // Démarre (ou reprend depuis la pause) la lecture. Au premier démarrage, choisit un fichier
    // au hasard et se place à une position aléatoire dans le morceau (c'est une longue playlist,
    // pas la peine de toujours entendre le même début).
    fun start(context: Context) {
        val existing = player
        if (existing != null) {
            try { existing.start() } catch (_: Exception) {}
            return
        }

        val chosen = musicFiles(context).randomOrNull() ?: return
        val mp = MediaPlayer()
        try {
            mp.setDataSource(chosen.absolutePath)
            mp.isLooping = true
            mp.setOnPreparedListener { prepared ->
                val randomPosition = if (prepared.duration > 0) Random.nextInt(prepared.duration) else 0
                prepared.seekTo(randomPosition)
                applyVolume()
                prepared.start()
            }
            mp.prepareAsync()
            player = mp
        } catch (_: Exception) {
            mp.release()
        }
    }

    fun pause() {
        try { player?.pause() } catch (_: Exception) {}
    }

    fun stopAndRelease() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
        targetVolume = 1f
        mutedManually = false
    }

    // Avance de `ms` dans le morceau en cours (par défaut 5 minutes), pour passer un passage
    // non désiré. Se cale juste avant la fin plutôt que de dépasser (la boucle naturelle du
    // MediaPlayer reprendra au début si besoin).
    fun seekForward(ms: Long = 5 * 60_000L) {
        try {
            player?.let { mp ->
                val target = (mp.currentPosition + ms).toInt().coerceAtMost((mp.duration - 500).coerceAtLeast(0))
                mp.seekTo(target)
            }
        } catch (_: Exception) {
        }
    }

    // Volume "cible" utilisé pendant le ducking (voir AmbientClipPlayer) : n'a d'effet immédiat
    // que si le son n'est pas coupé manuellement.
    fun setVolume(level: Float) {
        targetVolume = level.coerceIn(0f, 1f)
        applyVolume()
    }

    fun isMuted(): Boolean = mutedManually

    fun toggleMute(): Boolean {
        mutedManually = !mutedManually
        applyVolume()
        return mutedManually
    }

    private fun applyVolume() {
        val effective = if (mutedManually) 0f else targetVolume
        try { player?.setVolume(effective, effective) } catch (_: Exception) {}
    }
}
