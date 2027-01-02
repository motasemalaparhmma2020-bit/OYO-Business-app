package com.oyoplast.myoyobusinessapp

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import com.oyoplast.myoyobusinessapp.ui.runAndroidBackgroundOutbox
import kotlinx.coroutines.*

/**
 * Sends queued vouchers/invoices while the app is closed.
 * JobScheduler wakes this up when a network is available; the queue lives in `docs.outbox`
 * and every item keeps its UUID, so a retry can never duplicate a document on the server.
 * Skipped while an activity is open: the in-app loop owns the queue then.
 */
class OyoOutboxJobService : JobService() {
    companion object {
        private const val JOB_ID = 41972
        private var activityCount = 0
        private var running: Job? = null

        fun activityOpened() { activityCount++; running?.cancel() }

        fun activityClosed() { activityCount = (activityCount - 1).coerceAtLeast(0) }

        fun schedule(context: Context) {
            val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as JobScheduler
            if (scheduler.allPendingJobs.none { it.id == JOB_ID }) {
                scheduler.schedule(
                    JobInfo.Builder(JOB_ID, ComponentName(context, OyoOutboxJobService::class.java))
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setPeriodic(15 * 60 * 1000L)
                        .build()
                )
            }
        }
    }

    private var stopped = false
    private var job: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        if (activityCount > 0 || running?.isActive == true) return false
        stopped = false
        val task = CoroutineScope(Dispatchers.Main).launch(start = CoroutineStart.LAZY) {
            var retry = false
            try {
                runAndroidBackgroundOutbox(applicationContext)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                retry = true
            } finally {
                if (running === job) running = null
                job = null
                if (!stopped) jobFinished(params, retry)
            }
        }
        job = task
        running = task
        task.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        stopped = true
        job?.cancel()
        return true
    }
}
