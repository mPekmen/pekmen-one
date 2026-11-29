package net.pekmen.one.core.cloud.sync

import android.app.Application
import android.app.job.JobParameters
import android.os.Looper
import android.os.PersistableBundle
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.util.ReflectionHelpers
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = SyncJobServiceTest.SyncTestApplication::class)
class SyncJobServiceTest {

    @Test
    fun stoppingImmediateSyncLeavesPeriodicWorkAlone() {
        val app = ApplicationProvider.getApplicationContext<SyncTestApplication>()
        val controller = Robolectric.buildService(SyncJobService::class.java).create()
        val service = controller.get()
        val periodic = params(JobSchedulerSyncScheduler.PERIODIC_JOB_ID, "periodic")
        val immediate = params(JobSchedulerSyncScheduler.IMMEDIATE_JOB_ID, "immediate")
        try {
            assertTrue(service.onStartJob(periodic))
            assertTrue(service.onStartJob(immediate))
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(app.bothStarted.await(5, TimeUnit.SECONDS))

            assertTrue(service.onStopJob(immediate))
            assertTrue(app.immediateStopped.await(5, TimeUnit.SECONDS))
            assertEquals(1L, app.periodicStopped.count)

            assertTrue(service.onStopJob(periodic))
            assertTrue(app.periodicStopped.await(5, TimeUnit.SECONDS))
        } finally {
            controller.destroy()
        }
    }

    private fun params(id: Int, owner: String): JobParameters =
        Shadow.newInstanceOf(JobParameters::class.java).also {
            ReflectionHelpers.setField(it, "jobId", id)
            ReflectionHelpers.setField(it, "extras", PersistableBundle().apply {
                putString(JobSchedulerSyncScheduler.OWNER_KEY, owner)
            })
        }

    class SyncTestApplication : Application(), SyncTriggerProvider {
        val bothStarted = CountDownLatch(2)
        val immediateStopped = CountDownLatch(1)
        val periodicStopped = CountDownLatch(1)

        override suspend fun runSync(ownerUserId: String): Result<Int> {
            bothStarted.countDown()
            try {
                awaitCancellation()
            } finally {
                if (ownerUserId == "immediate") immediateStopped.countDown() else periodicStopped.countDown()
            }
        }
    }
}
