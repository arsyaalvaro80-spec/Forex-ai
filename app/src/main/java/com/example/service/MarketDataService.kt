package com.example.service

import com.example.model.Candle
import com.example.model.DataSourceMode
import com.example.model.ForexPair
import com.example.model.SimulationScenario
import com.example.model.TradingMode
import com.example.model.TrendingTimeframe
import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.Path
import retrofit2.http.Query

@JsonClass(generateAdapter = true)
data class TwelveDataResponse(
  val meta: TwelveDataMeta? = null,
  val values: List<TwelveDataValue>? = null,
  val status: String? = null,
  val code: Int? = null,
  val message: String? = null,
)

@JsonClass(generateAdapter = true)
data class TwelveDataMeta(
  val symbol: String? = null,
  val interval: String? = null,
)

@JsonClass(generateAdapter = true)
data class TwelveDataValue(
  val datetime: String,
  @Json(name = "open") val open: String,
  @Json(name = "high") val high: String,
  @Json(name = "low") val low: String,
  @Json(name = "close") val close: String,
  @Json(name = "volume") val volume: String? = null,
)

interface TwelveDataApi {
  @GET("time_series")
  suspend fun getTimeSeries(
    @Query("symbol") symbol: String,
    @Query("interval") interval: String,
    @Query("outputsize") outputsize: Int = 240,
    @Query("timezone") timezone: String = "UTC",
    @Query("apikey") apiKey: String,
  ): TwelveDataResponse
}

@JsonClass(generateAdapter = true)
data class YahooChartResponse(
  val chart: YahooChartContainer? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartContainer(
  val result: List<YahooChartResult>? = null,
  val error: YahooChartError? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartError(
  val code: String? = null,
  val description: String? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartMeta(
  val regularMarketPrice: Double? = null,
  val regularMarketTime: Long? = null,
)

@JsonClass(generateAdapter = true)
data class YahooChartResult(
  val meta: YahooChartMeta? = null,
  val timestamp: List<Long>? = null,
  val indicators: YahooIndicators? = null,
)

@JsonClass(generateAdapter = true)
data class YahooIndicators(
  val quote: List<YahooQuote>? = null,
)

@JsonClass(generateAdapter = true)
data class YahooQuote(
  val open: List<Double?>? = null,
  val high: List<Double?>? = null,
  val low: List<Double?>? = null,
  val close: List<Double?>? = null,
  val volume: List<Double?>? = null,
)

interface YahooFinanceApi {
  @GET("v8/finance/chart/{symbol}")
  suspend fun getChart(
    @Path("symbol") symbol: String,
    @Query("interval") interval: String,
    @Query("range") range: String,
    @Query("includePrePost") includePrePost: Boolean = true,
    @Header("Accept") accept: String = "application/json",
    @Header("Cache-Control") cacheControl: String = "no-cache",
    @Header("User-Agent") userAgent: String = "Mozilla/5.0 (Android 14; Mobile)",
  ): YahooChartResponse
}

sealed interface MarketDataResult {
  data class Success(
    val candles: List<Candle>,
    val sourceLabel: String,
    val isFuturesFallback: Boolean = false,
  ) : MarketDataResult

  data class Error(
    val message: String,
    val fallbackCandles: List<Candle>,
  ) : MarketDataResult
}

class MarketDataService {

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(12, TimeUnit.SECONDS)
      .readTimeout(15, TimeUnit.SECONDS)
      .build()

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val twelveDataApi: TwelveDataApi =
    Retrofit.Builder()
      .baseUrl("https://api.twelvedata.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(TwelveDataApi::class.java)

  private val yahooApiPrimary: YahooFinanceApi =
    Retrofit.Builder()
      .baseUrl("https://query1.finance.yahoo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(YahooFinanceApi::class.java)

  private val yahooApiSecondary: YahooFinanceApi =
    Retrofit.Builder()
      .baseUrl("https://query2.finance.yahoo.com/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(YahooFinanceApi::class.java)

  private val yahooEndpoints: List<YahooFinanceApi> = listOf(yahooApiPrimary, yahooApiSecondary)

  suspend fun fetchCandles(
    pair: ForexPair,
    mode: TradingMode,
    trendingTimeframe: TrendingTimeframe,
    sourceMode: DataSourceMode,
    apiKey: String,
    simulationScenario: SimulationScenario,
    tickSeed: Int,
  ): MarketDataResult {
    val interval =
      if (mode == TradingMode.TRENDING) trendingTimeframe.apiInterval else "5min"

    return when (sourceMode) {
      DataSourceMode.SIMULATION -> {
        val simCandles =
          generateSimulatedCandles(
            pair = pair,
            mode = mode,
            interval = interval,
            scenario = simulationScenario,
            tickSeed = tickSeed,
          )
        MarketDataResult.Success(
          candles = simCandles,
          sourceLabel = "Simulasi (${simulationScenario.title})",
        )
      }
      DataSourceMode.YAHOO_FREE -> {
        fetchFromYahooFree(
          pair = pair,
          mode = mode,
          trendingTimeframe = trendingTimeframe,
          simulationScenario = simulationScenario,
          tickSeed = tickSeed,
        )
      }
      DataSourceMode.TWELVE_DATA_API -> {
        fetchFromTwelveData(
          pair = pair,
          mode = mode,
          interval = interval,
          apiKey = apiKey,
          simulationScenario = simulationScenario,
          tickSeed = tickSeed,
        )
      }
    }
  }

  private suspend fun fetchFromYahooFree(
    pair: ForexPair,
    mode: TradingMode,
    trendingTimeframe: TrendingTimeframe,
    simulationScenario: SimulationScenario,
    tickSeed: Int,
  ): MarketDataResult {
    val fallbackInterval =
      if (mode == TradingMode.TRENDING) trendingTimeframe.apiInterval else "5min"
    val yahooSymbols =
      when (pair) {
        ForexPair.XAU_USD -> listOf("XAUUSD=X", "GC=F")
        ForexPair.EUR_USD -> listOf("EURUSD=X")
        ForexPair.GBP_USD -> listOf("GBPUSD=X")
        ForexPair.USD_JPY -> listOf("USDJPY=X")
      }

    val (yahooInterval, yahooRange, aggregate4h) =
      when {
        mode == TradingMode.SCALPING -> Triple("5m", "5d", false)
        trendingTimeframe == TrendingTimeframe.H4 -> Triple("1h", "3mo", true)
        else -> Triple("1h", "1mo", false)
      }

    var lastError: String? = null
    for (ticker in yahooSymbols) {
      for (endpoint in yahooEndpoints) {
        try {
          val response =
            endpoint.getChart(symbol = ticker, interval = yahooInterval, range = yahooRange)
          val chartError = response.chart?.error
          if (chartError != null) {
            lastError =
              chartError.description ?: chartError.code ?: "Gagal mengambil data Yahoo Finance."
            continue
          }
          val result = response.chart?.result?.firstOrNull()
          val timestamps = result?.timestamp
          val quote = result?.indicators?.quote?.firstOrNull()
          if (timestamps.isNullOrEmpty() || quote == null) {
            lastError = "Data candle kosong dari feed gratis untuk ${pair.symbol}."
            continue
          }

          val parsed = ArrayList<Candle>(timestamps.size)
          for (i in timestamps.indices) {
            val o = quote.open?.getOrNull(i)
            val h = quote.high?.getOrNull(i)
            val l = quote.low?.getOrNull(i)
            val c = quote.close?.getOrNull(i)
            val v = quote.volume?.getOrNull(i)?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
            if (
              o != null &&
                h != null &&
                l != null &&
                c != null &&
                o.isFinite() &&
                h.isFinite() &&
                l.isFinite() &&
                c.isFinite() &&
                o > 0.0 &&
                c > 0.0
            ) {
              parsed.add(
                Candle(
                  timestampMillis = timestamps[i] * 1000L,
                  open = o,
                  high = maxOf(h, o, c),
                  low = minOf(l, o, c),
                  close = c,
                  volume = v,
                )
              )
            }
          }

          val ordered =
            parsed
              .associateBy { it.timestampMillis }
              .values
              .sortedBy { it.timestampMillis }
          val aggregated = if (aggregate4h) aggregateToFourHourCandles(ordered) else ordered
          val finalCandles =
            applyLiveMarketPrice(
              candles = aggregated,
              regularMarketPrice = result.meta?.regularMarketPrice,
              regularMarketTimeSec = result.meta?.regularMarketTime,
            )
          if (finalCandles.size >= 30) {
            val tfTag = if (mode == TradingMode.SCALPING) "M5" else trendingTimeframe.label
            val isFutures = ticker == "GC=F"
            val tickerNote =
              if (isFutures) "Yahoo Gold Futures GC=F ($tfTag)" else "Yahoo Gratis ($tfTag)"
            return MarketDataResult.Success(
              candles = finalCandles,
              sourceLabel = tickerNote,
              isFuturesFallback = isFutures,
            )
          } else {
            lastError = "Jumlah candle tidak mencukupi (${finalCandles.size})."
          }
        } catch (e: IOException) {
          lastError = "Gagal terhubung ke feed gratis (periksa koneksi internet)."
        } catch (e: Exception) {
          lastError = "Kesalahan feed gratis: ${e.localizedMessage ?: "Unknown"}"
        }
      }
    }

    return MarketDataResult.Error(
      message = lastError ?: "Feed gratis tidak tersedia saat ini.",
      fallbackCandles =
        generateSimulatedCandles(pair, mode, fallbackInterval, simulationScenario, tickSeed),
    )
  }

  internal fun aggregateToFourHourCandles(hourlyCandles: List<Candle>): List<Candle> {
    if (hourlyCandles.isEmpty()) return emptyList()
    val fourHoursMs = 4L * 3_600_000L
    return hourlyCandles
      .sortedBy { it.timestampMillis }
      .groupBy { it.timestampMillis / fourHoursMs }
      .toSortedMap()
      .values
      .map { group ->
        val open = group.first().open
        val close = group.last().close
        Candle(
          timestampMillis = group.first().timestampMillis,
          open = open,
          high = maxOf(group.maxOf { it.high }, open, close),
          low = minOf(group.minOf { it.low }, open, close),
          close = close,
          volume = group.sumOf { it.volume },
        )
      }
  }

  /**
   * Patches the latest candle with Yahoo Finance's live regularMarketPrice tick when fresher,
   * ensuring displayed prices reflect real-time ticks even before a bar closes.
   */
  internal fun applyLiveMarketPrice(
    candles: List<Candle>,
    regularMarketPrice: Double?,
    regularMarketTimeSec: Long?,
  ): List<Candle> {
    if (candles.isEmpty()) return candles
    val livePrice = regularMarketPrice?.takeIf { it.isFinite() && it > 0.0 } ?: return candles
    val last = candles.last()
    val liveTimeMs = regularMarketTimeSec?.let { it * 1000L }
    if (liveTimeMs != null && liveTimeMs < last.timestampMillis) return candles
    // Reject anomalous price jumps > 15% from last bar close
    if (abs(livePrice - last.close) / last.close > 0.15) return candles

    val updatedLast =
      last.copy(
        close = livePrice,
        high = maxOf(last.high, livePrice),
        low = minOf(last.low, livePrice),
      )
    return candles.dropLast(1) + updatedLast
  }

  private suspend fun fetchFromTwelveData(
    pair: ForexPair,
    mode: TradingMode,
    interval: String,
    apiKey: String,
    simulationScenario: SimulationScenario,
    tickSeed: Int,
  ): MarketDataResult {
    val trimmedKey = apiKey.trim()
    if (trimmedKey.isEmpty()) {
      val fallback =
        generateSimulatedCandles(pair, mode, interval, simulationScenario, tickSeed)
      return MarketDataResult.Error(
        message = "API Key Twelve Data belum diisi. Gunakan Live Gratis (Tanpa Key) atau isi API Key.",
        fallbackCandles = fallback,
      )
    }

    return try {
      val response =
        twelveDataApi.getTimeSeries(
          symbol = pair.symbol,
          interval = interval,
          outputsize = 240,
          timezone = "UTC",
          apiKey = trimmedKey,
        )

      if (response.status == "error" || response.values.isNullOrEmpty()) {
        val rawMsg = response.message ?: "Data OHLC kosong dari Twelve Data."
        val friendlyMsg =
          when {
            response.code == 401 || rawMsg.contains("apikey", ignoreCase = true) ->
              "API Key Twelve Data tidak valid."
            response.code == 429 || rawMsg.contains("credit", ignoreCase = true) ->
              "Batas request Twelve Data tercapai (rate limit). Jeda refresh otomatis menjaga kuota."
            else -> rawMsg
          }
        MarketDataResult.Error(
          message = friendlyMsg,
          fallbackCandles =
            generateSimulatedCandles(pair, mode, interval, simulationScenario, tickSeed),
        )
      } else {
        val utcZone = TimeZone.getTimeZone("UTC")
        val dateTimeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = utcZone }
        val dateOnlyFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = utcZone }

        val chronological =
          response.values
            .reversed()
            .mapNotNull { item ->
              val open = item.open.toDoubleOrNull()
              val high = item.high.toDoubleOrNull()
              val low = item.low.toDoubleOrNull()
              val close = item.close.toDoubleOrNull()
              val timestamp = parseUtcDateTime(item.datetime, dateTimeFormat, dateOnlyFormat)
              if (
                timestamp == null ||
                  open == null ||
                  high == null ||
                  low == null ||
                  close == null ||
                  !open.isFinite() ||
                  !high.isFinite() ||
                  !low.isFinite() ||
                  !close.isFinite() ||
                  open <= 0.0 ||
                  close <= 0.0
              ) {
                null
              } else {
                Candle(
                  timestampMillis = timestamp,
                  open = open,
                  high = maxOf(high, open, close),
                  low = minOf(low, open, close),
                  close = close,
                  volume = item.volume?.toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0,
                )
              }
            }
            .associateBy { it.timestampMillis }
            .values
            .sortedBy { it.timestampMillis }

        if (chronological.size < 30) {
          MarketDataResult.Error(
            message = "Jumlah candle API tidak mencukupi (${chronological.size}).",
            fallbackCandles =
              generateSimulatedCandles(pair, mode, interval, simulationScenario, tickSeed),
          )
        } else {
          MarketDataResult.Success(
            candles = chronological,
            sourceLabel = "Twelve Data ($interval)",
          )
        }
      }
    } catch (e: IOException) {
      MarketDataResult.Error(
        message = "Gagal terhubung ke Twelve Data: periksa koneksi internet.",
        fallbackCandles =
          generateSimulatedCandles(pair, mode, interval, simulationScenario, tickSeed),
      )
    } catch (e: Exception) {
      MarketDataResult.Error(
        message = "Kesalahan memproses data API: ${e.localizedMessage ?: "Unknown"}",
        fallbackCandles =
          generateSimulatedCandles(pair, mode, interval, simulationScenario, tickSeed),
      )
    }
  }

  private fun parseUtcDateTime(
    datetime: String,
    dateTimeFormat: SimpleDateFormat,
    dateOnlyFormat: SimpleDateFormat,
  ): Long? {
    return try {
      dateTimeFormat.parse(datetime)?.time ?: dateOnlyFormat.parse(datetime)?.time
    } catch (_: Exception) {
      try {
        dateOnlyFormat.parse(datetime)?.time
      } catch (_: Exception) {
        null
      }
    }
  }

  fun generateSimulatedCandles(
    pair: ForexPair,
    mode: TradingMode,
    interval: String,
    scenario: SimulationScenario,
    tickSeed: Int,
  ): List<Candle> {
    val count = 240
    val stepMillis =
      when (interval) {
        "5min" -> 5L * 60_000L
        "4h" -> 4L * 3_600_000L
        else -> 3_600_000L
      }

    val now = System.currentTimeMillis()
    val startTime = now - (count * stepMillis)
    val scale = if (mode == TradingMode.TRENDING) pair.defaultAtr * 1.1 else pair.defaultAtr * 0.55
    val rng = Random(pair.ordinal * 997 + mode.ordinal * 131 + scenario.ordinal * 37 + tickSeed)

    val candles = ArrayList<Candle>(count)
    var price =
      when (scenario) {
        SimulationScenario.UPTREND -> pair.basePrice - scale * 18.0
        SimulationScenario.DOWNTREND -> pair.basePrice + scale * 18.0
        SimulationScenario.SIDEWAYS -> pair.basePrice
      }

    for (i in 0 until count) {
      val progress = i.toDouble() / count.toDouble()
      val impulseWave = sin(i * 0.95 + pair.ordinal * 0.5) * scale * 0.42
      val noise = (rng.nextDouble() - 0.5) * scale * 0.20

      val drift =
        when (scenario) {
          SimulationScenario.UPTREND -> {
            when {
              progress < 0.25 -> scale * 0.02
              progress < 0.82 -> scale * 0.08
              progress < 0.89 -> -scale * 0.06
              else -> scale * 0.09
            }
          }
          SimulationScenario.DOWNTREND -> {
            when {
              progress < 0.25 -> -scale * 0.02
              progress < 0.82 -> -scale * 0.08
              progress < 0.89 -> scale * 0.06
              else -> -scale * 0.09
            }
          }
          SimulationScenario.SIDEWAYS -> {
            sin(i * 0.55 + tickSeed * 0.25) * scale * 0.30
          }
        }

      val open = price
      val close =
        if (scenario == SimulationScenario.SIDEWAYS) {
          pair.basePrice + drift + noise * 0.45
        } else {
          open + drift + impulseWave + noise
        }

      val bodyTop = max(open, close)
      val bodyBottom = min(open, close)
      val upperWick = abs(rng.nextDouble() * scale * 0.35) + pair.pipStep
      val lowerWick = abs(rng.nextDouble() * scale * 0.35) + pair.pipStep

      candles.add(
        Candle(
          timestampMillis = startTime + i * stepMillis,
          open = open,
          high = bodyTop + upperWick,
          low = bodyBottom - lowerWick,
          close = close,
          volume = 100.0 + rng.nextInt(400),
        )
      )
      price = close
    }

    return candles
  }
}
