package com.controlecartoes.app.dados

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DuplicatasTest {
    private fun tx(id: Long, hora: String, nome: String, valor: Double, banco: String = "br.com.intermedium", texto: String? = null) =
        Transacao(id = id, data = LocalDate.of(2026, 12, 20), hora = hora, banco = banco, estabelecimento = nome,
            valor = valor, categoria = "Mercado", tipo = Tipos.CARTAO, fonte = Fontes.NOTIFICACAO, textoOriginal = texto)

    @Test fun mesmoAvisoRepetidoEhDuplicata() {
        val existe = listOf(tx(1, "10:02", "ATACAREJO LTDA", 287.45))
        assertTrue(Duplicatas.ehDuplicata(tx(0, "10:03", "ATACAREJO LTDA", 287.45), existe))
        assertTrue(Duplicatas.ehDuplicata(tx(0, "10:03", "Atacarejo", 287.45), existe)) // IA escreveu o nome diferente
        assertTrue(Duplicatas.ehDuplicata(tx(0, "10:04", "Compra aprovada", 287.45, banco = "com.google.android.apps.walletnfcrel"), existe))
    }

    @Test fun comprasDiferentesNaoSaoDuplicatas() {
        val existe = listOf(tx(1, "10:02", "ATACAREJO LTDA", 287.45))
        assertFalse(Duplicatas.ehDuplicata(tx(0, "10:03", "PEDE AI", 287.45), existe))       // outro lugar, mesmo valor
        assertFalse(Duplicatas.ehDuplicata(tx(0, "10:03", "ATACAREJO LTDA", 52.10), existe)) // outro valor
        assertFalse(Duplicatas.ehDuplicata(tx(0, "18:30", "ATACAREJO LTDA", 287.45), existe)) // horas depois: nova compra
    }
}
