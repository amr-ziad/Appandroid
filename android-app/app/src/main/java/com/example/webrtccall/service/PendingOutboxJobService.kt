package com.example.webrtccall.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.webrtccall.data.CallStorage
import com.example.webrtccall.data.WaslLocalDatabase

/**
 * Reliable OS-managed background JobService (zero external dependencies) that wakes up
 * automatically when network connectivity returns—even after the app was closed or rebooted—
 * to flush any queued messages in SQLite `pending_outbox`.
 */
class PendingOutboxJobService : JobService() {

    override fun onStartJob(params: JobParameters?): Boolean {
        val pending = runCatching { WaslLocalDatabase.getInstance(applicationContext).loadAllOutbox() }
            .getOrDefault(emptyList())
        if (pending.isEmpty()) {
            Log.d(TAG, "No pending outbox items; finishing job")
            return false
        }
        val storage = CallStorage(applicationContext)
        if (!storage.isLoggedIn()) return false

        Log.d(TAG, "Network available with ${pending.size} pending outbox messages — ensuring connection")
        runCatching {
            AppConnectionManager.ensureConnected(applicationContext)
            CallBackgroundService.start(applicationContext)
        }
        // Finish immediately; AppConnectionManager.flushPendingOutbox() handles delivery on socket connect
        jobFinished(params, false)
        return false
    }

    override fun onStopJob(params: JobParameters?): Boolean {
        // Reschedule if stopped prematurely while outbox still has items
        val hasPending = runCatching { WaslLocalDatabase.getInstance(applicationContext).loadAllOutbox().isNotEmpty() }
            .getOrDefault(false)
        return hasPending
    }

    companion object {
        private const val TAG = "PendingOutboxJob"
        private const val JOB_ID = 42091

        fun schedule(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                val component = ComponentName(context.applicationContext, PendingOutboxJobService::class.java)
                val info = JobInfo.Builder(JOB_ID, component)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .setBackoffCriteria(15_000L, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                    .build()
                scheduler.schedule(info)
                Log.d(TAG, "Scheduled PendingOutboxJobService")
            }.onFailure {
                Log.w(TAG, "Failed to schedule outbox job", it)
            }
        }

        fun cancel(context: Context) {
            runCatching {
                val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
                scheduler.cancel(JOB_ID)
            }
        }
    }
}
