package com.JOSEPH.sportreminder.audio

import android.content.Context
import android.media.MediaPlayer
import kotlin.random.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DUCK_VOLUME = 0.25f
private const val NORMAL_VOLUME = 1f
private const val MIN_INTERVAL_MS = 2 * 60_000L
private const val MAX_INTERVAL_MS = 3 * 60_000L

// Joue un clip ambiant au hasard (voir ClipPool) toutes les 2-3 minutes pendant qu'un minuteur
// tourne, par-dessus la musique de fond (voir TimerMusicPlayer) plutôt qu'à sa place : la
// musique est abaissée en volume ("duck") le temps du clip puis remontée. Un second MediaPlayer
// indépendant, dédié à la lecture ponctuelle (un seul à la fois).
object AmbientClipPlayer {
    private var loopJob: Job? = null
    private var oneShotPlayer: MediaPlayer? = null

    fun start(context: Context, scope: CoroutineScope) {
        if (loopJob?.isActive == true) return
        loopJob = scope.launch(Dispatchers.Default) {
            while (true) {
                delay(Random.nextLong(MIN_INTERVAL_MS, MAX_INTERVAL_MS + 1))
                playOneRandomClip(context)
            }
        }
    }

    fun stop() {
        loopJob?.cancel()
        loopJob = null
        releaseOneShot()
        TimerMusicPlayer.setVolume(NORMAL_VOLUME)
    }

    private fun playOneRandomClip(context: Context) {
        val clip = ClipPool.randomClip(context) ?: return
        releaseOneShot()

        val mp = MediaPlayer()
        try {
            when (clip) {
                is ClipSource.Asset -> {
                    val afd = ClipPool.openAsset(context, clip.assetPath)
                    mp.setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                    afd.close()
                }
                is ClipSource.LocalFile -> mp.setDataSource(clip.file.absolutePath)
            }
            mp.setOnPreparedListener {
                TimerMusicPlayer.setVolume(DUCK_VOLUME)
                it.start()
            }
            mp.setOnCompletionListener {
                TimerMusicPlayer.setVolume(NORMAL_VOLUME)
                releaseOneShot()
            }
            mp.prepareAsync()
            oneShotPlayer = mp
        } catch (_: Exception) {
            mp.release()
            TimerMusicPlayer.setVolume(NORMAL_VOLUME)
        }
    }

    private fun releaseOneShot() {
        try { oneShotPlayer?.stop() } catch (_: Exception) {}
        try { oneShotPlayer?.release() } catch (_: Exception) {}
        oneShotPlayer = null
    }
}
