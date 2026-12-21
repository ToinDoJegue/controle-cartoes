package com.controlecartoes.app.relatorio

import android.content.Context
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Relatorio
import com.controlecartoes.app.dados.filtrarParaAcompanhamento
import com.controlecartoes.app.ia.ErroIA
import com.controlecartoes.app.ia.Gemini
import org.json.JSONArray
import org.json.JSONObject
import java.time.YearMonth

/** Uma seção do texto da IA. */
data class Topico(val titulo: String, val texto: String)

data class AnaliseIA(
    val resumo: String,
    val ondeMaisGasta: List<Topico>,
    val epocas: List<Topico>,
    val padroes: List<Topico>,
    val alertas: List<Topico>,
    val sugestoes: List<Topico>,
)

object Relatorios {

    // ---------------- números ↔ JSON ----------------

    private fun lista(l: List<ValorRotulo>) = JSONArray().apply {
        l.forEach { put(JSONObject().put("rotulo", it.rotulo).put("valor", Math.round(it.valor * 100) / 100.0).put("qtd", it.qtd)) }
    }

    private fun lerLista(a: JSONArray?) = (0 until (a?.length() ?: 0)).map {
        val o = a!!.getJSONObject(it)
        ValorRotulo(o.getString("rotulo"), o.getDouble("valor"), o.optInt("qtd"))
    }

    fun paraJson(a: AnaliseDados): JSONObject = JSONObject().apply {
        put("inicio", a.inicio.toString()); put("fim", a.fim.toString())
        put("totalGastos", Math.round(a.totalGastos * 100) / 100.0); put("totalEntradas", Math.round(a.totalEntradas * 100) / 100.0)
        put("qtdCompras", a.qtdCompras); put("mediaMensal", Math.round(a.mediaMensal * 100) / 100.0)
        put("ticketMedio", Math.round(a.ticketMedio * 100) / 100.0)
        put("porMes", lista(a.porMes)); put("porCategoria", lista(a.porCategoria))
        put("categoriasPorMes", JSONObject().apply { a.categoriasPorMes.forEach { (k, v) -> put(k, JSONArray(v.map { Math.round(it * 100) / 100.0 })) } })
        put("topEstabelecimentos", lista(a.topEstabelecimentos)); put("porDiaSemana", lista(a.porDiaSemana))
        put("porFaixaDoMes", lista(a.porFaixaDoMes)); put("porPeriodoDoDia", lista(a.porPeriodoDoDia))
        put("porTipo", lista(a.porTipo)); put("maioresCompras", lista(a.maioresCompras))
        put("recorrentes", JSONArray().apply {
            a.recorrentes.forEach { put(JSONObject().put("nome", it.nome).put("categoria", it.categoria).put("valorMedio", Math.round(it.valorMedio * 100) / 100.0).put("meses", it.meses)) }
        })
        put("parcelasFuturas", Math.round(a.parcelasFuturas * 100) / 100.0); put("qtdParceladasAbertas", a.qtdParceladasAbertas)
    }

    fun lerDados(s: String): AnaliseDados {
        val o = JSONObject(s)
        val cpm = o.optJSONObject("categoriasPorMes")
        return AnaliseDados(
            inicio = YearMonth.parse(o.getString("inicio")), fim = YearMonth.parse(o.getString("fim")),
            totalGastos = o.getDouble("totalGastos"), totalEntradas = o.getDouble("totalEntradas"),
            qtdCompras = o.getInt("qtdCompras"), mediaMensal = o.getDouble("mediaMensal"), ticketMedio = o.getDouble("ticketMedio"),
            porMes = lerLista(o.optJSONArray("porMes")), porCategoria = lerLista(o.optJSONArray("porCategoria")),
            categoriasPorMes = cpm?.keys()?.asSequence()?.associateWith { k -> cpm.getJSONArray(k).let { a -> (0 until a.length()).map { a.getDouble(it) } } } ?: emptyMap(),
            topEstabelecimentos = lerLista(o.optJSONArray("topEstabelecimentos")), porDiaSemana = lerLista(o.optJSONArray("porDiaSemana")),
            porFaixaDoMes = lerLista(o.optJSONArray("porFaixaDoMes")), porPeriodoDoDia = lerLista(o.optJSONArray("porPeriodoDoDia")),
            porTipo = lerLista(o.optJSONArray("porTipo")), maioresCompras = lerLista(o.optJSONArray("maioresCompras")),
            recorrentes = o.optJSONArray("recorrentes")?.let { a ->
                (0 until a.length()).map { val r = a.getJSONObject(it); Recorrente(r.getString("nome"), r.getString("categoria"), r.getDouble("valorMedio"), r.getInt("meses")) }
            } ?: emptyList(),
            parcelasFuturas = o.optDouble("parcelasFuturas", 0.0), qtdParceladasAbertas = o.optInt("qtdParceladasAbertas"),
        )
    }

    fun lerAnalise(s: String?): AnaliseIA? {
        if (s.isNullOrBlank()) return null
        return runCatching {
            val o = JSONObject(s)
            fun topicos(k: String) = o.optJSONArray(k)?.let { a ->
                (0 until a.length()).mapNotNull { i ->
                    val x = a.opt(i)
                    when (x) {
                        is JSONObject -> Topico(x.optString("titulo"), x.optString("texto"))
                        is String -> Topico("", x)
                        else -> null
                    }
                }
            } ?: emptyList()
            AnaliseIA(o.optString("resumo"), topicos("onde_mais_gasta"), topicos("epocas"), topicos("padroes"), topicos("alertas"), topicos("sugestoes"))
        }.getOrNull()
    }

    // ---------------- geração ----------------

    fun titulo(inicio: YearMonth, fim: YearMonth): String {
        val nomes = listOf("Jan", "Fev", "Mar", "Abr", "Mai", "Jun", "Jul", "Ago", "Set", "Out", "Nov", "Dez")
        fun n(m: YearMonth) = "${nomes[m.monthValue - 1]}/${m.year}"
        return if (inicio == fim) n(inicio) else "${n(inicio)} a ${n(fim)}"
    }

    private fun prompt(dados: JSONObject) = """
Você é um consultor de finanças pessoais analisando os gastos de um casal brasileiro (fale com eles como "vocês").
Abaixo estão os números já calculados pelo app (valores em reais). Faça uma análise clara, prática e sem julgamentos.

Como ler os dados:
- "porMes": total gasto por mês (compras no cartão contam no mês da fatura). "categoriasPorMes": as maiores categorias mês a mês, na mesma ordem de "porMes".
- "porDiaSemana", "porFaixaDoMes" e "porPeriodoDoDia": quando as compras acontecem (sem contar parcelas antigas).
- "recorrentes": gastos que se repetem todo mês com valor parecido (assinaturas, contas fixas).
- "parcelasFuturas": total que ainda falta pagar de compras parceladas.
- "totalEntradas": Pix recebidos, estornos e outras entradas.

Responda SOMENTE um objeto JSON:
{"resumo": "2 a 3 frases com a visão geral do período",
 "onde_mais_gasta": [{"titulo": "...", "texto": "..."}],
 "epocas": [{"titulo": "...", "texto": "..."}],
 "padroes": [{"titulo": "...", "texto": "..."}],
 "alertas": [{"titulo": "...", "texto": "..."}],
 "sugestoes": [{"titulo": "...", "texto": "..."}]}

Regras:
- "onde_mais_gasta": 2 a 4 itens sobre categorias e estabelecimentos que mais pesam, com valor e percentual do total.
- "epocas": 2 a 4 itens sobre os meses de pico e de menor gasto, e em que dias/semana/horários gastam mais. Explique o que puxou os picos (quais categorias subiram).
- "padroes": 2 a 5 hábitos encontrados (ex.: delivery concentrado no fim de semana, gastos recorrentes, compras pequenas frequentes que somam muito).
- "alertas": 0 a 3 pontos de atenção (categoria crescendo, muitas parcelas futuras, assinaturas esquecidas). Lista vazia se não houver.
- "sugestoes": 2 a 4 ações concretas, com estimativa de economia em reais quando possível.
- Cada "texto" com 1 a 3 frases. Escreva valores no formato brasileiro (R$ 1.234,56).
- Use SOMENTE os números fornecidos; não invente estabelecimentos, valores ou meses. Se houver poucos dados (ex.: só 1 mês), diga isso e seja mais breve.

Dados:
$dados
""".trim()

    /** Calcula os números, pede a análise à IA e salva. Se a IA falhar, salva só os números. */
    fun gerar(ctx: Context, inicio: YearMonth, fim: YearMonth, incluirOcultos: Boolean = false): Pair<Relatorio, String?> {
        val db = BancoDados.get(ctx)
        val transacoes = if (incluirOcultos) db.todas() else filtrarParaAcompanhamento(db.todas(), db.cartoes()).first
        val dados = Analise.calcular(transacoes, inicio, fim, db.regras())
        val json = paraJson(dados)
        var erro: String? = null
        val analise = if (dados.qtdCompras == 0) {
            erro = "Não há gastos nesse período."
            null
        } else try {
            (Gemini(ctx).gerar(prompt(json)) as? JSONObject)?.toString() ?: throw ErroIA("resposta inválida da IA", true)
        } catch (e: ErroIA) {
            erro = e.message
            null
        }
        val r = Relatorio(
            criadoEm = System.currentTimeMillis(), inicio = inicio.atDay(1), fim = fim.atEndOfMonth(),
            titulo = titulo(inicio, fim), dados = json.toString(), analise = analise,
            incluiOcultos = incluirOcultos,
        )
        val id = db.salvarRelatorio(r)
        return r.copy(id = id) to erro
    }

    /** Refaz só a parte da IA de um relatório salvo. */
    fun refazerAnalise(ctx: Context, r: Relatorio): Relatorio {
        val db = BancoDados.get(ctx)
        val analise = (Gemini(ctx).gerar(prompt(JSONObject(r.dados))) as? JSONObject)?.toString()
            ?: throw ErroIA("resposta inválida da IA", true)
        val novo = r.copy(analise = analise)
        db.salvarRelatorio(novo)
        return novo
    }

    /** Texto simples para compartilhar no WhatsApp. */
    fun comoTexto(r: Relatorio, moeda: (Double) -> String): String = buildString {
        val d = runCatching { lerDados(r.dados) }.getOrNull()
        val a = lerAnalise(r.analise)
        append("Relatório de gastos — ${r.titulo}\n\n")
        if (d != null) {
            append("Total gasto: ${moeda(d.totalGastos)} (média ${moeda(d.mediaMensal)}/mês, ${d.qtdCompras} compras)\n")
            d.porCategoria.take(5).forEach { append("• ${it.rotulo}: ${moeda(it.valor)}\n") }
            append("\n")
        }
        if (a != null) {
            append(a.resumo).append("\n")
            listOf("Onde mais gastamos" to a.ondeMaisGasta, "Épocas" to a.epocas, "Padrões" to a.padroes,
                "Atenção" to a.alertas, "Sugestões" to a.sugestoes).forEach { (t, l) ->
                if (l.isNotEmpty()) {
                    append("\n*$t*\n")
                    l.forEach { append("• ").append(if (it.titulo.isNotBlank()) "${it.titulo}: " else "").append(it.texto).append("\n") }
                }
            }
        }
    }

}
