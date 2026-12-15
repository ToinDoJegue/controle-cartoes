package com.controlecartoes.app.alertas

import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Limite
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class LimitesTest {
    private var id = 0L
    private fun tx(data: String, valor: Double, cat: String, fatura: String? = null, pa: Int? = null, pt: Int? = null) = Transacao(
        id = ++id, data = LocalDate.parse(data), banco = "Inter", cartaoId = 1, estabelecimento = "LOJA $id",
        valor = valor, categoria = cat, tipo = Tipos.CARTAO, fonte = Fontes.NOTIFICACAO,
        parcelaAtual = pa, parcelaTotal = pt, fatura = fatura?.let { YearMonth.parse(it) },
    )

    @Test fun niveisDoLimite() {
        val dez = YearMonth.of(2026, 12)
        val lista = listOf(
            tx("2026-12-02", 500.0, "Alimentação", "2027-01"),   // conta em dezembro (mês da compra), mesmo com fatura de janeiro
            tx("2026-12-10", 350.0, "alimentação"),               // maiúsculas/minúsculas não importam
            tx("2026-11-28", 900.0, "Alimentação"),               // novembro: fora
            tx("2026-12-05", -100.0, "Alimentação"),              // estorno: não reduz nem soma
            tx("2026-12-03", 1600.0, "Mercado"),
            tx("2026-03-10", 50.0, "Mercado", "2026-12", pa = 4, pt = 10), // parcela 4/10 conta no mês da fatura
        )
        val usos = Limites.calcular(lista, listOf(Limite("Alimentação", 1000.0, 80), Limite("Mercado", 1500.0, 80), Limite("Lazer", 300.0, 80)), dez)
        val alim = usos.first { it.limite.categoria == "Alimentação" }
        assertEquals(850.0, alim.gasto, 0.001); assertEquals(85, alim.pct); assertEquals(1, alim.nivel)
        val merc = usos.first { it.limite.categoria == "Mercado" }
        assertEquals(1650.0, merc.gasto, 0.001); assertEquals(2, merc.nivel)
        assertEquals(0, usos.first { it.limite.categoria == "Lazer" }.nivel)
    }
}
