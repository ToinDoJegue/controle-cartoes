package com.controlecartoes.app.relatorio

import com.controlecartoes.app.dados.RegraEstabelecimento
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import java.time.DayOfWeek
import java.time.YearMonth
import kotlin.math.sqrt

data class ValorRotulo(val rotulo: String, val valor: Double, val qtd: Int = 0)

data class Recorrente(val nome: String, val categoria: String, val valorMedio: Double, val meses: Int)

/** Números do relatório, calculados no celular (a IA só interpreta). */
data class AnaliseDados(
    val inicio: YearMonth,
    val fim: YearMonth,
    val totalGastos: Double,
    val totalEntradas: Double,
    val qtdCompras: Int,
    val mediaMensal: Double,
    val ticketMedio: Double,
    val porMes: List<ValorRotulo>,
    val porCategoria: List<ValorRotulo>,
    /** categoria → valor em cada mês de [porMes] (só as maiores categorias) */
    val categoriasPorMes: Map<String, List<Double>>,
    val topEstabelecimentos: List<ValorRotulo>,
    val porDiaSemana: List<ValorRotulo>,
    val porFaixaDoMes: List<ValorRotulo>,
    val porPeriodoDoDia: List<ValorRotulo>,
    val porTipo: List<ValorRotulo>,
    val maioresCompras: List<ValorRotulo>,
    val recorrentes: List<Recorrente>,
    val parcelasFuturas: Double,
    val qtdParceladasAbertas: Int,
)

object Analise {

    /**
     * Mês de referência: compras no cartão contam no mês da fatura (quando o dinheiro sai);
     * o resto, no mês da data. Assim parcelas antigas não se acumulam no mês da compra original.
     */
    fun mesReferencia(t: Transacao): YearMonth =
        if (t.tipo == Tipos.CARTAO && t.fatura != null) t.fatura else YearMonth.from(t.data)

    private val DIAS = listOf(
        DayOfWeek.MONDAY to "Segunda", DayOfWeek.TUESDAY to "Terça", DayOfWeek.WEDNESDAY to "Quarta",
        DayOfWeek.THURSDAY to "Quinta", DayOfWeek.FRIDAY to "Sexta", DayOfWeek.SATURDAY to "Sábado", DayOfWeek.SUNDAY to "Domingo",
    )

    private fun nomeMesCurto(ym: YearMonth): String {
        val nomes = listOf("jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez")
        return "${nomes[ym.monthValue - 1]}/${ym.year % 100}"
    }

    fun calcular(todas: List<Transacao>, inicio: YearMonth, fim: YearMonth, regras: List<RegraEstabelecimento>): AnaliseDados {
        val doPeriodo = todas.filter { val m = mesReferencia(it); !m.isBefore(inicio) && !m.isAfter(fim) }
        val gastos = doPeriodo.filter { it.valor > 0 }
        val total = gastos.sumOf { it.valor }
        val entradas = doPeriodo.filter { it.valor < 0 }.sumOf { -it.valor }

        val meses = generateSequence(inicio) { it.plusMonths(1) }.takeWhile { !it.isAfter(fim) }.toList()
        val porMesMapa = gastos.groupBy { mesReferencia(it) }
        val porMes = meses.map { m -> porMesMapa[m].orEmpty().let { ValorRotulo(nomeMesCurto(m), it.sumOf { t -> t.valor }, it.size) } }

        val porCategoria = gastos.groupBy { it.categoria }
            .map { (c, l) -> ValorRotulo(c, l.sumOf { it.valor }, l.size) }.sortedByDescending { it.valor }
        val categoriasPorMes = porCategoria.take(6).associate { c ->
            c.rotulo to meses.map { m -> porMesMapa[m].orEmpty().filter { it.categoria == c.rotulo }.sumOf { it.valor } }
        }

        fun nomeExibicao(chave: String, exemplos: List<Transacao>): String {
            val regra = regras.firstOrNull { it.chave == chave }
            return regra?.nomeAmigavel?.takeIf { it.isNotBlank() }
                ?: exemplos.groupingBy { it.estabelecimento }.eachCount().maxBy { it.value }.key
        }

        val porChave = gastos.groupBy { it.chave }
        val topEstab = porChave.map { (k, l) -> ValorRotulo(nomeExibicao(k, l), l.sumOf { it.valor }, l.size) }
            .sortedByDescending { it.valor }.take(15)

        // eventos de compra (sem repetir parcelas antigas) para dia da semana / faixa do mês / horário
        val eventos = gastos.filter { (it.parcelaAtual ?: 1) <= 1 }
        val porDia = DIAS.map { (d, nome) -> eventos.filter { it.data.dayOfWeek == d }.let { ValorRotulo(nome, it.sumOf { t -> t.valor }, it.size) } }
        val faixas = listOf("Dias 1 a 10" to 1..10, "Dias 11 a 20" to 11..20, "Dias 21 a 31" to 21..31)
        val porFaixa = faixas.map { (n, r) -> eventos.filter { it.data.dayOfMonth in r }.let { ValorRotulo(n, it.sumOf { t -> t.valor }, it.size) } }
        val comHora = eventos.mapNotNull { t -> t.hora?.substringBefore(":")?.toIntOrNull()?.let { h -> h to t } }
        val periodos = listOf("Madrugada (0h–6h)" to 0..5, "Manhã (6h–12h)" to 6..11, "Tarde (12h–18h)" to 12..17, "Noite (18h–24h)" to 18..23)
        val porPeriodo = if (comHora.size < 5) emptyList() else periodos.map { (n, r) ->
            comHora.filter { it.first in r }.let { l -> ValorRotulo(n, l.sumOf { it.second.valor }, l.size) }
        }
        val porTipo = gastos.groupBy { it.tipo }.map { (t, l) -> ValorRotulo(Tipos.rotulo(t), l.sumOf { it.valor }, l.size) }
            .sortedByDescending { it.valor }

        val maiores = gastos.sortedByDescending { it.valor }.take(10).map {
            val parc = if (it.parcelaAtual != null && it.parcelaTotal != null) " (${it.parcelaAtual}/${it.parcelaTotal})" else ""
            ValorRotulo("${it.data.dayOfMonth.toString().padStart(2, '0')}/${it.data.monthValue.toString().padStart(2, '0')} · ${it.estabelecimento}$parc", it.valor)
        }

        // gastos que se repetem todo mês com valor parecido (assinaturas, contas fixas)
        val minimoMeses = if (meses.size <= 3) 2 else 3
        val recorrentes = porChave.mapNotNull { (k, l) ->
            val semParcela = l.filter { it.parcelaTotal == null }
            val mesesDistintos = semParcela.map { mesReferencia(it) }.distinct().size
            if (mesesDistintos < minimoMeses) return@mapNotNull null
            val porMesValor = semParcela.groupBy { mesReferencia(it) }.map { (_, v) -> v.sumOf { it.valor } }
            val media = porMesValor.average()
            val desvio = sqrt(porMesValor.map { (it - media) * (it - media) }.average())
            if (media <= 0 || desvio / media > 0.25) return@mapNotNull null
            Recorrente(nomeExibicao(k, semParcela), semParcela.first().categoria, media, mesesDistintos)
        }.sortedByDescending { it.valorMedio }.take(15)

        // parcelas que ainda vão cair (pela última parcela vista de cada compra parcelada)
        val parceladas = todas.filter { it.valor > 0 && it.parcelaAtual != null && it.parcelaTotal != null }
            .groupBy { Triple(it.chave, it.parcelaTotal, Math.round(it.valor * 100)) }
            .map { (_, l) -> l.maxBy { it.parcelaAtual!! } }
            .filter { it.parcelaAtual!! < it.parcelaTotal!! }
        val futuras = parceladas.sumOf { it.valor * (it.parcelaTotal!! - it.parcelaAtual!!) }

        return AnaliseDados(
            inicio = inicio, fim = fim, totalGastos = total, totalEntradas = entradas, qtdCompras = gastos.size,
            mediaMensal = if (meses.isNotEmpty()) total / meses.size else 0.0,
            ticketMedio = if (gastos.isNotEmpty()) total / gastos.size else 0.0,
            porMes = porMes, porCategoria = porCategoria, categoriasPorMes = categoriasPorMes,
            topEstabelecimentos = topEstab, porDiaSemana = porDia, porFaixaDoMes = porFaixa,
            porPeriodoDoDia = porPeriodo, porTipo = porTipo, maioresCompras = maiores,
            recorrentes = recorrentes, parcelasFuturas = futuras, qtdParceladasAbertas = parceladas.size,
        )
    }

}
