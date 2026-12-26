package com.example.kanjiwidget

import androidx.datastore.preferences.core.Preferences
import java.util.Locale

/** Alle Texte der App in einer Sprache. */
class Strings(
    val newKanji: String,
    val tabSettings: String,
    val tabHistory: (Int) -> String,
    val secLevels: String,
    val noLevel: String,
    val jlptLoading: String,
    val secFont: String,
    val fontSans: String,
    val fontSerif: String,
    val fontTrad: String,
    val fontMissing: String,
    val secInfo: String,
    val showJlpt: String,
    val showStrokes: String,
    val showGrade: String,
    val showMeanings: String,
    val meaningCount: String,
    val secReadings: String,
    val showOn: String,
    val showKun: String,
    val secVocab: String,
    val showVocab: String,
    val wordCount: String,
    val furigana: String,
    val wordMeaning: String,
    val secAppearance: String,
    val kanjiSize: String,
    val textSize: String,
    val bgOpacity: String,
    val darkText: String,
    val emptyPreview: String,
    val emptyHistory: String,
    val tabFavorites: (Int) -> String,
    val emptyFavorites: String,
    val today: String,
    val yesterday: String,
    val secSchedule: String,
    val perDay: String,
    val fromHour: String,
    val toHour: String,
    val hourUnit: String,
    val toWidget: String,
    val loadingToast: String,
    val widgetLoading: String,
    val strokes: (Int) -> String,
    val grade: (Int) -> String
)

val STRINGS_DE = Strings(
    newKanji = "Neues Kanji",
    tabSettings = "Einstellungen",
    tabHistory = { n -> "Verlauf ($n)" },
    secLevels = "JLPT-Level",
    noLevel = "Ohne JLPT-Level",
    jlptLoading = "JLPT-Daten werden geladen …",
    secFont = "Schriftart",
    fontSans = "Serifenlos (Gothic)",
    fontSerif = "Serifen (Mincho)",
    fontTrad = "Traditionell (kalligrafisch)",
    fontMissing = "Schriftdatei fehlt, System-Schrift wird genutzt.",
    secInfo = "Infos",
    showJlpt = "JLPT-Level",
    showStrokes = "Strichzahl",
    showGrade = "Schulstufe",
    showMeanings = "Bedeutungen",
    meaningCount = "Anzahl Bedeutungen",
    secReadings = "Lesungen",
    showOn = "On-Lesung (音:)",
    showKun = "Kun-Lesung (訓:)",
    secVocab = "Vokabeln",
    showVocab = "Vokabeln anzeigen",
    wordCount = "Anzahl Vokabeln",
    furigana = "Furigana",
    wordMeaning = "Bedeutung der Vokabel",
    secAppearance = "Aussehen",
    kanjiSize = "Kanji-Größe",
    textSize = "Textgröße",
    bgOpacity = "Hintergrund-Deckkraft",
    darkText = "Dunkle Schrift",
    emptyPreview = "Noch kein Kanji. Tippe auf „Neues Kanji“.",
    emptyHistory = "Noch kein Verlauf.",
    tabFavorites = { n -> "Favoriten ($n)" },
    emptyFavorites = "Noch keine Favoriten. Tippe auf ☆.",
    today = "Heute",
    yesterday = "Gestern",
    secSchedule = "Zeitplan",
    perDay = "Kanji pro Tag",
    fromHour = "Wechsel ab",
    toHour = "Wechsel bis",
    hourUnit = " Uhr",
    toWidget = "Ins Widget",
    loadingToast = "Lade …",
    widgetLoading = "Lade Kanji …",
    strokes = { n -> "$n Striche" },
    grade = { g ->
        when (g) {
            in 1..6 -> "Klasse $g"
            8 -> "Sekundarstufe"
            else -> "Jinmeiyō"
        }
    }
)

val STRINGS_EN = Strings(
    newKanji = "New kanji",
    tabSettings = "Settings",
    tabHistory = { n -> "History ($n)" },
    secLevels = "JLPT levels",
    noLevel = "No JLPT level",
    jlptLoading = "Loading JLPT data …",
    secFont = "Font",
    fontSans = "Sans-serif (Gothic)",
    fontSerif = "Serif (Mincho)",
    fontTrad = "Traditional (calligraphic)",
    fontMissing = "Font file missing, using system font.",
    secInfo = "Info",
    showJlpt = "JLPT level",
    showStrokes = "Stroke count",
    showGrade = "School grade",
    showMeanings = "Meanings",
    meaningCount = "Number of meanings",
    secReadings = "Readings",
    showOn = "On reading (音:)",
    showKun = "Kun reading (訓:)",
    secVocab = "Vocabulary",
    showVocab = "Show vocabulary",
    wordCount = "Number of words",
    furigana = "Furigana",
    wordMeaning = "Word meaning",
    secAppearance = "Appearance",
    kanjiSize = "Kanji size",
    textSize = "Text size",
    bgOpacity = "Background opacity",
    darkText = "Dark text",
    emptyPreview = "No kanji yet. Tap “New kanji”.",
    emptyHistory = "No history yet.",
    tabFavorites = { n -> "Favorites ($n)" },
    emptyFavorites = "No favorites yet. Tap ☆.",
    today = "Today",
    yesterday = "Yesterday",
    secSchedule = "Schedule",
    perDay = "Kanji per day",
    fromHour = "Changes from",
    toHour = "Changes until",
    hourUnit = ":00",
    toWidget = "To widget",
    loadingToast = "Loading …",
    widgetLoading = "Loading kanji …",
    strokes = { n -> "$n strokes" },
    grade = { g ->
        when (g) {
            in 1..6 -> "Grade $g"
            8 -> "Secondary school"
            else -> "Jinmeiyō"
        }
    }
)

/** Gewählte Sprache; ohne Auswahl die Sprache des Handys (Deutsch, sonst Englisch). */
fun Preferences.lang(): String =
    this[Keys.language] ?: if (Locale.getDefault().language == "de") "de" else "en"

fun Preferences.strings(): Strings = if (lang() == "de") STRINGS_DE else STRINGS_EN
