package com.controlecartoes.app.dados

import java.text.Normalizer
import java.time.LocalDate
import java.time.YearMonth

object Normalizador {

    /** Intermediadores de pagamento: "MP *LOJA X" → a loja é "LOJA X". */
    private val GATEWAYS = setOf(
        "PG", "PAG", "PAGS", "PAGSEGURO", "MP", "MERCPAGO", "MERCADOPAGO", "EC", "SUMUP", "SUM",
        "STONE", "CIELO", "GETNET", "PICPAY", "PAYPAL", "EBANX", "EBN", "DL", "PP", "INFINITEPAY",
        "TON", "ZP", "ZOOP", "ASAAS", "IUGU", "PAGBANK", "SQ", "CPG",
    )
    private val UFS = setOf(
        "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA", "PB",
        "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO", "BR", "BRA",
    )

    fun semAcentos(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")

    /**
     * Chave usada pela memória: o mesmo estabelecimento com variações
     * (número do pedido, parcela, cidade, intermediador) cai na mesma chave.
     */
    fun chave(nome: String): String {
        var s = semAcentos(nome).uppercase().trim()
        // remove indicação de parcela
        s = s.replace(Regex("PARC(ELA)?\\.?\\s*\\d+\\s*(/|DE)\\s*\\d+"), " ")
        s = s.replace(Regex("\\b\\d{1,2}\\s*/\\s*\\d{1,2}\\b"), " ")
        // intermediador no começo: "PG *IFOOD" → "IFOOD"
        val m = Regex("^([A-Z0-9.]{1,14})\\s*\\*\\s*(.+)$").find(s)
        if (m != null) {
            val prefixo = m.groupValues[1].replace(".", "")
            s = if (prefixo in GATEWAYS) m.groupValues[2] else "$prefixo ${m.groupValues[2]}"
        }
        s = s.replace(Regex("[0-9]+"), " ")
        s = s.replace(Regex("[^A-Z ]"), " ")
        var partes = s.split(" ").filter { it.isNotBlank() }
        while (partes.size > 1 && partes.last() in UFS) partes = partes.dropLast(1)
        val r = partes.joinToString(" ")
        return r.ifBlank { semAcentos(nome).uppercase().trim() }
    }

    /** Mês da fatura (mês do vencimento) para uma compra no cartão. */
    fun faturaDe(data: LocalDate, cartao: Cartao?): YearMonth {
        val ym = YearMonth.from(data)
        if (cartao == null || cartao.diaFechamento <= 0) return ym
        val fechamentoNoMes = minOf(cartao.diaFechamento, ym.lengthOfMonth())
        // compra no dia do fechamento ou depois já vai para o próximo ciclo
        val mesFechamento = if (data.dayOfMonth >= fechamentoNoMes) ym.plusMonths(1) else ym
        return if (cartao.diaVencimento > cartao.diaFechamento) mesFechamento else mesFechamento.plusMonths(1)
    }

    /**
     * Vencimento com ano implausível (a IA "chutou" o ano): leva para o ano mais próximo de hoje.
     * Faturas de mais de ~1 ano atrás continuam como estão.
     */
    fun corrigirVencimento(venc: LocalDate, hoje: LocalDate): LocalDate {
        if (kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(hoje, venc)) <= 400) return venc
        return (-1..1).map { venc.withYear(hoje.year + it) }
            .minBy { kotlin.math.abs(java.time.temporal.ChronoUnit.DAYS.between(hoje, it)) }
    }

    /**
     * Datas plausíveis (até [mesesMax] meses antes da referência — vencimento ou hoje — e não
     * depois dela) ficam como estão. Fora disso, a IA errou o ano: usa o ano mais recente
     * que não passe da referência. Só troca o ano; dia e mês ficam iguais.
     */
    fun corrigirAno(data: LocalDate, referencia: LocalDate, mesesMax: Int): LocalDate {
        val janela = maxOf(mesesMax, 13).toLong()
        if (!data.isAfter(referencia) && !data.isBefore(referencia.minusMonths(janela))) return data
        val d = data.withYear(referencia.year)
        return if (d.isAfter(referencia)) d.minusYears(1) else d
    }

    /** Converte "R$ 1.234,56", "1234.56", "-45,9" etc. */
    fun valor(texto: String): Double? {
        var s = texto.replace("R$", "").replace(Regex("\\s"), "").trim()
        if (s.isEmpty()) return null
        val negativo = s.startsWith("-") || (s.startsWith("(") && s.endsWith(")"))
        s = s.replace(Regex("[^0-9.,]"), "")
        if (s.isEmpty()) return null
        val ultimaVirgula = s.lastIndexOf(',')
        val ultimoPonto = s.lastIndexOf('.')
        s = when {
            ultimaVirgula > ultimoPonto -> s.replace(".", "").replace(',', '.')
            ultimoPonto > ultimaVirgula && ultimaVirgula >= 0 -> s.replace(",", "")
            else -> s
        }
        val v = s.toDoubleOrNull() ?: return null
        return if (negativo) -v else v
    }
}
