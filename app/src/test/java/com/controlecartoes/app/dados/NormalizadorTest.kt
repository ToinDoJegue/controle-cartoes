package com.controlecartoes.app.dados

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class NormalizadorTest {
    @Test fun chaveJuntaVariacoes() {
        assertEquals("IFOOD DL", Normalizador.chave("PG *IFOOD DL 8734")) // a memória casa "IFOOD DL" com "IFOOD" por prefixo
        assertEquals("IFOOD", Normalizador.chave("pg*iFood"))
        assertEquals("LOJAS RENNER", Normalizador.chave("LOJAS RENNER PARC 03/10"))
        assertEquals("LOJAS RENNER", Normalizador.chave("Lojas Renner 3/10"))
        assertEquals("POSTO SHELL JD AMERICA", Normalizador.chave("POSTO SHELL JD AMERICA 02 SP"))
        assertEquals("PADARIA SAO JOSE", Normalizador.chave("MP *PADARIA SÃO JOSÉ"))
        assertEquals("IFD BURGER KING", Normalizador.chave("IFD*BURGER KING"))
        assertEquals("NETFLIX COM", Normalizador.chave("NETFLIX.COM"))
    }

    @Test fun faturaPeloFechamento() {
        val k = Cartao(1, "Inter", "Inter", diaFechamento = 3, diaVencimento = 10)
        assertEquals(YearMonth.of(2026, 12), Normalizador.faturaDe(LocalDate.of(2026, 12, 2), k))
        assertEquals(YearMonth.of(2027, 1), Normalizador.faturaDe(LocalDate.of(2026, 12, 3), k)) // dia do fechamento → próxima
        val k2 = Cartao(1, "X", "X", diaFechamento = 25, diaVencimento = 5)
        assertEquals(YearMonth.of(2027, 1), Normalizador.faturaDe(LocalDate.of(2026, 12, 20), k2))
        assertEquals(YearMonth.of(2027, 2), Normalizador.faturaDe(LocalDate.of(2026, 12, 26), k2))
        assertEquals(YearMonth.of(2026, 12), Normalizador.faturaDe(LocalDate.of(2026, 12, 26), Cartao(1, "Y", "Y", 0, 0)))
    }

    @Test fun valores() {
        assertEquals(1234.56, Normalizador.valor("R$ 1.234,56")!!, 0.001)
        assertEquals(45.9, Normalizador.valor("45,9")!!, 0.001)
        assertEquals(-45.9, Normalizador.valor("-45.90")!!, 0.001)
        assertEquals(1234.5, Normalizador.valor("1,234.50")!!, 0.001)
        assertEquals(12.0, Normalizador.valor("12")!!, 0.001)
    }

    @Test fun corrigeAnoChutadoPelaIA() {
        val hoje = LocalDate.of(2026, 12, 14)
        // caso real: IA leu vencimento 2021 e compras em dez/2020 e jan/2021
        val venc = Normalizador.corrigirVencimento(LocalDate.of(2021, 1, 10), hoje)
        assertEquals(LocalDate.of(2027, 1, 10), venc)
        assertEquals(LocalDate.of(2026, 12, 5), Normalizador.corrigirAno(LocalDate.of(2020, 12, 5), venc, 1))
        assertEquals(LocalDate.of(2027, 1, 1), Normalizador.corrigirAno(LocalDate.of(2021, 1, 1), venc, 1))
        // sem vencimento: referência é hoje
        assertEquals(LocalDate.of(2026, 12, 5), Normalizador.corrigirAno(LocalDate.of(2020, 12, 5), hoje, 1))
        assertEquals(LocalDate.of(2025, 12, 20), Normalizador.corrigirAno(LocalDate.of(2026, 12, 20), hoje, 1)) // futuro → ano anterior
        // datas corretas não mudam; parcela antiga (compra de março, 10x) também não
        assertEquals(LocalDate.of(2026, 11, 28), Normalizador.corrigirAno(LocalDate.of(2026, 11, 28), venc, 1))
        assertEquals(LocalDate.of(2026, 3, 15), Normalizador.corrigirAno(LocalDate.of(2026, 3, 15), venc, 11))
        assertEquals(LocalDate.of(2026, 1, 10), Normalizador.corrigirVencimento(LocalDate.of(2026, 1, 10), hoje))
    }

    @Test fun maisNova() {
        assert(com.controlecartoes.app.atualizacao.Atualizador.maisNova("1.10.0", "1.9.3"))
        assert(!com.controlecartoes.app.atualizacao.Atualizador.maisNova("1.0.0", "1.0.0"))
    }
}
