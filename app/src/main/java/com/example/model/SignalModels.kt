package com.example.model

import java.util.Locale

enum class ForexPair(
  val symbol: String,
  val displayName: String,
  val decimals: Int,
  val basePrice: Double,
  val pipStep: Double,
  val defaultAtr: Double,
) {
  XAU_USD(
    symbol = "XAU/USD",
    displayName = "Gold Spot",
    decimals = 2,
    basePrice = 2645.50,
    pipStep = 0.10,
    defaultAtr = 4.20,
  ),
  EUR_USD(
    symbol = "EUR/USD",
    displayName = "Euro / US Dollar",
    decimals = 5,
    basePrice = 1.08420,
    pipStep = 0.00010,
    defaultAtr = 0.00140,
  ),
  GBP_USD(
    symbol = "GBP/USD",
    displayName = "Pound / US Dollar",
    decimals = 5,
    basePrice = 1.26850,
    pipStep = 0.00010,
    defaultAtr = 0.00180,
  ),
  USD_JPY(
    symbol = "USD/JPY",
    displayName = "US Dollar / Yen",
    decimals = 3,
    basePrice = 153.420,
    pipStep = 0.010,
    defaultAtr = 0.220,
  );

  fun formatPrice(price: Double): String {
    return String.format(Locale.US, "%.${decimals}f", price)
  }
}

enum class TradingMode(
  val title: String,
  val shortLabel: String,
  val indicatorSummary: String,
) {
  TRENDING(
    title = "Trending (H1/H4)",
    shortLabel = "Trending",
    indicatorSummary = "EMA 50 • EMA 200 • RSI (14) • S/R & SMC",
  ),
  SCALPING(
    title = "Scalping (M5)",
    shortLabel = "Scalping",
    indicatorSummary = "EMA 9 • EMA 21 • RSI (14) • S/R & SMC • Filter WIB",
  ),
}

enum class TrendingTimeframe(
  val apiInterval: String,
  val label: String,
) {
  H1(apiInterval = "1h", label = "H1"),
  H4(apiInterval = "4h", label = "H4"),
}

enum class SignalDirection(val label: String) {
  BUY("BELI"),
  SELL("JUAL"),
  WAIT("WAIT / NETRAL"),
}

enum class SimulationScenario(
  val title: String,
  val shortTag: String,
) {
  UPTREND(title = "Tren Naik", shortTag = "BELI"),
  DOWNTREND(title = "Tren Turun", shortTag = "JUAL"),
  SIDEWAYS(title = "Sideways", shortTag = "WAIT"),
}

enum class DataSourceMode(val label: String) {
  YAHOO_FREE("Live Gratis (Tanpa Key)"),
  TWELVE_DATA_API("Twelve Data API"),
  SIMULATION("Simulasi Bawaan"),
}

enum class ExnessAccountType(
  val title: String,
  val shortLabel: String,
  val spreadPipsXau: Double,
  val spreadPipsMajor: Double,
) {
  STANDARD(
    title = "Exness Standard",
    shortLabel = "Standard",
    spreadPipsXau = 2.0,
    spreadPipsMajor = 1.0,
  ),
  PRO(
    title = "Exness Pro",
    shortLabel = "Pro",
    spreadPipsXau = 1.2,
    spreadPipsMajor = 0.6,
  ),
  RAW_ZERO(
    title = "Exness Raw / Zero",
    shortLabel = "Raw/Zero",
    spreadPipsXau = 0.3,
    spreadPipsMajor = 0.1,
  ),
  STANDARD_CENT(
    title = "Exness Standard Cent",
    shortLabel = "Cent",
    spreadPipsXau = 2.0,
    spreadPipsMajor = 1.0,
  );

  fun spreadBufferPipsFor(pair: ForexPair): Double =
    if (pair == ForexPair.XAU_USD) spreadPipsXau else spreadPipsMajor
}

enum class AiModelPreference(
  val title: String,
  val subtitle: String,
  val modelChain: List<String>,
) {
  AUTO_LOW_TRAFFIC(
    title = "Otomatis (Paling Sepi -> Cadangan)",
    subtitle = "Prioritas gemini-3.5-flash-lite lalu cadangan gemini-4-hydrogen, gemini-3.8-flash & gemini-4-argon.",
    modelChain = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash", "gemini-4-argon"),
  ),
  HYDROGEN(
    title = "Gemini 4 Hydrogen",
    subtitle = "Cepat & cerdas standar (cadangan: Flash-Lite -> Flash).",
    modelChain = listOf("gemini-4-hydrogen", "gemini-3.5-flash-lite", "gemini-3.8-flash"),
  ),
  FLASH_LITE(
    title = "Gemini 3.5 Flash-Lite",
    subtitle = "Paling ringan, cepat & longgar kuota (cadangan: Hydrogen -> Flash).",
    modelChain = listOf("gemini-3.5-flash-lite", "gemini-4-hydrogen", "gemini-3.8-flash"),
  ),
  FLASH(
    title = "Gemini 3.8 Flash",
    subtitle = "Analisis seimbang (cadangan: Flash-Lite -> Hydrogen).",
    modelChain = listOf("gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-4-hydrogen"),
  ),
  ARGON(
    title = "Gemini 4 Argon",
    subtitle = "Penalaran mendalam / Blaze (cadangan: Hydrogen -> Flash-Lite).",
    modelChain = listOf("gemini-4-argon", "gemini-4-hydrogen", "gemini-3.5-flash-lite"),
  ),
}

data class EconomicNewsEvent(
  val title: String,
  val currency: String,
  val timestampMillis: Long,
  val wibTimeLabel: String,
  val impact: String,
  val forecast: String = "",
  val previous: String = "",
)

data class MarketSessionStatus(
  val isHighLiquidityWib: Boolean,
  val sessionName: String,
  val wibTimeLabel: String,
  val detailText: String,
)

data class SupportResistanceSnapshot(
  val nearestSupport: Double,
  val nearestResistance: Double,
  val zoneStatus: String,
  val bias: SignalDirection,
)

data class CandlestickPatternResult(
  val patternName: String,
  val bias: SignalDirection,
)

data class PriceZone(
  val low: Double,
  val high: Double,
  val bias: SignalDirection,
)

data class SmcSnapshot(
  val structureLabel: String, // e.g., "Bullish BOS", "Bearish CHoCH", "Konsolidasi"
  val structureBias: SignalDirection,
  val fvgZone: PriceZone?,
  val fvgLabel: String,
  val orderBlockZone: PriceZone?,
  val orderBlockLabel: String,
)

data class IndicatorSnapshot(
  val fastPeriod: Int,
  val slowPeriod: Int,
  val fastEma: Double,
  val slowEma: Double,
  val fastEmaSeries: List<Double?>,
  val slowEmaSeries: List<Double?>,
  val rsi14: Double,
  val rsiSeries: List<Double?>,
  val atr14: Double,
  val supportResistance: SupportResistanceSnapshot,
  val candlestickPattern: CandlestickPatternResult,
  val smc: SmcSnapshot,
)

data class PairSignalAnalysis(
  val pair: ForexPair,
  val mode: TradingMode,
  val timeframeLabel: String,
  val direction: SignalDirection,
  val rawDirection: SignalDirection,
  val buyStrengthPercent: Int,
  val sellStrengthPercent: Int,
  val currentPrice: Double,
  val entryPrice: Double,
  val stopLoss: Double,
  val takeProfit: Double,
  val riskRewardLabel: String,
  val reason: String,
  val sessionStatus: MarketSessionStatus,
  val indicators: IndicatorSnapshot,
  val candles: List<Candle>,
  val cooldownRemainingSeconds: Long = 0L,
  val isBlockedBySessionFilter: Boolean = false,
  val isBlockedByCooldown: Boolean = false,
  val isBlockedByNewsFilter: Boolean = false,
  val activeNewsWarning: String? = null,
  val isFuturesFallback: Boolean = false,
  val spreadBufferPips: Double = 0.0,
  val lastUpdatedMillis: Long = System.currentTimeMillis(),
  val sourceLabel: String = "Simulasi",
  val errorMessage: String? = null,
)
