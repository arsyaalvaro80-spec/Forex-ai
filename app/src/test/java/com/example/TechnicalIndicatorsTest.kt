package com.example

import com.example.model.ForexPair
import com.example.model.SignalDirection
import com.example.model.SimulationScenario
import com.example.model.TradingMode
import com.example.service.MarketDataService
import com.example.service.TechnicalIndicators
import java.util.Calendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TechnicalIndicatorsTest {

  @Test
  fun ema_seedsWithSmaAndTracksTrendChronologically() {
    val closes = (1..25).map { it.toDouble() }
    val ema9 = TechnicalIndicators.calculateEmaSeries(closes, 9)
    assertEquals(25, ema9.size)
    // First 8 entries are null, index 8 is SMA of 1..9 = 5.0
    assertEquals(5.0, ema9[8]!!, 0.0001)
    assertTrue(ema9.last()!! > ema9[8]!!)
  }

  @Test
  fun rsiWilder_returnsHighForUptrendAndLowForDowntrend() {
    val upCloses = (1..40).map { 100.0 + it * 1.5 }
    val upRsi = TechnicalIndicators.calculateRsiWilderSeries(upCloses, 14).last()!!
    assertTrue("Expected high RSI for uptrend, got $upRsi", upRsi > 85.0)

    val downCloses = (1..40).map { 200.0 - it * 1.5 }
    val downRsi = TechnicalIndicators.calculateRsiWilderSeries(downCloses, 14).last()!!
    assertTrue("Expected low RSI for downtrend, got $downRsi", downRsi < 15.0)
  }

  @Test
  fun simulationScenarios_produceExpectedSignalsInTrendingAndActiveSessionScalping() {
    val marketData = MarketDataService()
    // Construct Wednesday 19:30 WIB timestamp (high liquidity window 14:00 - 23:00 WIB)
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
      set(Calendar.YEAR, 2026)
      set(Calendar.MONTH, Calendar.NOVEMBER)
      set(Calendar.DAY_OF_MONTH, 25) // Wednesday
      set(Calendar.HOUR_OF_DAY, 19)
      set(Calendar.MINUTE, 30)
      set(Calendar.SECOND, 0)
    }
    val activeWibTime = cal.timeInMillis

    val upCandles =
      marketData.generateSimulatedCandles(
        ForexPair.XAU_USD,
        TradingMode.TRENDING,
        "1h",
        SimulationScenario.UPTREND,
        1,
      )
    val upAnalysis =
      TechnicalIndicators.analyzePair(
        pair = ForexPair.XAU_USD,
        mode = TradingMode.TRENDING,
        timeframeLabel = "H1",
        candlesInput = upCandles,
        sourceLabel = "Simulasi",
        enforceWibSessionFilter = true,
        cooldownRemainingSeconds = 0L,
        nowMillis = activeWibTime,
      )
    assertEquals(SignalDirection.BUY, upAnalysis.direction)
    assertTrue(upAnalysis.buyStrengthPercent > 60)
    assertTrue(upAnalysis.takeProfit > upAnalysis.entryPrice)
    assertTrue(upAnalysis.stopLoss < upAnalysis.entryPrice)

    val downCandles =
      marketData.generateSimulatedCandles(
        ForexPair.EUR_USD,
        TradingMode.SCALPING,
        "5min",
        SimulationScenario.DOWNTREND,
        1,
      )
    val downAnalysis =
      TechnicalIndicators.analyzePair(
        pair = ForexPair.EUR_USD,
        mode = TradingMode.SCALPING,
        timeframeLabel = "M5",
        candlesInput = downCandles,
        sourceLabel = "Simulasi",
        enforceWibSessionFilter = true,
        cooldownRemainingSeconds = 0L,
        nowMillis = activeWibTime,
      )
    assertEquals(SignalDirection.SELL, downAnalysis.direction)
    assertTrue(downAnalysis.sellStrengthPercent > 60)
    assertTrue(downAnalysis.takeProfit < downAnalysis.entryPrice)
    assertTrue(downAnalysis.stopLoss > downAnalysis.entryPrice)

    val sidewaysCandles =
      marketData.generateSimulatedCandles(
        ForexPair.USD_JPY,
        TradingMode.TRENDING,
        "1h",
        SimulationScenario.SIDEWAYS,
        1,
      )
    val sidewaysAnalysis =
      TechnicalIndicators.analyzePair(
        pair = ForexPair.USD_JPY,
        mode = TradingMode.TRENDING,
        timeframeLabel = "H1",
        candlesInput = sidewaysCandles,
        sourceLabel = "Simulasi",
        enforceWibSessionFilter = true,
        cooldownRemainingSeconds = 0L,
        nowMillis = activeWibTime,
      )
    assertEquals(SignalDirection.WAIT, sidewaysAnalysis.direction)
  }

  @Test
  fun scalpingSessionFilter_blocksSignalOutsideLondonNewYorkWib() {
    val marketData = MarketDataService()
    // Wednesday 08:30 WIB (outside 14:00 - 23:00 WIB)
    val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
      set(Calendar.YEAR, 2026)
      set(Calendar.MONTH, Calendar.NOVEMBER)
      set(Calendar.DAY_OF_MONTH, 25) // Wednesday
      set(Calendar.HOUR_OF_DAY, 8)
      set(Calendar.MINUTE, 30)
    }
    val asiaTime = cal.timeInMillis

    val candles =
      marketData.generateSimulatedCandles(
        ForexPair.GBP_USD,
        TradingMode.SCALPING,
        "5min",
        SimulationScenario.UPTREND,
        1,
      )
    val analysis =
      TechnicalIndicators.analyzePair(
        pair = ForexPair.GBP_USD,
        mode = TradingMode.SCALPING,
        timeframeLabel = "M5",
        candlesInput = candles,
        sourceLabel = "Simulasi",
        enforceWibSessionFilter = true,
        cooldownRemainingSeconds = 0L,
        nowMillis = asiaTime,
      )
    assertFalse(analysis.sessionStatus.isHighLiquidityWib)
    assertTrue(analysis.isBlockedBySessionFilter)
    assertEquals(SignalDirection.WAIT, analysis.direction)
    assertNotNull(analysis.reason)
  }

  @Test
  fun candlestickAndSmc_detectBullishEngulfingAndSupportResistanceAndBos() {
    val pair = ForexPair.EUR_USD
    val base = 1.0800
    val candles = mutableListOf<com.example.model.Candle>()
    var t = 1_700_000_000_000L
    // Build a swing structure with a clear swing high at 1.0850 and swing low at 1.0780
    val prices =
      listOf(
        1.0800, 1.0810, 1.0825, 1.0850, 1.0830, 1.0815, 1.0795, 1.0780, 1.0798, 1.0812,
        1.0828, 1.0820, 1.0815, 1.0818, 1.0830, 1.0842, 1.0835,
      )
    for (i in prices.indices) {
      val c = prices[i]
      val o = if (i == 0) c - 0.0005 else prices[i - 1]
      candles.add(
        com.example.model.Candle(
          timestampMillis = t + i * 300_000L,
          open = o,
          high = maxOf(o, c) + 0.0004,
          low = minOf(o, c) - 0.0004,
          close = c,
        )
      )
    }
    // Add bearish candle followed by strong Bullish Engulfing breaking above 1.0850 swing high
    val prevOpen = 1.0840
    val prevClose = 1.0828
    candles.add(
      com.example.model.Candle(
        timestampMillis = t + 20 * 300_000L,
        open = prevOpen,
        high = 1.0842,
        low = 1.0825,
        close = prevClose,
      )
    )
    candles.add(
      com.example.model.Candle(
        timestampMillis = t + 21 * 300_000L,
        open = 1.0826,
        high = 1.0870,
        low = 1.0825,
        close = 1.0865,
      )
    )

    val pattern = TechnicalIndicators.detectCandlestickPattern(candles, pair)
    assertEquals("Bullish Engulfing", pattern.patternName)
    assertEquals(SignalDirection.BUY, pattern.bias)

    val sr = TechnicalIndicators.detectSupportResistance(candles, 1.0865, 0.0015, pair)
    assertTrue(sr.nearestSupport < 1.0865)

    val smc = TechnicalIndicators.detectSmcStructure(candles, 1.0865, 0.0015, pair)
    assertEquals(SignalDirection.BUY, smc.structureBias)
    assertTrue(smc.structureLabel.contains("BOS") || smc.structureLabel.contains("CHoCH"))
  }

  @Test
  fun aggregateToFourHourCandles_groupsByUtc4hBucketsAcrossGaps() {
    val marketData = MarketDataService()
    val hourMs = 3_600_000L
    // Bucket 100 (hours 400, 401, 402 — missing 403), then Bucket 102 (hour 408)
    val hourly =
      listOf(
        com.example.model.Candle(400 * hourMs, 1.1000, 1.1020, 1.0990, 1.1010),
        com.example.model.Candle(401 * hourMs, 1.1010, 1.1040, 1.1005, 1.1030),
        com.example.model.Candle(402 * hourMs, 1.1030, 1.1035, 1.0980, 1.0995),
        com.example.model.Candle(408 * hourMs, 1.1050, 1.1080, 1.1040, 1.1070),
      )

    val h4 = marketData.aggregateToFourHourCandles(hourly)
    assertEquals(2, h4.size)
    assertEquals(1.1000, h4[0].open, 0.00001)
    assertEquals(1.1040, h4[0].high, 0.00001)
    assertEquals(1.0980, h4[0].low, 0.00001)
    assertEquals(1.0995, h4[0].close, 0.00001)
    assertEquals(1.1050, h4[1].open, 0.00001)
    assertEquals(1.1070, h4[1].close, 0.00001)
  }

  @Test
  fun exnessLotCalculator_computesStandardAndCentLotsAccurately() {
    // $1000 balance, 2% risk ($20), XAU/USD SL = 50 pips ($5.00), Standard = $10/pip -> 0.04 lot
    val stdPlan =
      com.example.service.ExnessRiskCalculator.calculate(
        pair = ForexPair.XAU_USD,
        accountType = com.example.model.ExnessAccountType.STANDARD,
        balanceUsd = 1000.0,
        riskPercent = 2.0,
        entryPrice = 2650.00,
        stopLoss = 2645.00,
        takeProfit = 2660.00,
      )
    assertEquals(0.04, stdPlan.recommendedLots, 0.001)
    assertFalse(stdPlan.isBelowMinimumLot)
    assertEquals(20.0, stdPlan.actualRiskUsd, 0.01)
    assertEquals(40.0, stdPlan.potentialProfitUsd, 0.01)

    // Same setup on Standard Cent ($0.10/pip per cent lot) -> 4.00 cent lots
    val centPlan =
      com.example.service.ExnessRiskCalculator.calculate(
        pair = ForexPair.XAU_USD,
        accountType = com.example.model.ExnessAccountType.STANDARD_CENT,
        balanceUsd = 1000.0,
        riskPercent = 2.0,
        entryPrice = 2650.00,
        stopLoss = 2645.00,
        takeProfit = 2660.00,
      )
    assertEquals(4.00, centPlan.recommendedLots, 0.001)
    assertEquals("cent lot", centPlan.unitLabel)
  }

  @Test
  fun highImpactNewsFilter_blocksSignalWithinDangerWindowAndParsesIsoOffset() {
    val parsedMillis =
      com.example.service.EconomicNewsService.parseIsoOffsetDateTime("2026-11-26T08:30:00-05:00")
    assertNotNull(parsedMillis)

    val newsTime = parsedMillis!!
    val event =
      com.example.model.EconomicNewsEvent(
        title = "Non-Farm Employment Change",
        currency = "USD",
        timestampMillis = newsTime,
        wibTimeLabel = "Kam, 26 Nov 20:30 WIB",
        impact = "High",
      )

    // 20 minutes before NFP -> inside ±45 min danger window for XAU/USD
    val nowBeforeNews = newsTime - 20L * 60_000L
    val active =
      com.example.service.EconomicNewsService.findActiveDangerNews(
        pair = ForexPair.XAU_USD,
        events = listOf(event),
        nowMillis = nowBeforeNews,
      )
    assertNotNull(active)

    val marketData = MarketDataService()
    val upCandles =
      marketData.generateSimulatedCandles(
        ForexPair.XAU_USD,
        TradingMode.TRENDING,
        "1h",
        SimulationScenario.UPTREND,
        1,
      )
    val blocked =
      TechnicalIndicators.analyzePair(
        pair = ForexPair.XAU_USD,
        mode = TradingMode.TRENDING,
        timeframeLabel = "H1",
        candlesInput = upCandles,
        sourceLabel = "Simulasi",
        enforceWibSessionFilter = false,
        cooldownRemainingSeconds = 0L,
        exnessAccountType = com.example.model.ExnessAccountType.STANDARD,
        isFuturesFallback = true,
        activeDangerNews = active,
        nowMillis = nowBeforeNews,
      )
    assertTrue(blocked.isBlockedByNewsFilter)
    assertTrue(blocked.isFuturesFallback)
    assertEquals(2.0, blocked.spreadBufferPips, 0.001)
    assertEquals(SignalDirection.WAIT, blocked.direction)
  }

  @Test
  fun weekendSession_marksForexClosed_andLiveTickPatchesLatestCandle() {
    // Sunday 15:00 WIB -> Forex market is closed even though hour is 14..19
    val sundayCal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
      set(Calendar.YEAR, 2026)
      set(Calendar.MONTH, Calendar.NOVEMBER)
      set(Calendar.DAY_OF_MONTH, 29) // Sunday
      set(Calendar.HOUR_OF_DAY, 15)
      set(Calendar.MINUTE, 0)
    }
    val weekendStatus = TechnicalIndicators.getCurrentWibSessionStatus(sundayCal.timeInMillis)
    assertFalse(weekendStatus.isHighLiquidityWib)
    assertTrue(weekendStatus.sessionName.contains("Tutup", ignoreCase = true))

    // Live Yahoo tick should patch latest candle close & high
    val marketData = MarketDataService()
    val baseCandles =
      listOf(
        com.example.model.Candle(1_700_000_000_000L, 2650.0, 2652.0, 2648.0, 2651.0),
      )
    val patched =
      marketData.applyLiveMarketPrice(
        candles = baseCandles,
        regularMarketPrice = 2654.50,
        regularMarketTimeSec = 1_700_000_120L,
      )
    assertEquals(2654.50, patched.last().close, 0.001)
    assertEquals(2654.50, patched.last().high, 0.001)
    assertEquals(2648.0, patched.last().low, 0.001)
  }
}
