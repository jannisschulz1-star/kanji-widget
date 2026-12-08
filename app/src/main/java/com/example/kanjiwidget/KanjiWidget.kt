package com.example.kanjiwidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import java.time.LocalDate

class KanjiWidget : GlanceAppWidget() {

    // Exact: das Widget bekommt seine echte Größe (wichtig für Sperrbildschirm-Platzhalter)
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.settingsStore.data.first()
        val settings = prefs.toSettings()
        val data = prefs.cachedKanji()
        provideContent { Content(data, settings) }
    }

    @Composable
    private fun Content(d: CachedKanji?, s: WidgetSettings) {
        val fg = ColorProvider(if (s.darkText) Color.Black else Color.White)
        val bgColor = (if (s.darkText) Color.White else Color.Black)
            .copy(alpha = s.bgOpacity / 100f)
        val bg = ColorProvider(bgColor)

        if (d == null) {
            Row(
                GlanceModifier.fillMaxSize().background(bg).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Lade Kanji ...", style = TextStyle(color = fg))
            }
            return
        }

        val size = LocalSize.current
        val compact = size.height < 100.dp || size.width < 180.dp
        val c = buildContent(d, s)

        val url = "https://jisho.org/search/" + Uri.encode("${d.kanji} #kanji")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        fun style(sizeSp: Int, bold: Boolean = false) = TextStyle(
            fontSize = sizeSp.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = fg
        )

        val furiganaSize = (s.textSize - 4).coerceAtLeast(7)

        Row(
            GlanceModifier.fillMaxSize().background(bg).padding(12.dp)
                .clickable(actionStartActivity(intent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                GlanceModifier.padding(end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val kanjiSize = if (compact) minOf(s.kanjiSize, 40) else s.kanjiSize
                Text(c.kanji, style = style(kanjiSize))
                if (!compact && c.info.isNotEmpty()) {
                    Text(c.info, maxLines = 2, style = style(11))
                }
            }
            Column(GlanceModifier.defaultWeight()) {
                if (c.meanings.isNotEmpty()) {
                    Text(c.meanings, maxLines = 2, style = style(s.textSize + 2, bold = true))
                }
                if (c.on.isNotEmpty()) {
                    Text(c.on, maxLines = 1, style = style(s.textSize))
                }
                if (c.kun.isNotEmpty()) {
                    Text(c.kun, maxLines = 1, style = style(s.textSize))
                }
                if (!compact && c.words.isNotEmpty()) {
                    Spacer(GlanceModifier.height(4.dp))
                    c.words.forEach { w ->
                        // Furigana: die Lesung steht klein über dem Wort
                        Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                if (w.reading.isNotEmpty()) {
                                    Text(w.reading, maxLines = 1, style = style(furiganaSize))
                                }
                                Text(w.written, maxLines = 1, style = style(s.textSize))
                            }
                            if (w.gloss.isNotEmpty()) {
                                Text(
                                    " - ${w.gloss}",
                                    GlanceModifier.defaultWeight(),
                                    maxLines = 1,
                                    style = style(s.textSize - 1)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Wählt ein Kanji aus den gewählten JLPT-Leveln, lädt seine Daten und zeichnet das Widget neu.
 * random = false: festes Kanji des Tages, random = true: zufälliges neues Kanji.
 */
suspend fun updateKanjiWidget(context: Context, random: Boolean = false) {
    val prefs = context.settingsStore.data.first()
    val levels = prefs.levels()
    val all = KanjiRepository.joyoList()

    // JLPT-Stufe (neue Skala) jedes Kanji
    val index = JlptIndex.ensure(context)
    val levelOf = HashMap<String, String>()
    index.forEach { (level, kanjiList) -> kanjiList.forEach { levelOf[it] = level } }

    val pool: List<String> = if (levels.containsAll(ALL_LEVELS)) {
        all
    } else {
        all.filter { (levelOf[it] ?: "0") in levels }.ifEmpty { all }
    }

    val kanji = if (random) {
        val current = prefs.cachedKanji()?.kanji
        pool.filter { it != current }.ifEmpty { pool }.random()
    } else {
        // feste, aber durchgemischte Reihenfolge: jeder Tag ein anderes Kanji
        val order = pool.shuffled(java.util.Random(42))
        order[(LocalDate.now().toEpochDay() % order.size).toInt()]
    }

    val data = KanjiRepository.load(kanji, jlptName(levelOf[kanji] ?: "0"))
    context.settingsStore.edit {
        it[Keys.cache] = cacheJson.encodeToString(data)
    }
    KanjiWidget().updateAll(context)
}
