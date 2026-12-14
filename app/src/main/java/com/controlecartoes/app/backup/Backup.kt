package com.controlecartoes.app.backup

import android.content.Context
import android.net.Uri
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.RegraEstabelecimento
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.ia.Configuracoes
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.YearMonth

/** Backup em um arquivo escolhido por você (ex.: uma pasta do Google Drive). */
object Backup {

    fun automatico(ctx: Context) {
        val config = Configuracoes(ctx)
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
        val json = gerarJson(BancoDados.get(ctx)).toString(1)
        ctx.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            ?: throw IllegalStateException("não foi possível abrir o arquivo de backup")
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
        return JSONObject().apply {
            put("app", "ControleCartoes"); put("versaoBackup", 1); put("geradoEm", System.currentTimeMillis())
            put("transacoes", tx); put("estabelecimentos", regras); put("cartoes", cartoes)
            put("categorias", JSONArray(db.categorias()))
        }
    }

    private fun JSONObject.strOuNull(k: String) = if (isNull(k) || !has(k)) null else getString(k)
    private fun JSONObject.intOuNull(k: String) = if (isNull(k) || !has(k)) null else getInt(k)
    private fun JSONObject.longOuNull(k: String) = if (isNull(k) || !has(k)) null else getLong(k)

    /** Retorna a quantidade de transações restauradas. */
    fun restaurar(ctx: Context, uri: Uri): Int {
        val texto = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
            ?: throw IllegalStateException("não foi possível ler o arquivo")
        val j = JSONObject(texto)
        require(j.optString("app") == "ControleCartoes") { "este arquivo não é um backup do app" }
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
        BancoDados.get(ctx).substituirTudo(txs, regras, cartoes, categorias)
        return txs.size
    }
}
