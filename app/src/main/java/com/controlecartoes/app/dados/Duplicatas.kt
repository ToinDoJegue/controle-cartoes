package com.controlecartoes.app.dados

import java.time.LocalTime
import kotlin.math.abs

/**
 * Evita gravar a mesma compra duas vezes quando ela chega por notificação repetida
 * (o banco reenvia/atualiza o aviso, ou dois apps monitorados avisam da mesma compra).
 */
object Duplicatas {
    /** Janela, em minutos, em que dois avisos do mesmo valor são considerados a mesma compra. */
    const val JANELA_MIN = 15

    private fun minutos(h: String?): Int? = runCatching { LocalTime.parse(h).let { it.hour * 60 + it.minute } }.getOrNull()

    private fun nomesParecidos(a: String, b: String): Boolean {
        val ca = Normalizador.chave(a); val cb = Normalizador.chave(b)
        if (ca.isBlank() || cb.isBlank()) return false
        return ca == cb || ca.startsWith(cb) || cb.startsWith(ca)
    }

    /** True se [nova] (vinda de notificação) já está em [existentes]. */
    fun ehDuplicata(nova: Transacao, existentes: List<Transacao>): Boolean {
        val mNova = minutos(nova.hora)
        return existentes.any { e ->
            e.fonte == Fontes.NOTIFICACAO && e.id != nova.id &&
                e.data == nova.data &&
                abs(e.valor - nova.valor) < 0.005 &&
                run {
                    val mE = minutos(e.hora)
                    mNova == null || mE == null || abs(mNova - mE) <= JANELA_MIN
                } &&
                // mesmo estabelecimento, ou outro app avisando da mesma compra
                (nomesParecidos(e.estabelecimento, nova.estabelecimento) || e.banco != nova.banco ||
                    (e.textoOriginal != null && e.textoOriginal == nova.textoOriginal))
        }
    }
}
