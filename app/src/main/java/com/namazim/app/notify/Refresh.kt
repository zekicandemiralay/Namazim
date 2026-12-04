package com.namazim.app.notify

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.namazim.app.app
import com.namazim.app.wallpaper.Wallpapers
import com.namazim.app.widget.Widgets
import java.util.concurrent.TimeUnit

/** Brings everything outside the app up to date: weather, widgets, wallpaper, alarms. */
class RefreshWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
    override fun doWork(): Result {
        val context = applicationContext
        val app = context.app
        // Without a network this fails quietly and the cached forecast is used.
        app.weather.refreshBlocking(app.settings.value.place)
        Scheduler.schedule(context)
        Widgets.updateAll(context)
        Wallpapers.update(context)
        return Result.success()
    }

    companion object {
        fun ensurePeriodic(context: Context) {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "periodic",
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RefreshWorker>(30, TimeUnit.MINUTES).build(),
            )
        }

        fun runNow(context: Context) {
            WorkManager.getInstance(context).enqueueUniqueWork(
                "now",
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<RefreshWorker>().build(),
            )
        }
    }
}
