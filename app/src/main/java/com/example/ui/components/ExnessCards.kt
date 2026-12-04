package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EventNote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.EconomicNewsEvent
import com.example.model.ExnessAccountType
import com.example.model.PairSignalAnalysis
import com.example.service.EconomicNewsService
import com.example.service.ExnessRiskCalculator
import com.example.service.NewsFeedState
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.MonoPriceStyle
import java.util.Locale
import kotlinx.coroutines.delay

@Composable
fun ExnessLotCalculatorCard(
  analysis: PairSignalAnalysis,
  accountType: ExnessAccountType,
  balanceUsd: Double,
  riskPercent: Double,
  onSelectAccountType: (ExnessAccountType) -> Unit,
  onUpdateBalanceUsd: (Double) -> Unit,
  onSelectRiskPercent: (Double) -> Unit,
  onCopiedMessage: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val context = LocalContext.current

  var balanceText by remember {
    mutableStateOf(
      if (balanceUsd % 1.0 == 0.0) balanceUsd.toInt().toString()
      else String.format(Locale.US, "%.2f", balanceUsd)
    )
  }
  LaunchedEffect(balanceUsd) {
    val currentParsed = balanceText.replace(",", ".").toDoubleOrNull()
    if (currentParsed == null || kotlin.math.abs(currentParsed - balanceUsd) > 0.005) {
      balanceText =
        if (balanceUsd % 1.0 == 0.0) balanceUsd.toInt().toString()
        else String.format(Locale.US, "%.2f", balanceUsd)
    }
  }
  var copiedLot by remember { mutableStateOf(false) }

  LaunchedEffect(copiedLot) {
    if (copiedLot) {
      delay(1600L)
      copiedLot = false
    }
  }

  val effectiveBalance = balanceText.replace(",", ".").toDoubleOrNull()?.coerceAtLeast(1.0) ?: balanceUsd

  val plan =
    remember(
      analysis.pair,
      accountType,
      effectiveBalance,
      riskPercent,
      analysis.entryPrice,
      analysis.stopLoss,
      analysis.takeProfit,
    ) {
      ExnessRiskCalculator.calculate(
        pair = analysis.pair,
        accountType = accountType,
        balanceUsd = effectiveBalance,
        riskPercent = riskPercent,
        entryPrice = analysis.entryPrice,
        stopLoss = analysis.stopLoss,
        takeProfit = analysis.takeProfit,
      )
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
        .padding(14.dp)
        .testTag("exness_lot_calculator_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = Icons.Rounded.AccountBalanceWallet,
          contentDescription = null,
          tint = MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = "Kalkulator Lot Exness",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "${accountType.title} • Buffer Spread +${String.format(Locale.US, "%.1f", analysis.spreadBufferPips)} pips",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Account Type selector pills (compact horizontal padding so labels never truncate on 360dp)
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      ExnessAccountType.entries.forEach { type ->
        val selected = type == accountType
        Box(
          modifier =
            Modifier
              .weight(1f)
              .heightIn(min = 48.dp)
              .clip(RoundedCornerShape(10.dp))
              .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else tradingColors.elevatedSurface
              )
              .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else tradingColors.cardBorder,
                RoundedCornerShape(10.dp),
              )
              .clickable(role = Role.RadioButton) { onSelectAccountType(type) }
              .padding(horizontal = 4.dp, vertical = 8.dp)
              .testTag("exness_type_${type.name.lowercase()}"),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = type.shortLabel,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            style =
              MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                fontSize = 11.sp,
              ),
            color =
              if (selected) MaterialTheme.colorScheme.primary
              else MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }

    // Balance input (full-width for small-screen clarity) + Risk % selector below
    OutlinedTextField(
      value = balanceText,
      onValueChange = { raw ->
        val filtered = raw.filter { it.isDigit() || it == '.' || it == ',' }
        val normalized = filtered.replace(",", ".")
        val dotIndex = normalized.indexOf('.')
        val cleaned =
          if (dotIndex >= 0) {
            normalized.substring(0, dotIndex + 1) +
              normalized.substring(dotIndex + 1).replace(".", "")
          } else {
            normalized
          }
        balanceText = cleaned
        cleaned.toDoubleOrNull()?.let { parsed ->
          if (parsed >= 1.0) onUpdateBalanceUsd(parsed)
        }
      },
      label = { Text("Saldo Akun (USD)") },
      prefix = { Text("$") },
      singleLine = true,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      modifier = Modifier.fillMaxWidth().testTag("exness_balance_input"),
    )

    Column(
      modifier = Modifier.fillMaxWidth(),
      verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      Text(
        text = "Risiko / Trade",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        listOf(0.5, 1.0, 2.0, 3.0).forEach { pct ->
          val selected = kotlin.math.abs(riskPercent - pct) < 0.05
          FilterChip(
            selected = selected,
            onClick = { onSelectRiskPercent(pct) },
            label = {
              Text(
                text = if (pct % 1.0 == 0.0) "${pct.toInt()}%" else "$pct%",
                maxLines = 1,
                fontSize = 12.sp,
              )
            },
            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
            colors =
              FilterChipDefaults.filterChipColors(
                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                selectedLabelColor = MaterialTheme.colorScheme.primary,
              ),
          )
        }
      }
    }

    // Lot recommendation readout + Copy Lot button
    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(12.dp))
          .background(tradingColors.elevatedSurface)
          .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
          .padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(3.dp),
      ) {
        Text(
          text = "Rekomendasi Volume (${analysis.pair.symbol})",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = "${plan.formattedLots} ${plan.unitLabel}",
          style = MonoPriceStyle.copy(fontSize = 19.sp, fontWeight = FontWeight.Bold),
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text =
            "Risiko: -$${String.format(Locale.US, "%.2f", plan.actualRiskUsd)} • TP: +$${String.format(Locale.US, "%.2f", plan.potentialProfitUsd)}",
          style = MonoPriceStyle.copy(fontSize = 11.sp),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }

      Button(
        onClick = {
          copyTextToClipboard(context, "Lot Exness ${analysis.pair.symbol}", plan.formattedLots)
          copiedLot = true
          onCopiedMessage("Volume ${plan.formattedLots} ${plan.unitLabel} disalin untuk Exness.")
        },
        modifier = Modifier.heightIn(min = 48.dp).testTag("copy_lot_button"),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
      ) {
        Icon(
          imageVector = if (copiedLot) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
          contentDescription = "Salin ukuran lot",
          modifier = Modifier.size(16.dp),
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(if (copiedLot) "Tersalin" else "Salin Lot", maxLines = 1)
      }
    }

    if (plan.isBelowMinimumLot) {
      InfoBannerCard(
        text =
          "Batas risiko $${String.format(Locale.US, "%.2f", plan.targetRiskUsd)} lebih kecil dari 0.01 ${plan.unitLabel}. Pada 0.01 ${plan.unitLabel}, risiko aktual adalah $${String.format(Locale.US, "%.2f", plan.actualRiskUsd)} (pertimbangkan akun Cent atau kurangi SL).",
        accent = tradingColors.neutralBright,
      )
    }
  }
}

@Composable
fun EconomicNewsCard(
  pair: com.example.model.ForexPair,
  newsFeedState: NewsFeedState,
  enforceNewsFilter: Boolean,
  onRefreshNews: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val now = System.currentTimeMillis()
  val events: List<EconomicNewsEvent> =
    when (newsFeedState) {
      is NewsFeedState.Loaded ->
        EconomicNewsService.upcomingEventsForPair(pair, newsFeedState.highImpactEvents, now, limit = 3)
      else -> emptyList()
    }
  val activeDanger =
    when (newsFeedState) {
      is NewsFeedState.Loaded ->
        EconomicNewsService.findActiveDangerNews(pair, newsFeedState.highImpactEvents, now)
      else -> null
    }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(
          1.dp,
          if (activeDanger != null) tradingColors.bearishBright.copy(alpha = 0.65f)
          else tradingColors.cardBorder,
          RoundedCornerShape(18.dp),
        )
        .padding(14.dp)
        .testTag("economic_news_card"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector =
            if (activeDanger != null) Icons.Rounded.WarningAmber else Icons.Rounded.EventNote,
          contentDescription = null,
          tint =
            if (activeDanger != null) tradingColors.bearishBright
            else MaterialTheme.colorScheme.primary,
          modifier = Modifier.size(20.dp),
        )
        Column {
          Text(
            text = "Kalender Berita High-Impact",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text =
              if (enforceNewsFilter) {
                "Filter otomatis ±45 mnt AKTIF (${EconomicNewsService.currenciesForPair(pair).joinToString("/")})"
              } else {
                "Mode pantau saja (Filter berita OFF)"
              },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      IconButton(
        onClick = onRefreshNews,
        modifier = Modifier.minimumInteractiveComponentSize().testTag("refresh_news_button"),
      ) {
        if (newsFeedState is NewsFeedState.Loading) {
          CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
        } else {
          Icon(
            imageVector = Icons.Rounded.Refresh,
            contentDescription = "Perbarui kalender berita ekonomi",
            tint = MaterialTheme.colorScheme.primary,
          )
        }
      }
    }

    if (activeDanger != null) {
      InfoBannerCard(
        text =
          "WASPADA SPREAD EXNESS: Berita High-Impact ${activeDanger.currency} (${activeDanger.title}) pada ${activeDanger.wibTimeLabel}. Hindari entry agresif.",
        accent = tradingColors.bearishBright,
      )
    }

    when (newsFeedState) {
      is NewsFeedState.Loading -> {
        Text(
          text = "Memuat jadwal berita ekonomi High-Impact minggu ini...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
      is NewsFeedState.Error -> {
        InfoBannerCard(
          text = newsFeedState.message,
          accent = tradingColors.neutralBright,
        )
      }
      is NewsFeedState.Loaded -> {
        if (events.isEmpty()) {
          Text(
            text =
              "Tidak ada jadwal berita High-Impact tersisa minggu ini untuk ${pair.symbol}.",
            style = MaterialTheme.typography.bodyMedium,
            color = tradingColors.bullishBright,
          )
        } else {
          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            events.forEach { ev ->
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                  Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                  ) {
                    Text(
                      text = ev.currency,
                      style = MonoPriceStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold),
                      color = tradingColors.bearishBright,
                      modifier =
                        Modifier
                          .clip(RoundedCornerShape(5.dp))
                          .background(tradingColors.bearishContainer)
                          .padding(horizontal = 6.dp, vertical = 2.dp),
                    )
                    Text(
                      text = ev.title,
                      style = MaterialTheme.typography.labelLarge,
                      color = MaterialTheme.colorScheme.onSurface,
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                      modifier = Modifier.weight(1f),
                    )
                  }
                  Text(
                    text =
                      buildString {
                        append(ev.wibTimeLabel)
                        if (ev.forecast.isNotEmpty()) append(" • Perkiraan: ${ev.forecast}")
                        if (ev.previous.isNotEmpty()) append(" • Sebelumnya: ${ev.previous}")
                      },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}
