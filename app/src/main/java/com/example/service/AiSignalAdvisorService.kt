package com.example.service

import android.content.Context
import android.util.Log
import com.example.BuildConfig
import com.example.model.AiModelPreference
import com.example.model.PairSignalAnalysis
import com.google.firebase.Firebase
import com.google.firebase.FirebaseApp
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiSignalAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES =
  listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
  )

data class AiSignalAdvice(
  val pairSymbol: String,
  val timeframeLabel: String,
  val verdict: String,
  val confidencePercent: Int,
  val riskLevel: String,
  val summary: String,
  val keyLevelsNote: String,
  val modelUsed: String = "gemini-3.5-flash-lite",
  val analyzedAtMillis: Long = System.currentTimeMillis(),
)

sealed interface AiAdvisorUiState {
  data object Idle : AiAdvisorUiState

  data object Loading : AiAdvisorUiState

  data class Success(val advice: AiSignalAdvice) : AiAdvisorUiState

  data class Error(val message: String) : AiAdvisorUiState
}

class AiSignalAdvisorService {

  private val adviceSchema =
    Schema.obj(
      properties =
        mapOf(
          "verdict" to
            Schema.enumeration(
              values = listOf("KONFIRMASI BELI", "KONFIRMASI JUAL", "TUNGGU / HATI-HATI"),
              description = "Keputusan konfirmasi sinyal AI berdasarkan indikator dan struktur candle",
            ),
          "confidencePercent" to
            Schema.integer(description = "Skor keyakinan AI dari 0 sampai 100"),
          "riskLevel" to
            Schema.enumeration(
              values = listOf("RENDAH", "SEDANG", "TINGGI"),
              description = "Tingkat risiko eksekusi manual saat ini",
            ),
          "summary" to
            Schema.string(
              description = "Ringkasan analisis teknikal singkat dalam Bahasa Indonesia (maksimal 2 kalimat)"
            ),
          "keyLevelsNote" to
            Schema.string(
              description = "Catatan praktis Entry, SL, TP dan filter sesi pasar dalam 1 kalimat"
            ),
        )
    )

  private val modelCache = mutableMapOf<String, GenerativeModel>()

  private fun thinkingLevelForModel(modelName: String): ThinkingLevel =
    when (modelName) {
      "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
      else -> ThinkingLevel.LOW
    }

  private fun getOrCreateModel(modelName: String): GenerativeModel {
    return synchronized(modelCache) {
      modelCache.getOrPut(modelName) {
        val level = thinkingLevelForModel(modelName)
        Firebase.ai.generativeModel(
          modelName = modelName,
          generationConfig =
            generationConfig {
              responseMimeType = "application/json"
              responseSchema = adviceSchema
              maxOutputTokens = 4096
              thinkingConfig = thinkingConfig { thinkingLevel = level }
            },
        )
      }
    }
  }

  private fun isTransientAiFailure(e: Exception): Boolean {
    if (e is RequestTimeoutException || e is QuotaExceededException) {
      return true
    }
    if (e is ServerException) {
      val message = e.message.orEmpty().lowercase(Locale.US)
      if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
        return false
      }
      return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
        TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
    }
    return false
  }

  private fun formatFriendlyError(e: Exception): String {
    val raw = e.message.orEmpty()
    val lower = raw.lowercase(Locale.US)
    return when {
      "default firebaseapp is not initialized" in lower || "firebaseapp" in lower ->
        "Konfigurasi Firebase (google-services.json) tidak terbawa di APK ini. Untuk memakai Analisa AI di HP, unduh APK langsung dari menu Export AI Studio atau sertakan app/google-services.json saat build di GitHub."
      "app check" in lower || "403" in lower ->
        if (BuildConfig.DEBUG) {
          "Verifikasi App Check ditolak karena ini APK Debug. Unduh versi Release (SignalFX-APK) dari GitHub setelah Push terbaru, atau Generate APK dari AI Studio."
        } else {
          "Verifikasi App Check / izin Firebase ditolak (403) di build Release. Detail: $raw"
        }
      else -> raw.ifBlank { "Analisis AI gagal diproses." }
    }
  }

  suspend fun analyzeSignal(
    context: Context,
    analysis: PairSignalAnalysis,
    preference: AiModelPreference = AiModelPreference.AUTO_LOW_TRAFFIC,
  ): Result<AiSignalAdvice> {
    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      FirebaseApp.initializeApp(appCtx)
    }
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      return Result.failure(
        IllegalStateException(
          "Konfigurasi Firebase (google-services.json) belum terpasang di build APK ini. Sinyal teknikal tetap berjalan normal, sedangkan fitur Analisa AI memerlukan APK dari AI Studio atau repo dengan app/google-services.json."
        )
      )
    }

    val pair = analysis.pair
    val recentCandles = analysis.candles.takeLast(12)
    val candleSummary =
      recentCandles.joinToString("\n") { c ->
        "O:${pair.formatPrice(c.open)} H:${pair.formatPrice(c.high)} L:${pair.formatPrice(c.low)} C:${pair.formatPrice(c.close)}"
      }

    val prompt =
      """
      Kamu adalah analis teknikal forex profesional untuk aplikasi sinyal eksekusi manual (bukan bot auto-trading).
      Evaluasi data OHLC dan indikator berikut dalam Bahasa Indonesia yang ringkas, objektif, dan berhati-hati.

      Pair: ${pair.symbol} (${pair.displayName})
      Mode: ${analysis.mode.title} | Timeframe: ${analysis.timeframeLabel}
      Sumber Data: ${analysis.sourceLabel}
      Status Sesi Pasar: ${analysis.sessionStatus.sessionName} (${analysis.sessionStatus.wibTimeLabel}, HighLiquidity=${analysis.sessionStatus.isHighLiquidityWib})
      Sinyal Sistem Lokal: ${analysis.direction.label} (Kekuatan BELI=${analysis.buyStrengthPercent}%, JUAL=${analysis.sellStrengthPercent}%)
      Harga Saat Ini: ${pair.formatPrice(analysis.currentPrice)}
      EMA ${analysis.indicators.fastPeriod}: ${pair.formatPrice(analysis.indicators.fastEma)}
      EMA ${analysis.indicators.slowPeriod}: ${pair.formatPrice(analysis.indicators.slowEma)}
      RSI (14) Wilder: ${String.format(Locale.US, "%.2f", analysis.indicators.rsi14)}
      ATR (14): ${pair.formatPrice(analysis.indicators.atr14)}
      Support Terdekat: ${pair.formatPrice(analysis.indicators.supportResistance.nearestSupport)} | Resistance Terdekat: ${pair.formatPrice(analysis.indicators.supportResistance.nearestResistance)} (${analysis.indicators.supportResistance.zoneStatus})
      Pola Candlestick: ${analysis.indicators.candlestickPattern.patternName}
      Smart Money Concepts (SMC): ${analysis.indicators.smc.structureLabel} | ${analysis.indicators.smc.fvgLabel} | ${analysis.indicators.smc.orderBlockLabel}
      Rencana Level -> Entry: ${pair.formatPrice(analysis.entryPrice)}, SL: ${pair.formatPrice(analysis.stopLoss)}, TP: ${pair.formatPrice(analysis.takeProfit)} (R:R ${analysis.riskRewardLabel})

      12 Candle OHLC Terakhir (lama -> baru):
      $candleSummary

      Berikan penilaian konfirmasi AI yang realistis (jangan menjanjikan profit pasti).
      """.trimIndent()

    val candidateModels = preference.modelChain.distinct()
    val errors = mutableListOf<String>()

    for ((index, modelName) in candidateModels.withIndex()) {
      val timeoutMs = if (index == 0) PRIMARY_TIMEOUT_MS else FALLBACK_TIMEOUT_MS
      try {
        val model = getOrCreateModel(modelName)
        val jsonText =
          withTimeout(timeoutMs) {
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
              buffer.append(chunk.text.orEmpty())
            }
            buffer.toString()
          }

        if (jsonText.isBlank()) {
          throw IllegalStateException("Model $modelName mengembalikan respons kosong.")
        }

        val json = JSONObject(jsonText)
        val advice =
          AiSignalAdvice(
            pairSymbol = pair.symbol,
            timeframeLabel = analysis.timeframeLabel,
            verdict = json.optString("verdict", "TUNGGU / HATI-HATI"),
            confidencePercent = json.optInt("confidencePercent", 50).coerceIn(0, 100),
            riskLevel = json.optString("riskLevel", "SEDANG"),
            summary = json.optString("summary", "Analisis AI selesai."),
            keyLevelsNote = json.optString("keyLevelsNote", "Perhatikan manajemen risiko SL/TP."),
            modelUsed = modelName,
          )
        return Result.success(advice)
      } catch (e: TimeoutCancellationException) {
        currentCoroutineContext().ensureActive()
        Log.e(TAG, "AI model $modelName timed out after ${timeoutMs}ms, trying fallback...", e)
        errors.add("$modelName: timeout")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "AI model $modelName failed", e)
        if (!isTransientAiFailure(e)) {
          return Result.failure(Exception(formatFriendlyError(e)))
        }
        errors.add("$modelName: ${e.localizedMessage ?: "sibuk"}")
      }
    }

    val lastSummary = errors.lastOrNull() ?: "Semua model AI tidak tersedia saat ini."
    return Result.failure(
      Exception(
        "Semua ${candidateModels.size} model AI sedang sibuk (${candidateModels.joinToString(" -> ")}). Detail terakhir: $lastSummary"
      )
    )
  }
}
