package com.controlecartoes.app.ui

import kotlinx.coroutines.flow.MutableStateFlow
import java.time.LocalDate
import java.time.YearMonth

/** Pedido para abrir o Extrato numa fatura ou período específico (ex.: depois de importar). */
data class Destino(
    val cartaoId: Long? = null,
    val fatura: YearMonth? = null,
    val inicio: LocalDate? = null,
    val fim: LocalDate? = null,
)

object Navegacao {
    val destino = MutableStateFlow<Destino?>(null)
}
