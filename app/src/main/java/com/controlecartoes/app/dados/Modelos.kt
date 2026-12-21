package com.controlecartoes.app.dados

import java.time.LocalDate
import java.time.YearMonth

/** Valor positivo = gasto; valor negativo = entrada (Pix recebido, estorno...). */
data class Transacao(
    val id: Long = 0,
    val data: LocalDate,
    val hora: String? = null,
    val banco: String,
    val cartaoId: Long? = null,
    /** Nome exatamente como veio da fatura/notificação. */
    val estabelecimento: String,
    val valor: Double,
    val categoria: String,
    /** "cartao", "pix" ou "conta" */
    val tipo: String,
    /** "notificacao", "pdf", "print", "csv", "manual", "planilha" */
    val fonte: String,
    val parcelaAtual: Int? = null,
    val parcelaTotal: Int? = null,
    /** Mês da fatura (mês do vencimento), só para cartão. */
    val fatura: YearMonth? = null,
    val revisar: Boolean = false,
    val textoOriginal: String? = null,
) {
    val entrada: Boolean get() = valor < 0
    val chave: String get() = Normalizador.chave(estabelecimento)
}

data class Cartao(
    val id: Long = 0,
    val nome: String,
    val banco: String,
    /** 0 = não configurado (usa o mês da compra). */
    val diaFechamento: Int,
    val diaVencimento: Int,
    /** Últimos 4 dígitos (opcional), usado para reconhecer o cartão nas notificações. */
    val final: String? = null,
    /** true = não aparece para quem só acompanha. */
    val oculto: Boolean = false,
)

data class RegraEstabelecimento(
    val chave: String,
    val exemplo: String,
    val nomeAmigavel: String?,
    val categoria: String,
    val usos: Int,
)

object Tipos {
    const val CARTAO = "cartao"
    const val PIX = "pix"
    const val CONTA = "conta"
    fun rotulo(t: String) = when (t) {
        CARTAO -> "Cartão"
        PIX -> "Pix"
        else -> "Conta"
    }
}

object Fontes {
    const val NOTIFICACAO = "notificacao"
    const val PDF = "pdf"
    const val PRINT = "print"
    const val CSV = "csv"
    const val MANUAL = "manual"
    const val PLANILHA = "planilha"
    fun rotulo(f: String) = when (f) {
        NOTIFICACAO -> "Notificação"
        PDF -> "Fatura PDF"
        PRINT -> "Print"
        CSV -> "Arquivo CSV"
        PLANILHA -> "Planilha antiga"
        else -> "Manual"
    }
}

val CATEGORIAS_PADRAO = listOf(
    "Alimentação", "Mercado", "Transporte", "Combustível", "Saúde", "Farmácia",
    "Moradia", "Contas", "Assinaturas", "Compras", "Lazer", "Educação", "Viagem",
    "Pets", "Serviços", "Transferência", "Tarifas", "Receita", "Geral",
)

/** Relatório salvo. [dados] = números calculados (JSON); [analise] = texto da IA (JSON). */
data class Relatorio(
    val id: Long = 0,
    val criadoEm: Long,
    val inicio: LocalDate,
    val fim: LocalDate,
    val titulo: String,
    val dados: String,
    val analise: String?,
    /** true = veio do celular principal (modo Acompanhamento). */
    val remoto: Boolean = false,
    /** true = os números incluem cartões ocultos (não vai para quem acompanha). */
    val incluiOcultos: Boolean = false,
)

/**
 * Tira o que um cartão oculto tem: o cartão e as compras dele (tipo cartão com cartaoId oculto).
 * Pix e conta continuam. Usado no arquivo compartilhado e nos relatórios "sem ocultos".
 */
fun filtrarParaAcompanhamento(tx: List<Transacao>, cartoes: List<Cartao>): Pair<List<Transacao>, List<Cartao>> {
    val ocultos = cartoes.filter { it.oculto }.map { it.id }.toSet()
    val txVisiveis = tx.filterNot { it.tipo == Tipos.CARTAO && it.cartaoId != null && it.cartaoId in ocultos }
    return txVisiveis to cartoes.filterNot { it.oculto }
}

/** Limite mensal de gastos de uma categoria. Avisa ao chegar em [avisoPct]% e ao passar de 100%. */
data class Limite(val categoria: String, val valor: Double, val avisoPct: Int = 80)
