package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CooldownStore
import com.example.data.PreferencesRepository
import com.example.data.SignalHistoryDatabase
import com.example.data.SignalHistoryEntity
import com.example.data.SignalHistoryRepository
import com.example.data.UserSettings
import com.example.model.AiModelPreference
import com.example.model.DataSourceMode
import com.example.model.ExnessAccountType
import com.example.model.ForexPair
import com.example.model.MarketSessionStatus
import com.example.model.PairSignalAnalysis
import com.example.model.SignalDirection
import com.example.model.SimulationScenario
import com.example.model.TradingMode
import com.example.model.TrendingTimeframe
import com.example.service.AiAdvisorUiState
import com.example.service.AiSignalAdvisorService
import com.example.service.EconomicNewsService
import com.example.service.MarketDataResult
import com.example.service.MarketDataService
import com.example.service.NewsFeedState
import com.example.service.SignalMonitorController
import com.example.service.SignalNotificationService
import com.example.service.TechnicalIndicators
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class SignalDashboardUiState(
  val selectedPair: ForexPair = ForexPair.XAU_USD,
  val analyses: Map<ForexPair, PairSignalAnalysis> = emptyMap(),
  val aiStates: Map<ForexPair, AiAdvisorUiState> = emptyMap(),
  val newsFeedState: NewsFeedState = NewsFeedState.Loading,
  val settings: UserSettings = UserSettings(),
  val sessionStatus: MarketSessionStatus = TechnicalIndicators.getCurrentWibSessionStatus(),
  val isRefreshing: Boolean = false,
  val apiStatusBanner: String? = null,
  val nextRefreshCountdownSec: Int = 60,
  val hasNotificationPermission: Boolean = true,
  val statusSnackbarMessage: String? = null,
) {
  val selectedAnalysis: PairSignalAnalysis?
    get() = analyses[selectedPair]

  val selectedAiState: AiAdvisorUiState
    get() = aiStates[selectedPair] ?: AiAdvisorUiState.Idle
}

class SignalViewModel(application: Application) : AndroidViewModel(application) {

  private val prefsRepo = PreferencesRepository(application)
  private val cooldownStore = CooldownStore(application)
  private val historyRepo =
    SignalHistoryRepository(SignalHistoryDatabase.getInstance(application).signalHistoryDao())
  private val marketDataService = MarketDataService()
  private val newsService = EconomicNewsService()
  private val aiAdvisorService = AiSignalAdvisorService()
  private val notificationService = SignalNotificationService(application)

  private val _uiState =
    MutableStateFlow(
      SignalDashboardUiState(
        hasNotificationPermission = notificationService.hasNotificationPermission()
      )
    )
  val uiState: StateFlow<SignalDashboardUiState> = _uiState.asStateFlow()

  val signalHistory: StateFlow<List<SignalHistoryEntity>> =
    historyRepo.history.stateIn(
      scope = viewModelScope,
      started = SharingStarted.WhileSubscribed(5000),
      initialValue = emptyList(),
    )

  private val refreshMutex = Mutex()
  private val aiJobs = mutableMapOf<ForexPair, Job>()
  private var tickSeed: Int = 1
  private var isInitialLoadDone = false
  @Volatile private var isAppInForeground: Boolean = true
  @Volatile private var lastMarketFetchMillis: Long = 0L

  init {
    viewModelScope.launch {
      prefsRepo.settingsFlow.collect { newSettings ->
        val prevSettings = _uiState.value.settings
        val isFirstLoad = !isInitialLoadDone
        isInitialLoadDone = true

        val modeOrSourceChanged =
          prevSettings.tradingMode != newSettings.tradingMode ||
            prevSettings.trendingTimeframe != newSettings.trendingTimeframe ||
            prevSettings.simulationScenario != newSettings.simulationScenario ||
            prevSettings.dataSourceMode != newSettings.dataSourceMode

        val signalInputsChanged =
          modeOrSourceChanged ||
            prevSettings.twelveDataApiKey != newSettings.twelveDataApiKey ||
            prevSettings.enforceWibSessionFilter != newSettings.enforceWibSessionFilter ||
            prevSettings.enforceNewsFilter != newSettings.enforceNewsFilter ||
            prevSettings.exnessAccountType != newSettings.exnessAccountType ||
            prevSettings.scalpingCooldownMinutes != newSettings.scalpingCooldownMinutes

        val intervalChanged = prevSettings.refreshIntervalSeconds != newSettings.refreshIntervalSeconds
        val monitorConfigChanged =
          prevSettings.backgroundMonitoringEnabled != newSettings.backgroundMonitoringEnabled ||
            prevSettings.backgroundIntervalMinutes != newSettings.backgroundIntervalMinutes ||
            prevSettings.notificationsEnabled != newSettings.notificationsEnabled ||
            prevSettings.dataSourceMode != newSettings.dataSourceMode

        if (modeOrSourceChanged) {
          aiJobs.values.forEach { it.cancel() }
          aiJobs.clear()
        }

        _uiState.update {
          it.copy(
            settings = newSettings,
            nextRefreshCountdownSec =
              if (isFirstLoad || intervalChanged || signalInputsChanged) {
                newSettings.refreshIntervalSeconds
              } else {
                it.nextRefreshCountdownSec
              },
            aiStates = if (modeOrSourceChanged) emptyMap() else it.aiStates,
          )
        }

        if (isFirstLoad || monitorConfigChanged) {
          syncMonitorService(newSettings)
        }

        if (isFirstLoad || signalInputsChanged) {
          triggerRefresh(incrementSeed = false, resetCountdown = true)
        }
      }
    }

    // Unified 1-second realtime ticker: paused automatically when app goes to background to save mobile data
    viewModelScope.launch {
      while (isActive) {
        delay(1000L)
        if (!isAppInForeground) continue

        val now = System.currentTimeMillis()
        val liveSession = TechnicalIndicators.getCurrentWibSessionStatus(now)
        var shouldTriggerReeval = false
        var shouldTriggerAutoRefresh = false

        _uiState.update { state ->
          val nextSec =
            if (state.isRefreshing) {
              state.nextRefreshCountdownSec
            } else {
              (state.nextRefreshCountdownSec - 1).coerceAtLeast(0)
            }
          if (nextSec == 0 && !state.isRefreshing) {
            shouldTriggerAutoRefresh = true
          }

          val updatedAnalyses =
            state.analyses.mapValues { (pair, analysis) ->
              val remaining =
                cooldownStore.getRemainingSeconds(
                  pair = pair,
                  mode = analysis.mode,
                  scalpingCooldownMinutes = state.settings.scalpingCooldownMinutes,
                  nowMillis = now,
                )
              if (analysis.isBlockedByCooldown && remaining == 0L) {
                shouldTriggerReeval = true
              }
              if (
                analysis.isBlockedBySessionFilter &&
                  liveSession.isHighLiquidityWib &&
                  state.settings.enforceWibSessionFilter
              ) {
                shouldTriggerReeval = true
              }
              analysis.copy(
                sessionStatus = liveSession,
                cooldownRemainingSeconds = remaining,
                isBlockedByCooldown = analysis.isBlockedByCooldown && remaining > 0L,
              )
            }
          state.copy(
            sessionStatus = liveSession,
            nextRefreshCountdownSec =
              if (shouldTriggerAutoRefresh) {
                state.settings.refreshIntervalSeconds.coerceAtLeast(15)
              } else {
                nextSec
              },
            analyses = updatedAnalyses,
            hasNotificationPermission = notificationService.hasNotificationPermission(),
          )
        }

        val weekendCached =
          TechnicalIndicators.isForexMarketWeekendClosed(now) &&
            lastMarketFetchMillis > 0L &&
            (now - lastMarketFetchMillis) < 10L * 60_000L &&
            _uiState.value.analyses.isNotEmpty()

        if (shouldTriggerAutoRefresh && !refreshMutex.isLocked && !weekendCached) {
          triggerRefresh(incrementSeed = true, resetCountdown = true)
        } else if (shouldTriggerReeval && !refreshMutex.isLocked && !weekendCached) {
          triggerRefresh(incrementSeed = false, resetCountdown = false)
        }
      }
    }
  }

  fun setAppInForeground(inForeground: Boolean) {
    val wasInBackground = !isAppInForeground
    isAppInForeground = inForeground
    if (inForeground && wasInBackground) {
      syncMonitorService()
      val now = System.currentTimeMillis()
      val staleMs = now - lastMarketFetchMillis
      val weekendCached =
        TechnicalIndicators.isForexMarketWeekendClosed(now) && staleMs < 10L * 60_000L
      if (
        lastMarketFetchMillis > 0L &&
          staleMs >= 20_000L &&
          !weekendCached &&
          !refreshMutex.isLocked &&
          !_uiState.value.isRefreshing
      ) {
        triggerRefresh(incrementSeed = true, resetCountdown = true)
      }
    }
  }

  private fun syncMonitorService(settings: UserSettings = _uiState.value.settings) {
    SignalMonitorController.sync(
      context = getApplication(),
      backgroundEnabled = settings.backgroundMonitoringEnabled,
      notificationsEnabled = settings.notificationsEnabled,
      dataSourceMode = settings.dataSourceMode,
      intervalMinutes = settings.backgroundIntervalMinutes,
      hasNotificationPermission = notificationService.hasNotificationPermission(),
      isAppInForeground = isAppInForeground,
    )
  }

  fun selectPair(pair: ForexPair) {
    _uiState.update { it.copy(selectedPair = pair) }
  }

  fun refreshNow() {
    triggerRefresh(incrementSeed = true, resetCountdown = true)
  }

  fun refreshEconomicNews() {
    viewModelScope.launch {
      _uiState.update { it.copy(newsFeedState = NewsFeedState.Loading) }
      val nextState = newsService.fetchHighImpactEvents(forceRefresh = true)
      _uiState.update { it.copy(newsFeedState = nextState) }
      triggerRefresh(incrementSeed = false, resetCountdown = false)
    }
  }

  private fun triggerRefresh(incrementSeed: Boolean, resetCountdown: Boolean) {
    viewModelScope.launch {
      if (incrementSeed) tickSeed += 1
      refreshAllPairs()
      if (resetCountdown) {
        _uiState.update {
          it.copy(nextRefreshCountdownSec = it.settings.refreshIntervalSeconds.coerceAtLeast(15))
        }
      }
    }
  }

  fun analyzeSelectedPairWithAi() {
    val pair = _uiState.value.selectedPair
    val analysis = _uiState.value.analyses[pair] ?: return
    runAiAnalysisForPair(pair, analysis)
  }

  private fun runAiAnalysisForPair(pair: ForexPair, analysis: PairSignalAnalysis) {
    val current = _uiState.value.aiStates[pair]
    if (current is AiAdvisorUiState.Loading) return

    aiJobs[pair]?.cancel()
    aiJobs[pair] =
      viewModelScope.launch {
        _uiState.update { state ->
          state.copy(aiStates = state.aiStates + (pair to AiAdvisorUiState.Loading))
        }
        val result =
          aiAdvisorService.analyzeSignal(
            context = getApplication(),
            analysis = analysis,
            preference = _uiState.value.settings.aiModelPreference,
            geminiApiKey = _uiState.value.settings.geminiApiKey,
          )
        val nextAiState =
          result.fold(
            onSuccess = { advice -> AiAdvisorUiState.Success(advice) },
            onFailure = { error ->
              AiAdvisorUiState.Error(error.localizedMessage ?: "Analisis AI gagal.")
            },
          )
        _uiState.update { state ->
          state.copy(aiStates = state.aiStates + (pair to nextAiState))
        }
      }
  }

  fun setTradingMode(mode: TradingMode) {
    viewModelScope.launch { prefsRepo.updateTradingMode(mode) }
  }

  fun setTrendingTimeframe(timeframe: TrendingTimeframe) {
    viewModelScope.launch { prefsRepo.updateTrendingTimeframe(timeframe) }
  }

  fun setSimulationScenario(scenario: SimulationScenario) {
    cooldownStore.clearAll()
    tickSeed += 1
    viewModelScope.launch { prefsRepo.updateSimulationScenario(scenario) }
  }

  fun saveApiSettings(
    apiKey: String,
    sourceMode: DataSourceMode,
  ) {
    cooldownStore.clearAll()
    viewModelScope.launch {
      prefsRepo.updateApiKey(apiKey)
      prefsRepo.updateDataSourceMode(sourceMode)
      _uiState.update {
        it.copy(statusSnackbarMessage = "Sumber data diperbarui ke ${sourceMode.label}.")
      }
    }
  }

  fun saveGeminiApiKey(apiKey: String) {
    val clean = apiKey.trim()
    viewModelScope.launch {
      prefsRepo.updateGeminiApiKey(clean)
      _uiState.update { state ->
        state.copy(
          aiStates =
            state.aiStates.filterValues { ui -> ui !is AiAdvisorUiState.Error },
          statusSnackbarMessage =
            if (clean.isNotEmpty()) {
              "Gemini API Key disimpan. Analisa AI siap digunakan di HP."
            } else {
              "Gemini API Key dihapus (kembali ke mode Firebase App Check)."
            },
        )
      }
    }
  }

  fun setEnforceWibFilter(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateEnforceWibFilter(enabled) }
  }

  fun setEnforceNewsFilter(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateEnforceNewsFilter(enabled) }
  }

  fun setExnessAccountType(type: ExnessAccountType) {
    viewModelScope.launch { prefsRepo.updateExnessAccountType(type) }
  }

  fun setAccountBalanceUsd(balance: Double) {
    viewModelScope.launch { prefsRepo.updateAccountBalanceUsd(balance) }
  }

  fun setRiskPercentPerTrade(riskPercent: Double) {
    viewModelScope.launch { prefsRepo.updateRiskPercentPerTrade(riskPercent) }
  }

  fun setBackgroundMonitoringEnabled(enabled: Boolean) {
    viewModelScope.launch {
      prefsRepo.updateBackgroundMonitoring(enabled)
      _uiState.update {
        it.copy(
          statusSnackbarMessage =
            if (enabled) "Pemantauan latar belakang diaktifkan."
            else "Pemantauan latar belakang dimatikan."
        )
      }
    }
  }

  fun setBackgroundIntervalMinutes(minutes: Int) {
    viewModelScope.launch { prefsRepo.updateBackgroundIntervalMinutes(minutes) }
  }

  fun setCooldownMinutes(minutes: Int) {
    viewModelScope.launch { prefsRepo.updateCooldownMinutes(minutes) }
  }

  fun setRefreshIntervalSeconds(seconds: Int) {
    viewModelScope.launch { prefsRepo.updateRefreshIntervalSeconds(seconds) }
  }

  fun setNotificationsEnabled(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateNotificationsEnabled(enabled) }
  }

  fun setAutoAiOnSignal(enabled: Boolean) {
    viewModelScope.launch { prefsRepo.updateAutoAiOnSignal(enabled) }
  }

  fun setAiModelPreference(preference: AiModelPreference) {
    viewModelScope.launch {
      prefsRepo.updateAiModelPreference(preference)
      _uiState.update {
        it.copy(statusSnackbarMessage = "Prioritas AI diubah ke ${preference.title}.")
      }
    }
  }

  fun onNotificationPermissionResult(granted: Boolean) {
    _uiState.update {
      it.copy(
        hasNotificationPermission = granted,
        statusSnackbarMessage =
          if (granted) "Notifikasi sinyal diaktifkan." else "Izin notifikasi ditolak.",
      )
    }
    syncMonitorService()
  }

  fun sendTestNotification() {
    val sent = notificationService.sendTestNotification()
    _uiState.update {
      it.copy(
        hasNotificationPermission = notificationService.hasNotificationPermission(),
        statusSnackbarMessage =
          if (sent) {
            "Notifikasi tes berhasil dikirim ke bilah status HP."
          } else {
            "Izinkan notifikasi pada perangkat terlebih dahulu."
          },
      )
    }
  }

  fun clearHistory() {
    viewModelScope.launch {
      historyRepo.clearAll()
      _uiState.update { it.copy(statusSnackbarMessage = "Riwayat sinyal dibersihkan.") }
    }
  }

  fun deleteHistoryEntry(id: Long) {
    viewModelScope.launch { historyRepo.deleteById(id) }
  }

  fun showSnackbarMessage(message: String) {
    _uiState.update { it.copy(statusSnackbarMessage = message) }
  }

  fun clearSnackbarMessage() {
    _uiState.update { it.copy(statusSnackbarMessage = null) }
  }

  private suspend fun refreshAllPairs() =
    refreshMutex.withLock {
      val settings = prefsRepo.settingsFlow.first()
      _uiState.update { it.copy(isRefreshing = true) }

      val updatedMap = _uiState.value.analyses.toMutableMap()
      var firstApiError: String? = null
      try {
        val now = System.currentTimeMillis()
        val newsState = newsService.fetchHighImpactEvents(nowMillis = now)
        _uiState.update { it.copy(newsFeedState = newsState) }
        val highImpactEvents =
          when (newsState) {
            is NewsFeedState.Loaded -> newsState.highImpactEvents
            else -> emptyList()
          }

        val timeframeLabel =
          if (settings.tradingMode == TradingMode.TRENDING) {
            settings.trendingTimeframe.label
          } else {
            "M5"
          }

        val orderedPairs =
          listOf(_uiState.value.selectedPair) +
            ForexPair.entries.filter { it != _uiState.value.selectedPair }

        for ((index, pair) in orderedPairs.withIndex()) {
          if (index > 0) {
            when (settings.dataSourceMode) {
              DataSourceMode.TWELVE_DATA_API -> delay(350L)
              DataSourceMode.YAHOO_FREE -> delay(120L)
              DataSourceMode.SIMULATION -> Unit
            }
          }

          val result =
            marketDataService.fetchCandles(
              pair = pair,
              mode = settings.tradingMode,
              trendingTimeframe = settings.trendingTimeframe,
              sourceMode = settings.dataSourceMode,
              apiKey = settings.twelveDataApiKey,
              simulationScenario = settings.simulationScenario,
              tickSeed = tickSeed,
            )

          val candles =
            when (result) {
              is MarketDataResult.Success -> result.candles
              is MarketDataResult.Error -> {
                if (firstApiError == null) firstApiError = result.message
                result.fallbackCandles
              }
            }

          val sourceLabel =
            when (result) {
              is MarketDataResult.Success -> result.sourceLabel
              is MarketDataResult.Error -> "Fallback Simulasi"
            }

          val isFuturesFallback =
            result is MarketDataResult.Success && result.isFuturesFallback

          val cooldownRem =
            cooldownStore.getRemainingSeconds(
              pair = pair,
              mode = settings.tradingMode,
              scalpingCooldownMinutes = settings.scalpingCooldownMinutes,
              nowMillis = now,
            )

          val activeDangerNews =
            if (settings.enforceNewsFilter) {
              EconomicNewsService.findActiveDangerNews(pair, highImpactEvents, now)
            } else {
              null
            }

          val analysis =
            withContext(Dispatchers.Default) {
              TechnicalIndicators.analyzePair(
                pair = pair,
                mode = settings.tradingMode,
                timeframeLabel = timeframeLabel,
                candlesInput = candles,
                sourceLabel = sourceLabel,
                enforceWibSessionFilter = settings.enforceWibSessionFilter,
                cooldownRemainingSeconds = cooldownRem,
                exnessAccountType = settings.exnessAccountType,
                isFuturesFallback = isFuturesFallback,
                activeDangerNews = activeDangerNews,
                nowMillis = now,
              )
            }.copy(errorMessage = if (result is MarketDataResult.Error) result.message else null)

          updatedMap[pair] = analysis

          if (
            (analysis.direction == SignalDirection.BUY ||
              analysis.direction == SignalDirection.SELL) &&
              cooldownRem == 0L
          ) {
            cooldownStore.recordTriggered(pair, settings.tradingMode, now)
            val newCooldown =
              cooldownStore.getCooldownDurationSeconds(
                mode = settings.tradingMode,
                scalpingCooldownMinutes = settings.scalpingCooldownMinutes,
              )
            updatedMap[pair] = analysis.copy(cooldownRemainingSeconds = newCooldown)

            if (settings.notificationsEnabled) {
              notificationService.sendSignalNotification(analysis)
            }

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
                sourceLabel = analysis.sourceLabel,
              )
            )

            if (settings.autoAiOnSignal && pair == _uiState.value.selectedPair) {
              runAiAnalysisForPair(pair, analysis)
            }
          }

          // Stream each pair update immediately so the selected pair renders without waiting for all 4 pairs
          val snapshotMap = updatedMap.toMap()
          val currentError = firstApiError
          _uiState.update {
            it.copy(
              analyses = snapshotMap,
              apiStatusBanner = currentError,
            )
          }
        }

        lastMarketFetchMillis = System.currentTimeMillis()
        _uiState.update {
          it.copy(
            analyses = updatedMap.toMap(),
            isRefreshing = false,
            apiStatusBanner = firstApiError,
          )
        }
      } finally {
        _uiState.update { it.copy(isRefreshing = false) }
      }
    }
}
