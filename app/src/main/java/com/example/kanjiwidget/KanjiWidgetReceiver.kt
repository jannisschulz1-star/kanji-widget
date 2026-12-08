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
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private val networkConstraint = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .build()

/**
 * Einmalige Aktualisierung.
 * force = true: auch laden, wenn das Kanji von heute schon da ist.
 * random = true: zufälliges neues Kanji statt dem Kanji des Tages.
 */
fun enqueueKanjiUpdate(context: Context, force: Boolean, random: Boolean = false) {
    val request = OneTimeWorkRequestBuilder<KanjiWorker>()
        .setConstraints(networkConstraint)
        .setInputData(workDataOf("force" to force, "random" to random))
        .build()
    WorkManager.getInstance(context)
        .enqueueUniqueWork("kanji_now", ExistingWorkPolicy.REPLACE, request)
}

/** Baut (falls noch nicht vorhanden) die JLPT-Liste im Hintergrund auf. */
fun enqueueIndexBuild(context: Context) {
    val request = OneTimeWorkRequestBuilder<KanjiIndexWorker>()
        .setConstraints(networkConstraint)
        .build()
    WorkManager.getInstance(context)
        .enqueueUniqueWork("jlpt_index", ExistingWorkPolicy.KEEP, request)
}

/** Prüft alle 3 Stunden, ob es ein neues Kanji für den heutigen Tag gibt. */
fun scheduleKanjiUpdates(context: Context) {
    val request = PeriodicWorkRequestBuilder<KanjiWorker>(3, TimeUnit.HOURS)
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
        val prefs = applicationContext.settingsStore.data.first()
        val upToDate = prefs.cachedKanji()?.date == LocalDate.now().toString()
        if (force || !upToDate) {
            updateKanjiWidget(applicationContext, random)
        }
        Result.success()
    } catch (e: Exception) {
        Result.retry()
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
