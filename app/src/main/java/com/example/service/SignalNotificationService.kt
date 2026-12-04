package com.example.service

import android.Manifest
import android.app.Notification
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

    const val MONITOR_CHANNEL_ID = "signalfx_bg_monitor"
    private const val MONITOR_CHANNEL_NAME = "Status Pemantauan Latar Belakang"
    private const val MONITOR_CHANNEL_DESC =
      "Menjaga SignalFX tetap aktif memantau pasar saat aplikasi ditutup"
    const val MONITOR_NOTIFICATION_ID = 4200
  }

  init {
    ensureChannelCreated()
  }

  fun ensureChannelCreated() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val alertChannel =
        NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
          description = CHANNEL_DESC
          enableVibration(true)
        }
      val monitorChannel =
        NotificationChannel(
            MONITOR_CHANNEL_ID,
            MONITOR_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
          )
          .apply {
            description = MONITOR_CHANNEL_DESC
            setShowBadge(false)
            enableVibration(false)
          }
      manager.createNotificationChannel(alertChannel)
      manager.createNotificationChannel(monitorChannel)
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

  fun buildForegroundMonitorNotification(
    statusText: String,
    stopPendingIntent: PendingIntent,
  ): Notification {
    val openIntent =
      Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val openPendingIntent =
      PendingIntent.getActivity(
        context,
        420,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    return NotificationCompat.Builder(context, MONITOR_CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_stat_signalfx)
      .setContentTitle("SignalFX Aktif Memantau Pasar")
      .setContentText(statusText)
      .setStyle(NotificationCompat.BigTextStyle().bigText(statusText))
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setSilent(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .setPriority(NotificationCompat.PRIORITY_LOW)
      .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
      .setContentIntent(openPendingIntent)
      .addAction(0, "Hentikan", stopPendingIntent)
      .build()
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
