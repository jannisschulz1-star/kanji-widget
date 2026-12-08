package com.example.kanjiwidget

import kotlinx.serialization.Serializable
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

object KanjiRepository {
    private val client = OkHttpClient()
    private val json = Json { ignoreUnknownKeys = true }
    private const val BASE = "https://kanjiapi.dev/v1"

    private fun get(path: String): String {
        val request = Request.Builder().url("$BASE$path").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) error("HTTP ${response.code}")
            return response.body!!.string()
        }
    }

    private fun jlptLabel(jlpt: Int?): String = when (jlpt) {
        4 -> "N5"
        3 -> "N4"
        2 -> "N3/N2"
        1 -> "N1"
        else -> "-"
    }

    /** Lädt das Kanji des Tages mit allen Daten. */
    fun loadToday(): CachedKanji {
        val all = json.decodeFromString<List<String>>(get("/kanji/joyo"))
        val kanji = all[(LocalDate.now().toEpochDay() % all.size).toInt()]
        val info = json.decodeFromString<KanjiInfo>(get("/kanji/$kanji"))
        val words = json.decodeFromString<List<Word>>(get("/words/$kanji"))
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

        return CachedKanji(
            kanji = info.kanji,
            jlpt = jlptLabel(info.jlpt),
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
