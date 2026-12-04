package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.DataSourceMode
import com.example.model.ExnessAccountType
import com.example.model.ForexPair
import com.example.model.PairSignalAnalysis
import com.example.model.SignalDirection
import com.example.model.SimulationScenario
import com.example.model.TradingMode
import com.example.model.TrendingTimeframe
import com.example.service.AiAdvisorUiState
import com.example.ui.components.CandlestickIndicatorChart
import com.example.ui.components.EconomicNewsCard
import com.example.ui.components.ExnessLotCalculatorCard
import com.example.ui.components.InfoBannerCard
import com.example.ui.components.PriceLevelsGrid
import com.example.ui.components.RiskDisclaimerCard
import com.example.ui.components.SessionStatusPill
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.StrengthMeterBar
import com.example.ui.components.TradingViewChartWebView
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.MonoPriceStyle
import com.example.viewmodel.SignalDashboardUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class ChartTabMode(val label: String) {
  TRADINGVIEW("TradingView Live"),
  OHLC_OVERLAY("OHLC + SL/TP"),
}

@Composable
fun DashboardScreen(
  state: SignalDashboardUiState,
  onSelectPair: (ForexPair) -> Unit,
  onSelectMode: (TradingMode) -> Unit,
  onSelectTrendingTimeframe: (TrendingTimeframe) -> Unit,
  onSelectSimulationScenario: (SimulationScenario) -> Unit,
  onRefreshNow: () -> Unit,
  onAnalyzeWithAi: () -> Unit,
  onSelectExnessAccountType: (ExnessAccountType) -> Unit,
  onUpdateAccountBalanceUsd: (Double) -> Unit,
  onSelectRiskPercent: (Double) -> Unit,
  onRefreshNews: () -> Unit,
  onRequestNotificationPermission: () -> Unit,
  onNavigateToSettings: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  var selectedChartTab by remember { mutableStateOf(ChartTabMode.OHLC_OVERLAY) }

  Box(
    modifier = modifier.fillMaxSize(),
    contentAlignment = Alignment.TopCenter,
  ) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // 1. Top Terminal Header
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Text(
                text = "SignalFX",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
              )
              val (sourceBadgeText, sourceColor) =
                when (state.settings.dataSourceMode) {
                  DataSourceMode.YAHOO_FREE -> "LIVE GRATIS" to tradingColors.bullishBright
                  DataSourceMode.TWELVE_DATA_API -> "TWELVE DATA" to tradingColors.emaFast
                  DataSourceMode.SIMULATION -> "SIMULASI" to tradingColors.neutralBright
                }
              Text(
                text = sourceBadgeText,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = sourceColor,
                modifier =
                  Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(sourceColor.copy(alpha = 0.14f))
                    .clickable { onNavigateToSettings() }
                    .padding(horizontal = 8.dp, vertical = 3.dp),
              )
            }
            Spacer(modifier = Modifier.height(6.dp))
            SessionStatusPill(session = state.sessionStatus)
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
          ) {
            Column(horizontalAlignment = Alignment.End) {
              Text(
                text = "Auto",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Text(
                text = "${state.nextRefreshCountdownSec}d",
                style = MonoPriceStyle.copy(fontSize = 12.sp),
                color = MaterialTheme.colorScheme.primary,
              )
            }
            IconButton(
              onClick = onRefreshNow,
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .clip(CircleShape)
                  .background(tradingColors.elevatedSurface)
                  .border(1.dp, tradingColors.cardBorder, CircleShape)
                  .testTag("refresh_signals_button"),
            ) {
              if (state.isRefreshing) {
                CircularProgressIndicator(
                  modifier = Modifier.size(20.dp),
                  strokeWidth = 2.dp,
                  color = MaterialTheme.colorScheme.primary,
                )
              } else {
                Icon(
                  imageVector = Icons.Rounded.Refresh,
                  contentDescription = "Perbarui data sinyal",
                  tint = MaterialTheme.colorScheme.primary,
                )
              }
            }
          }
        }
      }

      // 2. Notification Permission Card (Android 13+)
      item {
        AnimatedVisibility(visible = !state.hasNotificationPermission) {
          Row(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                .border(
                  1.dp,
                  MaterialTheme.colorScheme.primary.copy(alpha = 0.4f),
                  RoundedCornerShape(14.dp),
                )
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.NotificationsActive,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(22.dp),
            )
            Column(modifier = Modifier.weight(1f)) {
              Text(
                text = "Aktifkan Notifikasi Sinyal",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Agar HP berbunyi saat sinyal BELI atau JUAL muncul.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Button(
              onClick = onRequestNotificationPermission,
              modifier = Modifier.heightIn(min = 48.dp).testTag("grant_notification_button"),
              contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            ) {
              Text("Izinkan")
            }
          }
        }
      }

      // 3. API error banner if any
      if (state.apiStatusBanner != null) {
        item {
          InfoBannerCard(
            text = state.apiStatusBanner,
            accent = tradingColors.neutralBright,
          )
        }
      }

      // 4. Trading Mode Switcher (Trending H1/H4 vs Scalping M5)
      item {
        TradingModeSwitcherCard(
          selectedMode = state.settings.tradingMode,
          trendingTimeframe = state.settings.trendingTimeframe,
          enforceWibFilter = state.settings.enforceWibSessionFilter,
          onSelectMode = onSelectMode,
          onSelectTimeframe = onSelectTrendingTimeframe,
        )
      }

      // 5. Simulation Scenario Switcher (only when in Simulation mode)
      if (state.settings.dataSourceMode == DataSourceMode.SIMULATION) {
        item {
          SimulationScenarioBar(
            selectedScenario = state.settings.simulationScenario,
            onSelectScenario = onSelectSimulationScenario,
            onOpenApiSettings = onNavigateToSettings,
          )
        }
      }

      // 6. Multi-Pair Watchlist Strip
      item {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Text(
            text = "Pantauan Pair Populer",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            items(ForexPair.entries, key = { it.name }) { pair ->
              val analysis = state.analyses[pair]
              PairWatchlistCard(
                pair = pair,
                analysis = analysis,
                isSelected = pair == state.selectedPair,
                onClick = { onSelectPair(pair) },
              )
            }
          }
        }
      }

      // 7. Hero Signal Analysis Card + AI Signal Advisor + Chart Switcher
      val selectedAnalysis = state.selectedAnalysis
      if (selectedAnalysis != null) {
        item {
          HeroSignalCard(
            analysis = selectedAnalysis,
            onCopiedMessage = onShowMessage,
          )
        }

        // 7b. Exness Lot Size & Risk Calculator
        item {
          ExnessLotCalculatorCard(
            analysis = selectedAnalysis,
            accountType = state.settings.exnessAccountType,
            balanceUsd = state.settings.accountBalanceUsd,
            riskPercent = state.settings.riskPercentPerTrade,
            onSelectAccountType = onSelectExnessAccountType,
            onUpdateBalanceUsd = onUpdateAccountBalanceUsd,
            onSelectRiskPercent = onSelectRiskPercent,
            onCopiedMessage = onShowMessage,
          )
        }

        // 7c. High-Impact Economic News Calendar & Exness Spread Warning
        item {
          EconomicNewsCard(
            pair = selectedAnalysis.pair,
            newsFeedState = state.newsFeedState,
            enforceNewsFilter = state.settings.enforceNewsFilter,
            onRefreshNews = onRefreshNews,
          )
        }

        // 8. AI Signal Advisor Card (Firebase AI Logic - Gemini, no API key needed)
        item {
          AiAdvisorCard(
            pair = selectedAnalysis.pair,
            aiState = state.selectedAiState,
            onAnalyzeClick = onAnalyzeWithAi,
          )
        }

        // 9. Chart Switcher (TradingView Live vs Custom OHLC + SL/TP)
        item {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              ChartTabMode.entries.forEach { tab ->
                val isSelected = selectedChartTab == tab
                FilterChip(
                  selected = isSelected,
                  onClick = { selectedChartTab = tab },
                  label = { Text(tab.label) },
                  modifier =
                    Modifier
                      .weight(1f)
                      .heightIn(min = 48.dp)
                      .testTag("chart_tab_${tab.name.lowercase()}"),
                  colors =
                    FilterChipDefaults.filterChipColors(
                      selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                      selectedLabelColor = MaterialTheme.colorScheme.primary,
                    ),
                )
              }
            }

            if (selectedChartTab == ChartTabMode.TRADINGVIEW) {
              TradingViewChartWebView(
                pair = selectedAnalysis.pair,
                mode = selectedAnalysis.mode,
                timeframeLabel = selectedAnalysis.timeframeLabel,
                onSwitchToOhlcChart = { selectedChartTab = ChartTabMode.OHLC_OVERLAY },
              )
            } else {
              CandlestickIndicatorChart(analysis = selectedAnalysis)
            }
          }
        }
      } else {
        item {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(28.dp),
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Mengambil data pasar & menghitung indikator...",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      // 10. Manual Execution & Risk Disclaimer
      item {
        RiskDisclaimerCard()
      }
    }
  }
}

@Composable
private fun AiAdvisorCard(
  pair: ForexPair,
  aiState: AiAdvisorUiState,
  onAnalyzeClick: () -> Unit,
) {
  val tradingColors = LocalTradingColors.current

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
        .padding(14.dp)
        .testTag("ai_advisor_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AutoAwesome,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.secondary,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = "Analisis Konfirmasi AI",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
          )
          Text(
            text = "Evaluasi candle OHLC, EMA & RSI (${pair.symbol})",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      Button(
        onClick = onAnalyzeClick,
        enabled = aiState !is AiAdvisorUiState.Loading,
        modifier = Modifier.heightIn(min = 48.dp).testTag("analyze_ai_button"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.secondary,
            contentColor = MaterialTheme.colorScheme.onSecondary,
          ),
      ) {
        if (aiState is AiAdvisorUiState.Loading) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onSecondary,
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text("Analisa...", maxLines = 1)
        } else {
          Text("Analisa AI", maxLines = 1)
        }
      }
    }

    when (aiState) {
      is AiAdvisorUiState.Idle -> {
        Text(
          text =
            "Tekan \"Analisa AI\" untuk konfirmasi kedua pada ${pair.symbol}. Otomatis memilih model AI paling ringan & cepat dengan cadangan multi-model.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      is AiAdvisorUiState.Loading -> {
        Text(
          text = "AI sedang membaca 12 candle terakhir, EMA, RSI, S/R & SMC (auto-failover multi-model)...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      is AiAdvisorUiState.Error -> {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
          InfoBannerCard(
            text = aiState.message,
            accent = tradingColors.bearishBright,
          )
          OutlinedButton(
            onClick = onAnalyzeClick,
            modifier = Modifier.heightIn(min = 48.dp),
          ) {
            Text("Coba Ulang Analisa AI")
          }
        }
      }
      is AiAdvisorUiState.Success -> {
        val advice = aiState.advice
        val verdictColor =
          when {
            advice.verdict.contains("BELI", ignoreCase = true) -> tradingColors.bullishBright
            advice.verdict.contains("JUAL", ignoreCase = true) -> tradingColors.bearishBright
            else -> tradingColors.neutralBright
          }
        val riskColor =
          when (advice.riskLevel.uppercase(Locale.US)) {
            "RENDAH" -> tradingColors.bullishBright
            "TINGGI" -> tradingColors.bearishBright
            else -> tradingColors.neutralBright
          }

        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(12.dp))
              .background(tradingColors.elevatedSurface)
              .padding(12.dp),
          verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = advice.verdict,
              style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
              color = verdictColor,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              modifier =
                Modifier
                  .weight(1f, fill = false)
                  .clip(RoundedCornerShape(8.dp))
                  .background(verdictColor.copy(alpha = 0.16f))
                  .padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              Text(
                text = "${advice.confidencePercent}%",
                style = MonoPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
              )
              Text(
                text = "Risiko ${advice.riskLevel}",
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                color = riskColor,
                maxLines = 1,
              )
            }
          }

          Text(
            text = advice.summary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Text(
            text = advice.keyLevelsNote,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )

          Text(
            text = "Dijawab oleh: ${advice.modelUsed}",
            style = MonoPriceStyle.copy(fontSize = 11.sp),
            color = MaterialTheme.colorScheme.secondary,
          )
        }
      }
    }
  }
}

@Composable
private fun TradingModeSwitcherCard(
  selectedMode: TradingMode,
  trendingTimeframe: TrendingTimeframe,
  enforceWibFilter: Boolean,
  onSelectMode: (TradingMode) -> Unit,
  onSelectTimeframe: (TrendingTimeframe) -> Unit,
) {
  val tradingColors = LocalTradingColors.current

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
        .padding(12.dp),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      TradingMode.entries.forEach { mode ->
        val selected = mode == selectedMode
        val icon =
          if (mode == TradingMode.TRENDING) Icons.Rounded.ShowChart else Icons.Rounded.Bolt
        val bg =
          if (selected) {
            MaterialTheme.colorScheme.primaryContainer
          } else {
            tradingColors.elevatedSurface
          }
        val border =
          if (selected) MaterialTheme.colorScheme.primary else tradingColors.cardBorder

        Row(
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 52.dp)
              .clip(RoundedCornerShape(14.dp))
              .background(bg)
              .border(1.dp, border, RoundedCornerShape(14.dp))
              .clickable { onSelectMode(mode) }
              .padding(horizontal = 12.dp, vertical = 10.dp)
              .testTag("mode_tab_${mode.name.lowercase()}"),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Icon(
            imageVector = icon,
            contentDescription = mode.title,
            tint =
              if (selected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
          )
          Column {
            Text(
              text = mode.title,
              style = MaterialTheme.typography.labelLarge,
              color =
                if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurface,
              maxLines = 1,
            )
            Text(
              text = if (mode == TradingMode.TRENDING) "EMA 50/200" else "EMA 9/21",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    }

    if (selectedMode == TradingMode.TRENDING) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Timeframe Tren Utama:",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          TrendingTimeframe.entries.forEach { tf ->
            FilterChip(
              selected = tf == trendingTimeframe,
              onClick = { onSelectTimeframe(tf) },
              label = { Text(tf.label) },
              modifier = Modifier.heightIn(min = 48.dp).testTag("tf_${tf.label.lowercase()}"),
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
          }
        }
      }
    } else {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tradingColors.elevatedSurface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "M5 • EMA 9/21 + RSI(14) + Cooldown Anti-Spam",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.weight(1f),
        )
        Text(
          text = if (enforceWibFilter) "Filter 14–23 WIB ON" else "Filter WIB OFF",
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color =
            if (enforceWibFilter) tradingColors.bullishBright else tradingColors.neutralBright,
        )
      }
    }
  }
}

@Composable
private fun SimulationScenarioBar(
  selectedScenario: SimulationScenario,
  onSelectScenario: (SimulationScenario) -> Unit,
  onOpenApiSettings: () -> Unit,
) {
  val tradingColors = LocalTradingColors.current
  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(16.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.Science,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = "Mode Simulasi Data Uji",
          style = MaterialTheme.typography.labelLarge,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
      Text(
        text = "Sumber Live",
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.primary,
        modifier =
          Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
            .clickable { onOpenApiSettings() }
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("quick_enter_api_key"),
      )
    }

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      SimulationScenario.entries.forEach { scenario ->
        val selected = scenario == selectedScenario
        val chipAccent =
          when (scenario) {
            SimulationScenario.UPTREND -> tradingColors.bullishBright
            SimulationScenario.DOWNTREND -> tradingColors.bearishBright
            SimulationScenario.SIDEWAYS -> tradingColors.neutralBright
          }
        Button(
          onClick = { onSelectScenario(scenario) },
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .testTag("sim_${scenario.name.lowercase()}"),
          shape = RoundedCornerShape(10.dp),
          contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor =
                if (selected) chipAccent.copy(alpha = 0.2f) else tradingColors.elevatedSurface,
              contentColor =
                if (selected) chipAccent else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
              text = scenario.title,
              style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
              maxLines = 1,
            )
            Text(
              text = scenario.shortTag,
              style = MaterialTheme.typography.labelMedium,
              fontSize = 10.sp,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun PairWatchlistCard(
  pair: ForexPair,
  analysis: PairSignalAnalysis?,
  isSelected: Boolean,
  onClick: () -> Unit,
) {
  val tradingColors = LocalTradingColors.current
  val direction = analysis?.direction ?: SignalDirection.WAIT
  val accent =
    when (direction) {
      SignalDirection.BUY -> tradingColors.bullishBright
      SignalDirection.SELL -> tradingColors.bearishBright
      SignalDirection.WAIT -> tradingColors.neutralBright
    }

  val borderColor =
    if (isSelected) MaterialTheme.colorScheme.primary else tradingColors.cardBorder
  val bg =
    if (isSelected) {
      MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
    } else {
      MaterialTheme.colorScheme.surface
    }

  Column(
    modifier =
      Modifier
        .width(142.dp)
        .heightIn(min = 90.dp)
        .clip(RoundedCornerShape(16.dp))
        .background(bg)
        .border(if (isSelected) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(16.dp))
        .clickable(onClick = onClick)
        .padding(12.dp)
        .testTag("pair_card_${pair.name.lowercase()}"),
    verticalArrangement = Arrangement.SpaceBetween,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = pair.symbol,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
        color = MaterialTheme.colorScheme.onSurface,
      )
      Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(accent))
    }

    Spacer(modifier = Modifier.height(6.dp))

    Text(
      text = analysis?.let { pair.formatPrice(it.currentPrice) } ?: "--",
      style = MonoPriceStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
    )

    Spacer(modifier = Modifier.height(6.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = direction.label,
        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
        color = accent,
      )
      if (analysis != null) {
        val dominant =
          if (analysis.buyStrengthPercent >= analysis.sellStrengthPercent) {
            "${analysis.buyStrengthPercent}%"
          } else {
            "${analysis.sellStrengthPercent}%"
          }
        Text(
          text = dominant,
          style = MonoPriceStyle.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Composable
private fun HeroSignalCard(
  analysis: PairSignalAnalysis,
  onCopiedMessage: (String) -> Unit,
) {
  val tradingColors = LocalTradingColors.current
  val pair = analysis.pair

  val glowAccent: Color =
    when (analysis.direction) {
      SignalDirection.BUY -> tradingColors.bullish
      SignalDirection.SELL -> tradingColors.bearish
      SignalDirection.WAIT -> tradingColors.neutral
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(22.dp))
        .background(
          Brush.verticalGradient(
            colors =
              listOf(
                glowAccent.copy(alpha = 0.14f),
                MaterialTheme.colorScheme.surface,
                MaterialTheme.colorScheme.surface,
              )
          )
        )
        .border(1.dp, glowAccent.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
        .padding(16.dp)
        .testTag("hero_signal_card"),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Row(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          Text(
            text = pair.symbol,
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
          )
          Text(
            text = analysis.timeframeLabel,
            style = MonoPriceStyle.copy(fontSize = 12.sp),
            color = MaterialTheme.colorScheme.primary,
            modifier =
              Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                .padding(horizontal = 7.dp, vertical = 2.dp),
          )
        }

        SignalDirectionBadge(
          direction = analysis.direction,
          modifier = Modifier.testTag("signal_status_badge"),
        )
      }

      Text(
        text = "${pair.displayName} • ${pair.formatPrice(analysis.currentPrice)}",
        style = MonoPriceStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val updatedWibLabel =
        remember(analysis.lastUpdatedMillis) {
          SimpleDateFormat("HH:mm:ss 'WIB'", Locale.US)
            .apply { timeZone = TimeZone.getTimeZone("Asia/Jakarta") }
            .format(Date(analysis.lastUpdatedMillis))
        }
      Text(
        text = "Update: $updatedWibLabel • ${analysis.sourceLabel}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (analysis.isFuturesFallback) {
      InfoBannerCard(
        text =
          "Perhatian Exness (${pair.symbol}): Harga memakai feed Futures (GC=F) yang bisa berbeda dari spot Exness. Gunakan jarak pips SL & TP (bukan angka harga mentah).",
        accent = tradingColors.neutralBright,
      )
    }

    if (analysis.isBlockedByNewsFilter && analysis.activeNewsWarning != null) {
      InfoBannerCard(
        text = "Filter Berita High-Impact Aktif: ${analysis.activeNewsWarning}",
        accent = tradingColors.bearishBright,
      )
    }

    if (analysis.cooldownRemainingSeconds > 0L || analysis.isBlockedBySessionFilter) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tradingColors.neutralContainer.copy(alpha = 0.55f))
            .border(
              1.dp,
              tradingColors.neutralBright.copy(alpha = 0.4f),
              RoundedCornerShape(10.dp),
            )
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.Timer,
          contentDescription = null,
          tint = tradingColors.neutralBright,
          modifier = Modifier.size(16.dp),
        )
        val msg =
          if (analysis.isBlockedBySessionFilter) {
            "Filter Sesi WIB Aktif: Scalping M5 ditunggu hingga 14.00–23.00 WIB."
          } else {
            val m = analysis.cooldownRemainingSeconds / 60
            val s = analysis.cooldownRemainingSeconds % 60
            "Cooldown Anti-Spam: ${m}m ${s}d sebelum sinyal berikutnya pada ${pair.symbol}."
          }
        Text(
          text = msg,
          style = MaterialTheme.typography.labelMedium,
          color = tradingColors.neutralBright,
        )
      }
    }

    StrengthMeterBar(
      buyPercent = analysis.buyStrengthPercent,
      sellPercent = analysis.sellStrengthPercent,
    )

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(tradingColors.elevatedSurface)
          .padding(horizontal = 12.dp, vertical = 10.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      IndicatorReadout(
        label = "EMA ${analysis.indicators.fastPeriod}",
        value = pair.formatPrice(analysis.indicators.fastEma),
        color = tradingColors.emaFast,
      )
      IndicatorReadout(
        label = "EMA ${analysis.indicators.slowPeriod}",
        value = pair.formatPrice(analysis.indicators.slowEma),
        color = tradingColors.emaSlow,
      )
      IndicatorReadout(
        label = "RSI (14)",
        value = String.format(Locale.US, "%.1f", analysis.indicators.rsi14),
        color =
          when {
            analysis.indicators.rsi14 >= 70.0 -> tradingColors.bearishBright
            analysis.indicators.rsi14 <= 30.0 -> tradingColors.bullishBright
            else -> MaterialTheme.colorScheme.onSurface
          },
      )
    }

    PriceLevelsGrid(
      analysis = analysis,
      onCopiedMessage = onCopiedMessage,
    )

    // Support/Resistance, Candlestick & Smart Money Concepts (SMC) Confluence Card
    val sr = analysis.indicators.supportResistance
    val candlePat = analysis.indicators.candlestickPattern
    val smc = analysis.indicators.smc

    fun colorForBias(bias: SignalDirection): Color =
      when (bias) {
        SignalDirection.BUY -> tradingColors.bullishBright
        SignalDirection.SELL -> tradingColors.bearishBright
        SignalDirection.WAIT -> tradingColors.neutralBright
      }

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(tradingColors.elevatedSurface)
          .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(12.dp))
          .padding(12.dp)
          .testTag("sr_smc_confluence_card"),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Text(
        text = "Konfluensi S/R, Candlestick & SMC",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Support Terdekat",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = pair.formatPrice(sr.nearestSupport),
            style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = tradingColors.bullishBright,
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = "Resistance Terdekat",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Text(
            text = pair.formatPrice(sr.nearestResistance),
            style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = tradingColors.bearishBright,
          )
        }
      }

      Text(
        text = "Zona Harga: ${sr.zoneStatus}",
        style = MaterialTheme.typography.labelMedium,
        color = colorForBias(sr.bias),
      )

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Candlestick:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = candlePat.patternName,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = colorForBias(candlePat.bias),
          modifier = Modifier.weight(1f),
          textAlign = androidx.compose.ui.text.style.TextAlign.End,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "Struktur SMC:",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
          text = smc.structureLabel,
          style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
          color = colorForBias(smc.structureBias),
          modifier = Modifier.weight(1f),
          textAlign = androidx.compose.ui.text.style.TextAlign.End,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Text(
        text = "FVG: ${smc.fvgLabel} • OB: ${smc.orderBlockLabel}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }

    Column(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.background.copy(alpha = 0.5f))
          .padding(12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = "Alasan Sinyal (${analysis.sourceLabel})",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
      )
      Text(
        text = analysis.reason,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "Sesi: ${analysis.sessionStatus.sessionName} — ${analysis.sessionStatus.detailText}",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun IndicatorReadout(
  label: String,
  value: String,
  color: Color,
) {
  Column {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = value,
      style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
      color = color,
    )
  }
}
