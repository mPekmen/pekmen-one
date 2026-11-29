package net.pekmen.one.core.cloud.sync

import android.app.job.JobParameters
import android.app.job.JobService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Implemented by PekmenApplication when cloud sync is enabled.
 */
interface SyncTriggerProvider {
    suspend fun runSync(ownerUserId: String): Result<Int>
}

/**
 * Native Android JobScheduler service executing outbox push + delta pull on network availability.
 * Registered in AndroidManifest.xml with android:permission="android.permission.BIND_JOB_SERVICE"
 * and android:exported="false" only when cloud builds are enabled.
 */
class SyncJobService : JobService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val activeJobs = mutableMapOf<Int, Job>()

    override fun onStartJob(params: JobParameters?): Boolean {
        val provider = applicationContext as? SyncTriggerProvider ?: return false
        val owner = params?.extras?.getString(JobSchedulerSyncScheduler.OWNER_KEY) ?: return false
        val jobId = params.jobId
        activeJobs.remove(jobId)?.cancel()
        activeJobs[jobId] = serviceScope.launch {
            val shouldReschedule = try {
                withContext(Dispatchers.IO) { provider.runSync(owner).isFailure }
            } catch (_: CancellationException) {
                ensureActive()
                true
            } catch (_: Exception) {
                true
            }
            if (activeJobs[jobId] === coroutineContext.job) {
                activeJobs.remove(jobId)
                jobFinished(params, shouldReschedule)
            }
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        val jobId = params?.jobId ?: return false
        activeJobs.remove(jobId)?.cancel()
        return true
    }

    override fun onDestroy() {
        activeJobs.clear()
        serviceScope.cancel()
        super.onDestroy()
    }
}
