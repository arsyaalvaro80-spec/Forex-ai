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
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject

private const val TAG = "AiSignalAdvisor"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L
private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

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

  private val restClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
      .connectTimeout(20, TimeUnit.SECONDS)
      .readTimeout(30, TimeUnit.SECONDS)
      .writeTimeout(20, TimeUnit.SECONDS)
      .build()
  }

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
        "Konfigurasi Firebase belum aktif dan Gemini API Key belum diisi. Isi Gemini API Key di tab API & Mode untuk memakai Analisa AI di APK GitHub."
      "app check" in lower || "403" in lower ->
        if (BuildConfig.DEBUG) {
          "Verifikasi App Check ditolak di APK Debug ini. Isi Gemini API Key di tab API & Mode (atau pasang Release APK AI Studio) agar Analisa AI aktif."
        } else {
          "App Check menolak APK build eksternal GitHub (403). Solusinya: isi Gemini API Key gratis di tab API & Mode (buat key di aistudio.google.com/apikey), lalu coba Analisa AI lagi."
        }
      else -> raw.ifBlank { "Analisis AI gagal diproses." }
    }
  }

  private fun restModelsForPreference(preference: AiModelPreference): List<String> =
    preference.modelChain.distinct()

  private fun buildPrompt(analysis: PairSignalAnalysis): String {
    val pair = analysis.pair
    val recentCandles = analysis.candles.takeLast(12)
    val candleSummary =
      recentCandles.joinToString("\n") { c ->
        "O:${pair.formatPrice(c.open)} H:${pair.formatPrice(c.high)} L:${pair.formatPrice(c.low)} C:${pair.formatPrice(c.close)}"
      }

    return """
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
  }

  private fun parseAdviceJson(
    rawText: String,
    analysis: PairSignalAnalysis,
    modelUsed: String,
  ): AiSignalAdvice {
    val cleaned =
      rawText
        .trim()
        .removePrefix("```json")
        .removePrefix("```")
        .removeSuffix("```")
        .trim()
    val json = JSONObject(cleaned)
    return AiSignalAdvice(
      pairSymbol = analysis.pair.symbol,
      timeframeLabel = analysis.timeframeLabel,
      verdict = json.optString("verdict", "TUNGGU / HATI-HATI"),
      confidencePercent = json.optInt("confidencePercent", 50).coerceIn(0, 100),
      riskLevel = json.optString("riskLevel", "SEDANG"),
      summary = json.optString("summary", "Analisis AI selesai."),
      keyLevelsNote = json.optString("keyLevelsNote", "Perhatikan manajemen risiko SL/TP."),
      modelUsed = modelUsed,
    )
  }

  private fun buildRestPayload(prompt: String, modelName: String): String {
    val schemaProps =
      JSONObject()
        .put(
          "verdict",
          JSONObject()
            .put("type", "STRING")
            .put("enum", JSONArray(listOf("KONFIRMASI BELI", "KONFIRMASI JUAL", "TUNGGU / HATI-HATI"))),
        )
        .put("confidencePercent", JSONObject().put("type", "INTEGER"))
        .put(
          "riskLevel",
          JSONObject()
            .put("type", "STRING")
            .put("enum", JSONArray(listOf("RENDAH", "SEDANG", "TINGGI"))),
        )
        .put("summary", JSONObject().put("type", "STRING"))
        .put("keyLevelsNote", JSONObject().put("type", "STRING"))

    val schema =
      JSONObject()
        .put("type", "OBJECT")
        .put("properties", schemaProps)
        .put(
          "required",
          JSONArray(listOf("verdict", "confidencePercent", "riskLevel", "summary", "keyLevelsNote")),
        )

    val thinkingLevelName =
      if (modelName == "gemini-3.5-flash-lite") "MINIMAL" else "LOW"

    val generationConfig =
      JSONObject()
        .put("responseMimeType", "application/json")
        .put("responseSchema", schema)
        .put("maxOutputTokens", 4096)
        .put("thinkingConfig", JSONObject().put("thinkingLevel", thinkingLevelName))

    val contents =
      JSONArray().put(
        JSONObject().put(
          "parts",
          JSONArray().put(JSONObject().put("text", prompt)),
        )
      )

    return JSONObject()
      .put("contents", contents)
      .put("generationConfig", generationConfig)
      .toString()
  }

  private suspend fun analyzeWithGeminiRestApi(
    apiKey: String,
    analysis: PairSignalAnalysis,
    preference: AiModelPreference,
    prompt: String,
  ): Result<AiSignalAdvice> {
    val models = restModelsForPreference(preference)
    val errors = mutableListOf<String>()

    for (modelName in models) {
      currentCoroutineContext().ensureActive()
      val payload = buildRestPayload(prompt, modelName)
      try {
        val responsePair =
          withContext(Dispatchers.IO) {
            val request =
              Request.Builder()
                .url(
                  "https://generativelanguage.googleapis.com/v1beta/models/$modelName:generateContent"
                )
                .addHeader("x-goog-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .post(payload.toRequestBody(JSON_MEDIA_TYPE))
                .build()

            restClient.newCall(request).execute().use { response ->
              response.code to response.body?.string().orEmpty()
            }
          }

        val statusCode = responsePair.first
        val bodyText = responsePair.second

        if (statusCode in 200..299) {
          val root = JSONObject(bodyText)
          val parts =
            root
              .optJSONArray("candidates")
              ?.optJSONObject(0)
              ?.optJSONObject("content")
              ?.optJSONArray("parts")
          val textBuilder = StringBuilder()
          if (parts != null) {
            for (i in 0 until parts.length()) {
              val part = parts.optJSONObject(i) ?: continue
              if (!part.optBoolean("thought", false)) {
                textBuilder.append(part.optString("text"))
              }
            }
          }
          val text = textBuilder.toString()
          if (text.isBlank()) {
            throw IllegalStateException("Model $modelName mengembalikan respons kosong.")
          }
          return Result.success(parseAdviceJson(text, analysis, "$modelName (API Key)"))
        }

        val apiErrMsg =
          runCatching { JSONObject(bodyText).optJSONObject("error")?.optString("message").orEmpty() }
            .getOrDefault("")
            .ifBlank { "HTTP $statusCode" }

        if (statusCode == 400 || statusCode == 401 || statusCode == 403) {
          return Result.failure(
            IllegalStateException(
              "Gemini API Key ditolak ($statusCode): $apiErrMsg. Periksa kembali API Key Anda di tab API & Mode."
            )
          )
        }
        errors.add("$modelName ($statusCode): $apiErrMsg")
      } catch (e: CancellationException) {
        throw e
      } catch (e: IOException) {
        Log.e(TAG, "Gemini REST network error on $modelName", e)
        errors.add("$modelName: koneksi gagal (${e.localizedMessage ?: "timeout"})")
      } catch (e: Exception) {
        Log.e(TAG, "Gemini REST parse/unexpected error on $modelName", e)
        errors.add("$modelName: ${e.localizedMessage ?: "gagal"}")
      }
    }

    val lastError = errors.lastOrNull() ?: "Semua model Gemini REST sedang sibuk."
    return Result.failure(
      Exception("Analisis Gemini API gagal (${models.joinToString(" -> ")}). Detail: $lastError")
    )
  }

  suspend fun analyzeSignal(
    context: Context,
    analysis: PairSignalAnalysis,
    preference: AiModelPreference = AiModelPreference.AUTO_LOW_TRAFFIC,
    geminiApiKey: String = "",
  ): Result<AiSignalAdvice> {
    val prompt = buildPrompt(analysis)

    val cleanApiKey = geminiApiKey.trim()
    if (cleanApiKey.isNotEmpty()) {
      return analyzeWithGeminiRestApi(
        apiKey = cleanApiKey,
        analysis = analysis,
        preference = preference,
        prompt = prompt,
      )
    }

    val appCtx = context.applicationContext
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      FirebaseApp.initializeApp(appCtx)
    }
    if (FirebaseApp.getApps(appCtx).isEmpty()) {
      return Result.failure(
        IllegalStateException(
          "Konfigurasi Firebase belum terpasang dan Gemini API Key kosong. Masukkan Gemini API Key gratis Anda di tab API & Mode untuk mengaktifkan Analisa AI."
        )
      )
    }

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

        return Result.success(parseAdviceJson(jsonText, analysis, modelName))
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
