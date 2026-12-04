package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.PairSignalAnalysis
import com.example.model.SignalDirection
import com.example.ui.theme.LocalTradingColors
import com.example.ui.theme.MonoPriceStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

@Composable
fun CandlestickIndicatorChart(
  analysis: PairSignalAnalysis,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  val visibleCount = 45
  val candles = analysis.candles.takeLast(visibleCount)
  val fastSeries = analysis.indicators.fastEmaSeries.takeLast(candles.size)
  val slowSeries = analysis.indicators.slowEmaSeries.takeLast(candles.size)
  val rsiSeries = analysis.indicators.rsiSeries.takeLast(candles.size)

  val gridColor = tradingColors.cardBorder.copy(alpha = 0.55f)
  val bullColor = tradingColors.bullish
  val bearColor = tradingColors.bearish
  val fastColor = tradingColors.emaFast
  val slowColor = tradingColors.emaSlow
  val neutralColor = tradingColors.neutral

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
        .padding(14.dp)
  ) {
    // Legend header
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "Grafik OHLC • ${analysis.timeframeLabel}",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LegendDot(color = fastColor, label = "EMA ${analysis.indicators.fastPeriod}")
        LegendDot(color = slowColor, label = "EMA ${analysis.indicators.slowPeriod}")
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    if (candles.isEmpty()) {
      Box(
        modifier = Modifier.fillMaxWidth().height(190.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = "Memuat data candle OHLC...",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      }
    } else {
      // Price & EMA Canvas
      Canvas(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(185.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .padding(vertical = 8.dp, horizontal = 6.dp)
      ) {
        val w = size.width
        val h = size.height

        var minPrice = candles.minOf { it.low }
        var maxPrice = candles.maxOf { it.high }

        fastSeries.filterNotNull().forEach {
          minPrice = min(minPrice, it)
          maxPrice = max(maxPrice, it)
        }
        slowSeries.filterNotNull().forEach {
          minPrice = min(minPrice, it)
          maxPrice = max(maxPrice, it)
        }

        if (analysis.direction != SignalDirection.WAIT) {
          minPrice = min(minPrice, min(analysis.stopLoss, analysis.takeProfit))
          maxPrice = max(maxPrice, max(analysis.stopLoss, analysis.takeProfit))
        }

        val visibleRange = (maxPrice - minPrice).coerceAtLeast(analysis.pair.pipStep * 4.0)
        val sr = analysis.indicators.supportResistance
        if (sr.nearestSupport >= minPrice - visibleRange * 0.45) {
          minPrice = min(minPrice, sr.nearestSupport)
        }
        if (sr.nearestResistance <= maxPrice + visibleRange * 0.45) {
          maxPrice = max(maxPrice, sr.nearestResistance)
        }

        val range = (maxPrice - minPrice).coerceAtLeast(analysis.pair.pipStep * 4.0)
        val pad = range * 0.08
        val effectiveMin = minPrice - pad
        val effectiveMax = maxPrice + pad
        val effectiveRange = effectiveMax - effectiveMin

        fun yForPrice(price: Double): Float {
          val norm = ((price - effectiveMin) / effectiveRange).toFloat().coerceIn(0f, 1f)
          return h * (1f - norm)
        }

        // Draw SMC Fair Value Gap (FVG) shaded imbalance zone if visible in chart range
        analysis.indicators.smc.fvgZone?.let { fvg ->
          if (fvg.high >= effectiveMin && fvg.low <= effectiveMax) {
            val topY = yForPrice(min(fvg.high, effectiveMax))
            val bottomY = yForPrice(max(fvg.low, effectiveMin))
            val fvgColor =
              if (fvg.bias == SignalDirection.BUY) bullColor.copy(alpha = 0.14f)
              else bearColor.copy(alpha = 0.14f)
            drawRect(
              color = fvgColor,
              topLeft = Offset(0f, min(topY, bottomY)),
              size = Size(w, max(abs(bottomY - topY), 4f)),
            )
          }
        }

        // Support & Resistance subtle dotted reference lines when within visible Y-range
        val srDash = PathEffect.dashPathEffect(floatArrayOf(4f, 6f), 0f)
        if (sr.nearestSupport in effectiveMin..effectiveMax) {
          drawLine(
            color = bullColor.copy(alpha = 0.45f),
            start = Offset(0f, yForPrice(sr.nearestSupport)),
            end = Offset(w, yForPrice(sr.nearestSupport)),
            strokeWidth = 1.6f,
            pathEffect = srDash,
          )
        }
        if (sr.nearestResistance in effectiveMin..effectiveMax) {
          drawLine(
            color = bearColor.copy(alpha = 0.45f),
            start = Offset(0f, yForPrice(sr.nearestResistance)),
            end = Offset(w, yForPrice(sr.nearestResistance)),
            strokeWidth = 1.6f,
            pathEffect = srDash,
          )
        }

        // Horizontal grid lines
        for (step in 1..3) {
          val gy = h * (step / 4f)
          drawLine(
            color = gridColor,
            start = Offset(0f, gy),
            end = Offset(w, gy),
            strokeWidth = 1f,
          )
        }

        // Entry / SL / TP reference lines when active signal
        if (analysis.direction != SignalDirection.WAIT) {
          val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
          drawLine(
            color = fastColor.copy(alpha = 0.7f),
            start = Offset(0f, yForPrice(analysis.entryPrice)),
            end = Offset(w, yForPrice(analysis.entryPrice)),
            strokeWidth = 2f,
            pathEffect = dash,
          )
          drawLine(
            color = bearColor.copy(alpha = 0.75f),
            start = Offset(0f, yForPrice(analysis.stopLoss)),
            end = Offset(w, yForPrice(analysis.stopLoss)),
            strokeWidth = 2f,
            pathEffect = dash,
          )
          drawLine(
            color = bullColor.copy(alpha = 0.75f),
            start = Offset(0f, yForPrice(analysis.takeProfit)),
            end = Offset(w, yForPrice(analysis.takeProfit)),
            strokeWidth = 2f,
            pathEffect = dash,
          )
        }

        val slotW = w / candles.size.toFloat()
        val bodyW = (slotW * 0.62f).coerceIn(3f, 14f)

        // Draw OHLC candles
        candles.forEachIndexed { idx, c ->
          val cx = idx * slotW + slotW / 2f
          val isBull = c.close >= c.open
          val color = if (isBull) bullColor else bearColor

          val yHigh = yForPrice(c.high)
          val yLow = yForPrice(c.low)
          val yOpen = yForPrice(c.open)
          val yClose = yForPrice(c.close)

          // Wick
          drawLine(
            color = color,
            start = Offset(cx, yHigh),
            end = Offset(cx, yLow),
            strokeWidth = 2f,
            cap = StrokeCap.Round,
          )

          // Body
          val top = min(yOpen, yClose)
          val bodyHeight = max(abs(yClose - yOpen), 2.5f)
          drawRect(
            color = color,
            topLeft = Offset(cx - bodyW / 2f, top),
            size = Size(bodyW, bodyHeight),
          )
        }

        // Draw Slow EMA line
        val slowPath = Path()
        var slowStarted = false
        slowSeries.forEachIndexed { idx, value ->
          if (value != null) {
            val x = idx * slotW + slotW / 2f
            val y = yForPrice(value)
            if (!slowStarted) {
              slowPath.moveTo(x, y)
              slowStarted = true
            } else {
              slowPath.lineTo(x, y)
            }
          }
        }
        if (slowStarted) {
          drawPath(
            path = slowPath,
            color = slowColor,
            style = Stroke(width = 3.2f, cap = StrokeCap.Round),
          )
        }

        // Draw Fast EMA line
        val fastPath = Path()
        var fastStarted = false
        fastSeries.forEachIndexed { idx, value ->
          if (value != null) {
            val x = idx * slotW + slotW / 2f
            val y = yForPrice(value)
            if (!fastStarted) {
              fastPath.moveTo(x, y)
              fastStarted = true
            } else {
              fastPath.lineTo(x, y)
            }
          }
        }
        if (fastStarted) {
          drawPath(
            path = fastPath,
            color = fastColor,
            style = Stroke(width = 3.2f, cap = StrokeCap.Round),
          )
        }
      }

      Spacer(modifier = Modifier.height(10.dp))

      // RSI(14) Oscillator Strip
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = "RSI (14) Wilder",
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val rsiText = String.format(Locale.US, "%.1f", analysis.indicators.rsi14)
        val rsiStatusColor =
          when {
            analysis.indicators.rsi14 >= 70.0 -> bearColor
            analysis.indicators.rsi14 <= 30.0 -> bullColor
            else -> fastColor
          }
        Text(
          text = "RSI: $rsiText",
          style = MonoPriceStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
          color = rsiStatusColor,
        )
      }

      Spacer(modifier = Modifier.height(6.dp))

      Canvas(
        modifier =
          Modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.background.copy(alpha = 0.65f))
            .padding(vertical = 6.dp, horizontal = 6.dp)
      ) {
        val w = size.width
        val h = size.height
        fun yForRsi(rsi: Double): Float {
          val clamped = rsi.coerceIn(0.0, 100.0) / 100.0
          return h * (1f - clamped.toFloat())
        }

        val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
        drawLine(
          color = bearColor.copy(alpha = 0.45f),
          start = Offset(0f, yForRsi(70.0)),
          end = Offset(w, yForRsi(70.0)),
          strokeWidth = 1.5f,
          pathEffect = dash,
        )
        drawLine(
          color = neutralColor.copy(alpha = 0.35f),
          start = Offset(0f, yForRsi(50.0)),
          end = Offset(w, yForRsi(50.0)),
          strokeWidth = 1f,
          pathEffect = dash,
        )
        drawLine(
          color = bullColor.copy(alpha = 0.45f),
          start = Offset(0f, yForRsi(30.0)),
          end = Offset(w, yForRsi(30.0)),
          strokeWidth = 1.5f,
          pathEffect = dash,
        )

        val slotW = w / candles.size.toFloat()
        val rsiPath = Path()
        var started = false
        rsiSeries.forEachIndexed { idx, value ->
          if (value != null) {
            val x = idx * slotW + slotW / 2f
            val y = yForRsi(value)
            if (!started) {
              rsiPath.moveTo(x, y)
              started = true
            } else {
              rsiPath.lineTo(x, y)
            }
          }
        }
        if (started) {
          drawPath(
            path = rsiPath,
            color = fastColor,
            style = Stroke(width = 2.6f, cap = StrokeCap.Round),
          )
        }
      }
    }
  }
}

@Composable
private fun LegendDot(color: Color, label: String) {
  Row(
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(5.dp),
  ) {
    Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
  }
}
