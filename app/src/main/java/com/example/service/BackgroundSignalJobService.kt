package com.example.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

private const val BG_TAG = "SignalFxBgMonitor"

object BackgroundMonitorScheduler {
  private const val JOB_ID = 4201

  fun syncSchedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
    val scheduler = context.getSystemService(Context.JOB_SCHEDULER_SERVICE) as? JobScheduler ?: return
    if (!enabled) {
      scheduler.cancel(JOB_ID)
      return
    }

    // Android JobScheduler requires at least 15 minutes for periodic jobs
    val safeMinutes = intervalMinutes.coerceAtLeast(15)
    val intervalMs = safeMinutes * 60_000L
    val component = ComponentName(context.applicationContext, BackgroundSignalJobService::class.java)

    val existing = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
    if (existing != null && existing.intervalMillis == intervalMs && existing.isPersisted) {
      return
    }

    val jobInfo =
      JobInfo.Builder(JOB_ID, component)
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        .setPeriodic(intervalMs)
        .setPersisted(true)
        .build()

    val result = scheduler.schedule(jobInfo)
    Log.d(BG_TAG, "Scheduled background signal monitor every ${safeMinutes}m -> result=$result")
  }
}

/**
 * Battery-friendly periodic background signal scanner via Android JobScheduler (backup & post-reboot).
 */
class BackgroundSignalJobService : JobService() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var runningJob: Job? = null

  override fun onStartJob(params: JobParameters?): Boolean {
    runningJob?.cancel()
    runningJob =
      scope.launch {
        try {
          BackgroundSignalScanner.scanAllPairs(applicationContext, sourceTag = "Latar Belakang")
        } catch (e: Exception) {
          Log.e(BG_TAG, "Background scan failed", e)
        } finally {
          jobFinished(params, false)
        }
      }
    return true
  }

  override fun onStopJob(params: JobParameters?): Boolean {
    runningJob?.cancel()
    return true
  }

  override fun onDestroy() {
    scope.cancel()
    super.onDestroy()
  }
}
