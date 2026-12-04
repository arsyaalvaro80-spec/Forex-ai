package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.MarketSessionStatus
import com.example.model.PairSignalAnalysis
import com.example.model.SignalDirection
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.MonoPriceStyle
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

fun copyTextToClipboard(context: Context, label: String, text: String) {
  val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
  clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

@Composable
fun SignalDirectionBadge(
  direction: SignalDirection,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val tradingColors = LocalTradingColors.current
  val targetBg =
    when (direction) {
      SignalDirection.BUY -> tradingColors.bullishContainer
      SignalDirection.SELL -> tradingColors.bearishContainer
      SignalDirection.WAIT -> tradingColors.neutralContainer
    }
  val targetAccent =
    when (direction) {
      SignalDirection.BUY -> tradingColors.bullishBright
      SignalDirection.SELL -> tradingColors.bearishBright
      SignalDirection.WAIT -> tradingColors.neutralBright
    }

  val bgColor by animateColorAsState(targetBg, label = "badge_bg")
  val accentColor by animateColorAsState(targetAccent, label = "badge_accent")

  val icon =
    when (direction) {
      SignalDirection.BUY -> Icons.AutoMirrored.Rounded.TrendingUp
      SignalDirection.SELL -> Icons.AutoMirrored.Rounded.TrendingDown
      SignalDirection.WAIT -> Icons.Rounded.HourglassTop
    }

  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(if (compact) 8.dp else 12.dp))
        .background(bgColor)
        .border(1.dp, accentColor.copy(alpha = 0.5f), RoundedCornerShape(if (compact) 8.dp else 12.dp))
        .padding(
          horizontal = if (compact) 8.dp else 14.dp,
          vertical = if (compact) 4.dp else 8.dp,
        ),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = direction.label,
      tint = accentColor,
      modifier = Modifier.size(if (compact) 14.dp else 20.dp),
    )
    Text(
      text = direction.label,
      style =
        if (compact) {
          MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
        } else {
          MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
        },
      color = accentColor,
      maxLines = 1,
      softWrap = false,
    )
  }
}

@Composable
fun StrengthMeterBar(
  buyPercent: Int,
  sellPercent: Int,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val animatedFraction by
    animateFloatAsState(
      targetValue = (buyPercent / 100f).coerceIn(0.02f, 0.98f),
      animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
      label = "buy_strength_fraction",
    )

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
          modifier =
            Modifier.size(8.dp).clip(CircleShape).background(tradingColors.bullishBright)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
          text = "BELI $buyPercent%",
          style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
          color = tradingColors.bullishBright,
        )
      }

      Text(
        text = "Kekuatan Sinyal",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )

      Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
          text = "$sellPercent% JUAL",
          style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
          color = tradingColors.bearishBright,
        )
        Spacer(modifier = Modifier.width(6.dp))
        Box(
          modifier =
            Modifier.size(8.dp).clip(CircleShape).background(tradingColors.bearishBright)
        )
      }
    }

    Spacer(modifier = Modifier.height(8.dp))

    // Dual-sided 0% - 100% progress bar
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(12.dp)
          .clip(RoundedCornerShape(999.dp))
          .background(tradingColors.bearish.copy(alpha = 0.85f))
          .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(999.dp))
    ) {
      Box(
        modifier =
          Modifier
            .fillMaxWidth(animatedFraction)
            .fillMaxHeight()
            .background(
              Brush.horizontalGradient(
                colors = listOf(tradingColors.bullish, tradingColors.bullishBright)
              )
            )
      )
    }
  }
}

@Composable
fun PriceLevelsGrid(
  analysis: PairSignalAnalysis,
  onCopiedMessage: (String) -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val context = LocalContext.current
  val pair = analysis.pair
  val isWait = analysis.direction == SignalDirection.WAIT

  val entryText = pair.formatPrice(analysis.entryPrice)
  val slText = pair.formatPrice(analysis.stopLoss)
  val tpText = pair.formatPrice(analysis.takeProfit)
  val slPips = (abs(analysis.entryPrice - analysis.stopLoss) / pair.pipStep).roundToInt()
  val tpPips = (abs(analysis.takeProfit - analysis.entryPrice) / pair.pipStep).roundToInt()

  var lastCopiedKey by remember(analysis.pair, analysis.lastUpdatedMillis) { mutableStateOf<String?>(null) }

  LaunchedEffect(lastCopiedKey) {
    if (lastCopiedKey != null) {
      delay(1600L)
      lastCopiedKey = null
    }
  }

  fun copyValue(key: String, label: String, value: String, toastMessage: String) {
    copyTextToClipboard(context, label, value)
    lastCopiedKey = key
    onCopiedMessage(toastMessage)
  }

  Column(modifier = modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = if (isWait) "Referensi Level (Menunggu)" else "Rencana Eksekusi Manual",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(1f),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Text(
        text = "R:R ${analysis.riskRewardLabel}",
        style = MonoPriceStyle.copy(fontSize = 11.sp),
        color = MaterialTheme.colorScheme.primary,
        maxLines = 1,
        modifier =
          Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f))
            .padding(horizontal = 8.dp, vertical = 3.dp),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      LevelMetricTile(
        label = "ENTRY",
        value = entryText,
        subLabel = "Ketuk salin",
        accent = MaterialTheme.colorScheme.primary,
        copied = lastCopiedKey == "ENTRY",
        onClick = {
          copyValue(
            key = "ENTRY",
            label = "Entry ${pair.symbol}",
            value = entryText,
            toastMessage = "Entry ${pair.symbol} ($entryText) disalin.",
          )
        },
        modifier = Modifier.weight(1f).testTag("copy_entry_button"),
      )
      LevelMetricTile(
        label = "STOP LOSS",
        value = slText,
        subLabel = "$slPips pips",
        accent = tradingColors.bearishBright,
        copied = lastCopiedKey == "SL",
        onClick = {
          copyValue(
            key = "SL",
            label = "SL ${pair.symbol}",
            value = slText,
            toastMessage = "Stop Loss ${pair.symbol} ($slText) disalin.",
          )
        },
        modifier = Modifier.weight(1f).testTag("copy_sl_button"),
      )
      LevelMetricTile(
        label = "TAKE PROFIT",
        value = tpText,
        subLabel = "$tpPips pips",
        accent = tradingColors.bullishBright,
        copied = lastCopiedKey == "TP",
        onClick = {
          copyValue(
            key = "TP",
            label = "TP ${pair.symbol}",
            value = tpText,
            toastMessage = "Take Profit ${pair.symbol} ($tpText) disalin.",
          )
        },
        modifier = Modifier.weight(1f).testTag("copy_tp_button"),
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedButton(
      onClick = {
        val summary =
          "${pair.symbol} ${analysis.direction.label} (${analysis.timeframeLabel}) | Entry: $entryText | SL: $slText ($slPips pips) | TP: $tpText ($tpPips pips) | R:R ${analysis.riskRewardLabel}"
        copyValue(
          key = "ALL",
          label = "Sinyal ${pair.symbol}",
          value = summary,
          toastMessage = "Ringkasan Entry, SL & TP ${pair.symbol} disalin.",
        )
      },
      modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("copy_all_levels_button"),
      shape = RoundedCornerShape(12.dp),
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Icon(
        imageVector = if (lastCopiedKey == "ALL") Icons.Rounded.Check else Icons.Rounded.ContentCopy,
        contentDescription = "Salin semua level Entry, SL dan TP",
        modifier = Modifier.size(16.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text =
          if (lastCopiedKey == "ALL") {
            "Tersalin ke Clipboard"
          } else {
            "Salin Semua Level (Entry / SL / TP)"
          },
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun LevelMetricTile(
  label: String,
  value: String,
  subLabel: String,
  accent: Color,
  copied: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val borderColor by
    animateColorAsState(
      targetValue = if (copied) accent else accent.copy(alpha = 0.35f),
      label = "tile_copy_border",
    )

  Column(
    modifier =
      modifier
        .heightIn(min = 70.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(
          if (copied) accent.copy(alpha = 0.14f) else tradingColors.elevatedSurface
        )
        .border(if (copied) 1.5.dp else 1.dp, borderColor, RoundedCornerShape(12.dp))
        .clickable(role = Role.Button, onClick = onClick)
        .padding(horizontal = 7.dp, vertical = 9.dp),
    horizontalAlignment = Alignment.Start,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(3.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp, fontWeight = FontWeight.Bold),
        color = accent,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.weight(1f),
      )
      Icon(
        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
        contentDescription = "Salin $label",
        tint = if (copied) accent else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(12.dp),
      )
    }
    Spacer(modifier = Modifier.height(4.dp))
    Text(
      text = value,
      style = MonoPriceStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
      color = MaterialTheme.colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    Spacer(modifier = Modifier.height(2.dp))
    Text(
      text = if (copied) "Tersalin!" else subLabel,
      style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
      color = if (copied) accent else MaterialTheme.colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun SessionStatusPill(
  session: MarketSessionStatus,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val accent =
    if (session.isHighLiquidityWib) tradingColors.bullishBright else tradingColors.neutralBright
  val bg =
    if (session.isHighLiquidityWib) {
      tradingColors.bullishContainer.copy(alpha = 0.65f)
    } else {
      tradingColors.neutralContainer.copy(alpha = 0.65f)
    }

  Row(
    modifier =
      modifier
        .clip(RoundedCornerShape(999.dp))
        .background(bg)
        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(999.dp))
        .padding(horizontal = 10.dp, vertical = 5.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Schedule,
      contentDescription = "Waktu sesi pasar WIB",
      tint = accent,
      modifier = Modifier.size(14.dp),
    )
    Text(
      text = "${session.wibTimeLabel} • ${if (session.isHighLiquidityWib) "Likuiditas Tinggi" else "Di Luar Sesi"}",
      style = MaterialTheme.typography.labelMedium,
      color = accent,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
fun RiskDisclaimerCard(modifier: Modifier = Modifier) {
  val tradingColors = LocalTradingColors.current
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(14.dp))
        .background(tradingColors.elevatedSurface.copy(alpha = 0.7f))
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(14.dp))
        .padding(12.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(10.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Shield,
      contentDescription = "Peringatan risiko eksekusi manual",
      tint = tradingColors.neutralBright,
      modifier = Modifier.size(18.dp).padding(top = 1.dp),
    )
    Column {
      Text(
        text = "Catatan Risiko & Eksekusi Manual",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = stringResource(R.string.risk_disclaimer_short),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
fun InfoBannerCard(
  text: String,
  accent: Color,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(12.dp))
        .background(accent.copy(alpha = 0.12f))
        .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Icon(
      imageVector = Icons.Rounded.Info,
      contentDescription = null,
      tint = accent,
      modifier = Modifier.size(18.dp),
    )
    Text(
      text = text,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
  }
}
