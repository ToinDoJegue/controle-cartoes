package com.controlecartoes.app.dados

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class FiltroAcompanhamentoTest {
    private var seq = 0L
    private fun tx(tipo: String, cartaoId: Long?) = Transacao(
        id = ++seq, data = LocalDate.of(2026, 12, 1), banco = "Inter", cartaoId = cartaoId,
        estabelecimento = "LOJA", valor = 10.0, categoria = "Geral", tipo = tipo, fonte = Fontes.MANUAL,
    )

    private val visivel = Cartao(1, "Inter", "Inter", 3, 10)
    private val oculto = Cartao(2, "Secreto", "Nubank", 5, 12, final = "9999", oculto = true)

    @Test fun removeComprasDoCartaoOcultoEMantemOResto() {
        val deVisivel = tx(Tipos.CARTAO, 1)
        val deOculto = tx(Tipos.CARTAO, 2)
        val pix = tx(Tipos.PIX, null)
        val conta = tx(Tipos.CONTA, null)
        val (txs, cartoes) = filtrarParaAcompanhamento(listOf(deVisivel, deOculto, pix, conta), listOf(visivel, oculto))
        assertEquals(listOf(deVisivel, pix, conta), txs)
        assertEquals(listOf(visivel), cartoes)
    }

    @Test fun semCartaoOcultoNadaMuda() {
        val lista = listOf(tx(Tipos.CARTAO, 1), tx(Tipos.PIX, null))
        val (txs, cartoes) = filtrarParaAcompanhamento(lista, listOf(visivel))
        assertEquals(lista, txs)
        assertEquals(listOf(visivel), cartoes)
    }

    @Test fun pixComIdDeCartaoOcultoNaoEhRemovido() {
        val pix = tx(Tipos.PIX, 2)
        val (txs, _) = filtrarParaAcompanhamento(listOf(pix), listOf(oculto))
        assertTrue(txs.contains(pix))
    }
}
