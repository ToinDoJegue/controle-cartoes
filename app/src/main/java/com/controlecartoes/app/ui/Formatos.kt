package com.controlecartoes.app.ui

import androidx.compose.ui.graphics.Color
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

val BR: Locale = Locale.forLanguageTag("pt-BR")
private val moedaFmt: NumberFormat = NumberFormat.getCurrencyInstance(BR)

fun moeda(v: Double): String = moedaFmt.format(v).replace(' ', ' ')

fun dataCurta(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))

fun dataTitulo(d: LocalDate): String {
    val hoje = LocalDate.now()
    val base = d.format(DateTimeFormatter.ofPattern("EEE, d 'de' MMMM", BR)).replaceFirstChar { it.uppercase() }
    return when (d) {
        hoje -> "Hoje · $base"
        hoje.minusDays(1) -> "Ontem · $base"
        else -> if (d.year != hoje.year) "$base de ${d.year}" else base
    }
}

fun nomeMes(ym: YearMonth): String =
    ym.month.getDisplayName(TextStyle.FULL, BR).replaceFirstChar { it.uppercase() } + " " + ym.year

val CORES_CATEGORIAS = listOf(
    Color(0xFFB45F2A), Color(0xFF3F6FA8), Color(0xFF7B5EA7), Color(0xFF3F8F6A), Color(0xFFB0473F),
    Color(0xFF3A8A9E), Color(0xFFA8832A), Color(0xFF7A6A5E), Color(0xFFAE5079), Color(0xFF5B64B0),
    Color(0xFF6B8E3A), Color(0xFF5F7080),
)

fun corCategoria(nome: String): Color = CORES_CATEGORIAS[(nome.hashCode() and 0x7fffffff) % CORES_CATEGORIAS.size]

val VERDE = Color(0xFF2E8B63)
val VERMELHO = Color(0xFFC2410C)
