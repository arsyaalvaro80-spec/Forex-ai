package com.example.service

import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.CooldownStore
import com.example.data.PreferencesRepository
import com.example.data.SignalHistoryDatabase
import com.example.data.SignalHistoryEntity
import com.example.data.SignalHistoryRepository
import com.example.model.DataSourceMode
import com.example.model.ForexPair
import com.example.model.SignalDirection
import com.example.model.TradingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private const val FGS_TAG = "SignalFxFgMonitor"

object BackgroundSignalScanner {
  suspend fun scanAllPairs(appCtx: Context, sourceTag: String): Int {
    val prefsRepo = PreferencesRepository(appCtx)
    val settings = prefsRepo.settingsFlow.first()
    if (!settings.backgroundMonitoringEnabled || !settings.notificationsEnabled) return 0
    if (settings.dataSourceMode == DataSourceMode.SIMULATION) return 0

    val notificationService = SignalNotificationService(appCtx)
    if (!notificationService.hasNotificationPermission()) return 0

    val now = System.currentTimeMillis()
    if (TechnicalIndicators.isForexMarketWeekendClosed(now)) {
      return 0
    }

    val marketDataService = MarketDataService()
    val newsService = EconomicNewsService()
    val cooldownStore = CooldownStore(appCtx)
    val historyRepo =
      SignalHistoryRepository(SignalHistoryDatabase.getInstance(appCtx).signalHistoryDao())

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

    var triggeredCount = 0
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
        triggeredCount += 1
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
            sourceLabel = "${analysis.sourceLabel} • $sourceTag",
          )
        )
      }
    }
    return triggeredCount
  }
}

object SignalMonitorController {
  fun sync(
    context: Context,
    backgroundEnabled: Boolean,
    notificationsEnabled: Boolean,
    dataSourceMode: DataSourceMode,
    intervalMinutes: Int,
    hasNotificationPermission: Boolean,
    isAppInForeground: Boolean,
  ) {
    val active =
      backgroundEnabled &&
        notificationsEnabled &&
        dataSourceMode != DataSourceMode.SIMULATION &&
        hasNotificationPermission

    BackgroundMonitorScheduler.syncSchedule(
      context = context,
      enabled = active,
      intervalMinutes = intervalMinutes,
    )

    val serviceIntent = Intent(context.applicationContext, SignalForegroundMonitorService::class.java)
    if (active) {
      if (isAppInForeground) {
        try {
          ContextCompat.startForegroundService(context.applicationContext, serviceIntent)
        } catch (e: Exception) {
          Log.w(FGS_TAG, "Cannot start foreground monitor service; JobScheduler remains active", e)
        }
      }
    } else {
      context.applicationContext.stopService(serviceIntent)
    }
  }
}

class SignalForegroundMonitorService : Service() {

  companion object {
    const val ACTION_STOP = "com.example.action.STOP_MONITOR"
  }

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private var monitorJob: Job? = null

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      monitorJob?.cancel()
      scope.launch {
        runCatching { PreferencesRepository(applicationContext).updateBackgroundMonitoring(false) }
        BackgroundMonitorScheduler.syncSchedule(applicationContext, enabled = false, intervalMinutes = 15)
        ServiceCompat.stopForeground(this@SignalForegroundMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
      }
      return START_NOT_STICKY
    }

    startForegroundWithStatus("Menjaga pantauan sinyal aktif meski aplikasi ditutup...")

    if (monitorJob?.isActive != true) {
      monitorJob =
        scope.launch {
          runMonitorLoop()
        }
    }

    return START_STICKY
  }

  override fun onTimeout(startId: Int, fgsType: Int) {
    Log.w(FGS_TAG, "Android 15+ dataSync FGS timeout reached; falling back to JobScheduler.")
    monitorJob?.cancel()
    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    stopSelf()
  }

  override fun onDestroy() {
    monitorJob?.cancel()
    scope.cancel()
    super.onDestroy()
  }

  private fun stopPendingIntent(): PendingIntent {
    val stopIntent =
      Intent(this, SignalForegroundMonitorService::class.java).apply { action = ACTION_STOP }
    return PendingIntent.getService(
      this,
      421,
      stopIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
  }

  private fun startForegroundWithStatus(statusText: String) {
    val notificationService = SignalNotificationService(applicationContext)
    val notification =
      notificationService.buildForegroundMonitorNotification(
        statusText = statusText,
        stopPendingIntent = stopPendingIntent(),
      )
    val fgsType =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
      } else {
        0
      }
    ServiceCompat.startForeground(
      this,
      SignalNotificationService.MONITOR_NOTIFICATION_ID,
      notification,
      fgsType,
    )
  }

  private fun updateStatusNotification(statusText: String) {
    val notificationService = SignalNotificationService(applicationContext)
    if (!notificationService.hasNotificationPermission()) return
    val notification =
      notificationService.buildForegroundMonitorNotification(
        statusText = statusText,
        stopPendingIntent = stopPendingIntent(),
      )
    try {
      NotificationManagerCompat.from(applicationContext)
        .notify(SignalNotificationService.MONITOR_NOTIFICATION_ID, notification)
    } catch (_: SecurityException) {
      // Permission revoked concurrently
    }
  }

  private suspend fun runMonitorLoop() {
    val appCtx = applicationContext
    val prefsRepo = PreferencesRepository(appCtx)
    val notificationService = SignalNotificationService(appCtx)
    val timeFormatter =
      SimpleDateFormat("HH:mm 'WIB'", Locale.US).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
      }

    // Brief initial delay so app startup refresh runs first without duplicating network calls
    delay(20_000L)

    while (scope.isActive) {
      val settings = prefsRepo.settingsFlow.first()
      if (
        !settings.backgroundMonitoringEnabled ||
          !settings.notificationsEnabled ||
          settings.dataSourceMode == DataSourceMode.SIMULATION ||
          !notificationService.hasNotificationPermission()
      ) {
        ServiceCompat.stopForeground(this@SignalForegroundMonitorService, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
        return
      }

      val intervalMinutes = settings.backgroundIntervalMinutes.coerceAtLeast(5)
      val now = System.currentTimeMillis()

      if (TechnicalIndicators.isForexMarketWeekendClosed(now)) {
        updateStatusNotification(
          "Pasar tutup akhir pekan (hemat kuota) • Aktif lagi Senin 04.00 WIB"
        )
        delay(10L * 60_000L)
        continue
      }

      try {
        BackgroundSignalScanner.scanAllPairs(appCtx, sourceTag = "Siaga")
        val timeLabel = timeFormatter.format(Date(System.currentTimeMillis()))
        updateStatusNotification(
          "Pantau ${settings.tradingMode.shortLabel} tiap ${intervalMinutes} mnt • Cek terakhir $timeLabel"
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(FGS_TAG, "Monitor loop iteration failed", e)
      }

      delay(intervalMinutes * 60_000L)
    }
  }
}
