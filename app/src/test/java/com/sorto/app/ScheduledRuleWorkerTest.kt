package com.sorto.app

import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import com.sorto.app.worker.ScheduledRuleWorker
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SortoApplication::class)
class ScheduledRuleWorkerTest {

    private lateinit var app: SortoApplication

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder()
            .setMinimumLoggingLevel(Log.DEBUG)
            .setExecutor(SynchronousExecutor())
            .build()
        WorkManagerTestInitHelper.initializeTestWorkManager(app, config)
    }

    @Test
    fun `syncSchedule enqueues battery-safe weekly work and cancels cleanly`() {
        val workManager = WorkManager.getInstance(app)

        ScheduledRuleWorker.syncSchedule(app, enabled = true)
        val enqueued = workManager.getWorkInfosForUniqueWork("sorto_weekly_rules").get()
        assertEquals(1, enqueued.size)
        assertEquals(WorkInfo.State.ENQUEUED, enqueued.single().state)
        assertTrue(enqueued.single().constraints.requiresBatteryNotLow())

        ScheduledRuleWorker.syncSchedule(app, enabled = false)
        val afterCancel = workManager.getWorkInfosForUniqueWork("sorto_weekly_rules").get()
        assertTrue(afterCancel.all { it.state == WorkInfo.State.CANCELLED })
    }

    @Test
    fun `worker returns success safely when schedule disabled or storage unavailable`() = runTest {
        val worker = TestListenableWorkerBuilder<ScheduledRuleWorker>(app).build()
        val result = worker.doWork()
        assertEquals(ListenableWorker.Result.success(), result)
    }
}
