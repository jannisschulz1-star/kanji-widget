package com.example.kanjiwidget

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.encodeToString
import java.time.LocalDate
import java.time.LocalDateTime

/** Warum ein neues Kanji gewählt wird. */
enum class Advance {
    DUE,     // ein neues Zeitfenster hat begonnen
    LEVELS,  // JLPT-Auswahl geändert: das aktuelle Kanji nur ersetzen, wenn es nicht mehr passt
    NEXT     // Knopf »nächstes Kanji«
}

private val updateLock = Mutex()

private class Pool(val kanji: List<String>, val levelOf: Map<String, String>)

private class Candidates(val list: List<String>, val roundDone: Boolean)

/** Alle Kanji der gewählten JLPT-Level (aus der gespeicherten Liste, ohne Internet). */
private suspend fun buildPool(context: Context, levels: Set<String>): Pool {
    val index = JlptIndex.ensure(context)
    val levelOf = HashMap<String, String>()
    index.forEach { (level, list) -> list.forEach { levelOf[it] = level } }
    val all = index.values.flatten()
    val pool = if (levels.containsAll(ALL_LEVELS)) {
        all
    } else {
        all.filter { (levelOf[it] ?: "0") in levels }.ifEmpty { all }
    }
    return Pool(pool, levelOf)
}

/** Schon gezeigte Kanji der laufenden Runde. Beim ersten Mal aus dem Verlauf übernommen. */
private fun seenBase(prefs: Preferences, current: String?): Set<String> =
    prefs[Keys.seen] ?: (prefs.history().map { it.kanji } + listOfNotNull(current)).toSet()

/**
 * Kandidaten für das nächste Kanji: nur solche, die in dieser Runde noch nicht dran waren.
 * Sind alle durch, beginnt eine neue Runde (roundDone = true).
 */
private fun candidates(pool: Pool, seen: Set<String>, current: String?): Candidates {
    val unseen = pool.kanji.filter { it !in seen && it != current }
    if (unseen.isNotEmpty()) return Candidates(unseen, false)
    val fresh = pool.kanji.filter { it != current }.ifEmpty { pool.kanji }
    return Candidates(fresh, true)
}

/** Übernimmt das Kanji ins Widget, in den Verlauf und in die Liste der gezeigten Kanji. */
private suspend fun commit(context: Context, data: CachedKanji, roundDone: Boolean) {
    val shown = data.copy(
        shownAt = System.currentTimeMillis(),
        date = LocalDate.now().toString()
    )
    context.settingsStore.edit { p ->
        val base = p[Keys.seen]
            ?: (p.history().map { it.kanji } + listOfNotNull(p.cachedKanji()?.kanji)).toSet()
        p[Keys.seen] = if (roundDone) setOf(shown.kanji) else base + shown.kanji
        p[Keys.cache] = cacheJson.encodeToString(shown)
        p[Keys.history] = cacheJson.encodeToString(p.history().withFront(shown))
        if (p.prefetched()?.kanji == shown.kanji) p.remove(Keys.prefetch)
    }
}

/**
 * Wählt das nächste Kanji und zeigt es im Widget.
 * Ein Kanji kommt erst wieder, wenn alle Kanji der gewählten Level einmal dran waren.
 * Ist ein Kanji im Voraus geladen (Vorrat), geht das ohne Internet und sofort.
 * allowNetwork = false: nur den Vorrat nutzen; false wird zurückgegeben, wenn keiner da ist.
 */
suspend fun advanceKanji(context: Context, mode: Advance, allowNetwork: Boolean = true): Boolean {
    val changed = updateLock.withLock {
        val prefs = context.settingsStore.data.first()
        val cache = prefs.cachedKanji()
        val upToDate = cache != null &&
            cache.shownAt >= slotStartMillis(LocalDateTime.now(), prefs.toSettings())
        if (mode == Advance.DUE && upToDate) return@withLock false

        val pool = buildPool(context, prefs.levels())
        if (mode == Advance.LEVELS && cache != null && cache.kanji in pool.kanji) {
            return@withLock false
        }

        val current = cache?.kanji
        val cand = candidates(pool, seenBase(prefs, current), current)
        val pre = prefs.prefetched()
        val data = when {
            pre != null && pre.kanji in cand.list -> pre
            allowNetwork -> {
                val k = cand.list.random()
                KanjiRepository.load(k, jlptName(pool.levelOf[k] ?: "0"))
            }
            else -> return@withLock false
        }
        commit(context, data, cand.roundDone)
        true
    }
    if (changed) KanjiWidget().updateAll(context)
    return changed
}

/** Lädt das übernächste Kanji im Voraus, damit »Weiter« sofort reagiert. */
suspend fun prefetchKanji(context: Context) {
    val prefs = context.settingsStore.data.first()
    val pool = buildPool(context, prefs.levels())
    val current = prefs.cachedKanji()?.kanji
    val cand = candidates(pool, seenBase(prefs, current), current)
    val existing = prefs.prefetched()
    if (existing != null && existing.kanji in cand.list) return

    val k = cand.list.random()
    val data = KanjiRepository.load(k, jlptName(pool.levelOf[k] ?: "0"))
    context.settingsStore.edit { it[Keys.prefetch] = cacheJson.encodeToString(data) }
}
