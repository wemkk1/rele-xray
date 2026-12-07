package com.veyro.vpn.sync

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.veyro.vpn.VeyroApplication
import com.veyro.vpn.domain.model.Subscription
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

object SubscriptionSyncScheduler {
    private const val JOB_ID = 4107

    fun schedule(context: Context, subscriptions: List<Subscription>) {
        val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler
            ?: return

        val minHours = subscriptions
            .asSequence()
            .filter { !it.isLocal && it.backgroundUpdateEnabled }
            .map { it.effectiveUpdateIntervalHours }
            .minOrNull()

        if (minHours == null) {
            scheduler.cancel(JOB_ID)
            return
        }

        val intervalMs = (minHours * 3_600_000L).coerceAtLeast(JobInfo.getMinPeriodMillis())
        val existing = scheduler.getPendingJob(JOB_ID)
        if (existing != null && existing.intervalMillis == intervalMs) {
            return
        }

        val job = JobInfo.Builder(
            JOB_ID,
            ComponentName(context, SubscriptionSyncJobService::class.java)
        )
            .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(intervalMs)
            .build()

        scheduler.schedule(job)
    }
}

class SubscriptionSyncJobService : JobService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var runningJob: Job? = null

    override fun onStartJob(params: JobParameters?): Boolean {
        val app = applicationContext as? VeyroApplication ?: return false
        runningJob = serviceScope.launch {
            runCatching {
                if (app.protectedStorageReady.await()) app.repository.refreshDueBackgroundSubscriptions()
            }
            jobFinished(params, false)
        }
        return true
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        runningJob?.cancel()
        return true
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
