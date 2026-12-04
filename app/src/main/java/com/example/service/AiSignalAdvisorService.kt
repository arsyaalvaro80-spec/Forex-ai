package com.example.service

import android.util.Log
import com.example.model.AiModelPreference
import com.example.model.PairSignalAnalysis
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.generationConfig
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "AiSignalAdvisor"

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

  private val jsonConfig by lazy {
    generationConfig {
      responseMimeType = "application/json"
      responseSchema = adviceSchema
    }
  }

  private val modelCache = mutableMapOf<String, GenerativeModel>()

  private fun getOrCreateModel(modelName: String): GenerativeModel {
    return synchronized(modelCache) {
      modelCache.getOrPut(modelName) {
        Firebase.ai.generativeModel(
          modelName = modelName,
          generationConfig = jsonConfig,
        )
      }
    }
  }

  suspend fun analyzeSignal(
    analysis: PairSignalAnalysis,
    preference: AiModelPreference = AiModelPreference.AUTO_LOW_TRAFFIC,
  ): Result<AiSignalAdvice> {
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

    for (modelName in candidateModels) {
      try {
        val model = getOrCreateModel(modelName)
        val response = withTimeout(45_000L) { model.generateContent(prompt) }
        val jsonText =
          response.text?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("Model $modelName mengembalikan respons kosong.")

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
        Log.e(TAG, "AI model $modelName timed out, trying fallback...", e)
        errors.add("$modelName: timeout")
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        Log.e(TAG, "AI model $modelName failed, trying fallback...", e)
        errors.add("$modelName: ${e.localizedMessage ?: "gagal"}")
      }
    }

    val lastSummary = errors.lastOrNull() ?: "Semua model AI tidak tersedia saat ini."
    return Result.failure(
      Exception(
        "Semua ${candidateModels.size} model AI sedang sibuk/gagal (${candidateModels.joinToString(" -> ")}). Detail terakhir: $lastSummary"
      )
    )
  }
}
