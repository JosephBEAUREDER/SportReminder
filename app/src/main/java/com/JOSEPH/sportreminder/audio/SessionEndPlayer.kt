package com.JOSEPH.sportreminder.audio

import android.content.Context
import android.media.MediaPlayer

private const val ASSET_PATH = "sfx/boxing-bell.mp3"
private const val VOLUME = 0.5f

// Cloche de fin de séance (voir audio/boxing-bell.mp3, embarquée dans l'APK — contrairement à
// TimerMusicPlayer, un petit effet fixe n'alourdit pas le build). Volume délibérément abaissé
// (VOLUME) plutôt que le max, demande explicite pour ne pas surprendre en fin de séance.
object SessionEndPlayer {
    private var player: MediaPlayer? = null

    fun play(context: Context) {
        release()
        val mp = MediaPlayer()
        try {
            val afd = context.assets.openFd(ASSET_PATH)
            mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
            afd.close()
            mp.setVolume(VOLUME, VOLUME)
            mp.setOnCompletionListener { release() }
            mp.setOnPreparedListener { it.start() }
            mp.prepareAsync()
            player = mp
        } catch (_: Exception) {
            mp.release()
        }
    }

    private fun release() {
        try { player?.stop() } catch (_: Exception) {}
        try { player?.release() } catch (_: Exception) {}
        player = null
    }
}
