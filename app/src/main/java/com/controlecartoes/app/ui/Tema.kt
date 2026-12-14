package com.controlecartoes.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Claro = lightColorScheme(
    primary = Color(0xFFE56A00), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE0C2), onPrimaryContainer = Color(0xFF3A1A00),
    secondary = Color(0xFF475569), background = Color(0xFFF1F5F9), surface = Color.White,
    surfaceVariant = Color(0xFFE2E8F0), onSurfaceVariant = Color(0xFF475569),
)
private val Escuro = darkColorScheme(
    primary = Color(0xFFFF8F2E), onPrimary = Color(0xFF2A1200),
    primaryContainer = Color(0xFF5A2D00), onPrimaryContainer = Color(0xFFFFDCC0),
    secondary = Color(0xFF94A3B8), background = Color(0xFF0F172A), surface = Color(0xFF1E293B),
    surfaceVariant = Color(0xFF334155), onSurfaceVariant = Color(0xFFCBD5E1),
)

@Composable
fun TemaApp(tema: String, conteudo: @Composable () -> Unit) {
    val escuro = when (tema) { "claro" -> false; "escuro" -> true; else -> isSystemInDarkTheme() }
    MaterialTheme(colorScheme = if (escuro) Escuro else Claro, content = conteudo)
}
