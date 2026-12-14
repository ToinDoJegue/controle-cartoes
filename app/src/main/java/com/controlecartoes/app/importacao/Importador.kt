package com.controlecartoes.app.importacao

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Normalizador
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.ia.Anexo
import com.controlecartoes.app.ia.ErroIA
import com.controlecartoes.app.ia.Gemini
import com.controlecartoes.app.ia.Prompts
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import kotlin.math.abs

enum class Situacao { NOVA, JA_EXISTE, IGUAL_NOTIFICACAO }

data class ItemImportado(
    val data: LocalDate,
    val estabelecimento: String,
    /** positivo = gasto, negativo = entrada */
    val valor: Double,
    val tipo: String,
    val parcelaAtual: Int?,
    val parcelaTotal: Int?,
    val categoria: String,
    val revisar: Boolean,
    val situacao: Situacao = Situacao.NOVA,
    val existente: Transacao? = null,
    val selecionado: Boolean = true,
)

data class ResultadoImportacao(
    val fonte: String,
    val banco: String,
    val documento: String,
    val vencimento: LocalDate?,
    val itens: List<ItemImportado>,
    /** Aviso para mostrar na revisão (ex.: ano das datas corrigido). */
    val aviso: String? = null,
)

class ArquivoLido(val nome: String, val anexo: Anexo)

object Importador {

    // ---------------- leitura dos arquivos ----------------

    fun lerArquivo(ctx: Context, uri: Uri): ArquivoLido {
        val cr = ctx.contentResolver
        var nome = uri.lastPathSegment ?: "arquivo"
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) nome = c.getString(0)
        }
        var mime = cr.getType(uri) ?: ""
        val minusculo = nome.lowercase()
        if (mime.isBlank() || mime == "application/octet-stream") {
            mime = when {
                minusculo.endsWith(".pdf") -> "application/pdf"
                minusculo.endsWith(".csv") -> "text/csv"
                minusculo.endsWith(".txt") || minusculo.endsWith(".ofx") -> "text/plain"
                minusculo.endsWith(".png") -> "image/png"
                else -> "image/jpeg"
            }
        }
        if (mime == "text/comma-separated-values" || minusculo.endsWith(".csv")) mime = "text/csv"
        val bytes = cr.openInputStream(uri)?.use { it.readBytes() } ?: throw IllegalStateException("não consegui abrir $nome")
        val anexo = if (mime.startsWith("image/")) Anexo("image/jpeg", reduzirImagem(bytes)) else Anexo(mime, bytes)
        if (anexo.bytes.size > 18 * 1024 * 1024) throw IllegalStateException("$nome é grande demais (máx. 18 MB)")
        return ArquivoLido(nome, anexo)
    }

    private fun reduzirImagem(bytes: ByteArray): ByteArray {
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
        val escala = if (bmp.width > 1440) 1440f / bmp.width else 1f
        val final = if (escala < 1f) Bitmap.createScaledBitmap(bmp, 1440, (bmp.height * escala).toInt(), true) else bmp
        return ByteArrayOutputStream().use { out ->
            final.compress(Bitmap.CompressFormat.JPEG, 88, out)
            out.toByteArray()
        }
    }

    fun ehPlanilhaAntiga(a: ArquivoLido): Boolean {
        if (!a.anexo.mime.startsWith("text/")) return false
        val cab = String(a.anexo.bytes, Charsets.UTF_8).lineSequence().firstOrNull()?.lowercase() ?: return false
        return cab.contains("estabelecimento") && cab.contains("categoria") && cab.contains("valor")
    }

    // ---------------- leitura com IA ----------------

    fun lerComIA(ctx: Context, arquivos: List<ArquivoLido>): ResultadoImportacao {
        val db = BancoDados.get(ctx)
        val fonte = when {
            arquivos.any { it.anexo.mime == "application/pdf" } -> Fontes.PDF
            arquivos.all { it.anexo.mime.startsWith("image/") } -> Fontes.PRINT
            else -> Fontes.CSV
        }
        val prompt = Prompts.fatura(db.categorias(), Memoria.exemplosParaIA(db), arquivos.size > 1 && fonte == Fontes.PRINT)
        val r = Gemini(ctx).gerar(prompt, arquivos.map { it.anexo })
        val obj = when (r) {
            is JSONObject -> r
            is org.json.JSONArray -> JSONObject().put("itens", r)
            else -> throw ErroIA("a IA não devolveu a lista de compras", true)
        }
        val itensJson = obj.optJSONArray("itens") ?: throw ErroIA("nenhuma compra encontrada no arquivo", false)
        val hoje = LocalDate.now()
        val vencLido = obj.optString("vencimento").takeIf { it.length >= 10 }?.let { runCatching { LocalDate.parse(it.take(10)) }.getOrNull() }
        val vencimento = vencLido?.let { Normalizador.corrigirVencimento(it, hoje) }
        var anosCorrigidos = if (vencLido != null && vencLido != vencimento) 1 else 0
        val referencia = vencimento ?: hoje
        val documento = obj.optString("documento", "fatura")
        val regras = db.regras()
        val itens = (0 until itensJson.length()).mapNotNull { i ->
            val o = itensJson.optJSONObject(i) ?: return@mapNotNull null
            val dataLida = runCatching { LocalDate.parse(o.optString("data").take(10)) }.getOrNull() ?: referencia
            // a IA às vezes "chuta" o ano quando o print mostra só dia e mês
            val data = Normalizador.corrigirAno(dataLida, referencia, o.optInt("parcela_total", 0) + 1)
            if (data != dataLida) anosCorrigidos++
            val valor = abs(o.optDouble("valor", 0.0))
            if (valor == 0.0) return@mapNotNull null
            val entrada = o.optBoolean("entrada", false)
            val estab = o.optString("estabelecimento").trim().ifBlank { "Desconhecido" }
            val tipo = o.optString("tipo").takeIf { it in listOf(Tipos.CARTAO, Tipos.PIX, Tipos.CONTA) }
                ?: if (documento == "extrato") Tipos.CONTA else Tipos.CARTAO
            val cat = Memoria.categorizar(db, estab, o.optString("categoria"), entrada, regras)
            ItemImportado(
                data = data, estabelecimento = estab, valor = if (entrada) -valor else valor, tipo = tipo,
                parcelaAtual = o.optInt("parcela_atual", 0).takeIf { it > 0 },
                parcelaTotal = o.optInt("parcela_total", 0).takeIf { it > 1 },
                categoria = if (entrada && cat.revisar) "Receita" else cat.categoria,
                revisar = cat.revisar,
            )
        }
        val banco = obj.optString("banco").takeIf { it.isNotBlank() && it != "null" } ?: "Inter"
        val aviso = if (anosCorrigidos > 0)
            "A IA leu algumas datas com o ano errado. Ajustei $anosCorrigidos data(s) para o ano certo — confira as datas abaixo."
        else null
        return ResultadoImportacao(fonte, banco, documento, vencimento, itens, aviso)
    }

    /** Marca o que já existe no app (importado antes ou vindo de notificação). */
    fun conferirDuplicados(db: BancoDados, res: ResultadoImportacao, cartaoId: Long?, fatura: YearMonth?): ResultadoImportacao {
        if (res.itens.isEmpty()) return res
        val inicio = res.itens.minOf { it.data }.minusDays(5)
        val fim = res.itens.maxOf { it.data }.plusDays(5)
        val proximas = db.porPeriodo(inicio, fim)
        val daFatura = if (cartaoId != null && fatura != null) db.porFatura(cartaoId, fatura) else emptyList()
        val usadas = mutableSetOf<Long>()

        val itens = res.itens.map { item ->
            val chave = Normalizador.chave(item.estabelecimento)
            val igual = (daFatura + proximas).firstOrNull { t ->
                t.id !in usadas && t.fonte != Fontes.NOTIFICACAO && t.chave == chave &&
                    abs(t.valor - item.valor) < 0.01 && t.parcelaAtual == item.parcelaAtual &&
                    (t.fatura == fatura || abs(ChronoUnit.DAYS.between(t.data, item.data)) <= 3)
            }
            if (igual != null) {
                usadas += igual.id
                return@map item.copy(situacao = Situacao.JA_EXISTE, existente = igual, selecionado = false)
            }
            val primeiraParcela = item.parcelaAtual == null || item.parcelaAtual == 1
            val notif = proximas.filter { t ->
                t.id !in usadas && t.fonte == Fontes.NOTIFICACAO && primeiraParcela &&
                    abs(t.valor - item.valor) <= 0.05 && (t.valor < 0) == (item.valor < 0) &&
                    abs(ChronoUnit.DAYS.between(t.data, item.data)) <= 3
            }.minByOrNull { abs(ChronoUnit.DAYS.between(it.data, item.data)) }
            if (notif != null) {
                usadas += notif.id
                return@map item.copy(situacao = Situacao.IGUAL_NOTIFICACAO, existente = notif, selecionado = true)
            }
            item
        }
        return res.copy(itens = itens)
    }

    /** Salva os itens marcados. Itens iguais a uma notificação atualizam a notificação em vez de duplicar. */
    fun salvar(db: BancoDados, res: ResultadoImportacao, cartaoId: Long?, fatura: YearMonth?): Int {
        var n = 0
        val novos = mutableListOf<Transacao>()
        res.itens.filter { it.selecionado }.forEach { item ->
            val ehCartao = item.tipo == Tipos.CARTAO
            val ex = item.existente
            if (item.situacao == Situacao.IGUAL_NOTIFICACAO && ex != null) {
                db.atualizar(
                    ex.copy(
                        data = item.data,
                        estabelecimento = item.estabelecimento,
                        valor = item.valor,
                        tipo = item.tipo,
                        cartaoId = if (ehCartao) cartaoId else null,
                        fatura = if (ehCartao) fatura else null,
                        parcelaAtual = item.parcelaAtual, parcelaTotal = item.parcelaTotal,
                        categoria = if (!ex.revisar) ex.categoria else item.categoria,
                        revisar = ex.revisar && item.revisar,
                        fonte = res.fonte,
                    )
                )
            } else {
                novos += Transacao(
                    data = item.data, banco = res.banco,
                    cartaoId = if (ehCartao) cartaoId else null,
                    estabelecimento = item.estabelecimento, valor = item.valor, categoria = item.categoria,
                    tipo = item.tipo, fonte = res.fonte, parcelaAtual = item.parcelaAtual, parcelaTotal = item.parcelaTotal,
                    fatura = if (ehCartao) fatura else null, revisar = item.revisar,
                )
            }
            n++
        }
        db.inserirVarias(novos)
        return n
    }

    // ---------------- planilha antiga (CSV exportado do Google Sheets) ----------------

    private fun lerCsv(texto: String): List<List<String>> {
        val sep = if (texto.lineSequence().first().count { it == ';' } > texto.lineSequence().first().count { it == ',' }) ';' else ','
        val linhas = mutableListOf<List<String>>()
        var campo = StringBuilder()
        var linha = mutableListOf<String>()
        var aspas = false
        var i = 0
        while (i < texto.length) {
            val c = texto[i]
            when {
                aspas && c == '"' && i + 1 < texto.length && texto[i + 1] == '"' -> { campo.append('"'); i++ }
                c == '"' -> aspas = !aspas
                !aspas && c == sep -> { linha.add(campo.toString()); campo = StringBuilder() }
                !aspas && (c == '\n' || c == '\r') -> {
                    if (c == '\r' && i + 1 < texto.length && texto[i + 1] == '\n') i++
                    linha.add(campo.toString()); campo = StringBuilder()
                    if (linha.any { it.isNotBlank() }) linhas.add(linha)
                    linha = mutableListOf()
                }
                else -> campo.append(c)
            }
            i++
        }
        linha.add(campo.toString())
        if (linha.any { it.isNotBlank() }) linhas.add(linha)
        return linhas
    }

    private fun dataPlanilha(s: String): Pair<LocalDate, String?>? {
        val t = s.trim()
        val formatos = listOf("dd/MM/yyyy HH:mm:ss", "dd/MM/yyyy HH:mm", "d/M/yyyy HH:mm:ss", "d/M/yyyy H:mm:ss", "yyyy-MM-dd HH:mm:ss")
        for (f in formatos) runCatching {
            val dt = LocalDateTime.parse(t, DateTimeFormatter.ofPattern(f))
            return dt.toLocalDate() to dt.format(DateTimeFormatter.ofPattern("HH:mm"))
        }
        for (f in listOf("dd/MM/yyyy", "d/M/yyyy", "yyyy-MM-dd")) runCatching {
            return LocalDate.parse(t.take(10).trim(), DateTimeFormatter.ofPattern(f)) to null
        }
        runCatching { return LocalDate.parse(t.take(10)) to null }
        return null
    }

    /** Importa a aba "Transações" da planilha antiga e aprende as categorias que já estavam lá. */
    fun importarPlanilha(ctx: Context, arquivo: ArquivoLido): Int {
        val db = BancoDados.get(ctx)
        val linhas = lerCsv(String(arquivo.anexo.bytes, Charsets.UTF_8).removePrefix("﻿"))
        if (linhas.size < 2) return 0
        val cab = linhas.first().map { Normalizador.semAcentos(it).lowercase().trim() }
        fun col(nome: String) = cab.indexOfFirst { it.contains(nome) }
        val cData = col("data"); val cBanco = col("banco"); val cEst = col("estabelecimento")
        val cValor = col("valor"); val cCat = col("categoria")
        require(cData >= 0 && cEst >= 0 && cValor >= 0) { "não encontrei as colunas Data, Estabelecimento e Valor" }

        val cartao = db.cartoes().firstOrNull()
        val lista = linhas.drop(1).mapNotNull { l ->
            val (data, hora) = dataPlanilha(l.getOrElse(cData) { "" }) ?: return@mapNotNull null
            val valor = Normalizador.valor(l.getOrElse(cValor) { "" }) ?: return@mapNotNull null
            if (valor == 0.0) return@mapNotNull null
            val estab = l.getOrElse(cEst) { "" }.trim().ifBlank { "Desconhecido" }
            val categoria = l.getOrElse(cCat) { "" }.trim().ifBlank { "Geral" }
            val entrada = valor < 0 || categoria.contains("receita", true) || categoria.contains("entrada", true)
            val tipo = if (entrada) Tipos.PIX else Tipos.CARTAO
            Transacao(
                data = data, hora = hora,
                banco = l.getOrElse(cBanco) { "" }.trim().ifBlank { "Inter" },
                cartaoId = if (tipo == Tipos.CARTAO) cartao?.id else null,
                estabelecimento = estab,
                valor = if (entrada) -abs(valor) else abs(valor),
                categoria = if (entrada) "Receita" else categoria,
                tipo = tipo, fonte = Fontes.PLANILHA,
                fatura = if (tipo == Tipos.CARTAO) Normalizador.faturaDe(data, cartao) else null,
                revisar = false,
            )
        }
        db.inserirVarias(lista)

        // aprende: para cada estabelecimento, a categoria mais usada (ignorando "Geral")
        val regrasAtuais = db.regras().map { it.chave }.toSet()
        lista.filter { it.categoria != "Geral" && it.valor > 0 }
            .groupBy { it.chave }
            .filterKeys { it !in regrasAtuais }
            .forEach { (_, txs) ->
                val cat = txs.groupingBy { it.categoria }.eachCount().maxBy { it.value }.key
                Memoria.aprender(db, txs.first().estabelecimento, cat, null)
            }
        return lista.size
    }
}
