package com.poketa.app.proactive

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.poketa.app.PoketaApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

class InsightRefreshWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        return try {
            val container = (applicationContext as PoketaApplication).container
            container.insightService.refresh()
            container.preferences.setLastInsightScanEpochMillis(System.currentTimeMillis())
            container.proactiveNotifier.dispatchPendingInsights()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (t: Throwable) {
            Result.retry()
        }
    }

    companion object {
        const val WORK_NAME = "poketa_insight_refresh"
    }
}

object ProactiveScheduler {
    fun schedule(context: Context) {
        val request = PeriodicWorkRequestBuilder<InsightRefreshWorker>(6, TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(false).build())
            .setInitialDelay(15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            InsightRefreshWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
