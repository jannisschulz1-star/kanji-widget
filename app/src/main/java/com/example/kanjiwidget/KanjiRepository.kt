package com.example.kanjiwidget

import android.content.Context
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.time.LocalDate

@Serializable
data class KanjiInfo(
    val kanji: String,
    val grade: Int? = null,
    val stroke_count: Int = 0,
    val meanings: List<String> = emptyList(),
    val kun_readings: List<String> = emptyList(),
    val on_readings: List<String> = emptyList(),
    val jlpt: Int? = null
)

@Serializable
data class WordVariant(
    val written: String = "",
    val pronounced: String = "",
    val priorities: List<String> = emptyList()
)

@Serializable
data class WordMeaning(val glosses: List<String> = emptyList())

@Serializable
data class Word(
    val variants: List<WordVariant> = emptyList(),
    val meanings: List<WordMeaning> = emptyList()
)

/** Ein Eintrag der JLPT-Datei: jlpt_new = 5 (N5) bis 1 (N1), sonst null. */
@Serializable
data class JlptEntry(val jlpt_new: Int? = null)

object KanjiRepository {
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private const val BASE = "https://kanjiapi.dev/v1"

    // Datensatz mit der neuen JLPT-Skala N5 bis N1 (Daten von Jonathan Waller, MIT-Lizenz)
    private const val JLPT_URL =
        "https://github.com/davidluzgouveia/kanji-data/raw/refs/heads/master/kanji-jouyou.json"

    private fun fetch(url: String): String {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body!!.string()
        }
    }

    private fun fetchWithRetry(url: String, tries: Int = 3): String {
        var last: Exception? = null
        repeat(tries) {
            try {
                return fetch(url)
            } catch (e: Exception) {
                last = e
            }
        }
        throw last ?: IllegalStateException("Abruf fehlgeschlagen")
    }

    /** Liste aller Jōyō-Kanji. */
    suspend fun joyoList(): List<String> = withContext(Dispatchers.IO) {
        json.decodeFromString<List<String>>(fetchWithRetry("$BASE/kanji/joyo"))
    }

    /** Lädt die JLPT-Datei (ca. 1 MB) und gruppiert die Kanji nach Stufe ("5" ... "1", "0" = ohne). */
    suspend fun downloadJlptIndex(): Map<String, List<String>> = withContext(Dispatchers.IO) {
        val entries = json.decodeFromString<Map<String, JlptEntry>>(fetchWithRetry(JLPT_URL))
        val grouped = entries.entries.groupBy(
            { (it.value.jlpt_new ?: 0).toString() },
            { it.key }
        )
        // Schutz: sieht die Datei unerwartet aus, wird sie nicht gespeichert
        val withLevel = grouped.filterKeys { it != "0" }.values.sumOf { it.size }
        check(withLevel > 500) { "JLPT-Daten unvollständig" }
        grouped
    }

    /** Lädt alle Daten (Lesungen, Bedeutungen, Vokabeln) eines Kanji. */
    suspend fun load(kanji: String, jlptLabel: String): CachedKanji = withContext(Dispatchers.IO) {
        val info = json.decodeFromString<KanjiInfo>(fetchWithRetry("$BASE/kanji/$kanji"))
        val words = json.decodeFromString<List<Word>>(fetchWithRetry("$BASE/words/$kanji"))
            // häufige Wörter (mit Prioritäts-Markierung) zuerst
            .sortedBy { w -> if (w.variants.any { it.priorities.isNotEmpty() }) 0 else 1 }
            .take(6)
            .mapNotNull { w ->
                val v = w.variants.firstOrNull() ?: return@mapNotNull null
                CachedWord(
                    written = v.written,
                    reading = v.pronounced,
                    gloss = w.meanings.firstOrNull()?.glosses?.take(2)?.joinToString("; ") ?: ""
                )
            }

        CachedKanji(
            kanji = info.kanji,
            jlpt = jlptLabel,
            grade = info.grade,
            strokes = info.stroke_count,
            meanings = info.meanings,
            on = info.on_readings,
            kun = info.kun_readings,
            words = words,
            date = LocalDate.now().toString()
        )
    }
}

/** Die einmalig geladene JLPT-Liste, gespeichert im Handy. */
object JlptIndex {
    private val mutex = Mutex()

    suspend fun ensure(context: Context): Map<String, List<String>> = mutex.withLock {
        val existing = context.settingsStore.data.first().jlptIndex()
        if (existing != null) return@withLock existing
        val built = KanjiRepository.downloadJlptIndex()
        context.settingsStore.edit { it[Keys.jlptIndex] = cacheJson.encodeToString(built) }
        built
    }
}
