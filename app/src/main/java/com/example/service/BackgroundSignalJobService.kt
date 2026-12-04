package com.example.service

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.util.Log
import com.example.data.CooldownStore
import com.example.data.PreferencesRepository
import com.example.data.SignalHistoryDatabase
import com.example.data.SignalHistoryEntity
import com.example.data.SignalHistoryRepository
import com.example.model.DataSourceMode
import com.example.model.ForexPair
import com.example.model.SignalDirection
import com.example.model.TradingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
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

    val safeMinutes = intervalMinutes.coerceAtLeast(15)
    val intervalMs = safeMinutes * 60_000L
    val component = ComponentName(context.applicationContext, BackgroundSignalJobService::class.java)

    val existing = scheduler.allPendingJobs.firstOrNull { it.id == JOB_ID }
    if (existing != null && existing.intervalMillis == intervalMs) {
      return
    }

    val jobInfo =
      JobInfo.Builder(JOB_ID, component)
        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
        .setPeriodic(intervalMs)
        .setPersisted(false)
        .build()

    val result = scheduler.schedule(jobInfo)
    Log.d(BG_TAG, "Scheduled background signal monitor every ${safeMinutes}m -> result=$result")
  }
}

/**
 * Battery-friendly periodic background signal scanner via Android JobScheduler.
 * Complies with Google Play background execution policies (no unnecessary Foreground Service).
 */
class BackgroundSignalJobService : JobService() {

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var runningJob: Job? = null

  override fun onStartJob(params: JobParameters?): Boolean {
    runningJob?.cancel()
    runningJob =
      scope.launch {
        try {
          scanAllPairsInBackground()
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

  private suspend fun scanAllPairsInBackground() {
    val appCtx = applicationContext
    val prefsRepo = PreferencesRepository(appCtx)
    val settings = prefsRepo.settingsFlow.first()
    if (!settings.backgroundMonitoringEnabled || !settings.notificationsEnabled) return
    if (settings.dataSourceMode == DataSourceMode.SIMULATION) return

    val notificationService = SignalNotificationService(appCtx)
    if (!notificationService.hasNotificationPermission()) return

    val marketDataService = MarketDataService()
    val newsService = EconomicNewsService()
    val cooldownStore = CooldownStore(appCtx)
    val historyRepo =
      SignalHistoryRepository(SignalHistoryDatabase.getInstance(appCtx).signalHistoryDao())

    val now = System.currentTimeMillis()
    val newsEvents =
      if (settings.enforceNewsFilter) {
        when (val state = newsService.fetchHighImpactEvents(nowMillis = now)) {
          is NewsFeedState.Loaded -> state.highImpactEvents
          else -> emptyList()
        }
      } else {
        emptyList()
      }

    val timeframeLabel =
      if (settings.tradingMode == TradingMode.TRENDING) {
        settings.trendingTimeframe.label
      } else {
        "M5"
      }

    for ((idx, pair) in ForexPair.entries.withIndex()) {
      if (idx > 0) {
        val gap = if (settings.dataSourceMode == DataSourceMode.TWELVE_DATA_API) 350L else 120L
        delay(gap)
      }

      val result =
        marketDataService.fetchCandles(
          pair = pair,
          mode = settings.tradingMode,
          trendingTimeframe = settings.trendingTimeframe,
          sourceMode = settings.dataSourceMode,
          apiKey = settings.twelveDataApiKey,
          simulationScenario = settings.simulationScenario,
          tickSeed = 1,
        )

      if (result !is MarketDataResult.Success) continue

      val cooldownRem =
        cooldownStore.getRemainingSeconds(
          pair = pair,
          mode = settings.tradingMode,
          scalpingCooldownMinutes = settings.scalpingCooldownMinutes,
          nowMillis = now,
        )

      val activeNews =
        if (settings.enforceNewsFilter) {
          EconomicNewsService.findActiveDangerNews(pair, newsEvents, now)
        } else {
          null
        }

      val analysis =
        TechnicalIndicators.analyzePair(
          pair = pair,
          mode = settings.tradingMode,
          timeframeLabel = timeframeLabel,
          candlesInput = result.candles,
          sourceLabel = result.sourceLabel,
          enforceWibSessionFilter = settings.enforceWibSessionFilter,
          cooldownRemainingSeconds = cooldownRem,
          exnessAccountType = settings.exnessAccountType,
          isFuturesFallback = result.isFuturesFallback,
          activeDangerNews = activeNews,
          nowMillis = now,
        )

      if (
        (analysis.direction == SignalDirection.BUY ||
          analysis.direction == SignalDirection.SELL) &&
          cooldownRem == 0L
      ) {
        cooldownStore.recordTriggered(pair, settings.tradingMode, now)
        notificationService.sendSignalNotification(analysis)

        val strength =
          if (analysis.direction == SignalDirection.BUY) {
            analysis.buyStrengthPercent
          } else {
            analysis.sellStrengthPercent
          }

        historyRepo.recordSignal(
          SignalHistoryEntity(
            timestampMillis = now,
            pairSymbol = pair.symbol,
            modeTitle = settings.tradingMode.title,
            timeframeLabel = analysis.timeframeLabel,
            directionLabel = analysis.direction.label,
            entryPriceFormatted = pair.formatPrice(analysis.entryPrice),
            stopLossFormatted = pair.formatPrice(analysis.stopLoss),
            takeProfitFormatted = pair.formatPrice(analysis.takeProfit),
            strengthPercent = strength,
            reason = analysis.reason,
            sourceLabel = "${analysis.sourceLabel} • Latar Belakang",
          )
        )
      }
    }
  }
}
