package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.AiModelPreference
import com.example.model.DataSourceMode
import com.example.model.ExnessAccountType
import com.example.model.SimulationScenario
import com.example.model.TradingMode
import com.example.model.TrendingTimeframe
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "signalfx_prefs")

private const val PLACEHOLDER_TWELVE_DATA_KEY = "YOUR_TWELVE_DATA_API_KEY"
private const val PLACEHOLDER_GEMINI_API_KEY = "YOUR_GEMINI_API_KEY"

private fun resolveBuildConfigApiKey(): String {
  val raw = BuildConfig.TWELVE_DATA_API_KEY.trim()
  return if (raw.isNotEmpty() && raw != PLACEHOLDER_TWELVE_DATA_KEY) raw else ""
}

private fun resolveBuildConfigGeminiApiKey(): String {
  val raw = BuildConfig.GEMINI_API_KEY.trim()
  return if (raw.isNotEmpty() && raw != PLACEHOLDER_GEMINI_API_KEY) raw else ""
}

data class UserSettings(
  val twelveDataApiKey: String = resolveBuildConfigApiKey(),
  val dataSourceMode: DataSourceMode =
    if (resolveBuildConfigApiKey().isNotEmpty()) {
      DataSourceMode.TWELVE_DATA_API
    } else {
      DataSourceMode.YAHOO_FREE
    },
  val tradingMode: TradingMode = TradingMode.TRENDING,
  val trendingTimeframe: TrendingTimeframe = TrendingTimeframe.H1,
  val simulationScenario: SimulationScenario = SimulationScenario.UPTREND,
  val enforceWibSessionFilter: Boolean = true,
  val enforceNewsFilter: Boolean = true,
  val scalpingCooldownMinutes: Int = 15,
  val refreshIntervalSeconds: Int = 45,
  val notificationsEnabled: Boolean = true,
  val autoAiOnSignal: Boolean = true,
  val aiModelPreference: AiModelPreference = AiModelPreference.AUTO_LOW_TRAFFIC,
  val exnessAccountType: ExnessAccountType = ExnessAccountType.STANDARD,
  val accountBalanceUsd: Double = 100.0,
  val riskPercentPerTrade: Double = 1.0,
  val backgroundMonitoringEnabled: Boolean = true,
  val backgroundIntervalMinutes: Int = 15,
  val geminiApiKey: String = resolveBuildConfigGeminiApiKey(),
)

class PreferencesRepository(private val context: Context) {

  private object Keys {
    val API_KEY = stringPreferencesKey("twelve_data_api_key")
    val DATA_SOURCE = stringPreferencesKey("data_source_mode")
    val TRADING_MODE = stringPreferencesKey("trading_mode")
    val TRENDING_TF = stringPreferencesKey("trending_timeframe")
    val SIM_SCENARIO = stringPreferencesKey("simulation_scenario")
    val ENFORCE_WIB_FILTER = booleanPreferencesKey("enforce_wib_session_filter")
    val ENFORCE_NEWS_FILTER = booleanPreferencesKey("enforce_news_filter")
    val COOLDOWN_MINUTES = intPreferencesKey("scalping_cooldown_minutes")
    val REFRESH_SECONDS = intPreferencesKey("refresh_interval_seconds")
    val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
    val AUTO_AI_ON_SIGNAL = booleanPreferencesKey("auto_ai_on_signal")
    val AI_MODEL_PREF = stringPreferencesKey("ai_model_preference")
    val EXNESS_ACCOUNT_TYPE = stringPreferencesKey("exness_account_type")
    val ACCOUNT_BALANCE_USD = doublePreferencesKey("account_balance_usd")
    val RISK_PERCENT_PER_TRADE = doublePreferencesKey("risk_percent_per_trade")
    val BG_MONITORING_ENABLED = booleanPreferencesKey("bg_monitoring_enabled")
    val BG_INTERVAL_MINUTES = intPreferencesKey("bg_interval_minutes")
    val GEMINI_API_KEY = stringPreferencesKey("gemini_api_key")
  }

  val settingsFlow: Flow<UserSettings> =
    context.dataStore.data.map { prefs ->
      val buildConfigKey = resolveBuildConfigApiKey()
      val storedKey = prefs[Keys.API_KEY]?.trim().orEmpty()
      val effectiveKey = storedKey.ifEmpty { buildConfigKey }
      val buildConfigGeminiKey = resolveBuildConfigGeminiApiKey()
      val effectiveGeminiKey = prefs[Keys.GEMINI_API_KEY]?.trim() ?: buildConfigGeminiKey
      val defaultSource =
        if (effectiveKey.isNotEmpty()) DataSourceMode.TWELVE_DATA_API else DataSourceMode.YAHOO_FREE

      UserSettings(
        twelveDataApiKey = effectiveKey,
        dataSourceMode =
          prefs[Keys.DATA_SOURCE]?.let { name ->
            DataSourceMode.entries.firstOrNull { it.name == name }
          } ?: defaultSource,
        tradingMode =
          prefs[Keys.TRADING_MODE]?.let { name ->
            TradingMode.entries.firstOrNull { it.name == name }
          } ?: TradingMode.TRENDING,
        trendingTimeframe =
          prefs[Keys.TRENDING_TF]?.let { name ->
            TrendingTimeframe.entries.firstOrNull { it.name == name }
          } ?: TrendingTimeframe.H1,
        simulationScenario =
          prefs[Keys.SIM_SCENARIO]?.let { name ->
            SimulationScenario.entries.firstOrNull { it.name == name }
          } ?: SimulationScenario.UPTREND,
        enforceWibSessionFilter = prefs[Keys.ENFORCE_WIB_FILTER] ?: true,
        enforceNewsFilter = prefs[Keys.ENFORCE_NEWS_FILTER] ?: true,
        scalpingCooldownMinutes = prefs[Keys.COOLDOWN_MINUTES] ?: 15,
        refreshIntervalSeconds = prefs[Keys.REFRESH_SECONDS] ?: 45,
        notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
        autoAiOnSignal = prefs[Keys.AUTO_AI_ON_SIGNAL] ?: true,
        aiModelPreference =
          prefs[Keys.AI_MODEL_PREF]?.let { name ->
            AiModelPreference.entries.firstOrNull { it.name == name }
          } ?: AiModelPreference.AUTO_LOW_TRAFFIC,
        exnessAccountType =
          prefs[Keys.EXNESS_ACCOUNT_TYPE]?.let { name ->
            ExnessAccountType.entries.firstOrNull { it.name == name }
          } ?: ExnessAccountType.STANDARD,
        accountBalanceUsd = (prefs[Keys.ACCOUNT_BALANCE_USD] ?: 100.0).coerceAtLeast(1.0),
        riskPercentPerTrade = (prefs[Keys.RISK_PERCENT_PER_TRADE] ?: 1.0).coerceIn(0.1, 20.0),
        backgroundMonitoringEnabled = prefs[Keys.BG_MONITORING_ENABLED] ?: true,
        backgroundIntervalMinutes = (prefs[Keys.BG_INTERVAL_MINUTES] ?: 15).coerceAtLeast(15),
        geminiApiKey = effectiveGeminiKey,
      )
    }

  suspend fun updateApiKey(key: String) {
    context.dataStore.edit { it[Keys.API_KEY] = key.trim() }
  }

  suspend fun updateGeminiApiKey(key: String) {
    context.dataStore.edit { it[Keys.GEMINI_API_KEY] = key.trim() }
  }

  suspend fun updateDataSourceMode(mode: DataSourceMode) {
    context.dataStore.edit { it[Keys.DATA_SOURCE] = mode.name }
  }

  suspend fun updateTradingMode(mode: TradingMode) {
    context.dataStore.edit { it[Keys.TRADING_MODE] = mode.name }
  }

  suspend fun updateTrendingTimeframe(timeframe: TrendingTimeframe) {
    context.dataStore.edit { it[Keys.TRENDING_TF] = timeframe.name }
  }

  suspend fun updateSimulationScenario(scenario: SimulationScenario) {
    context.dataStore.edit { it[Keys.SIM_SCENARIO] = scenario.name }
  }

  suspend fun updateEnforceWibFilter(enabled: Boolean) {
    context.dataStore.edit { it[Keys.ENFORCE_WIB_FILTER] = enabled }
  }

  suspend fun updateEnforceNewsFilter(enabled: Boolean) {
    context.dataStore.edit { it[Keys.ENFORCE_NEWS_FILTER] = enabled }
  }

  suspend fun updateCooldownMinutes(minutes: Int) {
    context.dataStore.edit { it[Keys.COOLDOWN_MINUTES] = minutes }
  }

  suspend fun updateRefreshIntervalSeconds(seconds: Int) {
    context.dataStore.edit { it[Keys.REFRESH_SECONDS] = seconds }
  }

  suspend fun updateNotificationsEnabled(enabled: Boolean) {
    context.dataStore.edit { it[Keys.NOTIFICATIONS_ENABLED] = enabled }
  }

  suspend fun updateAutoAiOnSignal(enabled: Boolean) {
    context.dataStore.edit { it[Keys.AUTO_AI_ON_SIGNAL] = enabled }
  }

  suspend fun updateAiModelPreference(preference: AiModelPreference) {
    context.dataStore.edit { it[Keys.AI_MODEL_PREF] = preference.name }
  }

  suspend fun updateExnessAccountType(type: ExnessAccountType) {
    context.dataStore.edit { it[Keys.EXNESS_ACCOUNT_TYPE] = type.name }
  }

  suspend fun updateAccountBalanceUsd(balance: Double) {
    context.dataStore.edit { it[Keys.ACCOUNT_BALANCE_USD] = balance.coerceAtLeast(1.0) }
  }

  suspend fun updateRiskPercentPerTrade(riskPercent: Double) {
    context.dataStore.edit { it[Keys.RISK_PERCENT_PER_TRADE] = riskPercent.coerceIn(0.1, 20.0) }
  }

  suspend fun updateBackgroundMonitoring(enabled: Boolean) {
    context.dataStore.edit { it[Keys.BG_MONITORING_ENABLED] = enabled }
  }

  suspend fun updateBackgroundIntervalMinutes(minutes: Int) {
    context.dataStore.edit { it[Keys.BG_INTERVAL_MINUTES] = minutes.coerceAtLeast(15) }
  }
}
