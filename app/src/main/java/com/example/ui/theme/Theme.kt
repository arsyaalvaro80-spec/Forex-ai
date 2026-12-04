package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

@Immutable
data class TradingExtendedColors(
  val bullish: Color,
  val bullishBright: Color,
  val bullishContainer: Color,
  val bearish: Color,
  val bearishBright: Color,
  val bearishContainer: Color,
  val neutral: Color,
  val neutralBright: Color,
  val neutralContainer: Color,
  val emaFast: Color,
  val emaSlow: Color,
  val cardBorder: Color,
  val elevatedSurface: Color,
  val mutedText: Color,
)

val LocalTradingColors = staticCompositionLocalOf {
  TradingExtendedColors(
    bullish = BullishGreen,
    bullishBright = BullishGreenBright,
    bullishContainer = BullishContainer,
    bearish = BearishRed,
    bearishBright = BearishRedBright,
    bearishContainer = BearishContainer,
    neutral = NeutralAmber,
    neutralBright = NeutralAmberBright,
    neutralContainer = NeutralContainer,
    emaFast = CyanAccent,
    emaSlow = VioletAccent,
    cardBorder = ObsidianBorder,
    elevatedSurface = ObsidianSurfaceElevated,
    mutedText = TextMuted,
  )
}

private val SignalFxDarkColorScheme =
  darkColorScheme(
    primary = CyanAccent,
    onPrimary = ObsidianBg,
    primaryContainer = CyanContainer,
    onPrimaryContainer = TextPrimary,
    secondary = VioletAccent,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianSurfaceHighlight,
    onSecondaryContainer = TextPrimary,
    tertiary = BullishGreen,
    onTertiary = ObsidianBg,
    background = ObsidianBg,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = ObsidianBorder,
    error = BearishRed,
    onError = TextPrimary,
    errorContainer = BearishContainer,
    onErrorContainer = BearishRedBright,
  )

private val SignalFxLightColorScheme =
  lightColorScheme(
    primary = Color(0xFF0284C7),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = Color(0xFF0C4A6E),
    secondary = Color(0xFF7C3AED),
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    error = BearishRed,
    onError = Color.White,
  )

private val SignalFxShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
  )

@Composable
fun SignalFxTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) SignalFxDarkColorScheme else SignalFxLightColorScheme
  val tradingColors =
    if (darkTheme) {
      TradingExtendedColors(
        bullish = BullishGreen,
        bullishBright = BullishGreenBright,
        bullishContainer = BullishContainer,
        bearish = BearishRed,
        bearishBright = BearishRedBright,
        bearishContainer = BearishContainer,
        neutral = NeutralAmber,
        neutralBright = NeutralAmberBright,
        neutralContainer = NeutralContainer,
        emaFast = CyanAccent,
        emaSlow = VioletAccent,
        cardBorder = ObsidianBorder,
        elevatedSurface = ObsidianSurfaceElevated,
        mutedText = TextMuted,
      )
    } else {
      TradingExtendedColors(
        bullish = Color(0xFF059669),
        bullishBright = Color(0xFF10B981),
        bullishContainer = Color(0xFFD1FAE5),
        bearish = Color(0xFFE11D48),
        bearishBright = Color(0xFFF43F5E),
        bearishContainer = Color(0xFFFFE4E6),
        neutral = Color(0xFFD97706),
        neutralBright = Color(0xFFF59E0B),
        neutralContainer = Color(0xFFFEF3C7),
        emaFast = Color(0xFF0284C7),
        emaSlow = Color(0xFF7C3AED),
        cardBorder = LightBorder,
        elevatedSurface = LightSurfaceElevated,
        mutedText = LightTextSecondary,
      )
    }

  CompositionLocalProvider(LocalTradingColors provides tradingColors) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = SignalFxTypography,
      shapes = SignalFxShapes,
      content = content,
    )
  }
}
