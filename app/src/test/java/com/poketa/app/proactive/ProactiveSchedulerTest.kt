package com.poketa.app.proactive

import android.app.Application
import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class ProactiveSchedulerTest {
    private lateinit var context: Context
    private lateinit var workManager: WorkManager

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        workManager = WorkManager.getInstance(context)
    }

    @After
    fun tearDown() {
        WorkManagerTestInitHelper.closeWorkDatabase()
    }

    private fun uniqueWorkInfos(): List<WorkInfo> =
        workManager.getWorkInfosForUniqueWork(InsightRefreshWorker.WORK_NAME)
            .get(5, TimeUnit.SECONDS)

    @Test
    fun schedule_enqueuesUniquePeriodicWorkWithExpectedConfiguration() {
        ProactiveScheduler.schedule(context)

        val infos = uniqueWorkInfos()
        assertEquals(1, infos.size)
        val info = infos.single()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertEquals(InsightRefreshWorker::class.java.name, info.workerClassName)
        assertEquals(TimeUnit.HOURS.toMillis(6), info.periodicityInfo?.repeatIntervalMillis)
        assertEquals(TimeUnit.HOURS.toMillis(6), info.periodicityInfo?.flexIntervalMillis)
        assertEquals(TimeUnit.MINUTES.toMillis(15), info.initialDelayMillis)
        assertFalse(info.constraints.requiresBatteryNotLow())
        assertFalse(info.constraints.requiresCharging())
        assertFalse(info.constraints.requiresDeviceIdle())
        assertEquals(NetworkType.NOT_REQUIRED, info.constraints.requiredNetworkType)
    }

    @Test
    fun schedule_keepsExistingWorkForSameUniqueName() {
        val existing = PeriodicWorkRequestBuilder<InsightRefreshWorker>(1, TimeUnit.HOURS)
            .build()
        workManager.enqueueUniquePeriodicWork(
            InsightRefreshWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            existing
        ).result.get()
        val before = uniqueWorkInfos().single()
        assertEquals(TimeUnit.HOURS.toMillis(1), before.periodicityInfo?.repeatIntervalMillis)
        assertEquals(0L, before.initialDelayMillis)

        ProactiveScheduler.schedule(context)

        val after = uniqueWorkInfos()
        assertEquals(1, after.size)
        assertEquals(before.id, after.single().id)
        assertEquals(TimeUnit.HOURS.toMillis(1), after.single().periodicityInfo?.repeatIntervalMillis)
        assertEquals(0L, after.single().initialDelayMillis)
    }
}
