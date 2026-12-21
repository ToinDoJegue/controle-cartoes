package com.controlecartoes.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Paleta neutra com um único acento (verde-petróleo). Sem cor dinâmica: a marca é sempre a mesma.
private val Claro = lightColorScheme(
    primary = Color(0xFF0F766E), onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEFEC), onPrimaryContainer = Color(0xFF0B3F3B),
    secondary = Color(0xFF5B616B), onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEFEC), onSecondaryContainer = Color(0xFF0B3F3B),
    tertiary = Color(0xFF5B616B),
    background = Color(0xFFF7F7F5), onBackground = Color(0xFF16181B),
    surface = Color(0xFFFFFFFF), onSurface = Color(0xFF16181B),
    surfaceVariant = Color(0xFFEEEEEA), onSurfaceVariant = Color(0xFF6B7078),
    surfaceTint = Color(0xFFFFFFFF),
    surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFFFFFF),
    surfaceContainer = Color(0xFFFFFFFF), surfaceContainerHigh = Color(0xFFFAFAF8),
    surfaceContainerHighest = Color(0xFFF1F1EE),
    outline = Color(0xFFC9CAC5), outlineVariant = Color(0xFFE6E6E1),
    error = Color(0xFFC2410C), onError = Color.White,
    errorContainer = Color(0xFFFBE7DD), onErrorContainer = Color(0xFF5A1D05),
)
private val Escuro = darkColorScheme(
    primary = Color(0xFF2DD4BF), onPrimary = Color(0xFF04201D),
    primaryContainer = Color(0xFF143A36), onPrimaryContainer = Color(0xFFBDF1E9),
    secondary = Color(0xFF9AA0A8), onSecondary = Color(0xFF0E0F11),
    secondaryContainer = Color(0xFF143A36), onSecondaryContainer = Color(0xFFBDF1E9),
    tertiary = Color(0xFF9AA0A8),
    background = Color(0xFF0E0F11), onBackground = Color(0xFFECEDEE),
    surface = Color(0xFF16181B), onSurface = Color(0xFFECEDEE),
    surfaceVariant = Color(0xFF23262A), onSurfaceVariant = Color(0xFF9AA0A8),
    surfaceTint = Color(0xFF16181B),
    surfaceContainerLowest = Color(0xFF0E0F11), surfaceContainerLow = Color(0xFF16181B),
    surfaceContainer = Color(0xFF16181B), surfaceContainerHigh = Color(0xFF1C1F23),
    surfaceContainerHighest = Color(0xFF23262A),
    outline = Color(0xFF3B3F45), outlineVariant = Color(0xFF292C31),
    error = Color(0xFFF08A5D), onError = Color(0xFF2A1006),
    errorContainer = Color(0xFF4A2412), onErrorContainer = Color(0xFFFFDBCB),
)

private val Numeros = "tnum"

private val Tipografia = Typography(
    displaySmall = TextStyle(fontSize = 36.sp, lineHeight = 42.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.8).sp, fontFeatureSettings = Numeros),
    headlineMedium = TextStyle(fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.4).sp, fontFeatureSettings = Numeros),
    headlineSmall = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, fontFeatureSettings = Numeros),
    titleLarge = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp, fontFeatureSettings = Numeros),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp, fontFeatureSettings = Numeros),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp, fontFeatureSettings = Numeros),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp, fontFeatureSettings = Numeros),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.sp, fontFeatureSettings = Numeros),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.Normal, letterSpacing = 0.1.sp, fontFeatureSettings = Numeros),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.sp, fontFeatureSettings = Numeros),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.2.sp, fontFeatureSettings = Numeros),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.3.sp, fontFeatureSettings = Numeros),
)

private val Formas = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

@Composable
fun TemaApp(tema: String, conteudo: @Composable () -> Unit) {
    val escuro = when (tema) { "claro" -> false; "escuro" -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(
        colorScheme = if (escuro) Escuro else Claro,
        typography = Tipografia,
        shapes = Formas,
        content = conteudo,
    )
}
