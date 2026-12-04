package com.example.service

import com.example.model.EconomicNewsEvent
import com.example.model.ForexPair
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.GET
import retrofit2.http.Header

@JsonClass(generateAdapter = true)
data class FairEconomyEventDto(
  val title: String? = null,
  val country: String? = null,
  val date: String? = null,
  val impact: String? = null,
  val forecast: String? = null,
  val previous: String? = null,
)

interface EconomicCalendarApi {
  @GET("ff_calendar_thisweek.json")
  suspend fun getWeeklyCalendar(
    @Header("Accept") accept: String = "application/json",
    @Header("User-Agent") userAgent: String = "Mozilla/5.0 (Android 14; Mobile)",
  ): List<FairEconomyEventDto>

  @GET("ff_calendar_nextweek.json")
  suspend fun getNextWeekCalendar(
    @Header("Accept") accept: String = "application/json",
    @Header("User-Agent") userAgent: String = "Mozilla/5.0 (Android 14; Mobile)",
  ): List<FairEconomyEventDto>
}

sealed interface NewsFeedState {
  data object Loading : NewsFeedState

  data class Loaded(
    val highImpactEvents: List<EconomicNewsEvent>,
    val fetchedAtMillis: Long,
  ) : NewsFeedState

  data class Error(val message: String) : NewsFeedState
}

class EconomicNewsService {

  private val okHttpClient: OkHttpClient =
    OkHttpClient.Builder()
      .connectTimeout(10, TimeUnit.SECONDS)
      .readTimeout(12, TimeUnit.SECONDS)
      .build()

  private val moshi: Moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()

  private val api: EconomicCalendarApi =
    Retrofit.Builder()
      .baseUrl("https://nfs.faireconomy.media/")
      .client(okHttpClient)
      .addConverterFactory(MoshiConverterFactory.create(moshi))
      .build()
      .create(EconomicCalendarApi::class.java)

  private var cachedEvents: List<EconomicNewsEvent> = emptyList()
  private var lastFetchedMillis: Long = 0L

  private fun parseEvents(raw: List<FairEconomyEventDto>): List<EconomicNewsEvent> {
    val watchedCurrencies = setOf("USD", "EUR", "GBP", "JPY")
    val wibFormatter =
      SimpleDateFormat("EEE, dd MMM HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
      }

    return raw
      .mapNotNull { dto ->
        val title = dto.title?.trim().orEmpty()
        val country = dto.country?.trim()?.uppercase(Locale.US).orEmpty()
        val impact = dto.impact?.trim().orEmpty()
        val dateStr = dto.date?.trim().orEmpty()
        if (
          title.isEmpty() ||
            country !in watchedCurrencies ||
            !impact.equals("High", ignoreCase = true)
        ) {
          return@mapNotNull null
        }
        val millis = parseIsoOffsetDateTime(dateStr) ?: return@mapNotNull null
        EconomicNewsEvent(
          title = title,
          currency = country,
          timestampMillis = millis,
          wibTimeLabel = wibFormatter.format(Date(millis)),
          impact = impact,
          forecast = dto.forecast?.trim().orEmpty(),
          previous = dto.previous?.trim().orEmpty(),
        )
      }
      .sortedBy { it.timestampMillis }
  }

  suspend fun fetchHighImpactEvents(
    forceRefresh: Boolean = false,
    nowMillis: Long = System.currentTimeMillis(),
  ): NewsFeedState {
    // Cache calendar for 20 minutes and throttle manual refreshes to 30s to avoid HTTP 429
    val cacheValidMs = 20L * 60_000L
    val minForceIntervalMs = 30_000L
    if (lastFetchedMillis > 0L) {
      val age = nowMillis - lastFetchedMillis
      if ((!forceRefresh && age < cacheValidMs) || (forceRefresh && age < minForceIntervalMs)) {
        return NewsFeedState.Loaded(cachedEvents, lastFetchedMillis)
      }
    }

    return try {
      val thisWeekParsed = parseEvents(api.getWeeklyCalendar())
      val cutoff = nowMillis - NEWS_DANGER_WINDOW_MINUTES * 60_000L
      val hasUpcomingThisWeek = thisWeekParsed.any { it.timestampMillis >= cutoff }

      // On Friday night / weekend when this week's High-Impact events have finished, also pull next week's calendar
      val nextWeekParsed =
        if (!hasUpcomingThisWeek) {
          runCatching { parseEvents(api.getNextWeekCalendar()) }.getOrDefault(emptyList())
        } else {
          emptyList()
        }

      val merged =
        (thisWeekParsed + nextWeekParsed)
          .distinctBy { Triple(it.title, it.currency, it.timestampMillis) }
          .sortedBy { it.timestampMillis }

      cachedEvents = merged
      lastFetchedMillis = nowMillis
      NewsFeedState.Loaded(merged, nowMillis)
    } catch (e: HttpException) {
      if (lastFetchedMillis > 0L) {
        NewsFeedState.Loaded(cachedEvents, lastFetchedMillis)
      } else if (e.code() == 429) {
        NewsFeedState.Error(
          "Server kalender ForexFactory sedang membatasi permintaan (HTTP 429). Coba muat ulang beberapa menit lagi."
        )
      } else {
        NewsFeedState.Error("Gagal memuat kalender berita (HTTP ${e.code()}).")
      }
    } catch (_: IOException) {
      if (lastFetchedMillis > 0L) {
        NewsFeedState.Loaded(cachedEvents, lastFetchedMillis)
      } else {
        NewsFeedState.Error("Kalender berita tidak dapat dimuat (periksa koneksi internet).")
      }
    } catch (e: Exception) {
      if (lastFetchedMillis > 0L) {
        NewsFeedState.Loaded(cachedEvents, lastFetchedMillis)
      } else {
        NewsFeedState.Error("Gagal memuat kalender berita: ${e.localizedMessage ?: "Unknown"}")
      }
    }
  }

  companion object {
    const val NEWS_DANGER_WINDOW_MINUTES: Long = 45L

    fun currenciesForPair(pair: ForexPair): Set<String> =
      when (pair) {
        ForexPair.XAU_USD -> setOf("USD")
        ForexPair.EUR_USD -> setOf("EUR", "USD")
        ForexPair.GBP_USD -> setOf("GBP", "USD")
        ForexPair.USD_JPY -> setOf("USD", "JPY")
      }

    /**
     * Returns the nearest High-Impact news event affecting [pair] within ±45 minutes of [nowMillis],
     * or null if no high-impact news is active right now.
     */
    fun findActiveDangerNews(
      pair: ForexPair,
      events: List<EconomicNewsEvent>,
      nowMillis: Long = System.currentTimeMillis(),
      windowMinutes: Long = NEWS_DANGER_WINDOW_MINUTES,
    ): EconomicNewsEvent? {
      val relevantCurrencies = currenciesForPair(pair)
      val windowMs = windowMinutes * 60_000L
      return events
        .filter { it.currency in relevantCurrencies && abs(it.timestampMillis - nowMillis) <= windowMs }
        .minByOrNull { abs(it.timestampMillis - nowMillis) }
    }

    /**
     * Returns upcoming (or just-released within 45 min) high-impact events for [pair].
     */
    fun upcomingEventsForPair(
      pair: ForexPair,
      events: List<EconomicNewsEvent>,
      nowMillis: Long = System.currentTimeMillis(),
      limit: Int = 4,
    ): List<EconomicNewsEvent> {
      val relevantCurrencies = currenciesForPair(pair)
      val cutoff = nowMillis - NEWS_DANGER_WINDOW_MINUTES * 60_000L
      return events
        .filter { it.currency in relevantCurrencies && it.timestampMillis >= cutoff }
        .sortedBy { it.timestampMillis }
        .take(limit)
    }

    /**
     * Parses ISO-8601 timestamps with timezone offsets (e.g. "2026-11-26T08:30:00-05:00" or "...Z")
     * safely on Android API 24+ without java.time.
     */
    fun parseIsoOffsetDateTime(raw: String): Long? {
      if (raw.isBlank()) return null
      val trimmed = raw.trim()
      val patterns =
        listOf(
          "yyyy-MM-dd'T'HH:mm:ssXXX",
          "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
          "yyyy-MM-dd'T'HH:mm:ssZ",
        )
      for (pattern in patterns) {
        try {
          val sdf = SimpleDateFormat(pattern, Locale.US)
          val parsed = sdf.parse(trimmed)
          if (parsed != null) return parsed.time
        } catch (_: Exception) {
          // try fallback pattern
        }
      }
      // Fallback: strip colon in timezone offset (e.g. -05:00 -> -0500) for older ICU variants
      val normalized =
        if (trimmed.length > 6 && (trimmed[trimmed.length - 6] == '+' || trimmed[trimmed.length - 6] == '-') && trimmed[trimmed.length - 3] == ':') {
          trimmed.substring(0, trimmed.length - 3) + trimmed.substring(trimmed.length - 2)
        } else if (trimmed.endsWith("Z")) {
          trimmed.dropLast(1) + "+0000"
        } else {
          trimmed
        }
      return try {
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", Locale.US).parse(normalized)?.time
      } catch (_: Exception) {
        null
      }
    }
  }
}
