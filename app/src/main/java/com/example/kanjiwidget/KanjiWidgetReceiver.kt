package com.example.kanjiwidget

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

private val networkConstraint = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .build()

/**
 * Einmalige Aktualisierung.
 * random = true: nächstes Kanji (Knopf), force = true ohne random: JLPT-Auswahl wurde geändert,
 * beides false: nur wechseln, wenn ein neues Zeitfenster begonnen hat.
 */
fun enqueueKanjiUpdate(context: Context, force: Boolean, random: Boolean = false) {
    val request = OneTimeWorkRequestBuilder<KanjiWorker>()
        .setConstraints(networkConstraint)
        .setInputData(workDataOf("force" to force, "random" to random))
        .build()
    WorkManager.getInstance(context)
        .enqueueUniqueWork("kanji_now", ExistingWorkPolicy.REPLACE, request)
}

/** Lädt das nächste Kanji im Hintergrund vor, damit der »Weiter«-Knopf sofort reagiert. */
fun enqueuePrefetch(context: Context) {
    val request = OneTimeWorkRequestBuilder<KanjiPrefetchWorker>()
        .setConstraints(networkConstraint)
        .build()
    WorkManager.getInstance(context)
        .enqueueUniqueWork("kanji_prefetch", ExistingWorkPolicy.KEEP, request)
}

/** Baut (falls noch nicht vorhanden) die JLPT-Liste im Hintergrund auf. */
fun enqueueIndexBuild(context: Context) {
    val request = OneTimeWorkRequestBuilder<KanjiIndexWorker>()
        .setConstraints(networkConstraint)
        .build()
    WorkManager.getInstance(context)
        .enqueueUniqueWork("jlpt_index", ExistingWorkPolicy.KEEP, request)
}

/** Prüft alle 30 Minuten, ob ein neues Kanji-Zeitfenster begonnen hat. */
fun scheduleKanjiUpdates(context: Context) {
    val request = PeriodicWorkRequestBuilder<KanjiWorker>(30, TimeUnit.MINUTES)
        .setConstraints(networkConstraint)
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        "daily_kanji", ExistingPeriodicWorkPolicy.UPDATE, request
    )
}

class KanjiWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = KanjiWidget()

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        scheduleKanjiUpdates(context)
    }

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        super.onUpdate(context, appWidgetManager, appWidgetIds)
        enqueueKanjiUpdate(context, force = false)
    }
}

class KanjiWorker(ctx: Context, params: WorkerParameters) :
    CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = try {
        val force = inputData.getBoolean("force", false)
        val random = inputData.getBoolean("random", false)
        val mode = when {
            random -> Advance.NEXT
            force -> Advance.LEVELS
            else -> Advance.DUE
        }
        advanceKanji(applicationContext, mode)
        // Vorrat für den nächsten Tipp auf »Weiter« auffüllen (Fehler hier sind unkritisch)
        runCatching { prefetchKanji(applicationContext) }
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}

class KanjiPrefetchWorker(ctx: Context, params: WorkerParameters) :
    CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = try {
        prefetchKanji(applicationContext)
        Result.success()
    } catch (e: Exception) {
        if (runAttemptCount >= 3) Result.failure() else Result.retry()
    }
}

class KanjiIndexWorker(ctx: Context, params: WorkerParameters) :
    CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result = try {
        JlptIndex.ensure(applicationContext)
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
