package com.tongdian.bijia.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Green = Color(0xFF1F6F4A)
private val GreenDark = Color(0xFF0B3D28)
private val Mint = Color(0xFFD6F5E4)

private val LightColors = lightColorScheme(
    primary = Green,
    onPrimary = Color.White,
    primaryContainer = Mint,
    onPrimaryContainer = GreenDark,
    secondary = Color(0xFF4A6358),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEDE3),
    onSecondaryContainer = Color(0xFF0B1F17),
    tertiary = Color(0xFFB3541E),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBCA),
    onTertiaryContainer = Color(0xFF371000),
    background = Color(0xFFF6F8F7),
    onBackground = Color(0xFF171D1A),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF171D1A),
    surfaceVariant = Color(0xFFEDF2EF),
    onSurfaceVariant = Color(0xFF414944),
    outline = Color(0xFF717972),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

@Composable
fun BiJiaTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = Typography(),
        content = content,
    )
}
