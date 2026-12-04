package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.UserSettings
import com.example.model.AiModelPreference
import com.example.model.DataSourceMode
import com.example.ui.components.RiskDisclaimerCard
import com.example.ui.theme.LocalTradingColors

@Composable
fun SettingsScreen(
  settings: UserSettings,
  onSaveApiSettings: (String, DataSourceMode) -> Unit,
  onToggleWibFilter: (Boolean) -> Unit,
  onToggleNewsFilter: (Boolean) -> Unit,
  onToggleBackgroundMonitoring: (Boolean) -> Unit,
  onSelectBackgroundIntervalMinutes: (Int) -> Unit,
  onSelectCooldownMinutes: (Int) -> Unit,
  onSelectRefreshSeconds: (Int) -> Unit,
  onToggleNotifications: (Boolean) -> Unit,
  onToggleAutoAi: (Boolean) -> Unit,
  onSelectAiModelPreference: (AiModelPreference) -> Unit,
  onSaveGeminiApiKey: (String) -> Unit,
  onSendTestNotification: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  var apiKeyInput by remember(settings.twelveDataApiKey) { mutableStateOf(settings.twelveDataApiKey) }
  var geminiKeyInput by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
  var selectedSource by remember(settings.dataSourceMode) { mutableStateOf(settings.dataSourceMode) }
  var showKey by remember { mutableStateOf(false) }
  var showGeminiKey by remember { mutableStateOf(false) }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.widthIn(max = 720.dp).fillMaxSize(),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        Column {
          Text(
            text = "Sumber Data, AI & Filter",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
          )
          Text(
            text = "Feed OHLC gratis tanpa API Key, Twelve Data, dan analisis AI",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }

      // 1. Data Source & Optional Twelve Data API Key
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Key,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Sumber Data OHLC",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            DataSourceMode.entries.forEach { mode ->
              val isSelected = selectedSource == mode
              val subtitle =
                when (mode) {
                  DataSourceMode.YAHOO_FREE ->
                    "Feed Yahoo Finance publik (M5/H1/H4) langsung jalan tanpa API Key."
                  DataSourceMode.TWELVE_DATA_API ->
                    "Presisi tinggi via REST API Twelve Data (memerlukan API Key)."
                  DataSourceMode.SIMULATION ->
                    "Data uji Tren Naik, Tren Turun & Sideways secara offline."
                }
              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                      if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                      else tradingColors.elevatedSurface
                    )
                    .border(
                      1.dp,
                      if (isSelected) MaterialTheme.colorScheme.primary else tradingColors.cardBorder,
                      RoundedCornerShape(12.dp),
                    )
                    .clickable { selectedSource = mode }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("source_${mode.name.lowercase()}"),
              ) {
                Text(
                  text = mode.label,
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color =
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }

          AnimatedVisibility(visible = selectedSource == DataSourceMode.TWELVE_DATA_API) {
            OutlinedTextField(
              value = apiKeyInput,
              onValueChange = { apiKeyInput = it },
              label = { Text("Twelve Data API Key") },
              placeholder = { Text("Tempel API Key Twelve Data Anda...") },
              singleLine = true,
              visualTransformation =
                if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = { showKey = !showKey },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector =
                      if (showKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription = if (showKey) "Sembunyikan API Key" else "Tampilkan API Key",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("api_key_input"),
            )
          }

          Button(
            onClick = { onSaveApiSettings(apiKeyInput, selectedSource) },
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_api_settings_button"),
          ) {
            Text("Terapkan Sumber Data")
          }
        }
      }

      // 2. AI Advisor settings
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.AutoAwesome,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.secondary,
            )
            Text(
              text = "Analisis AI (Firebase / API Key)",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
              value = geminiKeyInput,
              onValueChange = { geminiKeyInput = it },
              label = { Text("Gemini API Key (Untuk APK GitHub)") },
              placeholder = { Text("AIza... (buat gratis di aistudio.google.com/apikey)") },
              singleLine = true,
              visualTransformation =
                if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
              trailingIcon = {
                IconButton(
                  onClick = { showGeminiKey = !showGeminiKey },
                  modifier = Modifier.minimumInteractiveComponentSize(),
                ) {
                  Icon(
                    imageVector =
                      if (showGeminiKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                    contentDescription =
                      if (showGeminiKey) "Sembunyikan Gemini Key" else "Tampilkan Gemini Key",
                  )
                }
              },
              modifier = Modifier.fillMaxWidth().testTag("gemini_api_key_input"),
            )
            Text(
              text =
                if (settings.geminiApiKey.isNotEmpty()) {
                  "Mode aktif: Gemini API Key (langsung aktif di APK GitHub tanpa App Check)."
                } else {
                  "Kosong = mode Firebase App Check. Untuk APK hasil build GitHub, isi Gemini API Key gratis Anda di sini atau lewat GitHub Secret GEMINI_API_KEY."
                },
              style = MaterialTheme.typography.bodySmall,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
              onClick = { onSaveGeminiApiKey(geminiKeyInput) },
              modifier =
                Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("save_gemini_key_button"),
            ) {
              Text("Simpan Gemini API Key", fontWeight = FontWeight.SemiBold)
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Auto-Analisa AI saat Sinyal Muncul",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "AI otomatis memberi konfirmasi & skor keyakinan saat BELI/JUAL aktif.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.autoAiOnSignal,
              onCheckedChange = onToggleAutoAi,
              modifier = Modifier.testTag("auto_ai_switch"),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
              text = "Prioritas & Cadangan Multi-Model AI",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            AiModelPreference.entries.forEach { pref ->
              val isSelected = settings.aiModelPreference == pref
              Column(
                modifier =
                  Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                      if (isSelected) MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f)
                      else tradingColors.elevatedSurface
                    )
                    .border(
                      1.dp,
                      if (isSelected) MaterialTheme.colorScheme.secondary else tradingColors.cardBorder,
                      RoundedCornerShape(12.dp),
                    )
                    .clickable { onSelectAiModelPreference(pref) }
                    .padding(horizontal = 12.dp, vertical = 10.dp)
                    .testTag("ai_pref_${pref.name.lowercase()}"),
              ) {
                Text(
                  text = pref.title,
                  style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                  color =
                    if (isSelected) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                  text = pref.subtitle,
                  style = MaterialTheme.typography.bodyMedium,
                  color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
              }
            }
          }
        }
      }

      // 3. Scalping Filters & Refresh Interval
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = "Filter Scalping & Anti-Spam",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
          )

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Filter Sesi London & NY (14.00–23.00 WIB)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Menahan sinyal Scalping M5 di luar jam likuiditas tinggi.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.enforceWibSessionFilter,
              onCheckedChange = onToggleWibFilter,
              modifier = Modifier.testTag("wib_filter_switch"),
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Filter Berita High-Impact (±45 mnt)",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Menahan sinyal saat berita besar USD/EUR/GBP/JPY (NFP, CPI, FOMC) agar terhindar dari lonjakan spread Exness.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.enforceNewsFilter,
              onCheckedChange = onToggleNewsFilter,
              modifier = Modifier.testTag("news_filter_switch"),
            )
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Cooldown Anti-Spam per Pair (Scalping M5)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(5, 15, 30).forEach { mins ->
                FilterChip(
                  selected = settings.scalpingCooldownMinutes == mins,
                  onClick = { onSelectCooldownMinutes(mins) },
                  label = { Text("$mins mnt") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }

          Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
              text = "Jeda Refresh Otomatis (Saat Aplikasi Dibuka)",
              style = MaterialTheme.typography.labelLarge,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
              listOf(30, 45, 60, 120).forEach { secs ->
                FilterChip(
                  selected = settings.refreshIntervalSeconds == secs,
                  onClick = { onSelectRefreshSeconds(secs) },
                  label = { Text("${secs}d") },
                  modifier = Modifier.heightIn(min = 48.dp),
                )
              }
            }
          }
        }
      }

      // 3b. Background Monitoring (Android JobScheduler)
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Schedule,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Pemantauan Latar Belakang",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Pantau Sinyal Saat Aplikasi Ditutup",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Menampilkan notifikasi siaga aktif (dengan tombol Hentikan) agar pantauan & notifikasi sinyal tetap berjalan meski aplikasi ditutup dari daftar Recent, serta otomatis jeda saat akhir pekan.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.backgroundMonitoringEnabled,
              onCheckedChange = onToggleBackgroundMonitoring,
              modifier = Modifier.testTag("bg_monitor_switch"),
            )
          }

          AnimatedVisibility(visible = settings.backgroundMonitoringEnabled) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              Text(
                text = "Interval Pemindaian Latar Belakang",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
              Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 15, 30, 60).forEach { mins ->
                  FilterChip(
                    selected = settings.backgroundIntervalMinutes == mins,
                    onClick = { onSelectBackgroundIntervalMinutes(mins) },
                    label = { Text("$mins mnt") },
                    modifier = Modifier.heightIn(min = 48.dp),
                  )
                }
              }
            }
          }
        }
      }

      // 4. Notifications
      item {
        Column(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(18.dp))
              .background(MaterialTheme.colorScheme.surface)
              .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
              .padding(16.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Rounded.Notifications,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Notifikasi Lokal HP",
              style = MaterialTheme.typography.titleMedium,
              color = MaterialTheme.colorScheme.onSurface,
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
              Text(
                text = "Peringatan Sinyal BELI & JUAL",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
              )
              Text(
                text = "Kirim notifikasi saat sinyal lolos filter & cooldown.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
            Switch(
              checked = settings.notificationsEnabled,
              onCheckedChange = onToggleNotifications,
              modifier = Modifier.testTag("notifications_switch"),
            )
          }

          OutlinedButton(
            onClick = onSendTestNotification,
            modifier =
              Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("test_notification_button"),
          ) {
            Text(
              text = "Kirim Tes Notifikasi ke HP",
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      item {
        Spacer(modifier = Modifier.height(2.dp))
        RiskDisclaimerCard()
      }
    }
  }
}
