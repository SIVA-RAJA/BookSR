package com.sivaraja.books.service

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

class WeeklyLibraryScanWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val service = BackupRestoreService(applicationContext)
            val savedFolder = BackgroundScanService.getSavedFolderPath(applicationContext)
            val scanFolder = when {
                !savedFolder.isNullOrEmpty() -> savedFolder
                java.io.File(BackupRestoreService.DEFAULT_LIBRARY_FOLDER).isDirectory ->
                    BackupRestoreService.DEFAULT_LIBRARY_FOLDER
                else -> null
            }

            if (!scanFolder.isNullOrEmpty()) {
                runCatching { service.scanLibraryFolder(scanFolder) }
            }

            // Always run weekly backup so reading progress, streaks, and favorites stay backed up
            runCatching { service.backup() }
            Result.success()
        } catch (_: Exception) {
            Result.success()
        }
    }
}

object BackgroundScanService {
    private const val PREFS_NAME = "booksr_prefs"
    private const val KEY_FOLDER_PATH = "library_folder_path"
    private const val WEEKLY_SCAN_WORK = "weekly_library_scan"

    fun saveFolderPath(context: Context, path: String) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_FOLDER_PATH, path)
            .apply()
    }

    fun getSavedFolderPath(context: Context): String? {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_FOLDER_PATH, null)
    }

    fun ensureWeeklyScheduled(context: Context) {
        val delayMillis = delayUntilNextSundayMidnightMillis()
        val request = PeriodicWorkRequestBuilder<WeeklyLibraryScanWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WEEKLY_SCAN_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun scheduleWeeklyScan(context: Context, folderPath: String) {
        saveFolderPath(context, folderPath)
        val delayMillis = delayUntilNextSundayMidnightMillis()

        val request = PeriodicWorkRequestBuilder<WeeklyLibraryScanWorker>(7, TimeUnit.DAYS)
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
                    .build()
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            WEEKLY_SCAN_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    private fun delayUntilNextSundayMidnightMillis(): Long {
        val now = LocalDateTime.now()
        val nextSunday = now.toLocalDate()
            .with(TemporalAdjusters.next(DayOfWeek.SUNDAY))
            .atStartOfDay()
        return Duration.between(now, nextSunday).toMillis().coerceAtLeast(0L)
    }
}
