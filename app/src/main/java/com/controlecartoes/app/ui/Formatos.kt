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
    Color(0xFFFF7A00), Color(0xFF2979FF), Color(0xFF8A05BE), Color(0xFF00A86B), Color(0xFFE53935),
    Color(0xFF00B8D4), Color(0xFFFFB300), Color(0xFF6D4C41), Color(0xFFD81B60), Color(0xFF5E35B1),
    Color(0xFF43A047), Color(0xFF546E7A),
)

fun corCategoria(nome: String): Color = CORES_CATEGORIAS[(nome.hashCode() and 0x7fffffff) % CORES_CATEGORIAS.size]

val VERDE = Color(0xFF16A34A)
val VERMELHO = Color(0xFFDC2626)
