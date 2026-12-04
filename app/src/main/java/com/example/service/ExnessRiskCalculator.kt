package com.example.service

import com.example.model.ExnessAccountType
import com.example.model.ForexPair
import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

data class ExnessLotPlan(
  val recommendedLots: Double,
  val formattedLots: String,
  val unitLabel: String,
  val slPips: Double,
  val tpPips: Double,
  val targetRiskUsd: Double,
  val actualRiskUsd: Double,
  val potentialProfitUsd: Double,
  val pipValuePerLotUsd: Double,
  val isBelowMinimumLot: Boolean,
)

object ExnessRiskCalculator {

  /**
   * Computes recommended lot size for manual Exness execution based on balance, risk %,
   * Exness account type (Standard, Pro, Raw/Zero, Standard Cent), and active SL distance.
   */
  fun calculate(
    pair: ForexPair,
    accountType: ExnessAccountType,
    balanceUsd: Double,
    riskPercent: Double,
    entryPrice: Double,
    stopLoss: Double,
    takeProfit: Double,
  ): ExnessLotPlan {
    val safeBalance = balanceUsd.coerceAtLeast(1.0)
    val safeRiskPct = riskPercent.coerceIn(0.1, 20.0)
    val targetRiskUsd = safeBalance * (safeRiskPct / 100.0)

    val slPips = max(abs(entryPrice - stopLoss) / pair.pipStep, 1.0)
    val tpPips = max(abs(takeProfit - entryPrice) / pair.pipStep, 1.0)

    val standardPipValueUsd =
      when (pair) {
        // 1 standard lot = 100 oz; 0.10 move = $10 per pip
        ForexPair.XAU_USD -> 10.0
        // 1 standard lot = 100,000 units; 0.0001 move = $10 per pip
        ForexPair.EUR_USD,
        ForexPair.GBP_USD -> 10.0
        // 1 standard lot = 100,000 USD; 0.01 JPY move = 1,000 JPY / price in USD
        ForexPair.USD_JPY -> 1000.0 / entryPrice.coerceAtLeast(1.0)
      }

    // Exness Standard Cent uses 1/100th contract size per 1.00 cent lot
    val pipValuePerLotUsd =
      if (accountType == ExnessAccountType.STANDARD_CENT) {
        standardPipValueUsd / 100.0
      } else {
        standardPipValueUsd
      }

    val riskPerOneLot = slPips * pipValuePerLotUsd
    val rawLots = if (riskPerOneLot > 0.0) targetRiskUsd / riskPerOneLot else 0.01
    val flooredLots = floor(rawLots * 100.0) / 100.0
    val isBelowMin = flooredLots < 0.01
    val finalLots = flooredLots.coerceAtLeast(0.01)

    val actualRiskUsd = finalLots * slPips * pipValuePerLotUsd
    val potentialProfitUsd = finalLots * tpPips * pipValuePerLotUsd

    return ExnessLotPlan(
      recommendedLots = finalLots,
      formattedLots = String.format(Locale.US, "%.2f", finalLots),
      unitLabel = if (accountType == ExnessAccountType.STANDARD_CENT) "cent lot" else "lot",
      slPips = slPips,
      tpPips = tpPips,
      targetRiskUsd = targetRiskUsd,
      actualRiskUsd = actualRiskUsd,
      potentialProfitUsd = potentialProfitUsd,
      pipValuePerLotUsd = pipValuePerLotUsd,
      isBelowMinimumLot = isBelowMin,
    )
  }
}
