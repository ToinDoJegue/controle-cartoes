package com.controlecartoes.app.dados

/** Memória de estabelecimentos: aprende com as categorias que você escolhe. */
object Memoria {

    private fun combina(chave: String, regra: String): Boolean {
        if (chave == regra) return true
        if (minOf(chave.length, regra.length) < 4) return false
        return chave.startsWith("$regra ") || regra.startsWith("$chave ")
    }

    fun buscar(db: BancoDados, nome: String, regras: List<RegraEstabelecimento> = db.regras()): RegraEstabelecimento? {
        val chave = Normalizador.chave(nome)
        regras.firstOrNull { it.chave == chave }?.let { return it }
        return regras.filter { combina(chave, it.chave) }.maxByOrNull { it.chave.length }
    }

    data class Resultado(val categoria: String, val revisar: Boolean)

    /** Usa a memória; se não conhecer o estabelecimento, usa a sugestão da IA e marca para revisar. */
    fun categorizar(db: BancoDados, nome: String, sugestaoIA: String?, entrada: Boolean, regras: List<RegraEstabelecimento> = db.regras()): Resultado {
        val regra = buscar(db, nome, regras)
        if (regra != null) {
            db.registrarUso(regra.chave)
            return Resultado(regra.categoria, false)
        }
        val categorias = db.categorias()
        val sugestao = sugestaoIA?.trim()?.let { s -> categorias.firstOrNull { it.equals(s, true) } ?: s.takeIf { it.isNotBlank() } }
        return Resultado(sugestao ?: if (entrada) "Receita" else "Geral", true)
    }

    fun nomeAmigavel(nome: String, regras: List<RegraEstabelecimento>): String? {
        val chave = Normalizador.chave(nome)
        val r = regras.firstOrNull { it.chave == chave } ?: regras.filter { combina(chave, it.chave) }.maxByOrNull { it.chave.length }
        return r?.nomeAmigavel
    }

    /** Grava a regra. Retorna as outras transações do mesmo estabelecimento com categoria diferente. */
    fun aprender(db: BancoDados, nome: String, categoria: String, nomeAmigavel: String?): List<Transacao> {
        val chave = Normalizador.chave(nome)
        val existente = db.regras().firstOrNull { it.chave == chave }
        db.salvarRegra(
            RegraEstabelecimento(
                chave = chave,
                exemplo = nome.trim(),
                nomeAmigavel = nomeAmigavel?.trim()?.ifBlank { null } ?: existente?.nomeAmigavel,
                categoria = categoria,
                usos = (existente?.usos ?: 0) + 1,
            )
        )
        db.adicionarCategoria(categoria)
        return semelhantes(db, chave).filter { it.categoria != categoria || it.revisar }
    }

    fun semelhantes(db: BancoDados, chave: String): List<Transacao> =
        db.todas().filter { combina(it.chave, chave) }

    /** Exemplos que vão junto no pedido para a IA acertar estabelecimentos parecidos. */
    fun exemplosParaIA(db: BancoDados, limite: Int = 80): String =
        db.regras().sortedByDescending { it.usos }.take(limite)
            .joinToString("\n") { "- \"${it.exemplo}\" → ${it.categoria}" }
}
