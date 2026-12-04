package com.example.model

/**
 * Represents one OHLC candlestick ordered chronologically from oldest to newest.
 */
data class Candle(
  val timestampMillis: Long,
  val open: Double,
  val high: Double,
  val low: Double,
  val close: Double,
  val volume: Double = 0.0,
)
