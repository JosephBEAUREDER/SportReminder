package com.JOSEPH.sportreminder.network

import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.json.JSONArray

// Un clip audio TTS généré côté serveur pour une quicknote (voir core/quicknote_tts.py sur
// Swaggy). `quicknoteId` sert de nom de fichier local pour la synchronisation (voir ClipPool).
data class QuicknoteTtsEntry(val quicknoteId: Long, val url: String, val generatedAt: Long)

// Client HTTP minimal vers le serveur Swaggy partagé (voir CLAUDE.md du projet). Utilisé
// uniquement pour la synchro des clips TTS des quicknotes (ClipPool) : quelques petits GET peu
// fréquents, jamais bloquants pour l'utilisateur — pas besoin d'une lib comme OkHttp pour ça.
object SwaggyApi {
    private const val BASE_URL = "https://itinheritage.univ-grenoble-alpes.fr/swaggy"
    private const val TIMEOUT_MS = 10_000

    fun listQuicknoteTts(): List<QuicknoteTtsEntry> {
        val json = get("$BASE_URL/api/quicknotes/tts") ?: return emptyList()
        val array = JSONArray(json)
        return (0 until array.length()).map { i ->
            val obj = array.getJSONObject(i)
            QuicknoteTtsEntry(
                quicknoteId = obj.getLong("quicknote_id"),
                url = obj.getString("url"),
                generatedAt = obj.optLong("generated_at", 0L)
            )
        }
    }

    // Télécharge le clip vers `destFile` (fichier temporaire à renommer par l'appelant une fois
    // le téléchargement complet, pour ne jamais laisser un fichier tronqué visible de ClipPool).
    fun download(url: String, destFile: File): Boolean {
        val fullUrl = if (url.startsWith("http")) url else "$BASE_URL$url"
        return try {
            (URL(fullUrl).openConnection() as HttpURLConnection).run {
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                connect()
                if (responseCode != HttpURLConnection.HTTP_OK) return false
                inputStream.use { input -> destFile.outputStream().use { output -> input.copyTo(output) } }
                disconnect()
                true
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun get(url: String): String? = try {
        (URL(url).openConnection() as HttpURLConnection).run {
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            requestMethod = "GET"
            connect()
            val text = if (responseCode == HttpURLConnection.HTTP_OK) inputStream.bufferedReader().readText() else null
            disconnect()
            text
        }
    } catch (_: Exception) {
        null
    }
}
