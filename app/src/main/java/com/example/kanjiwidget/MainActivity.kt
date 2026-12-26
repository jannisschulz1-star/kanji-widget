package com.example.kanjiwidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scheduleKanjiUpdates(this)
        enqueueKanjiUpdate(this, force = false)
        enqueueIndexBuild(this)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize()) { SettingsScreen() }
            }
        }
    }
}

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = if (Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
    } else {
        if (dark) darkColorScheme() else lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

private fun openJisho(context: Context, kanji: String) {
    val url = "https://jisho.org/search/" + Uri.encode("$kanji #kanji")
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}

private fun niceDate(iso: String, lang: String): String = runCatching {
    val date = LocalDate.parse(iso)
    if (lang == "de") {
        date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    } else {
        date.format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.ENGLISH))
    }
}.getOrDefault(iso)

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs: Preferences by remember { context.settingsStore.data }
        .collectAsState(initial = emptyPreferences())
    val s = prefs.toSettings()
    val str = prefs.strings()
    val lang = prefs.lang()
    val cache = prefs.cachedKanji()
    val levels = prefs.levels()
    val index = prefs.jlptIndex()
    val history = prefs.history()
    val favorites = prefs.favorites()
    var tab by remember { mutableIntStateOf(0) }

    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }

    fun <T> save(key: Preferences.Key<T>, value: T) {
        scope.launch { context.saveSetting(key, value) }
    }

    fun toggleFav(entry: CachedKanji) {
        scope.launch { toggleFavorite(context, entry) }
    }

    val fontOptions = listOf(
        KanjiFonts.SANS to str.fontSans,
        KanjiFonts.SERIF to str.fontSerif,
        KanjiFonts.TRADITIONAL to str.fontTrad
    )
    val currentIsFav = cache != null && favorites.any { it.kanji == cache.kanji }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Ganz oben: neues, zufälliges Kanji und Stern für das aktuelle Kanji
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = {
                    scope.launch {
                        // zuerst aus dem Vorrat (sofort), sonst aus dem Internet laden
                        if (!advanceKanji(context, Advance.NEXT, allowNetwork = false)) {
                            Toast.makeText(context, str.loadingToast, Toast.LENGTH_SHORT).show()
                            enqueueKanjiUpdate(context, force = true, random = true)
                        }
                        enqueuePrefetch(context)
                    }
                },
                modifier = Modifier.weight(1f)
            ) { Text(str.newKanji) }

            if (currentIsFav) {
                Button(onClick = { cache?.let { toggleFav(it) } }) { Text("★") }
            } else {
                OutlinedButton(
                    onClick = { cache?.let { toggleFav(it) } },
                    enabled = cache != null
                ) { Text("☆") }
            }
        }

        Preview(cache, s, str)

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TabButton(str.tabSettings, tab == 0, Modifier.weight(1f)) { tab = 0 }
            TabButton(str.tabHistory(history.size), tab == 1, Modifier.weight(1f)) { tab = 1 }
            TabButton(str.tabFavorites(favorites.size), tab == 2, Modifier.weight(1f)) { tab = 2 }
        }

        if (tab == 1) {
            HistoryList(history, favorites, s, str, lang, onToggleFav = { toggleFav(it) }) { entry ->
                scope.launch { showKanjiInWidget(context, entry) }
            }
        } else if (tab == 2) {
            FavoritesList(favorites, s, str, onToggleFav = { toggleFav(it) }) { entry ->
                scope.launch { showKanjiInWidget(context, entry) }
            }
        } else {
            Section("Sprache / Language")
            listOf("de" to "Deutsch", "en" to "English").forEach { (code, name) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { save(Keys.language, code) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = lang == code, onClick = { save(Keys.language, code) })
                    Text(name)
                }
            }

            Section(str.secLevels)
            LEVEL_LABELS.forEach { (key, label) ->
                val count = index?.get(key)?.size
                val name = if (key == "0") str.noLevel else label
                val text = if (count != null) "$name  ($count)" else name
                LevelRow(text, key in levels) { on ->
                    val updated = if (on) levels + key else levels - key
                    // mindestens ein Level muss ausgewählt bleiben
                    if (updated.isNotEmpty()) {
                        scope.launch {
                            context.saveSetting(Keys.levels, updated)
                            enqueueKanjiUpdate(context, force = true, random = false)
                        }
                    }
                }
            }
            if (index == null) {
                Text(str.jlptLoading, style = MaterialTheme.typography.bodySmall)
            }

            Section(str.secSchedule)
            SliderRow(str.perDay, s.perDay, 1..10) { v ->
                scope.launch {
                    context.saveSetting(Keys.perDay, v)
                    enqueueKanjiUpdate(context, force = false)
                }
            }
            SliderRow(str.fromHour, s.startHour, 0..23, unit = str.hourUnit) { v ->
                scope.launch {
                    context.saveSetting(Keys.startHour, v)
                    if (s.endHour <= v) context.saveSetting(Keys.endHour, v + 1)
                    enqueueKanjiUpdate(context, force = false)
                }
            }
            SliderRow(str.toHour, s.endHour, 1..24, unit = str.hourUnit) { v ->
                scope.launch {
                    context.saveSetting(Keys.endHour, v)
                    if (s.startHour >= v) context.saveSetting(Keys.startHour, v - 1)
                    enqueueKanjiUpdate(context, force = false)
                }
            }

            Section(str.secFont)
            val sampleColor = MaterialTheme.colorScheme.onSurface.toArgb()
            fontOptions.forEach { (id, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { save(Keys.fontStyle, id) },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = s.fontStyle == id, onClick = { save(Keys.fontStyle, id) })
                    val sample = remember(id, sampleColor) {
                        renderKanji(context, "永", 28, id, sampleColor)
                    }
                    Image(
                        bitmap = sample.bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.size(sample.widthDp.dp, sample.heightDp.dp)
                    )
                    Text(label, Modifier.padding(start = 8.dp))
                }
            }
            if (!KanjiFonts.isBundled(context, s.fontStyle)) {
                Text(str.fontMissing, style = MaterialTheme.typography.bodySmall)
            }

            Section(str.secInfo)
            SwitchRow(str.showJlpt, s.showJlpt) { save(Keys.showJlpt, it) }
            SwitchRow(str.showStrokes, s.showStrokes) { save(Keys.showStrokes, it) }
            SwitchRow(str.showGrade, s.showGrade) { save(Keys.showGrade, it) }
            SwitchRow(str.showMeanings, s.showMeanings) { save(Keys.showMeanings, it) }
            if (s.showMeanings) {
                SliderRow(str.meaningCount, s.meaningCount, 1..5) { save(Keys.meaningCount, it) }
            }

            Section(str.secReadings)
            SwitchRow(str.showOn, s.showOn) { save(Keys.showOn, it) }
            SwitchRow(str.showKun, s.showKun) { save(Keys.showKun, it) }

            Section(str.secVocab)
            SwitchRow(str.showVocab, s.showWords) { save(Keys.showWords, it) }
            if (s.showWords) {
                SliderRow(str.wordCount, s.wordCount, 1..5) { save(Keys.wordCount, it) }
                SwitchRow(str.furigana, s.showWordReading) { save(Keys.showWordReading, it) }
                SwitchRow(str.wordMeaning, s.showWordMeaning) { save(Keys.showWordMeaning, it) }
            }

            Section(str.secAppearance)
            SliderRow(str.kanjiSize, s.kanjiSize, 32..80) { save(Keys.kanjiSize, it) }
            SliderRow(str.textSize, s.textSize, 9..16) { save(Keys.textSize, it) }
            SliderRow(str.bgOpacity, s.bgOpacity, 0..100, unit = " %") {
                save(Keys.bgOpacity, it)
            }
            SwitchRow(str.darkText, s.darkText) { save(Keys.darkText, it) }
        }

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Text(
            "Kyou no Kanji  ·  Version $version",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun TabButton(label: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val padding = PaddingValues(horizontal = 4.dp)
    if (selected) {
        Button(onClick = onClick, modifier = modifier, contentPadding = padding) {
            Text(label, fontSize = 13.sp, maxLines = 1)
        }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier, contentPadding = padding) {
            Text(label, fontSize = 13.sp, maxLines = 1)
        }
    }
}

@Composable
private fun Section(title: String) {
    HorizontalDivider(Modifier.padding(top = 8.dp))
    Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun LevelRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = checked, onCheckedChange = onChange)
        Text(label)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Int,
    range: IntRange,
    unit: String = "",
    onDone: (Int) -> Unit
) {
    var local by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val span = range.last - range.first
    Column {
        Text("$label: ${local.toInt()}$unit")
        Slider(
            value = local,
            onValueChange = { local = it },
            valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = if (span <= 25) span - 1 else 0,
            onValueChangeFinished = { onDone(local.toInt()) }
        )
    }
}

private fun dayLabel(iso: String, str: Strings, lang: String): String {
    val d = runCatching { LocalDate.parse(iso) }.getOrNull() ?: return iso
    val today = LocalDate.now()
    return when (d) {
        today -> str.today
        today.minusDays(1) -> str.yesterday
        else -> niceDate(iso, lang)
    }
}

/** Die Kanji der letzten 10 Tage, nach Tag gruppiert. */
@Composable
private fun HistoryList(
    history: List<CachedKanji>,
    favorites: List<CachedKanji>,
    s: WidgetSettings,
    str: Strings,
    lang: String,
    onToggleFav: (CachedKanji) -> Unit,
    onShow: (CachedKanji) -> Unit
) {
    val context = LocalContext.current
    if (history.isEmpty()) {
        Text(str.emptyHistory)
        return
    }
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()

    var lastDate = ""
    history.forEach { h ->
        if (h.date != lastDate) {
            lastDate = h.date
            Text(
                dayLabel(h.date, str, lang),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(top = 8.dp)
            )
        }
        val isFav = favorites.any { it.kanji == h.kanji }
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { openJisho(context, h.kanji) }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val img = remember(h.kanji, s.fontStyle, textColor) {
                renderKanji(context, h.kanji, 40, s.fontStyle, textColor)
            }
            Image(
                bitmap = img.bitmap.asImageBitmap(),
                contentDescription = h.kanji,
                modifier = Modifier.size(img.widthDp.dp, img.heightDp.dp)
            )
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                Text(
                    h.meanings.take(3).joinToString(", ").ifEmpty { "-" },
                    fontWeight = FontWeight.Bold,
                    maxLines = 2
                )
                val details = listOfNotNull(
                    h.jlpt.takeIf { it != "-" }?.let { "JLPT $it" },
                    h.on.takeIf { it.isNotEmpty() }?.let { "音: " + it.joinToString("、") },
                    h.kun.takeIf { it.isNotEmpty() }?.let { "訓: " + it.joinToString("、") }
                ).joinToString("  |  ")
                if (details.isNotEmpty()) {
                    Text(details, style = MaterialTheme.typography.bodySmall, maxLines = 2)
                }
            }
            TextButton(onClick = { onToggleFav(h) }) { Text(if (isFav) "★" else "☆") }
            TextButton(onClick = { onShow(h) }) { Text(str.toWidget) }
        }
        HorizontalDivider()
    }
}

/** Dauerhaft gespeicherte Kanji mit allen Daten. */
@Composable
private fun FavoritesList(
    favorites: List<CachedKanji>,
    s: WidgetSettings,
    str: Strings,
    onToggleFav: (CachedKanji) -> Unit,
    onShow: (CachedKanji) -> Unit
) {
    if (favorites.isEmpty()) {
        Text(str.emptyFavorites)
        return
    }
    favorites.forEach { f ->
        FavoriteCard(f, s, str, onShow = { onShow(f) }, onRemove = { onToggleFav(f) })
    }
}

@Composable
private fun FavoriteCard(
    h: CachedKanji,
    s: WidgetSettings,
    str: Strings,
    onShow: () -> Unit,
    onRemove: () -> Unit
) {
    val context = LocalContext.current
    val textColor = MaterialTheme.colorScheme.onSurface.toArgb()
    // Bei Favoriten werden immer alle Daten gezeigt, unabhängig von den Widget-Einstellungen
    val full = remember(s) {
        s.copy(
            showJlpt = true, showStrokes = true, showGrade = true,
            showMeanings = true, meaningCount = 5,
            showOn = true, showKun = true,
            showWords = true, wordCount = 6,
            showWordReading = true, showWordMeaning = true
        )
    }
    val c = remember(h, full, str) { buildContent(h, full, str) }
    val img = remember(h.kanji, s.fontStyle, textColor) {
        renderKanji(context, h.kanji, 48, s.fontStyle, textColor)
    }
    val wordImages = remember(c.words, textColor) {
        c.words.map { renderWord(context, it.written, it.reading, 13, textColor) }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clickable { openJisho(context, h.kanji) }
            .padding(vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                bitmap = img.bitmap.asImageBitmap(),
                contentDescription = h.kanji,
                modifier = Modifier.size(img.widthDp.dp, img.heightDp.dp)
            )
            Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                if (c.meanings.isNotEmpty()) {
                    Text(c.meanings, fontWeight = FontWeight.Bold, maxLines = 3)
                }
                if (c.info.isNotEmpty()) {
                    Text(c.info, style = MaterialTheme.typography.bodySmall)
                }
            }
            TextButton(onClick = onRemove) { Text("★") }
            TextButton(onClick = onShow) { Text(str.toWidget) }
        }
        if (c.on.isNotEmpty()) Text(c.on)
        if (c.kun.isNotEmpty()) Text(c.kun)
        c.words.forEachIndexed { i, w ->
            val wi = wordImages.getOrNull(i)
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.Bottom) {
                if (wi != null) {
                    Image(
                        bitmap = wi.bitmap.asImageBitmap(),
                        contentDescription = w.written,
                        modifier = Modifier.size(wi.widthDp.dp, wi.heightDp.dp)
                    )
                }
                if (w.gloss.isNotEmpty()) {
                    Text(" - ${w.gloss}", Modifier.weight(1f), fontSize = 12.sp)
                }
            }
        }
    }
    HorizontalDivider()
}

/** Vorschau, die das Widget nachbildet. */
@Composable
private fun Preview(d: CachedKanji?, s: WidgetSettings, str: Strings) {
    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(8.dp)
    ) {
        if (d == null) {
            Text(str.emptyPreview, Modifier.padding(8.dp))
        } else {
            PreviewContent(d, s, str)
        }
    }
}

@Composable
private fun PreviewContent(d: CachedKanji, s: WidgetSettings, str: Strings) {
    val context = LocalContext.current
    val textColor = if (s.darkText) Color.Black else Color.White
    val bg = (if (s.darkText) Color.White else Color.Black).copy(alpha = s.bgOpacity / 100f)
    val c = buildContent(d, s, str)
    val colorInt = if (s.darkText) android.graphics.Color.BLACK else android.graphics.Color.WHITE
    val img = remember(d.kanji, s.kanjiSize, s.fontStyle, colorInt) {
        renderKanji(context, d.kanji, s.kanjiSize, s.fontStyle, colorInt)
    }
    val wordImages = remember(c.words, s.textSize, colorInt) {
        c.words.map { renderWord(context, it.written, it.reading, s.textSize, colorInt) }
    }

    Row(
        Modifier
            .fillMaxWidth()
            .background(bg, RoundedCornerShape(16.dp))
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.padding(end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                bitmap = img.bitmap.asImageBitmap(),
                contentDescription = d.kanji,
                modifier = Modifier.size(img.widthDp.dp, img.heightDp.dp)
            )
            if (c.info.isNotEmpty()) Text(c.info, color = textColor, fontSize = 11.sp)
        }
        Column(Modifier.weight(1f)) {
            if (c.meanings.isNotEmpty()) {
                Text(
                    c.meanings, color = textColor,
                    fontSize = (s.textSize + 2).sp, fontWeight = FontWeight.Bold
                )
            }
            if (c.on.isNotEmpty()) Text(c.on, color = textColor, fontSize = s.textSize.sp)
            if (c.kun.isNotEmpty()) Text(c.kun, color = textColor, fontSize = s.textSize.sp)
            c.words.forEachIndexed { i, w ->
                val wi = wordImages.getOrNull(i)
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 3.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    if (wi != null) {
                        Image(
                            bitmap = wi.bitmap.asImageBitmap(),
                            contentDescription = w.written,
                            modifier = Modifier.size(wi.widthDp.dp, wi.heightDp.dp)
                        )
                    }
                    if (w.gloss.isNotEmpty()) {
                        Text(
                            " - ${w.gloss}",
                            color = textColor,
                            fontSize = (s.textSize - 1).sp,
                            maxLines = 1,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
