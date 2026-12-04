package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.SignalHistoryEntity
import com.example.model.SignalDirection
import com.example.ui.components.RiskDisclaimerCard
import com.example.ui.components.SignalDirectionBadge
import com.example.ui.components.copyTextToClipboard
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.MonoPriceStyle
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

private enum class HistoryFilter(val label: String) {
  ALL("Semua"),
  BUY("BELI"),
  SELL("JUAL"),
}

@Composable
fun HistoryScreen(
  history: List<SignalHistoryEntity>,
  onDeleteEntry: (Long) -> Unit,
  onClearAll: () -> Unit,
  onShowMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  var selectedFilter by remember { mutableStateOf(HistoryFilter.ALL) }
  var showClearConfirm by remember { mutableStateOf(false) }

  val filtered =
    remember(history, selectedFilter) {
      when (selectedFilter) {
        HistoryFilter.ALL -> history
        HistoryFilter.BUY -> history.filter { it.directionLabel == SignalDirection.BUY.label }
        HistoryFilter.SELL -> history.filter { it.directionLabel == SignalDirection.SELL.label }
      }
    }

  val buyCount = remember(history) { history.count { it.directionLabel == SignalDirection.BUY.label } }
  val sellCount = remember(history) { history.count { it.directionLabel == SignalDirection.SELL.label } }

  if (showClearConfirm) {
    AlertDialog(
      onDismissRequest = { showClearConfirm = false },
      title = { Text("Hapus Semua Riwayat?") },
      text = { Text("Seluruh catatan sinyal BELI & JUAL yang tersimpan di perangkat akan dihapus.") },
      confirmButton = {
        TextButton(
          onClick = {
            onClearAll()
            showClearConfirm = false
          }
        ) {
          Text("Hapus", color = tradingColors.bearishBright)
        }
      },
      dismissButton = {
        TextButton(onClick = { showClearConfirm = false }) { Text("Batal") }
      },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
              text = "Riwayat Sinyal",
              style = MaterialTheme.typography.headlineMedium,
              color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
              text = "Catatan sinyal untuk evaluasi eksekusi manual",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }

          if (history.isNotEmpty()) {
            IconButton(
              onClick = { showClearConfirm = true },
              modifier =
                Modifier
                  .minimumInteractiveComponentSize()
                  .clip(RoundedCornerShape(12.dp))
                  .background(tradingColors.elevatedSurface)
                  .testTag("clear_history_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.DeleteSweep,
                contentDescription = "Hapus semua riwayat",
                tint = tradingColors.bearishBright,
              )
            }
          }
        }
      }

      // Summary + Filter row
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          HistorySummaryPill(
            label = "Total",
            count = history.size,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
          )
          HistorySummaryPill(
            label = "BELI",
            count = buyCount,
            color = tradingColors.bullishBright,
            modifier = Modifier.weight(1f),
          )
          HistorySummaryPill(
            label = "JUAL",
            count = sellCount,
            color = tradingColors.bearishBright,
            modifier = Modifier.weight(1f),
          )
        }
      }

      item {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          HistoryFilter.entries.forEach { filter ->
            FilterChip(
              selected = selectedFilter == filter,
              onClick = { selectedFilter = filter },
              label = { Text(filter.label) },
              modifier = Modifier.heightIn(min = 48.dp),
              colors =
                FilterChipDefaults.filterChipColors(
                  selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                  selectedLabelColor = MaterialTheme.colorScheme.primary,
                ),
            )
          }
        }
      }

      if (filtered.isEmpty()) {
        item {
          Column(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.History,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(44.dp),
            )
            Text(
              text = "Belum Ada Sinyal Tersimpan",
              style = MaterialTheme.typography.titleLarge,
              color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
              text =
                "Saat sinyal BELI atau JUAL muncul dan lolos filter sesi serta cooldown, riwayat akan otomatis tercatat di sini.",
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              textAlign = TextAlign.Center,
            )
          }
        }
      } else {
        items(filtered, key = { it.id }) { item ->
          HistoryEntryCard(
            entry = item,
            onDelete = { onDeleteEntry(item.id) },
            onCopiedMessage = onShowMessage,
          )
        }
      }

      item {
        Spacer(modifier = Modifier.height(4.dp))
        RiskDisclaimerCard()
      }
    }
  }
}

@Composable
private fun HistorySummaryPill(
  label: String,
  count: Int,
  color: androidx.compose.ui.graphics.Color,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(14.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(14.dp))
        .padding(12.dp),
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = count.toString(),
      style = MonoPriceStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
      color = color,
    )
  }
}

@Composable
private fun HistoryEntryCard(
  entry: SignalHistoryEntity,
  onDelete: () -> Unit,
  onCopiedMessage: (String) -> Unit,
) {
  val tradingColors = LocalTradingColors.current
  val context = LocalContext.current
  val direction =
    if (entry.directionLabel == SignalDirection.BUY.label) {
      SignalDirection.BUY
    } else {
      SignalDirection.SELL
    }

  val formattedTime =
    remember(entry.timestampMillis) {
      val sdf = SimpleDateFormat("dd MMM HH:mm 'WIB'", Locale.forLanguageTag("id-ID"))
      sdf.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
      sdf.format(Date(entry.timestampMillis))
    }

  Column(
    modifier =
      Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(16.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(16.dp))
        .padding(14.dp)
        .testTag("history_item_${entry.id}"),
    verticalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(
        modifier = Modifier.weight(1f).padding(end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        SignalDirectionBadge(direction = direction, compact = true)
        Column {
          Text(
            text = "${entry.pairSymbol} • ${entry.timeframeLabel}",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )
          Text(
            text = "$formattedTime • ${entry.modeTitle}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      IconButton(
        onClick = onDelete,
        modifier = Modifier.minimumInteractiveComponentSize(),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteOutline,
          contentDescription = "Hapus entri riwayat",
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Row(
      modifier =
        Modifier
          .fillMaxWidth()
          .clip(RoundedCornerShape(10.dp))
          .background(tradingColors.elevatedSurface)
          .padding(horizontal = 6.dp, vertical = 4.dp),
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      HistoryPriceColumn(
        label = "Entry",
        value = entry.entryPriceFormatted,
        color = MaterialTheme.colorScheme.primary,
        onClick = {
          copyTextToClipboard(context, "Entry ${entry.pairSymbol}", entry.entryPriceFormatted)
          onCopiedMessage("Entry ${entry.pairSymbol} (${entry.entryPriceFormatted}) disalin.")
        },
      )
      HistoryPriceColumn(
        label = "SL",
        value = entry.stopLossFormatted,
        color = tradingColors.bearishBright,
        onClick = {
          copyTextToClipboard(context, "SL ${entry.pairSymbol}", entry.stopLossFormatted)
          onCopiedMessage("Stop Loss ${entry.pairSymbol} (${entry.stopLossFormatted}) disalin.")
        },
      )
      HistoryPriceColumn(
        label = "TP",
        value = entry.takeProfitFormatted,
        color = tradingColors.bullishBright,
        onClick = {
          copyTextToClipboard(context, "TP ${entry.pairSymbol}", entry.takeProfitFormatted)
          onCopiedMessage("Take Profit ${entry.pairSymbol} (${entry.takeProfitFormatted}) disalin.")
        },
      )
      HistoryPriceColumn(
        label = "Kekuatan",
        value = "${entry.strengthPercent}%",
        color = MaterialTheme.colorScheme.onSurface,
        onClick = null,
      )
    }

    Text(
      text = "${entry.reason} (${entry.sourceLabel})",
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun HistoryPriceColumn(
  label: String,
  value: String,
  color: androidx.compose.ui.graphics.Color,
  onClick: (() -> Unit)?,
) {
  Column(
    modifier =
      Modifier
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(8.dp))
        .then(
          if (onClick != null) {
            Modifier.clickable(role = Role.Button, onClick = onClick)
          } else {
            Modifier
          }
        )
        .padding(horizontal = 6.dp, vertical = 6.dp),
    verticalArrangement = Arrangement.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
      text = value,
      style = MonoPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
      color = color,
    )
  }
}
