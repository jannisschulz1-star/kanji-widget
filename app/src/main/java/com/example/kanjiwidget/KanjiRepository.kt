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
data class WordVariant(val written: String = "", val pronounced: String = "")

@Serializable
data class WordMeaning(val glosses: List<String> = emptyList())

@Serializable
data class Word(
    val variants: List<WordVariant> = emptyList(),
    val meanings: List<WordMeaning> = emptyList()
)

data class DailyKanji(val info: KanjiInfo, val words: List<Word>)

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

    fun loadToday(): DailyKanji {
        val all = json.decodeFromString<List<String>>(get("/kanji/jouyou"))
        val index = (LocalDate.now().toEpochDay() % all.size).toInt()
        val kanji = all[index]
        val info = json.decodeFromString<KanjiInfo>(get("/kanji/$kanji"))
        val words = json.decodeFromString<List<Word>>(get("/words/$kanji")).take(4)
        return DailyKanji(info, words)
    }
}

fun KanjiInfo.jlptLabel(): String = when (jlpt) {
    4 -> "N5"
    3 -> "N4"
    2 -> "N3/N2"
    1 -> "N1"
    else -> "-"
}
