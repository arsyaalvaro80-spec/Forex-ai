package com.example.data

import android.content.Context
import com.example.model.ForexPair
import com.example.model.TradingMode

/**
 * Shared cooldown storage backed by SharedPreferences so both foreground SignalViewModel
 * and background JobService respect the exact same anti-spam cooldown timestamps.
 */
class CooldownStore(context: Context) {

  private val prefs =
    context.applicationContext.getSharedPreferences("signalfx_cooldowns", Context.MODE_PRIVATE)

  private fun keyFor(pair: ForexPair, mode: TradingMode): String =
    "cd_${pair.name}_${mode.name}"

  fun recordTriggered(pair: ForexPair, mode: TradingMode, nowMillis: Long) {
    prefs.edit().putLong(keyFor(pair, mode), nowMillis).apply()
  }

  fun getRemainingSeconds(
    pair: ForexPair,
    mode: TradingMode,
    scalpingCooldownMinutes: Int,
    nowMillis: Long,
  ): Long {
    val last = prefs.getLong(keyFor(pair, mode), 0L)
    if (last <= 0L) return 0L
    val cooldownSeconds = getCooldownDurationSeconds(mode, scalpingCooldownMinutes)
    val cooldownMs = cooldownSeconds * 1000L
    val elapsed = nowMillis - last
    return if (elapsed in 0 until cooldownMs) {
      ((cooldownMs - elapsed) / 1000L).coerceAtLeast(1L)
    } else {
      0L
    }
  }

  fun getCooldownDurationSeconds(mode: TradingMode, scalpingCooldownMinutes: Int): Long {
    return if (mode == TradingMode.SCALPING) {
      scalpingCooldownMinutes.coerceAtLeast(1) * 60L
    } else {
      60L * 60L
    }
  }

  fun clearAll() {
    prefs.edit().clear().apply()
  }
}
