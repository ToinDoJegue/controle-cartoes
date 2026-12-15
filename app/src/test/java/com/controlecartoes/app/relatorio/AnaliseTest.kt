package com.controlecartoes.app.relatorio

import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AnaliseTest {
    private var id = 0L
    private fun tx(data: String, nome: String, valor: Double, cat: String, fatura: String? = null,
                   pa: Int? = null, pt: Int? = null, tipo: String = Tipos.CARTAO) = Transacao(
        id = ++id, data = LocalDate.parse(data), banco = "Inter", cartaoId = 1, estabelecimento = nome, valor = valor,
        categoria = cat, tipo = tipo, fonte = Fontes.PDF, parcelaAtual = pa, parcelaTotal = pt,
        fatura = fatura?.let { YearMonth.parse(it) },
    )

    @Test fun calculaMesesCategoriasRecorrentesEParcelas() {
        val lista = listOf(
            // Netflix todo mês, mesmo valor → recorrente
            tx("2026-10-05", "NETFLIX.COM", 55.90, "Assinaturas", "2026-11"),
            tx("2026-11-05", "NETFLIX.COM", 55.90, "Assinaturas", "2026-12"),
            tx("2026-12-05", "NETFLIX.COM", 55.90, "Assinaturas", "2027-01"),
            // mercado
            tx("2026-10-10", "SUPERMERCADO X", 300.0, "Mercado", "2026-11"),
            tx("2026-11-12", "SUPERMERCADO X", 650.0, "Mercado", "2026-12"),
            // parcela 3/10 de compra antiga: conta no mês da FATURA (dez), não em março
            tx("2026-03-15", "LOJA TV", 200.0, "Compras", "2026-12", pa = 3, pt = 10),
            // Pix recebido (entrada)
            tx("2026-12-01", "JOAO", -100.0, "Receita", tipo = Tipos.PIX),
        )
        val a = Analise.calcular(lista, YearMonth.of(2026, 11), YearMonth.of(2027, 1), emptyList())

        assertEquals(listOf("nov/26", "dez/26", "jan/27"), a.porMes.map { it.rotulo })
        assertEquals(355.90, a.porMes[0].valor, 0.001)
        assertEquals(55.90 + 650.0 + 200.0, a.porMes[1].valor, 0.001)
        assertEquals(55.90, a.porMes[2].valor, 0.001)
        assertEquals(100.0, a.totalEntradas, 0.001)
        assertEquals("Mercado", a.porCategoria.first().rotulo)

        assertTrue(a.recorrentes.any { it.nome == "NETFLIX.COM" && it.meses == 3 })
        assertTrue(a.recorrentes.none { it.nome == "SUPERMERCADO X" }) // valor varia muito

        assertEquals(1, a.qtdParceladasAbertas)
        assertEquals(200.0 * 7, a.parcelasFuturas, 0.001)

        // parcela antiga não entra na contagem de dia da semana
        assertEquals(5, a.porDiaSemana.sumOf { it.qtd })
    }

    @Test fun periodoSemGastos() {
        val a = Analise.calcular(emptyList(), YearMonth.of(2026, 1), YearMonth.of(2026, 1), emptyList())
        assertEquals(0, a.qtdCompras)
        assertEquals(0.0, a.totalGastos, 0.0)
    }
}
