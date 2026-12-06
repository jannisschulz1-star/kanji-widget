package com.example.kanjiwidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

val KEY_DATA = stringPreferencesKey("kanji_json")

@Serializable
data class CachedKanji(
    val kanji: String,
    val jlpt: String,
    val strokes: Int,
    val meanings: String,
    val on: String,
    val kun: String,
    val words: List<String>
)

class KanjiWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val prefs = currentState<Preferences>()
            val raw = prefs[KEY_DATA]
            val data = raw?.let {
                runCatching { Json.decodeFromString<CachedKanji>(it) }.getOrNull()
            }
            Content(data)
        }
    }

    @Composable
    private fun Content(d: CachedKanji?) {
        val white = ColorProvider(Color.White)
        val bg = ColorProvider(Color(0xCC000000))

        if (d == null) {
            Row(
                GlanceModifier.fillMaxSize().background(bg).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lade Kanji ...", style = TextStyle(color = white))
            }
            return
        }

        val url = "https://jisho.org/search/" + Uri.encode("${d.kanji} #kanji")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        Row(
            GlanceModifier.fillMaxSize().background(bg).padding(12.dp)
                .clickable(actionStartActivity(intent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                GlanceModifier.padding(end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(d.kanji, style = TextStyle(fontSize = 56.sp, color = white))
                Text(
                    "JLPT ${d.jlpt} | ${d.strokes} Striche",
                    style = TextStyle(fontSize = 11.sp, color = white)
                )
            }
            Column {
                Text(
                    d.meanings,
                    maxLines = 2,
                    style = TextStyle(
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = white
                    )
                )
                Text(
                    "音 ${d.on}",
                    maxLines = 1,
                    style = TextStyle(fontSize = 12.sp, color = white)
                )
                Text(
                    "訓 ${d.kun}",
                    maxLines = 1,
                    style = TextStyle(fontSize = 12.sp, color = white)
                )
                Spacer(GlanceModifier.height(4.dp))
                d.words.forEach {
                    Text(
                        it,
                        maxLines = 1,
                        style = TextStyle(fontSize = 11.sp, color = white)
                    )
                }
            }
        }
    }
}

suspend fun updateKanjiWidget(context: Context) {
    val today = KanjiRepository.loadToday()
    val i = today.info
    val cached = CachedKanji(
        kanji = i.kanji,
        jlpt = i.jlptLabel(),
        strokes = i.stroke_count,
        meanings = i.meanings.take(3).joinToString(", "),
        on = i.on_readings.joinToString("、"),
        kun = i.kun_readings.joinToString("、"),
        words = today.words.mapNotNull { w ->
            val v = w.variants.firstOrNull() ?: return@mapNotNull null
            val gloss = w.meanings.firstOrNull()?.glosses?.take(2)?.joinToString("; ") ?: ""
            "${v.written} (${v.pronounced}) - $gloss"
        }
    )
    val text = Json.encodeToString(cached)
    val ids = GlanceAppWidgetManager(context).getGlanceIds(KanjiWidget::class.java)
    ids.forEach { id ->
        updateAppWidgetState(context, id) { prefs ->
            prefs[KEY_DATA] = text
        }
    }
    KanjiWidget().updateAll(context)
}
