package com.controlecartoes.app.notif

import android.content.Context
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Normalizador
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.ia.ErroIA
import com.controlecartoes.app.ia.Gemini
import com.controlecartoes.app.ia.Prompts
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.round

object ProcessadorNotificacoes {

    /** Processa a fila. Retorna true se ainda sobrou algo para tentar depois. */
    @Synchronized
    fun processar(ctx: Context): Boolean {
        val db = BancoDados.get(ctx)
        val ia = Gemini(ctx)
        var sobrou = false
        for (p in db.pendentes()) {
            if (!ia.configurado()) return true
            try {
                val prompt = Prompts.notificacao(p.app, p.titulo, p.texto, db.categorias(), Memoria.exemplosParaIA(db))
                val r = ia.gerar(prompt) as? JSONObject ?: throw ErroIA("resposta inválida", true)
                if (r.optBoolean("transacao", false)) salvar(ctx, db, r, p.app, "${p.titulo}\n${p.texto}", p.recebidoEm)
                db.removerPendente(p.id)
            } catch (e: ErroIA) {
                if (!e.tentarDeNovoDepois || p.tentativas >= 8) {
                    salvarSemIA(db, p.app, p.titulo, p.texto, p.recebidoEm)
                    db.removerPendente(p.id)
                } else {
                    db.falhouPendente(p.id)
                    sobrou = true
                }
            } catch (e: Exception) {
                salvarSemIA(db, p.app, p.titulo, p.texto, p.recebidoEm)
                db.removerPendente(p.id)
            }
        }
        return sobrou
    }

    private fun salvar(ctx: Context, db: BancoDados, r: JSONObject, app: String, original: String, quando: Long) {
        val instante = Instant.ofEpochMilli(quando).atZone(ZoneId.systemDefault())
        val data = instante.toLocalDate()
        val entrada = r.optBoolean("entrada", false)
        var valor = abs(r.optDouble("valor", 0.0))
        if (valor == 0.0) return
        val tipo = r.optString("tipo", Tipos.CARTAO).let { if (it in listOf(Tipos.CARTAO, Tipos.PIX, Tipos.CONTA)) it else Tipos.CONTA }
        val estab = r.optString("estabelecimento").ifBlank { original.lines().last() }
        val parcelas = r.optInt("parcelas", 0).takeIf { it > 1 }
        // regra: só a parcela do mês — uma compra em 10x entra como a parcela 1/10
        if (parcelas != null && tipo == Tipos.CARTAO) valor = round(valor / parcelas * 100) / 100

        val cat = Memoria.categorizar(db, estab, r.optString("categoria"), entrada)
        val cartao = if (tipo == Tipos.CARTAO) db.cartaoPara(app, r.optString("final_cartao").takeIf { it != "null" }) else null
        inserirSeNova(db, 
            Transacao(
                data = data,
                hora = instante.format(DateTimeFormatter.ofPattern("HH:mm")),
                banco = app,
                cartaoId = cartao?.id,
                estabelecimento = estab.trim(),
                valor = if (entrada) -valor else valor,
                categoria = if (entrada && cat.revisar) "Receita" else cat.categoria,
                tipo = tipo,
                fonte = Fontes.NOTIFICACAO,
                parcelaAtual = if (parcelas != null && tipo == Tipos.CARTAO) 1 else null,
                parcelaTotal = if (tipo == Tipos.CARTAO) parcelas else null,
                fatura = if (cartao != null) Normalizador.faturaDe(data, cartao) else null,
                revisar = cat.revisar,
                textoOriginal = original,
            )
        )
    }

    /** Se a IA falhar de vez, não perde a notificação: salva para você revisar. */
    private fun salvarSemIA(db: BancoDados, app: String, titulo: String, texto: String, quando: Long) {
        val conteudo = "$titulo\n$texto"
        val valor = Regex("R\\$\\s*([\\d.]+,\\d{2})").find(conteudo)?.groupValues?.get(1)?.let { Normalizador.valor(it) }
            ?: Regex("(\\d[\\d.]*,\\d{2})").find(conteudo)?.groupValues?.get(1)?.let { Normalizador.valor(it) }
            ?: return
        val entrada = Regex("receb|estorno|reembolso|dep[oó]sito|cr[eé]dito", RegexOption.IGNORE_CASE).containsMatchIn(conteudo)
        val instante = Instant.ofEpochMilli(quando).atZone(ZoneId.systemDefault())
        inserirSeNova(db, 
            Transacao(
                data = instante.toLocalDate(),
                hora = instante.format(DateTimeFormatter.ofPattern("HH:mm")),
                banco = app,
                estabelecimento = texto.ifBlank { titulo }.trim(),
                valor = if (entrada) -abs(valor) else abs(valor),
                categoria = if (entrada) "Receita" else "Geral",
                tipo = Tipos.CONTA,
                fonte = Fontes.NOTIFICACAO,
                revisar = true,
                textoOriginal = "$conteudo\n\n(A IA não conseguiu ler esta notificação — confira os dados.)",
            )
        )
    }
}

private fun inserirSeNova(db: BancoDados, t: com.controlecartoes.app.dados.Transacao) {
    val mesmoDia = db.porPeriodo(t.data, t.data)
    if (com.controlecartoes.app.dados.Duplicatas.ehDuplicata(t, mesmoDia)) return
    db.inserir(t)
}
