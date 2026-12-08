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
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString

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
                    c.words.forEach {
                        Text(it, maxLines = 1, style = style(s.textSize - 1))
                    }
                }
            }
        }
    }
}

/** Lädt das Kanji des Tages, speichert es und zeichnet alle Widgets neu. */
suspend fun updateKanjiWidget(context: Context) {
    val today = KanjiRepository.loadToday()
    context.settingsStore.edit {
        it[Keys.cache] = cacheJson.encodeToString(today)
    }
    KanjiWidget().updateAll(context)
}
