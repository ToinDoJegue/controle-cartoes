package com.controlecartoes.app.backup

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Limite
import com.controlecartoes.app.dados.RegraEstabelecimento
import com.controlecartoes.app.dados.Relatorio
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.dados.filtrarParaAcompanhamento
import com.controlecartoes.app.ia.Configuracoes
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * Backup num arquivo escolhido por você (ex.: Google Drive). O mesmo arquivo serve para o
 * celular em modo Acompanhamento ver os dados.
 */
object Backup {

    /** Celular principal: grava o backup no arquivo escolhido. */
    fun automatico(ctx: Context) {
        val config = Configuracoes(ctx)
        if (config.acompanhamento) return
        val uri = config.uriBackup
        if (uri != null) {
            try {
                salvar(ctx, Uri.parse(uri))
                config.ultimoBackup = System.currentTimeMillis()
                config.erroBackup = null
            } catch (e: Exception) {
                config.erroBackup = e.message ?: e.toString()
            }
        }
        automaticoCompartilhado(ctx)
    }

    /** Grava o arquivo compartilhado (sem cartões ocultos), se o usuário escolheu um. */
    fun automaticoCompartilhado(ctx: Context) {
        val config = Configuracoes(ctx)
        if (config.acompanhamento) return
        val uri = config.uriCompartilhado ?: return
        try {
            salvarCompartilhado(ctx, Uri.parse(uri))
            config.erroCompartilhado = null
        } catch (e: Exception) {
            config.erroCompartilhado = e.message ?: e.toString()
        }
    }

    fun salvar(ctx: Context, uri: Uri) = gravar(ctx, uri, gerarJson(BancoDados.get(ctx), paraAcompanhamento = false))

    fun salvarCompartilhado(ctx: Context, uri: Uri) = gravar(ctx, uri, gerarJson(BancoDados.get(ctx), paraAcompanhamento = true))

    private fun gravar(ctx: Context, uri: Uri, json: JSONObject) {
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toString().toByteArray(Charsets.UTF_8)) }
            ?: throw IllegalStateException("não foi possível abrir o arquivo")
    }

    /** Gera um arquivo (sem cartões ocultos) para mandar por WhatsApp/e-mail para o celular que acompanha. */
    fun arquivoParaCompartilhar(ctx: Context): Uri {
        val pasta = File(ctx.cacheDir, "compartilhar").apply { mkdirs() }
        val arquivo = File(pasta, "controle-cartoes-dados.json")
        arquivo.writeText(gerarJson(BancoDados.get(ctx), paraAcompanhamento = true).toString(), Charsets.UTF_8)
        return FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", arquivo)
    }

    /** Modo Acompanhamento: lê o arquivo do celular principal e atualiza os dados daqui. */
    fun sincronizarEspelho(ctx: Context): Int? {
        val config = Configuracoes(ctx)
        if (!config.acompanhamento) return null
        val uri = config.uriEspelho ?: return null
        return try {
            val n = importar(ctx, Uri.parse(uri), espelho = true)
            config.ultimaSincronizacao = System.currentTimeMillis()
            config.erroSincronizacao = null
            n
        } catch (e: Exception) {
            config.erroSincronizacao = e.message ?: e.toString()
            null
        }
    }

    /**
     * [paraAcompanhamento] = true: sem os cartões ocultos, as compras deles e os relatórios que
     * incluem ocultos. Falso = backup completo (só para o celular principal).
     */
    fun gerarJson(db: BancoDados, paraAcompanhamento: Boolean): JSONObject {
        val todasTx = db.todas()
        val todosCartoes = db.cartoes()
        val (txSaida, cartoesSaida) =
            if (paraAcompanhamento) filtrarParaAcompanhamento(todasTx, todosCartoes) else todasTx to todosCartoes
        val tx = JSONArray()
        txSaida.forEach { t ->
            tx.put(JSONObject().apply {
                put("id", t.id); put("data", t.data.toString()); put("hora", t.hora); put("banco", t.banco)
                put("cartaoId", t.cartaoId); put("estabelecimento", t.estabelecimento); put("valor", t.valor)
                put("categoria", t.categoria); put("tipo", t.tipo); put("fonte", t.fonte)
                put("parcelaAtual", t.parcelaAtual); put("parcelaTotal", t.parcelaTotal)
                put("fatura", t.fatura?.toString()); put("revisar", t.revisar); put("textoOriginal", t.textoOriginal)
            })
        }
        val regras = JSONArray()
        db.regras().forEach { r ->
            regras.put(JSONObject().apply {
                put("chave", r.chave); put("exemplo", r.exemplo); put("nomeAmigavel", r.nomeAmigavel)
                put("categoria", r.categoria); put("usos", r.usos)
            })
        }
        val cartoes = JSONArray()
        cartoesSaida.forEach { k ->
            cartoes.put(JSONObject().apply {
                put("id", k.id); put("nome", k.nome); put("banco", k.banco)
                put("diaFechamento", k.diaFechamento); put("diaVencimento", k.diaVencimento)
                put("final", k.final); put("oculto", k.oculto)
            })
        }
        // relatórios gerados no celular que acompanha não voltam para cá
        val relatorios = JSONArray()
        db.relatorios().filter { !it.remoto && !(paraAcompanhamento && it.incluiOcultos) }.forEach { r ->
            relatorios.put(JSONObject().apply {
                put("criadoEm", r.criadoEm); put("inicio", r.inicio.toString()); put("fim", r.fim.toString())
                put("titulo", r.titulo); put("dados", r.dados); put("analise", r.analise)
                put("incluiOcultos", r.incluiOcultos)
            })
        }
        return JSONObject().apply {
            put("app", "ControleCartoes"); put("versaoBackup", 2); put("geradoEm", System.currentTimeMillis())
            put("transacoes", tx); put("estabelecimentos", regras); put("cartoes", cartoes)
            put("categorias", JSONArray(db.categorias())); put("relatorios", relatorios)
            put("limites", JSONArray().apply {
                db.limites().forEach { l -> put(JSONObject().put("categoria", l.categoria).put("valor", l.valor).put("avisoPct", l.avisoPct)) }
            })
        }
    }

    private fun JSONObject.strOuNull(k: String) = if (!has(k) || isNull(k)) null else getString(k)
    private fun JSONObject.intOuNull(k: String) = if (!has(k) || isNull(k)) null else getInt(k)
    private fun JSONObject.longOuNull(k: String) = if (!has(k) || isNull(k)) null else getLong(k)

    /** Restaura um backup (celular principal). Retorna a quantidade de transações. */
    fun restaurar(ctx: Context, uri: Uri): Int = importar(ctx, uri, espelho = false)

    /** Lê o arquivo e troca os dados. Retorna a quantidade de transações. */
    fun importar(ctx: Context, uri: Uri, espelho: Boolean): Int {
        val texto = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IllegalStateException("não foi possível ler o arquivo")
        val j = JSONObject(texto)
        require(j.optString("app") == "ControleCartoes") { "este arquivo não é do Controle de Cartões" }
        val txs = j.getJSONArray("transacoes").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Transacao(
                    id = o.getLong("id"), data = LocalDate.parse(o.getString("data")), hora = o.strOuNull("hora"),
                    banco = o.getString("banco"), cartaoId = o.longOuNull("cartaoId"),
                    estabelecimento = o.getString("estabelecimento"), valor = o.getDouble("valor"),
                    categoria = o.getString("categoria"), tipo = o.getString("tipo"), fonte = o.getString("fonte"),
                    parcelaAtual = o.intOuNull("parcelaAtual"), parcelaTotal = o.intOuNull("parcelaTotal"),
                    fatura = o.strOuNull("fatura")?.let { YearMonth.parse(it) }, revisar = o.optBoolean("revisar"),
                    textoOriginal = o.strOuNull("textoOriginal"),
                )
            }
        }
        val regras = j.getJSONArray("estabelecimentos").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                RegraEstabelecimento(o.getString("chave"), o.getString("exemplo"), o.strOuNull("nomeAmigavel"), o.getString("categoria"), o.optInt("usos"))
            }
        }
        val cartoes = j.getJSONArray("cartoes").let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Cartao(o.getLong("id"), o.getString("nome"), o.getString("banco"), o.getInt("diaFechamento"), o.getInt("diaVencimento"),
                    o.strOuNull("final"), o.optBoolean("oculto", false))
            }
        }
        val categorias = j.getJSONArray("categorias").let { a -> (0 until a.length()).map { a.getString(it) } }
        val relatorios = j.optJSONArray("relatorios")?.let { a ->
            (0 until a.length()).map { i ->
                val o = a.getJSONObject(i)
                Relatorio(
                    criadoEm = o.getLong("criadoEm"), inicio = LocalDate.parse(o.getString("inicio")),
                    fim = LocalDate.parse(o.getString("fim")), titulo = o.getString("titulo"),
                    dados = o.getString("dados"), analise = o.strOuNull("analise"),
                    incluiOcultos = o.optBoolean("incluiOcultos", false),
                )
            }
        } ?: emptyList()
        val limites = j.optJSONArray("limites")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Limite(it.getString("categoria"), it.getDouble("valor"), it.optInt("avisoPct", 80)) } }
        }
        // No celular que acompanha, nunca guarda cartões ocultos (proteção extra caso o arquivo lido seja o backup completo)
        val (txFinal, cartoesFinal) = if (espelho) filtrarParaAcompanhamento(txs, cartoes) else txs to cartoes
        val relFinal = if (espelho) relatorios.filterNot { it.incluiOcultos } else relatorios
        BancoDados.get(ctx).substituirTudo(txFinal, regras, cartoesFinal, categorias, relFinal, limites, espelho)
        com.controlecartoes.app.alertas.Limites.verificar(ctx)
        if (espelho) Configuracoes(ctx).dadosGeradosEm = j.optLong("geradoEm")
        return txFinal.size
    }
}
