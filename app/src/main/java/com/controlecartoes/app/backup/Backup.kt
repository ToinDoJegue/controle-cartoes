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
        val uri = config.uriBackup ?: return
        try {
            salvar(ctx, Uri.parse(uri))
            config.ultimoBackup = System.currentTimeMillis()
            config.erroBackup = null
        } catch (e: Exception) {
            config.erroBackup = e.message ?: e.toString()
        }
    }

    fun salvar(ctx: Context, uri: Uri) {
        val json = gerarJson(BancoDados.get(ctx)).toString()
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: throw IllegalStateException("não foi possível abrir o arquivo de backup")
    }

    /** Gera um arquivo para mandar por WhatsApp/e-mail para o celular que acompanha. */
    fun arquivoParaCompartilhar(ctx: Context): Uri {
        val pasta = File(ctx.cacheDir, "compartilhar").apply { mkdirs() }
        val arquivo = File(pasta, "controle-cartoes-dados.json")
        arquivo.writeText(gerarJson(BancoDados.get(ctx)).toString(), Charsets.UTF_8)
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

    fun gerarJson(db: BancoDados): JSONObject {
        val tx = JSONArray()
        db.todas().forEach { t ->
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
        db.cartoes().forEach { k ->
            cartoes.put(JSONObject().apply {
                put("id", k.id); put("nome", k.nome); put("banco", k.banco)
                put("diaFechamento", k.diaFechamento); put("diaVencimento", k.diaVencimento)
            })
        }
        // relatórios gerados no celular que acompanha não voltam para cá
        val relatorios = JSONArray()
        db.relatorios().filter { !it.remoto }.forEach { r ->
            relatorios.put(JSONObject().apply {
                put("criadoEm", r.criadoEm); put("inicio", r.inicio.toString()); put("fim", r.fim.toString())
                put("titulo", r.titulo); put("dados", r.dados); put("analise", r.analise)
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
                Cartao(o.getLong("id"), o.getString("nome"), o.getString("banco"), o.getInt("diaFechamento"), o.getInt("diaVencimento"))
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
                )
            }
        } ?: emptyList()
        val limites = j.optJSONArray("limites")?.let { a ->
            (0 until a.length()).map { i -> a.getJSONObject(i).let { Limite(it.getString("categoria"), it.getDouble("valor"), it.optInt("avisoPct", 80)) } }
        }
        BancoDados.get(ctx).substituirTudo(txs, regras, cartoes, categorias, relatorios, limites, espelho)
        com.controlecartoes.app.alertas.Limites.verificar(ctx)
        if (espelho) Configuracoes(ctx).dadosGeradosEm = j.optLong("geradoEm")
        return txs.size
    }
}
