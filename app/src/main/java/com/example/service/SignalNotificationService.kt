package com.example.service

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.model.PairSignalAnalysis
import com.example.model.SignalDirection

class SignalNotificationService(private val context: Context) {

  companion object {
    const val CHANNEL_ID = "signalfx_trading_alerts"
    private const val CHANNEL_NAME = "Sinyal Trading Forex"
    private const val CHANNEL_DESC =
      "Notifikasi sinyal BELI dan JUAL untuk eksekusi manual SignalFX"
  }

  init {
    ensureChannelCreated()
  }

  fun ensureChannelCreated() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel =
        NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
          description = CHANNEL_DESC
          enableVibration(true)
        }
      manager.createNotificationChannel(channel)
    }
  }

  fun hasNotificationPermission(): Boolean {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      NotificationManagerCompat.from(context).areNotificationsEnabled()
    }
  }

  fun sendSignalNotification(analysis: PairSignalAnalysis) {
    if (analysis.direction == SignalDirection.WAIT) return
    if (!hasNotificationPermission()) return

    val pair = analysis.pair
    val strength =
      if (analysis.direction == SignalDirection.BUY) {
        analysis.buyStrengthPercent
      } else {
        analysis.sellStrengthPercent
      }

    val title = "[${analysis.direction.label}] ${pair.symbol} • ${analysis.mode.title}"
    val summary =
      "Entry: ${pair.formatPrice(analysis.entryPrice)} | SL: ${pair.formatPrice(analysis.stopLoss)} | TP: ${pair.formatPrice(analysis.takeProfit)} (Kekuatan $strength%)"
    val bigText = "$summary\n${analysis.reason}\n(Sinyal bantu eksekusi manual)"

    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        pair.ordinal,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_signalfx)
        .setContentTitle(title)
        .setContentText(summary)
        .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    try {
      NotificationManagerCompat.from(context)
        .notify(1000 + pair.ordinal * 10 + analysis.mode.ordinal, notification)
    } catch (_: SecurityException) {
      // Permission revoked concurrently
    }
  }

  fun sendTestNotification(): Boolean {
    if (!hasNotificationPermission()) return false

    val intent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        context,
        99,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val notification =
      NotificationCompat.Builder(context, CHANNEL_ID)
        .setSmallIcon(R.drawable.ic_stat_signalfx)
        .setContentTitle("[TES] Notifikasi SignalFX Aktif")
        .setContentText("HP Anda siap menerima sinyal BELI & JUAL untuk eksekusi manual.")
        .setPriority(NotificationCompat.PRIORITY_HIGH)
        .setAutoCancel(true)
        .setContentIntent(pendingIntent)
        .build()

    return try {
      NotificationManagerCompat.from(context).notify(9999, notification)
      true
    } catch (_: SecurityException) {
      false
    }
  }
}
