package com.example.kanjiwidget

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.glance.appwidget.updateAll
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

val Context.settingsStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Alle Einstellungen, die das Aussehen des Widgets bestimmen. */
data class WidgetSettings(
    val showJlpt: Boolean = true,
    val showStrokes: Boolean = true,
    val showGrade: Boolean = false,
    val showMeanings: Boolean = true,
    val meaningCount: Int = 3,
    val showOn: Boolean = true,
    val showKun: Boolean = true,
    val showWords: Boolean = true,
    val wordCount: Int = 3,
    val showWordReading: Boolean = true,   // Furigana über den Vokabeln
    val showWordMeaning: Boolean = true,
    val kanjiSize: Int = 56,
    val textSize: Int = 12,
    val darkText: Boolean = false,
    val bgOpacity: Int = 80,
    val fontStyle: Int = 0,   // 0 = serifenlos, 1 = Serifen, 2 = traditionell
    val perDay: Int = 1,      // wie viele Kanji pro Tag
    val startHour: Int = 7,   // Wechsel nur ab dieser Uhrzeit ...
    val endHour: Int = 24     // ... bis zu dieser Uhrzeit
)

object Keys {
    val showJlpt = booleanPreferencesKey("show_jlpt")
    val showStrokes = booleanPreferencesKey("show_strokes")
    val showGrade = booleanPreferencesKey("show_grade")
    val showMeanings = booleanPreferencesKey("show_meanings")
    val meaningCount = intPreferencesKey("meaning_count")
    val showOn = booleanPreferencesKey("show_on")
    val showKun = booleanPreferencesKey("show_kun")
    val showWords = booleanPreferencesKey("show_words")
    val wordCount = intPreferencesKey("word_count")
    val showWordReading = booleanPreferencesKey("show_word_reading")
    val showWordMeaning = booleanPreferencesKey("show_word_meaning")
    val kanjiSize = intPreferencesKey("kanji_size")
    val textSize = intPreferencesKey("text_size")
    val darkText = booleanPreferencesKey("dark_text")
    val bgOpacity = intPreferencesKey("bg_opacity")
    val fontStyle = intPreferencesKey("font_style")
    val history = stringPreferencesKey("history_v1")
    val language = stringPreferencesKey("language")
    val favorites = stringPreferencesKey("favorites_v1")
    val perDay = intPreferencesKey("per_day")
    val startHour = intPreferencesKey("start_hour")
    val endHour = intPreferencesKey("end_hour")
    val seen = stringSetPreferencesKey("seen_v1")
    val prefetch = stringPreferencesKey("prefetch_v1")
    val cache = stringPreferencesKey("cache_v2")
    val levels = stringSetPreferencesKey("jlpt_levels_v2")
    val jlptIndex = stringPreferencesKey("jlpt_index_v2")
}

fun Preferences.toSettings(): WidgetSettings {
    val d = WidgetSettings()
    return WidgetSettings(
        showJlpt = this[Keys.showJlpt] ?: d.showJlpt,
        showStrokes = this[Keys.showStrokes] ?: d.showStrokes,
        showGrade = this[Keys.showGrade] ?: d.showGrade,
        showMeanings = this[Keys.showMeanings] ?: d.showMeanings,
        meaningCount = this[Keys.meaningCount] ?: d.meaningCount,
        showOn = this[Keys.showOn] ?: d.showOn,
        showKun = this[Keys.showKun] ?: d.showKun,
        showWords = this[Keys.showWords] ?: d.showWords,
        wordCount = this[Keys.wordCount] ?: d.wordCount,
        showWordReading = this[Keys.showWordReading] ?: d.showWordReading,
        showWordMeaning = this[Keys.showWordMeaning] ?: d.showWordMeaning,
        kanjiSize = this[Keys.kanjiSize] ?: d.kanjiSize,
        textSize = this[Keys.textSize] ?: d.textSize,
        darkText = this[Keys.darkText] ?: d.darkText,
        bgOpacity = this[Keys.bgOpacity] ?: d.bgOpacity,
        fontStyle = this[Keys.fontStyle] ?: d.fontStyle,
        perDay = this[Keys.perDay] ?: d.perDay,
        startHour = this[Keys.startHour] ?: d.startHour,
        endHour = this[Keys.endHour] ?: d.endHour
    )
}

/** Speichert eine Einstellung und zeichnet das Widget sofort neu. */
suspend fun <T> Context.saveSetting(key: Preferences.Key<T>, value: T) {
    settingsStore.edit { it[key] = value }
    KanjiWidget().updateAll(this)
}

// ---------- JLPT-Auswahl ----------
// Schlüssel = Zahl der neuen JLPT-Skala (5 = N5 ... 1 = N1); "0" = ohne Level.

val ALL_LEVELS = setOf("5", "4", "3", "2", "1", "0")

val LEVEL_LABELS = listOf(
    "5" to "N5",
    "4" to "N4",
    "3" to "N3",
    "2" to "N2",
    "1" to "N1",
    "0" to "Ohne JLPT-Level"
)

fun jlptName(level: String): String = if (level == "0") "-" else "N$level"

fun Preferences.levels(): Set<String> =
    this[Keys.levels]?.takeIf { it.isNotEmpty() } ?: ALL_LEVELS

fun Preferences.jlptIndex(): Map<String, List<String>>? =
    this[Keys.jlptIndex]?.let {
        runCatching { cacheJson.decodeFromString<Map<String, List<String>>>(it) }.getOrNull()
    }

// ---------- Zwischengespeichertes Kanji ----------

@Serializable
data class CachedWord(
    val written: String = "",
    val reading: String = "",
    val gloss: String = ""
)

@Serializable
data class CachedKanji(
    val kanji: String,
    val jlpt: String = "-",
    val grade: Int? = null,
    val strokes: Int = 0,
    val meanings: List<String> = emptyList(),
    val on: List<String> = emptyList(),
    val kun: List<String> = emptyList(),
    val words: List<CachedWord> = emptyList(),
    val date: String = "",
    val shownAt: Long = 0L   // Zeitpunkt (ms), seit dem das Kanji im Widget steht
)

val cacheJson = Json { ignoreUnknownKeys = true }

fun Preferences.cachedKanji(): CachedKanji? =
    this[Keys.cache]?.let {
        runCatching { cacheJson.decodeFromString<CachedKanji>(it) }.getOrNull()
    }

// ---------- Verlauf: die Kanji der letzten 10 Tage ----------

const val HISTORY_DAYS = 10
const val HISTORY_MAX = 300   // Obergrenze, falls sehr oft »nächstes Kanji« gedrückt wird

private fun historyCutoff(): String = LocalDate.now().minusDays(HISTORY_DAYS - 1L).toString()

/** Verlauf, neueste zuerst. Einträge, die älter als 10 Tage sind, fallen heraus. */
fun Preferences.history(): List<CachedKanji> {
    val cutoff = historyCutoff()
    val all = this[Keys.history]?.let {
        runCatching { cacheJson.decodeFromString<List<CachedKanji>>(it) }.getOrNull()
    } ?: emptyList()
    return all.filter { it.date >= cutoff }   // ISO-Datum, lässt sich als Text vergleichen
}

/** Stellt ein Kanji an die erste Stelle (ohne Doppelte) und entfernt zu alte Einträge. */
fun List<CachedKanji>.withFront(k: CachedKanji): List<CachedKanji> {
    val cutoff = historyCutoff()
    return (listOf(k) + filter { it.kanji != k.kanji })
        .filter { it.date >= cutoff }
        .take(HISTORY_MAX)
}

// ---------- Favoriten: dauerhaft gespeicherte Kanji mit allen Daten ----------

fun Preferences.favorites(): List<CachedKanji> =
    this[Keys.favorites]?.let {
        runCatching { cacheJson.decodeFromString<List<CachedKanji>>(it) }.getOrNull()
    } ?: emptyList()

// ---------- Zeitplan: wie viele Kanji pro Tag, und nur innerhalb eines Zeitfensters ----------

/** Das im Voraus geladene nächste Kanji (damit der »Weiter«-Knopf sofort reagiert). */
fun Preferences.prefetched(): CachedKanji? =
    this[Keys.prefetch]?.let {
        runCatching { cacheJson.decodeFromString<CachedKanji>(it) }.getOrNull()
    }

/**
 * Beginn des aktuellen Kanji-Zeitfensters in Millisekunden.
 * Das Zeitfenster zwischen startHour und endHour wird in perDay gleich lange Abschnitte geteilt.
 * Vor dem ersten Abschnitt (z. B. nachts) bleibt der letzte Abschnitt des Vortags aktiv.
 * Ein Kanji ist aktuell, wenn es seit Beginn dieses Abschnitts angezeigt wird.
 */
fun slotStartMillis(now: LocalDateTime, s: WidgetSettings): Long {
    val n = s.perDay.coerceIn(1, 10)
    val startMin = s.startHour.coerceIn(0, 23) * 60
    val windowMin = ((s.endHour.coerceIn(1, 24) * 60) - startMin).coerceAtLeast(60)
    val minutes = now.hour * 60 + now.minute
    val today = now.toLocalDate()

    val date: LocalDate
    val offsetMin: Int
    if (minutes < startMin) {
        date = today.minusDays(1)
        offsetMin = startMin + ((n - 1) * windowMin + n - 1) / n
    } else {
        val k = ((minutes - startMin) * n / windowMin).coerceAtMost(n - 1)
        date = today
        offsetMin = startMin + (k * windowMin + n - 1) / n
    }
    return date.atStartOfDay().plusMinutes(offsetMin.toLong())
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

// ---------- Aus Daten + Einstellungen werden die anzuzeigenden Zeilen ----------

data class WordLine(val written: String, val reading: String, val gloss: String)

data class WidgetContent(
    val kanji: String,
    val info: String,
    val meanings: String,
    val on: String,
    val kun: String,
    val words: List<WordLine>
)

fun buildContent(d: CachedKanji, s: WidgetSettings, str: Strings): WidgetContent {
    val info = buildList {
        if (s.showJlpt && d.jlpt != "-") add("JLPT ${d.jlpt}")
        if (s.showStrokes && d.strokes > 0) add(str.strokes(d.strokes))
        if (s.showGrade && d.grade != null) add(str.grade(d.grade))
    }.joinToString(" | ")

    val meanings =
        if (s.showMeanings) d.meanings.take(s.meaningCount).joinToString(", ") else ""
    val on = if (s.showOn && d.on.isNotEmpty()) "音: " + d.on.joinToString("、") else ""
    val kun = if (s.showKun && d.kun.isNotEmpty()) "訓: " + d.kun.joinToString("、") else ""

    val words = if (s.showWords) {
        d.words.take(s.wordCount).map { w ->
            WordLine(
                written = w.written,
                reading = if (s.showWordReading) w.reading else "",
                gloss = if (s.showWordMeaning) w.gloss else ""
            )
        }
    } else emptyList()

    return WidgetContent(d.kanji, info, meanings, on, kun, words)
}
