package com.example.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.model.ForexPair
import com.example.model.TradingMode
import com.example.ui.theme.LocalTradingColors

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
fun TradingViewChartWebView(
  pair: ForexPair,
  mode: TradingMode,
  timeframeLabel: String,
  onSwitchToOhlcChart: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  val tradingColors = LocalTradingColors.current
  var isLoading by remember { mutableStateOf(true) }
  var renderCrashOrError by remember { mutableStateOf<String?>(null) }
  var reloadGeneration by remember { mutableIntStateOf(0) }

  val tvSymbol =
    when (pair) {
      ForexPair.XAU_USD -> "OANDA:XAUUSD"
      ForexPair.EUR_USD -> "OANDA:EURUSD"
      ForexPair.GBP_USD -> "OANDA:GBPUSD"
      ForexPair.USD_JPY -> "OANDA:USDJPY"
    }

  val tvInterval =
    when {
      mode == TradingMode.SCALPING -> "5"
      timeframeLabel == "H4" -> "240"
      else -> "60"
    }

  val embedUrl =
    remember(tvSymbol, tvInterval) {
      Uri.Builder()
        .scheme("https")
        .authority("www.tradingview.com")
        .path("widgetembed/")
        .appendQueryParameter("symbol", tvSymbol)
        .appendQueryParameter("interval", tvInterval)
        .appendQueryParameter("theme", "dark")
        .appendQueryParameter("style", "1")
        .appendQueryParameter("timezone", "Asia/Jakarta")
        .appendQueryParameter("locale", "id")
        .appendQueryParameter("hide_side_toolbar", "1")
        .appendQueryParameter("allow_symbol_change", "0")
        .appendQueryParameter("save_image", "0")
        .build()
        .toString()
    }

  LaunchedEffect(embedUrl) {
    renderCrashOrError = null
    isLoading = true
  }

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(MaterialTheme.colorScheme.surface)
        .border(1.dp, tradingColors.cardBorder, RoundedCornerShape(18.dp))
        .padding(12.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = "TradingView Live • ${pair.symbol} ($timeframeLabel)",
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onSurface,
      )
      Text(
        text = "WIB",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.primary,
      )
    }

    Spacer(modifier = Modifier.height(8.dp))

    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .height(300.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(MaterialTheme.colorScheme.background),
    ) {
      if (renderCrashOrError == null) {
        androidx.compose.runtime.key(reloadGeneration) {
          var isDestroyed by remember(reloadGeneration) { mutableStateOf(false) }
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
              WebView(context).apply {
                layoutParams =
                  ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                  )
                // Software layer prevents Chromium GPU surface sharing crashes in emulators
                setLayerType(View.LAYER_TYPE_SOFTWARE, null)
                setBackgroundColor(Color.parseColor("#0B0F17"))
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.cacheMode = WebSettings.LOAD_DEFAULT
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                setOnTouchListener { view, event ->
                  when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN,
                    MotionEvent.ACTION_MOVE -> view.parent?.requestDisallowInterceptTouchEvent(true)
                    MotionEvent.ACTION_UP,
                    MotionEvent.ACTION_CANCEL -> view.parent?.requestDisallowInterceptTouchEvent(false)
                  }
                  false
                }
                webViewClient =
                  object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                      isLoading = false
                    }

                    override fun onReceivedError(
                      view: WebView?,
                      request: WebResourceRequest?,
                      error: WebResourceError?,
                    ) {
                      if (request?.isForMainFrame == true) {
                        isLoading = false
                        renderCrashOrError =
                          "Gagal memuat TradingView (${error?.description ?: "Koneksi terputus"})."
                      }
                    }

                    override fun onRenderProcessGone(
                      view: WebView?,
                      detail: RenderProcessGoneDetail?,
                    ): Boolean {
                      // Prevent app crash if Chromium renderer process terminates
                      isLoading = false
                      renderCrashOrError =
                        "Proses renderer WebView berhenti. Anda dapat memuat ulang atau memakai grafik OHLC bawaan."
                      if (!isDestroyed && view != null) {
                        isDestroyed = true
                        (view.parent as? ViewGroup)?.removeView(view)
                        view.destroy()
                      }
                      return true
                    }
                  }
                loadUrl(embedUrl)
                tag = embedUrl
              }
            },
            update = { webView ->
              if (!isDestroyed && webView.tag != embedUrl) {
                isLoading = true
                renderCrashOrError = null
                webView.tag = embedUrl
                webView.loadUrl(embedUrl)
              }
            },
            onRelease = { webView ->
              if (!isDestroyed) {
                isDestroyed = true
                webView.stopLoading()
                (webView.parent as? ViewGroup)?.removeView(webView)
                webView.destroy()
              }
            },
          )
        }
      }

      if (isLoading && renderCrashOrError == null) {
        Box(
          modifier =
            Modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background.copy(alpha = 0.85f)),
          contentAlignment = Alignment.Center,
        ) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            CircularProgressIndicator(
              modifier = Modifier.size(28.dp),
              color = MaterialTheme.colorScheme.primary,
            )
            Text(
              text = "Memuat grafik TradingView...",
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }

      if (renderCrashOrError != null) {
        Column(
          modifier =
            Modifier
              .fillMaxSize()
              .background(MaterialTheme.colorScheme.background)
              .padding(16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.Center,
        ) {
          Text(
            text = renderCrashOrError.orEmpty(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          Spacer(modifier = Modifier.height(12.dp))
          Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
              onClick = {
                renderCrashOrError = null
                isLoading = true
                reloadGeneration += 1
              },
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Muat Ulang")
            }
            OutlinedButton(
              onClick = onSwitchToOhlcChart,
              modifier = Modifier.heightIn(min = 48.dp),
            ) {
              Text("Pakai Chart OHLC")
            }
          }
        }
      }
    }
  }
}
