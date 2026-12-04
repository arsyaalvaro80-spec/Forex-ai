package com.example.service

import com.example.model.Candle
import com.example.model.CandlestickPatternResult
import com.example.model.EconomicNewsEvent
import com.example.model.ExnessAccountType
import com.example.model.ForexPair
import com.example.model.IndicatorSnapshot
import com.example.model.MarketSessionStatus
import com.example.model.PairSignalAnalysis
import com.example.model.PriceZone
import com.example.model.SignalDirection
import com.example.model.SmcSnapshot
import com.example.model.SupportResistanceSnapshot
import com.example.model.TradingMode
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object TechnicalIndicators {

  /**
   * Computes Exponential Moving Average (EMA) on chronological closes (oldest -> newest).
   * Seeds the first EMA value at index (period - 1) using Simple Moving Average.
   */
  fun calculateEmaSeries(closes: List<Double>, period: Int): List<Double?> {
    if (period <= 0 || closes.size < period) {
      return List(closes.size) { null }
    }
    val result = MutableList<Double?>(closes.size) { null }
    var sum = 0.0
    for (i in 0 until period) {
      sum += closes[i]
    }
    var prevEma = sum / period
    result[period - 1] = prevEma

    val multiplier = 2.0 / (period + 1).toDouble()
    for (i in period until closes.size) {
      val ema = (closes[i] - prevEma) * multiplier + prevEma
      result[i] = ema
      prevEma = ema
    }
    return result
  }

  /**
   * Computes Wilder's Smoothed RSI (14) on chronological closes (oldest -> newest).
   */
  fun calculateRsiWilderSeries(closes: List<Double>, period: Int = 14): List<Double?> {
    if (period <= 0 || closes.size <= period) {
      return List(closes.size) { null }
    }
    val result = MutableList<Double?>(closes.size) { null }
    var gainSum = 0.0
    var lossSum = 0.0

    for (i in 1..period) {
      val delta = closes[i] - closes[i - 1]
      if (delta >= 0.0) {
        gainSum += delta
      } else {
        lossSum += -delta
      }
    }

    var avgGain = gainSum / period
    var avgLoss = lossSum / period
    result[period] = rsiFromAverages(avgGain, avgLoss)

    for (i in (period + 1) until closes.size) {
      val delta = closes[i] - closes[i - 1]
      val currentGain = if (delta > 0.0) delta else 0.0
      val currentLoss = if (delta < 0.0) -delta else 0.0

      avgGain = ((avgGain * (period - 1)) + currentGain) / period
      avgLoss = ((avgLoss * (period - 1)) + currentLoss) / period
      result[i] = rsiFromAverages(avgGain, avgLoss)
    }

    return result
  }

  private fun rsiFromAverages(avgGain: Double, avgLoss: Double): Double {
    if (avgLoss == 0.0 && avgGain == 0.0) return 50.0
    if (avgLoss == 0.0) return 100.0
    if (avgGain == 0.0) return 0.0
    val rs = avgGain / avgLoss
    return 100.0 - (100.0 / (1.0 + rs))
  }

  /**
   * Computes Wilder's ATR(14) from chronological OHLC candles.
   */
  fun calculateAtr14(candles: List<Candle>, period: Int = 14): Double? {
    if (candles.size <= period) return null
    var trSum = 0.0
    for (i in 1..period) {
      val current = candles[i]
      val prevClose = candles[i - 1].close
      val tr =
        max(
          current.high - current.low,
          max(abs(current.high - prevClose), abs(current.low - prevClose)),
        )
      trSum += tr
    }
    var atr = trSum / period
    for (i in (period + 1) until candles.size) {
      val current = candles[i]
      val prevClose = candles[i - 1].close
      val tr =
        max(
          current.high - current.low,
          max(abs(current.high - prevClose), abs(current.low - prevClose)),
        )
      atr = ((atr * (period - 1)) + tr) / period
    }
    return atr
  }

  /**
   * Detects nearest Support and Resistance levels from swing fractals (5-bar pivot).
   */
  fun detectSupportResistance(
    candles: List<Candle>,
    currentPrice: Double,
    atr14: Double,
    pair: ForexPair,
  ): SupportResistanceSnapshot {
    if (candles.size < 7) {
      return SupportResistanceSnapshot(
        nearestSupport = currentPrice - atr14 * 1.5,
        nearestResistance = currentPrice + atr14 * 1.5,
        zoneStatus = "Area Tengah",
        bias = SignalDirection.WAIT,
      )
    }

    val window = candles.takeLast(120)
    val swingHighs = mutableListOf<Double>()
    val swingLows = mutableListOf<Double>()

    for (i in 2 until window.size - 2) {
      val h = window[i].high
      if (
        h >= window[i - 1].high &&
          h >= window[i - 2].high &&
          h >= window[i + 1].high &&
          h >= window[i + 2].high
      ) {
        swingHighs.add(h)
      }
      val l = window[i].low
      if (
        l <= window[i - 1].low &&
          l <= window[i - 2].low &&
          l <= window[i + 1].low &&
          l <= window[i + 2].low
      ) {
        swingLows.add(l)
      }
    }

    val fallbackLow = window.minOf { it.low }
    val fallbackHigh = window.maxOf { it.high }

    val nearestSupport =
      swingLows.filter { it < currentPrice - pair.pipStep * 2 }.maxOrNull()
        ?: min(fallbackLow, currentPrice - atr14)

    val nearestResistance =
      swingHighs.filter { it > currentPrice + pair.pipStep * 2 }.minOrNull()
        ?: max(fallbackHigh, currentPrice + atr14)

    val proximityThreshold = atr14 * 0.90
    val nearSupport = abs(currentPrice - nearestSupport) <= proximityThreshold
    val nearResistance = abs(nearestResistance - currentPrice) <= proximityThreshold

    val (zoneStatus, bias) =
      when {
        nearSupport && !nearResistance -> "Dekat Support (Potensi Pantul Naik)" to SignalDirection.BUY
        nearResistance && !nearSupport ->
          "Dekat Resistance (Potensi Tolak Turun)" to SignalDirection.SELL
        else -> "Area Tengah (Mid-Range)" to SignalDirection.WAIT
      }

    return SupportResistanceSnapshot(
      nearestSupport = nearestSupport,
      nearestResistance = nearestResistance,
      zoneStatus = zoneStatus,
      bias = bias,
    )
  }

  /**
   * Detects classic Price Action Candlestick Patterns on the latest completed/current candles.
   */
  fun detectCandlestickPattern(
    candles: List<Candle>,
    pair: ForexPair,
  ): CandlestickPatternResult {
    if (candles.size < 2) {
      return CandlestickPatternResult("Data Kurang", SignalDirection.WAIT)
    }
    val prev = candles[candles.size - 2]
    val curr = candles[candles.size - 1]

    val currBody = abs(curr.close - curr.open)
    val prevBody = abs(prev.close - prev.open)
    val currRange = (curr.high - curr.low).coerceAtLeast(pair.pipStep)
    val upperWick = curr.high - max(curr.open, curr.close)
    val lowerWick = min(curr.open, curr.close) - curr.low

    val currBull = curr.close > curr.open
    val currBear = curr.close < curr.open
    val prevBull = prev.close > prev.open
    val prevBear = prev.close < prev.open

    return when {
      // Bullish Engulfing
      prevBear &&
        currBull &&
        curr.close >= prev.open &&
        curr.open <= prev.close &&
        currBody > prevBody * 0.9 ->
        CandlestickPatternResult("Bullish Engulfing", SignalDirection.BUY)

      // Bearish Engulfing
      prevBull &&
        currBear &&
        curr.close <= prev.open &&
        curr.open >= prev.close &&
        currBody > prevBody * 0.9 ->
        CandlestickPatternResult("Bearish Engulfing", SignalDirection.SELL)

      // Bullish Pin Bar / Hammer
      lowerWick >= currBody * 2.0 && lowerWick > currRange * 0.50 && upperWick <= currRange * 0.25 ->
        CandlestickPatternResult("Bullish Pin Bar (Hammer)", SignalDirection.BUY)

      // Bearish Pin Bar / Shooting Star
      upperWick >= currBody * 2.0 && upperWick > currRange * 0.50 && lowerWick <= currRange * 0.25 ->
        CandlestickPatternResult("Bearish Pin Bar (Shooting Star)", SignalDirection.SELL)

      // Doji
      currBody <= currRange * 0.16 ->
        CandlestickPatternResult("Doji (Indecision)", SignalDirection.WAIT)

      // Strong directional marubozu-like candle
      currBull && currBody >= currRange * 0.65 ->
        CandlestickPatternResult("Candle Impulsif Bullish", SignalDirection.BUY)

      currBear && currBody >= currRange * 0.65 ->
        CandlestickPatternResult("Candle Impulsif Bearish", SignalDirection.SELL)

      else -> CandlestickPatternResult("Price Action Netral", SignalDirection.WAIT)
    }
  }

  /**
   * Detects Smart Money Concepts (SMC): Market Structure (BOS / CHoCH),
   * unfilled Fair Value Gap (FVG), and recent Order Block (OB).
   */
  fun detectSmcStructure(
    candles: List<Candle>,
    currentPrice: Double,
    atr14: Double,
    pair: ForexPair,
  ): SmcSnapshot {
    if (candles.size < 15) {
      return SmcSnapshot(
        structureLabel = "Konsolidasi Struktur",
        structureBias = SignalDirection.WAIT,
        fvgZone = null,
        fvgLabel = "Tidak ada FVG aktif",
        orderBlockZone = null,
        orderBlockLabel = "Tidak ada OB aktif",
      )
    }

    val window = candles.takeLast(80)
    val swingHighs = mutableListOf<Pair<Int, Double>>()
    val swingLows = mutableListOf<Pair<Int, Double>>()

    for (i in 2 until window.size - 2) {
      val h = window[i].high
      if (
        h >= window[i - 1].high &&
          h >= window[i - 2].high &&
          h >= window[i + 1].high &&
          h >= window[i + 2].high
      ) {
        swingHighs.add(i to h)
      }
      val l = window[i].low
      if (
        l <= window[i - 1].low &&
          l <= window[i - 2].low &&
          l <= window[i + 1].low &&
          l <= window[i + 2].low
      ) {
        swingLows.add(i to l)
      }
    }

    val latestClose = window.last().close
    val lastSwingHigh = swingHighs.lastOrNull()?.second
    val prevSwingHigh = swingHighs.dropLast(1).lastOrNull()?.second
    val lastSwingLow = swingLows.lastOrNull()?.second
    val prevSwingLow = swingLows.dropLast(1).lastOrNull()?.second

    val priorBearish =
      prevSwingHigh != null && lastSwingHigh != null && lastSwingHigh < prevSwingHigh
    val priorBullish =
      prevSwingLow != null && lastSwingLow != null && lastSwingLow > prevSwingLow

    val (structureLabel, structureBias) =
      when {
        lastSwingHigh != null && latestClose > lastSwingHigh -> {
          if (priorBearish) {
            "Bullish CHoCH (Perubahan Arah)" to SignalDirection.BUY
          } else {
            "Bullish BOS (Break of Structure)" to SignalDirection.BUY
          }
        }
        lastSwingLow != null && latestClose < lastSwingLow -> {
          if (priorBullish) {
            "Bearish CHoCH (Perubahan Arah)" to SignalDirection.SELL
          } else {
            "Bearish BOS (Break of Structure)" to SignalDirection.SELL
          }
        }
        priorBullish -> "Struktur Higher-Low (Bullish)" to SignalDirection.BUY
        priorBearish -> "Struktur Lower-High (Bearish)" to SignalDirection.SELL
        else -> "Konsolidasi Struktur" to SignalDirection.WAIT
      }

    // Detect most recent unfilled Fair Value Gap (FVG) in last 30 bars
    var latestFvg: PriceZone? = null
    var latestFvgLabel = "Tidak ada FVG aktif"
    val fvgStart = (window.size - 30).coerceAtLeast(2)
    for (i in window.size - 1 downTo fvgStart) {
      val c0 = window[i - 2]
      val c2 = window[i]
      // Bullish FVG: gap between c0.high and c2.low
      if (c2.low > c0.high + pair.pipStep) {
        val gapLow = c0.high
        val gapHigh = c2.low
        val afterIdx = (i + 1).coerceAtMost(window.size)
        val filled = window.subList(afterIdx, window.size).any { it.low <= gapLow }
        if (!filled && currentPrice >= gapLow - atr14) {
          latestFvg = PriceZone(gapLow, gapHigh, SignalDirection.BUY)
          latestFvgLabel =
            "Bullish FVG (${pair.formatPrice(gapLow)}–${pair.formatPrice(gapHigh)})"
          break
        }
      }
      // Bearish FVG: gap between c2.high and c0.low
      if (c2.high < c0.low - pair.pipStep) {
        val gapLow = c2.high
        val gapHigh = c0.low
        val afterIdx = (i + 1).coerceAtMost(window.size)
        val filled = window.subList(afterIdx, window.size).any { it.high >= gapHigh }
        if (!filled && currentPrice <= gapHigh + atr14) {
          latestFvg = PriceZone(gapLow, gapHigh, SignalDirection.SELL)
          latestFvgLabel =
            "Bearish FVG (${pair.formatPrice(gapLow)}–${pair.formatPrice(gapHigh)})"
          break
        }
      }
    }

    // Detect recent Order Block (last opposite candle before impulsive move)
    var latestOb: PriceZone? = null
    var latestObLabel = "Belum ada OB signifikan"
    val obStart = (window.size - 35).coerceAtLeast(1)
    for (i in window.size - 2 downTo obStart) {
      val base = window[i]
      val impulse = window[i + 1]
      val impulseBody = abs(impulse.close - impulse.open)
      if (impulseBody >= atr14 * 0.9) {
        if (base.close < base.open && impulse.close > impulse.open) {
          latestOb = PriceZone(base.low, base.high, SignalDirection.BUY)
          val inside = currentPrice in base.low..base.high + atr14 * 0.4
          latestObLabel =
            if (inside) {
              "Retest Bullish OB (${pair.formatPrice(base.low)}–${pair.formatPrice(base.high)})"
            } else {
              "Bullish OB (${pair.formatPrice(base.low)}–${pair.formatPrice(base.high)})"
            }
          break
        } else if (base.close > base.open && impulse.close < impulse.open) {
          latestOb = PriceZone(base.low, base.high, SignalDirection.SELL)
          val inside = currentPrice in (base.low - atr14 * 0.4)..base.high
          latestObLabel =
            if (inside) {
              "Retest Bearish OB (${pair.formatPrice(base.low)}–${pair.formatPrice(base.high)})"
            } else {
              "Bearish OB (${pair.formatPrice(base.low)}–${pair.formatPrice(base.high)})"
            }
          break
        }
      }
    }

    return SmcSnapshot(
      structureLabel = structureLabel,
      structureBias = structureBias,
      fvgZone = latestFvg,
      fvgLabel = latestFvgLabel,
      orderBlockZone = latestOb,
      orderBlockLabel = latestObLabel,
    )
  }

  fun isForexMarketWeekendClosed(nowMillis: Long = System.currentTimeMillis()): Boolean {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"))
    calendar.timeInMillis = nowMillis
    val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    return (dayOfWeek == Calendar.SATURDAY && hour >= 5) ||
      dayOfWeek == Calendar.SUNDAY ||
      (dayOfWeek == Calendar.MONDAY && hour < 4)
  }

  /**
   * Checks current Jakarta/WIB (UTC+7) trading session liquidity.
   * High liquidity London & New York window: 14:00 - 23:00 WIB.
   */
  fun getCurrentWibSessionStatus(nowMillis: Long = System.currentTimeMillis()): MarketSessionStatus {
    val calendar = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta"))
    calendar.timeInMillis = nowMillis
    val hour = calendar.get(Calendar.HOUR_OF_DAY)
    val minute = calendar.get(Calendar.MINUTE)
    val wibTimeLabel = String.format(Locale.US, "%02d:%02d WIB", hour, minute)

    val isWeekendClosed = isForexMarketWeekendClosed(nowMillis)

    return when {
      isWeekendClosed ->
        MarketSessionStatus(
          isHighLiquidityWib = false,
          sessionName = "Pasar Forex Tutup (Akhir Pekan)",
          wibTimeLabel = wibTimeLabel,
          detailText = "Pasar Forex libur Sabtu 05.00 – Senin 04.00 WIB. Harga menampilkan penutupan terakhir.",
        )
      hour in 19 until 23 ->
        MarketSessionStatus(
          isHighLiquidityWib = true,
          sessionName = "Overlap London & New York",
          wibTimeLabel = wibTimeLabel,
          detailText = "Likuiditas puncak (14.00–23.00 WIB). Ideal untuk Scalping & Trending.",
        )
      hour in 14 until 19 ->
        MarketSessionStatus(
          isHighLiquidityWib = true,
          sessionName = "Sesi London Aktif",
          wibTimeLabel = wibTimeLabel,
          detailText = "Jendela likuiditas tinggi aktif (14.00–23.00 WIB).",
        )
      hour in 7 until 14 ->
        MarketSessionStatus(
          isHighLiquidityWib = false,
          sessionName = "Sesi Asia / Tokyo",
          wibTimeLabel = wibTimeLabel,
          detailText = "Di luar jam likuiditas utama (14.00–23.00 WIB). Scalping M5 difilter.",
        )
      else ->
        MarketSessionStatus(
          isHighLiquidityWib = false,
          sessionName = "Sesi Pasca-NY / Rollover",
          wibTimeLabel = wibTimeLabel,
          detailText = "Spread cenderung lebar di luar 14.00–23.00 WIB. Scalping M5 ditahan.",
        )
    }
  }

  /**
   * Evaluates chronological candles across EMA, Wilder RSI(14), Support/Resistance,
   * Candlestick Price Action, and SMC (BOS/CHoCH, FVG, Order Block).
   */
  fun analyzePair(
    pair: ForexPair,
    mode: TradingMode,
    timeframeLabel: String,
    candlesInput: List<Candle>,
    sourceLabel: String,
    enforceWibSessionFilter: Boolean,
    cooldownRemainingSeconds: Long,
    exnessAccountType: ExnessAccountType = ExnessAccountType.STANDARD,
    isFuturesFallback: Boolean = false,
    activeDangerNews: EconomicNewsEvent? = null,
    nowMillis: Long = System.currentTimeMillis(),
  ): PairSignalAnalysis {
    val candles = candlesInput.sortedBy { it.timestampMillis }
    val closes = candles.map { it.close }
    val fastPeriod = if (mode == TradingMode.TRENDING) 50 else 9
    val slowPeriod = if (mode == TradingMode.TRENDING) 200 else 21

    val fastSeries = calculateEmaSeries(closes, fastPeriod)
    val slowSeries = calculateEmaSeries(closes, slowPeriod)
    val rsiSeries = calculateRsiWilderSeries(closes, 14)

    val currentCandle = candles.lastOrNull()
    val currentPrice = currentCandle?.close ?: pair.basePrice
    val fastEma = fastSeries.lastOrNull() ?: currentPrice
    val slowEma = slowSeries.lastOrNull() ?: currentPrice
    val prevFastEma = fastSeries.dropLast(1).lastOrNull() ?: fastEma
    val prevSlowEma = slowSeries.dropLast(1).lastOrNull() ?: slowEma
    val rsi14 = rsiSeries.lastOrNull() ?: 50.0
    val atr14 = (calculateAtr14(candles, 14) ?: pair.defaultAtr).coerceAtLeast(pair.pipStep * 6)

    val sessionStatus = getCurrentWibSessionStatus(nowMillis)
    val srSnapshot = detectSupportResistance(candles, currentPrice, atr14, pair)
    val candlePattern = detectCandlestickPattern(candles, pair)
    val smcSnapshot = detectSmcStructure(candles, currentPrice, atr14, pair)

    // Unified Confluence Strength (0% - 100%)
    val emaSpreadNormalized = ((fastEma - slowEma) / atr14).coerceIn(-2.5, 2.5)
    val emaAlignScore = (emaSpreadNormalized / 2.5) * 22.0

    val priceVsFastNormalized = ((currentPrice - fastEma) / atr14).coerceIn(-1.5, 1.5)
    val priceScore = (priceVsFastNormalized / 1.5) * 8.0

    val rsiScore = (((rsi14 - 50.0) / 25.0) * 10.0).coerceIn(-10.0, 10.0)

    val srScore =
      when (srSnapshot.bias) {
        SignalDirection.BUY -> 4.0
        SignalDirection.SELL -> -4.0
        SignalDirection.WAIT -> 0.0
      }

    val patternScore =
      when (candlePattern.bias) {
        SignalDirection.BUY -> 3.0
        SignalDirection.SELL -> -3.0
        SignalDirection.WAIT -> 0.0
      }

    val smcScore =
      when (smcSnapshot.structureBias) {
        SignalDirection.BUY -> 5.0
        SignalDirection.SELL -> -5.0
        SignalDirection.WAIT -> 0.0
      } +
        when (smcSnapshot.fvgZone?.bias) {
          SignalDirection.BUY -> 2.0
          SignalDirection.SELL -> -2.0
          else -> 0.0
        }

    val buyStrengthPercent =
      (50.0 + emaAlignScore + priceScore + rsiScore + srScore + patternScore + smcScore)
        .roundToInt()
        .coerceIn(2, 98)
    val sellStrengthPercent = 100 - buyStrengthPercent

    // Determine raw signal direction based on Mode rules + S/R, Candlestick & SMC confluence
    val emaBullish = fastEma > slowEma
    val emaBearish = fastEma < slowEma
    val freshCrossUp = prevFastEma <= prevSlowEma && fastEma > slowEma
    val freshCrossDown = prevFastEma >= prevSlowEma && fastEma < slowEma

    val smcNotes = buildList {
      if (smcSnapshot.structureBias != SignalDirection.WAIT) add(smcSnapshot.structureLabel)
      if (candlePattern.bias != SignalDirection.WAIT) add(candlePattern.patternName)
      if (srSnapshot.bias != SignalDirection.WAIT) add(srSnapshot.zoneStatus.substringBefore(" ("))
    }
    val confluenceSuffix =
      if (smcNotes.isNotEmpty()) " Konfluensi: ${smcNotes.joinToString(", ")}." else ""

    val rawDirection: SignalDirection
    val baseReason: String

    if (mode == TradingMode.TRENDING) {
      val spreadSignificant = abs(fastEma - slowEma) > atr14 * 0.25
      val smcBullishSetup =
        smcSnapshot.structureBias == SignalDirection.BUY &&
          (candlePattern.bias == SignalDirection.BUY || srSnapshot.bias == SignalDirection.BUY)
      val smcBearishSetup =
        smcSnapshot.structureBias == SignalDirection.SELL &&
          (candlePattern.bias == SignalDirection.SELL || srSnapshot.bias == SignalDirection.SELL)

      when {
        (emaBullish && (currentPrice >= fastEma * 0.9985 || freshCrossUp) &&
          rsi14 in 46.0..73.0 &&
          (spreadSignificant || freshCrossUp)) ||
          (smcBullishSetup && rsi14 in 40.0..70.0 && currentPrice >= slowEma) -> {
          rawDirection = SignalDirection.BUY
          baseReason =
            "EMA 50 (${pair.formatPrice(fastEma)}) di atas EMA 200 (${pair.formatPrice(slowEma)}), RSI(14) ${String.format(Locale.US, "%.1f", rsi14)}.$confluenceSuffix"
        }
        (emaBearish && (currentPrice <= fastEma * 1.0015 || freshCrossDown) &&
          rsi14 in 27.0..54.0 &&
          (spreadSignificant || freshCrossDown)) ||
          (smcBearishSetup && rsi14 in 30.0..60.0 && currentPrice <= slowEma) -> {
          rawDirection = SignalDirection.SELL
          baseReason =
            "EMA 50 (${pair.formatPrice(fastEma)}) di bawah EMA 200 (${pair.formatPrice(slowEma)}), RSI(14) ${String.format(Locale.US, "%.1f", rsi14)}.$confluenceSuffix"
        }
        else -> {
          rawDirection = SignalDirection.WAIT
          baseReason =
            when {
              rsi14 > 73.0 ->
                "Tren naik namun RSI(14) jenuh beli (${String.format(Locale.US, "%.1f", rsi14)}). Tunggu pullback ke Support/EMA 50."
              rsi14 < 27.0 ->
                "Tren turun namun RSI(14) jenuh jual (${String.format(Locale.US, "%.1f", rsi14)}). Tunggu koreksi ke Resistance."
              else ->
                "EMA 50/200 & struktur SMC netral (RSI ${String.format(Locale.US, "%.1f", rsi14)}).$confluenceSuffix Tunggu konfirmasi."
            }
        }
      }
    } else {
      // SCALPING (M5)
      val spreadSignificant = abs(fastEma - slowEma) > atr14 * 0.15
      when {
        emaBullish && currentPrice >= fastEma - atr14 * 0.25 && rsi14 in 50.0..74.0 &&
          (spreadSignificant || freshCrossUp) -> {
          rawDirection = SignalDirection.BUY
          baseReason =
            "Momentum M5 bullish: EMA 9 (${pair.formatPrice(fastEma)}) > EMA 21 (${pair.formatPrice(slowEma)}) & RSI(14) ${String.format(Locale.US, "%.1f", rsi14)}.$confluenceSuffix"
        }
        emaBearish && currentPrice <= fastEma + atr14 * 0.25 && rsi14 in 26.0..50.0 &&
          (spreadSignificant || freshCrossDown) -> {
          rawDirection = SignalDirection.SELL
          baseReason =
            "Momentum M5 bearish: EMA 9 (${pair.formatPrice(fastEma)}) < EMA 21 (${pair.formatPrice(slowEma)}) & RSI(14) ${String.format(Locale.US, "%.1f", rsi14)}.$confluenceSuffix"
        }
        else -> {
          rawDirection = SignalDirection.WAIT
          baseReason =
            "Momentum M5 belum searah atau sideways (EMA 9/21 datar, RSI ${String.format(Locale.US, "%.1f", rsi14)}).$confluenceSuffix"
        }
      }
    }

    val blockedByNews = activeDangerNews != null && rawDirection != SignalDirection.WAIT
    val activeNewsWarning =
      activeDangerNews?.let { news ->
        val diffMin = ((news.timestampMillis - nowMillis) / 60_000L)
        val timingText =
          when {
            diffMin > 0 -> "dalam $diffMin menit (${news.wibTimeLabel})"
            diffMin == 0L -> "sedang rilis sekarang (${news.wibTimeLabel})"
            else -> "${abs(diffMin)} menit lalu (${news.wibTimeLabel})"
          }
        "Berita High-Impact ${news.currency}: ${news.title} $timingText. Spread Exness rawan melebar."
      }

    val blockedBySession =
      !blockedByNews &&
        mode == TradingMode.SCALPING &&
        enforceWibSessionFilter &&
        !sessionStatus.isHighLiquidityWib &&
        rawDirection != SignalDirection.WAIT

    val blockedByCooldown =
      cooldownRemainingSeconds > 0L &&
        rawDirection != SignalDirection.WAIT &&
        !blockedByNews &&
        !blockedBySession

    val finalDirection =
      when {
        blockedByNews -> SignalDirection.WAIT
        blockedBySession -> SignalDirection.WAIT
        blockedByCooldown -> SignalDirection.WAIT
        else -> rawDirection
      }

    val finalReason =
      when {
        blockedByNews ->
          "Sinyal ${rawDirection.label} ditahan filter berita: ${activeNewsWarning.orEmpty()}"
        blockedBySession ->
          "Sinyal ${rawDirection.label} terdeteksi, namun ditahan filter sesi (${sessionStatus.wibTimeLabel}). Aktif pada 14.00–23.00 WIB."
        blockedByCooldown -> {
          val mins = cooldownRemainingSeconds / 60
          val secs = cooldownRemainingSeconds % 60
          "Sinyal ${rawDirection.label} ditahan cooldown anti-spam (${mins}m ${secs}d tersisa) agar pair tidak berulang."
        }
        else -> baseReason
      }

    // Calculate Entry, Stop Loss (with Exness spread buffer), and Take Profit levels
    val slMultiplier = if (mode == TradingMode.TRENDING) 1.6 else 1.2
    val rrMultiplier = if (mode == TradingMode.TRENDING) 2.0 else 1.8
    val spreadBufferPips = exnessAccountType.spreadBufferPipsFor(pair)
    val spreadBufferPrice = spreadBufferPips * pair.pipStep
    val baseSlDistance = (atr14 * slMultiplier).coerceAtLeast(pair.pipStep * 8)
    val slDistance = baseSlDistance + spreadBufferPrice
    val tpDistance = baseSlDistance * rrMultiplier

    val (entry, sl, tp) =
      when (rawDirection) {
        SignalDirection.BUY ->
          Triple(currentPrice, currentPrice - slDistance, currentPrice + tpDistance)
        SignalDirection.SELL ->
          Triple(currentPrice, currentPrice + slDistance, currentPrice - tpDistance)
        SignalDirection.WAIT ->
          if (buyStrengthPercent >= 50) {
            Triple(currentPrice, currentPrice - slDistance, currentPrice + tpDistance)
          } else {
            Triple(currentPrice, currentPrice + slDistance, currentPrice - tpDistance)
          }
      }

    return PairSignalAnalysis(
      pair = pair,
      mode = mode,
      timeframeLabel = timeframeLabel,
      direction = finalDirection,
      rawDirection = rawDirection,
      buyStrengthPercent = buyStrengthPercent,
      sellStrengthPercent = sellStrengthPercent,
      currentPrice = currentPrice,
      entryPrice = entry,
      stopLoss = sl,
      takeProfit = tp,
      riskRewardLabel = if (mode == TradingMode.TRENDING) "1 : 2.0" else "1 : 1.8",
      reason = finalReason,
      sessionStatus = sessionStatus,
      indicators =
        IndicatorSnapshot(
          fastPeriod = fastPeriod,
          slowPeriod = slowPeriod,
          fastEma = fastEma,
          slowEma = slowEma,
          fastEmaSeries = fastSeries,
          slowEmaSeries = slowSeries,
          rsi14 = rsi14,
          rsiSeries = rsiSeries,
          atr14 = atr14,
          supportResistance = srSnapshot,
          candlestickPattern = candlePattern,
          smc = smcSnapshot,
        ),
      candles = candles,
      cooldownRemainingSeconds = cooldownRemainingSeconds,
      isBlockedBySessionFilter = blockedBySession,
      isBlockedByCooldown = blockedByCooldown,
      isBlockedByNewsFilter = blockedByNews,
      activeNewsWarning = activeNewsWarning,
      isFuturesFallback = isFuturesFallback,
      spreadBufferPips = spreadBufferPips,
      lastUpdatedMillis = nowMillis,
      sourceLabel = sourceLabel,
    )
  }
}
