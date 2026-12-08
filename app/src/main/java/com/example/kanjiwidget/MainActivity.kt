package com.example.kanjiwidget

import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import kotlinx.coroutines.launch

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

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs: Preferences by remember { context.settingsStore.data }
        .collectAsState(initial = emptyPreferences())
    val s = prefs.toSettings()
    val cache = prefs.cachedKanji()
    val levels = prefs.levels()
    val index = prefs.jlptIndex()

    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "?"
    }

    fun <T> save(key: Preferences.Key<T>, value: T) {
        scope.launch { context.saveSetting(key, value) }
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Ganz oben: neues, zufälliges Kanji
        Button(
            onClick = {
                Toast.makeText(
                    context,
                    "Neues Kanji wird geladen (Internet nötig) ...",
                    Toast.LENGTH_SHORT
                ).show()
                enqueueKanjiUpdate(context, force = true, random = true)
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Neues Kanji") }

        Preview(cache, s)

        Section("Kanji aus welchen JLPT-Leveln?")
        LEVEL_LABELS.forEach { (key, label) ->
            val count = index?.get(key)?.size
            val text = if (count != null) "$label  ($count Kanji)" else label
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
        Text(
            if (index == null) {
                "Die JLPT-Daten (ca. 1 MB) werden einmalig geladen, Internet nötig. " +
                    "Danach wirkt die Auswahl sofort."
            } else {
                "JLPT-Stufen nach Jonathan Waller (neue Skala, N3 und N2 getrennt). " +
                    "\"Ohne JLPT-Level\" sind Kanji, die in keiner Stufe stehen."
            },
            style = MaterialTheme.typography.bodySmall
        )

        Section("Allgemeine Infos")
        SwitchRow("JLPT-Level anzeigen", s.showJlpt) { save(Keys.showJlpt, it) }
        SwitchRow("Strichzahl anzeigen", s.showStrokes) { save(Keys.showStrokes, it) }
        SwitchRow("Schulstufe anzeigen", s.showGrade) { save(Keys.showGrade, it) }
        SwitchRow("Bedeutungen anzeigen", s.showMeanings) { save(Keys.showMeanings, it) }
        if (s.showMeanings) {
            SliderRow("Anzahl Bedeutungen", s.meaningCount, 1..5) { save(Keys.meaningCount, it) }
        }

        Section("Aussprache")
        SwitchRow("On-Lesung (音:)", s.showOn) { save(Keys.showOn, it) }
        SwitchRow("Kun-Lesung (訓:)", s.showKun) { save(Keys.showKun, it) }

        Section("Vokabeln")
        SwitchRow("Vokabeln anzeigen", s.showWords) { save(Keys.showWords, it) }
        if (s.showWords) {
            SliderRow("Anzahl Vokabeln", s.wordCount, 1..5) { save(Keys.wordCount, it) }
            SwitchRow("Furigana über den Wörtern", s.showWordReading) {
                save(Keys.showWordReading, it)
            }
            SwitchRow("Bedeutung der Vokabel", s.showWordMeaning) {
                save(Keys.showWordMeaning, it)
            }
        }

        Section("Aussehen")
        SliderRow("Kanji-Größe", s.kanjiSize, 32..80) { save(Keys.kanjiSize, it) }
        SliderRow("Textgröße", s.textSize, 9..16) { save(Keys.textSize, it) }
        SliderRow("Hintergrund-Deckkraft", s.bgOpacity, 0..100, unit = " %") {
            save(Keys.bgOpacity, it)
        }
        SwitchRow("Dunkle Schrift (für hellen Hintergrund)", s.darkText) { save(Keys.darkText, it) }

        Section("Widget platzieren")
        Text(
            "Homescreen: Freie Fläche lange drücken, Widgets, Kanji Widget.\n\n" +
                "Sperrbildschirm: Ob und wie Widgets dort erscheinen, entscheidet dein Handy " +
                "(Hersteller und Android-Version). Suche in den Einstellungen nach " +
                "\"Sperrbildschirm\" und schau, ob es dort eine Widget-Option gibt. " +
                "Bei kleiner Fläche zeigt das Widget nur eine kompakte Version.\n\n" +
                "Ein Tipp auf das Widget öffnet das Kanji auf jisho.org.",
            style = MaterialTheme.typography.bodyMedium
        )

        Spacer(Modifier.height(8.dp))
        HorizontalDivider()
        Text(
            "Version $version",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.fillMaxWidth()
        )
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
            steps = if (span <= 20) span - 1 else 0,
            onValueChangeFinished = { onDone(local.toInt()) }
        )
    }
}

/** Vorschau, die das Widget nachbildet. */
@Composable
private fun Preview(d: CachedKanji?, s: WidgetSettings) {
    val textColor = if (s.darkText) Color.Black else Color.White
    val bg = (if (s.darkText) Color.White else Color.Black).copy(alpha = s.bgOpacity / 100f)
    val furiganaSize = (s.textSize - 4).coerceAtLeast(7)

    Box(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp))
            .padding(8.dp)
    ) {
        if (d == null) {
            Text(
                "Noch kein Kanji geladen. Internet an und \"Neues Kanji\" tippen.",
                Modifier.padding(8.dp)
            )
            return@Box
        }
        val c = buildContent(d, s)
        Row(
            Modifier
                .fillMaxWidth()
                .background(bg, RoundedCornerShape(16.dp))
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.padding(end = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(c.kanji, color = textColor, fontSize = s.kanjiSize.sp)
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
                c.words.forEach { w ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (w.reading.isNotEmpty()) {
                                Text(w.reading, color = textColor, fontSize = furiganaSize.sp)
                            }
                            Text(w.written, color = textColor, fontSize = s.textSize.sp)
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
}
