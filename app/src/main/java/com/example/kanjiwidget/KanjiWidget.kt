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
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.flow.first
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import android.graphics.Color as AndroidColor

class KanjiWidget : GlanceAppWidget() {

    // Exact: das Widget bekommt seine echte Größe (wichtig für Sperrbildschirm-Platzhalter)
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val prefs = context.settingsStore.data.first()
        val settings = prefs.toSettings()
        val str = prefs.strings()
        val data = prefs.cachedKanji()
        val isFav = data != null && prefs.favorites().any { it.kanji == data.kanji }

        // Kanji und Vokabeln werden als Bilder gezeichnet (eigene Schrift, enge Furigana)
        val colorInt = if (settings.darkText) AndroidColor.BLACK else AndroidColor.WHITE
        val content = data?.let { buildContent(it, settings, str) }
        val big = data?.let {
            renderKanji(context, it.kanji, settings.kanjiSize, settings.fontStyle, colorInt)
        }
        val small = data?.let {
            renderKanji(context, it.kanji, minOf(settings.kanjiSize, 40), settings.fontStyle, colorInt)
        }
        val wordImages = content?.words?.map { w ->
            renderWord(context, w.written, w.reading, settings.textSize, colorInt)
        } ?: emptyList()
        // kleines 字 als Knopf »App öffnen«
        val appIcon = renderKanji(context, "字", 14, KanjiFonts.TRADITIONAL, colorInt)

        provideContent {
            Content(data, content, settings, str, big, small, wordImages, appIcon, isFav)
        }
    }

    @Composable
    private fun Content(
        d: CachedKanji?,
        c: WidgetContent?,
        s: WidgetSettings,
        str: Strings,
        big: RenderedImage?,
        small: RenderedImage?,
        wordImages: List<RenderedImage>,
        appIcon: RenderedImage,
        isFav: Boolean
    ) {
        val fg = ColorProvider(if (s.darkText) Color.Black else Color.White)
        val gold = ColorProvider(Color(0xFFFFC107))
        val bgColor = (if (s.darkText) Color.White else Color.Black)
            .copy(alpha = s.bgOpacity / 100f)
        val bg = ColorProvider(bgColor)

        if (d == null || c == null) {
            Row(
                GlanceModifier.fillMaxSize().background(bg).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(str.widgetLoading, style = TextStyle(color = fg))
            }
            return
        }

        val size = LocalSize.current
        val compact = size.height < 100.dp || size.width < 180.dp
        val kanjiImage = if (compact) small else big

        val url = "https://jisho.org/search/" + Uri.encode("${d.kanji} #kanji")
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))

        fun style(sizeSp: Int, bold: Boolean = false) = TextStyle(
            fontSize = sizeSp.sp,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            color = fg
        )

        Row(
            GlanceModifier.fillMaxSize().background(bg)
                .padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp)
                .clickable(actionStartActivity(intent)),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                GlanceModifier.padding(end = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (kanjiImage != null) {
                    Image(
                        provider = ImageProvider(kanjiImage.bitmap),
                        contentDescription = d.kanji,
                        modifier = GlanceModifier.size(
                            kanjiImage.widthDp.dp, kanjiImage.heightDp.dp
                        )
                    )
                } else {
                    Text(c.kanji, style = style(s.kanjiSize))
                }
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
                    c.words.forEachIndexed { i, w ->
                        val img = wordImages.getOrNull(i)
                        Row(
                            GlanceModifier.fillMaxWidth().padding(bottom = 3.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            if (img != null) {
                                Image(
                                    provider = ImageProvider(img.bitmap),
                                    contentDescription = w.written,
                                    modifier = GlanceModifier.size(img.widthDp.dp, img.heightDp.dp)
                                )
                            } else {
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
            // Kleine Knöpfe rechts: Favorit, nächstes Kanji, App öffnen.
            // Bei wenig Höhe stehen sie nebeneinander statt untereinander.
            if (size.height >= 100.dp) {
                Column(
                    GlanceModifier.fillMaxHeight().padding(start = 2.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    StarButton(isFav, fg, gold)
                    NextButton(fg)
                    AppButton(appIcon, fg)
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StarButton(isFav, fg, gold)
                    NextButton(fg)
                    AppButton(appIcon, fg)
                }
            }
        }
    }
}

@Composable
private fun StarButton(isFav: Boolean, fg: ColorProvider, gold: ColorProvider) {
    Text(
        if (isFav) "★" else "☆",
        GlanceModifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
            .clickable(actionRunCallback<ToggleFavoriteAction>()),
        style = TextStyle(fontSize = 18.sp, color = if (isFav) gold else fg)
    )
}

@Composable
private fun NextButton(fg: ColorProvider) {
    Text(
        "»",
        GlanceModifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
            .clickable(actionRunCallback<NextKanjiAction>()),
        style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = fg)
    )
}

@Composable
private fun AppButton(icon: RenderedImage, fg: ColorProvider) {
    // Die App über ihren Klassennamen öffnen
    val openApp = actionStartActivity(
        Intent().setClassName(
            "com.example.kanjiwidget",
            "com.example.kanjiwidget.MainActivity"
        )
    )
    Box(
        GlanceModifier.padding(start = 8.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
            .clickable(openApp)
    ) {
        Image(
            provider = ImageProvider(icon.bitmap),
            contentDescription = "Kyou no Kanji",
            modifier = GlanceModifier.size(icon.widthDp.dp, icon.heightDp.dp)
        )
    }
}

/** Knopf im Widget: aktuelles Kanji als Favorit speichern oder entfernen. */
class ToggleFavoriteAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        toggleCurrentFavorite(context)
    }
}

/** Knopf im Widget: nächstes Kanji. Sofort aus dem Vorrat, sonst aus dem Internet. */
class NextKanjiAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        if (!advanceKanji(context, Advance.NEXT, allowNetwork = false)) {
            enqueueKanjiUpdate(context, force = true, random = true)
        }
        enqueuePrefetch(context)
    }
}

/** Zeigt ein gespeichertes Kanji (aus Verlauf oder Favoriten) im Widget an. */
suspend fun showKanjiInWidget(context: Context, entry: CachedKanji) {
    val shown = entry.copy(
        date = LocalDate.now().toString(),
        shownAt = System.currentTimeMillis()
    )
    context.settingsStore.edit { p ->
        p[Keys.cache] = cacheJson.encodeToString(shown)
        p[Keys.history] = cacheJson.encodeToString(p.history().withFront(shown))
        p[Keys.seen]?.let { p[Keys.seen] = it + shown.kanji }
    }
    KanjiWidget().updateAll(context)
}

/** Favorit setzen oder entfernen. Gespeichert wird das Kanji mit allen Daten. */
suspend fun toggleFavorite(context: Context, entry: CachedKanji) {
    context.settingsStore.edit { p ->
        val list = p.favorites()
        val updated = if (list.any { it.kanji == entry.kanji }) {
            list.filter { it.kanji != entry.kanji }
        } else {
            listOf(entry) + list
        }
        p[Keys.favorites] = cacheJson.encodeToString(updated)
    }
    KanjiWidget().updateAll(context)
}

suspend fun toggleCurrentFavorite(context: Context) {
    val current = context.settingsStore.data.first().cachedKanji() ?: return
    toggleFavorite(context, current)
}
