package com.JOSEPH.sportreminder.audio

import android.content.Context
import android.content.res.AssetFileDescriptor
import com.JOSEPH.sportreminder.network.SwaggyApi
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val ASSETS_DIR = "meanwhile"
private const val TTS_CACHE_DIR = "quicknote_tts"

// Une source de clip ambiant : soit un asset embarqué dans l'APK (voir app/src/main/assets/
// meanwhile/), soit un fichier TTS de quicknote synchronisé depuis Swaggy (voir SwaggyApi).
// MediaPlayer a besoin d'un chemin d'accès différent selon le cas (AssetFileDescriptor vs
// chemin fichier), d'où ce type scellé plutôt qu'un simple String.
sealed class ClipSource {
    data class Asset(val assetPath: String) : ClipSource()
    data class LocalFile(val file: File) : ClipSource()
}

// Pool partagé de clips ambiants joués aléatoirement pendant un minuteur (voir
// AmbientClipPlayer) : les 4 (et plus, au fil du temps) chuchotements "Meanwhile" fournis par
// l'utilisateur + les quicknotes lues à voix haute générées côté serveur (pipeline TTS Gemini,
// voir core/quicknote_tts.py sur Swaggy).
object ClipPool {

    private fun ttsCacheDir(context: Context): File =
        File(context.filesDir, TTS_CACHE_DIR).apply { mkdirs() }

    fun randomClip(context: Context): ClipSource? {
        val assetClips = context.assets.list(ASSETS_DIR)?.map { ClipSource.Asset("$ASSETS_DIR/$it") } ?: emptyList()
        val ttsClips = ttsCacheDir(context).listFiles()?.map { ClipSource.LocalFile(it) } ?: emptyList()
        val pool = assetClips + ttsClips
        return pool.randomOrNull()
    }

    fun openAsset(context: Context, assetPath: String): AssetFileDescriptor = context.assets.openFd(assetPath)

    // Synchronise les clips TTS disponibles côté serveur : télécharge uniquement ceux qui ne
    // sont pas encore en cache local. Best-effort : toute erreur (pas de réseau, serveur
    // injoignable) est silencieuse, un minuteur doit toujours pouvoir démarrer sans réseau.
    suspend fun syncTtsClips(context: Context) = withContext(Dispatchers.IO) {
        try {
            val cacheDir = ttsCacheDir(context)
            val existing = cacheDir.listFiles()?.map { it.nameWithoutExtension }?.toSet() ?: emptySet()
            val remote = SwaggyApi.listQuicknoteTts()
            for (entry in remote) {
                val idString = entry.quicknoteId.toString()
                if (idString in existing) continue
                val tempFile = File(cacheDir, "$idString.tmp")
                val finalFile = File(cacheDir, "$idString.wav")
                if (SwaggyApi.download(entry.url, tempFile)) {
                    tempFile.renameTo(finalFile)
                } else {
                    tempFile.delete()
                }
            }
        } catch (_: Exception) {
            // silencieux : la synchro TTS est un bonus, jamais un prérequis pour lancer une séance.
        }
    }
}
