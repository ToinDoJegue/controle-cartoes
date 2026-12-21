@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.Relatorio
import com.controlecartoes.app.ia.Configuracoes
import com.controlecartoes.app.ia.ErroIA
import com.controlecartoes.app.relatorio.AnaliseDados
import com.controlecartoes.app.relatorio.Relatorios
import com.controlecartoes.app.relatorio.Topico
import com.controlecartoes.app.relatorio.ValorRotulo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.YearMonth
import java.util.Date

@Composable
fun RelatorioTela(modifier: Modifier) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val config = remember { Configuracoes(ctx) }
    val escopo = rememberCoroutineScope()
    val mud by Eventos.mudancas.collectAsState()

    var lista by remember { mutableStateOf(emptyList<Relatorio>()) }
    var aberto by remember { mutableStateOf<Relatorio?>(null) }
    var gerando by remember { mutableStateOf(false) }
    var opcao by rememberSaveable { mutableStateOf("6") }
    var iniTxt by rememberSaveable { mutableStateOf(YearMonth.now().minusMonths(5).toString()) }
    var fimTxt by rememberSaveable { mutableStateOf(YearMonth.now().toString()) }
    val temChave = remember(mud) { config.chaveGemini.isNotBlank() }
    var temOculto by remember { mutableStateOf(false) }
    var incluirOcultos by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) { lista = db.relatorios(); temOculto = db.cartoes().any { it.oculto } }
    }

    val hoje = YearMonth.now()
    val (ini, fim) = when (opcao) {
        "1" -> hoje to hoje
        "3" -> hoje.minusMonths(2) to hoje
        "6" -> hoje.minusMonths(5) to hoje
        "12" -> hoje.minusMonths(11) to hoje
        "ano" -> YearMonth.of(hoje.year, 1) to hoje
        else -> YearMonth.parse(iniTxt).let { a -> val b = YearMonth.parse(fimTxt); if (b.isBefore(a)) b to a else a to b }
    }

    val r = aberto
    if (r != null) {
        BackHandler { aberto = null }
        DetalheRelatorio(modifier, r, temChave, onVoltar = { aberto = null }, onAtualizado = { aberto = it })
        return
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Relatórios", style = MaterialTheme.typography.headlineSmall)
                Text("A IA analisa onde vocês mais gastam, as épocas de maior gasto e os padrões de consumo.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        item {
            Secao("Novo relatório") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf("1" to "Este mês", "3" to "3 meses", "6" to "6 meses", "12" to "12 meses", "ano" to "Este ano", "livre" to "Escolher")) { (k, n) ->
                        FilterChip(opcao == k, { opcao = k }, label = { Text(n) })
                    }
                }
                if (opcao == "livre") {
                    SeletorMes("De", YearMonth.parse(iniTxt)) { iniTxt = it.toString() }
                    SeletorMes("Até", YearMonth.parse(fimTxt)) { fimTxt = it.toString() }
                }
                Text("Período: ${Relatorios.titulo(ini, fim)}", style = MaterialTheme.typography.bodySmall)
                if (!config.acompanhamento && temOculto) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Incluir cartões ocultos")
                            Text(
                                if (incluirOcultos) "Este relatório não aparece para quem acompanha."
                                else "Os cartões ocultos ficam de fora dos números.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        androidx.compose.material3.Switch(incluirOcultos, { incluirOcultos = it })
                    }
                }
                if (!temChave) {
                    Text(
                        if (config.acompanhamento) "Para gerar relatórios neste celular, cadastre uma chave do Gemini em Ajustes. Os relatórios feitos no celular principal aparecem abaixo."
                        else "Cadastre a chave do Gemini em Ajustes para a IA escrever a análise.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                    )
                }
                if (gerando) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CircularProgressIndicator(Modifier.height(24.dp))
                        Text("Analisando os gastos… (pode levar até 1 minuto)")
                    }
                } else {
                    Botao(enabled = temChave, onClick = {
                        gerando = true
                        escopo.launch {
                            val (novo, erro) = withContext(Dispatchers.IO) { Relatorios.gerar(ctx, ini, fim, incluirOcultos && !config.acompanhamento) }
                            gerando = false
                            if (erro != null) Toast.makeText(ctx, erro, Toast.LENGTH_LONG).show()
                            aberto = novo
                        }
                    }, modifier = Modifier.fillMaxWidth()) { ConteudoBotao(Icones.Ia, "Gerar relatório") }
                }
            }
        }
        if (lista.isNotEmpty()) item { Text("Relatórios salvos", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
        items(lista, key = { it.id }) { rel ->
            val total = remember(rel.dados) { runCatching { Relatorios.lerDados(rel.dados).totalGastos }.getOrNull() }
            Secao(null, Modifier.clickable { aberto = rel }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rel.titulo, fontWeight = FontWeight.SemiBold)
                        Text("Gerado em ${SimpleDateFormat("dd/MM/yyyy HH:mm", BR).format(Date(rel.criadoEm))}" +
                            (if (rel.remoto) " · celular principal" else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (rel.incluiOcultos) Text("Não aparece para quem acompanha", style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (rel.analise == null) Text("sem análise da IA", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                    total?.let { Text(moeda(it), fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
}

@Composable
private fun SeletorMes(rotulo: String, valor: YearMonth, onMudar: (YearMonth) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(rotulo, Modifier.weight(1f))
        BotaoIcone(Icones.Voltar, "Mês anterior", { onMudar(valor.minusMonths(1)) })
        Text(nomeMes(valor), fontWeight = FontWeight.SemiBold)
        BotaoIcone(Icones.Avancar, "Próximo mês", { onMudar(valor.plusMonths(1)) })
    }
}

@Composable
private fun DetalheRelatorio(modifier: Modifier, r: Relatorio, temChave: Boolean, onVoltar: () -> Unit, onAtualizado: (Relatorio) -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    val d = remember(r.dados) { runCatching { Relatorios.lerDados(r.dados) }.getOrNull() }
    val a = remember(r.analise) { Relatorios.lerAnalise(r.analise) }
    var refazendo by remember { mutableStateOf(false) }
    var confirmarExcluir by remember { mutableStateOf(false) }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BotaoIcone(Icones.Voltar, "Voltar", onVoltar)
                Text(r.titulo, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            if (r.incluiOcultos) Text("Inclui cartões ocultos. Não aparece para quem acompanha.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (d == null) {
            item { Text("Não foi possível abrir este relatório.") }
            return@LazyColumn
        }

        item { Numeros(d) }

        // texto da IA
        item {
            if (a != null) {
                Secao("Resumo") { Text(a.resumo) }
            } else {
                Secao("Análise") {
                    Text("Este relatório ainda não tem a análise da IA.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (a != null) {
            listOf("Onde mais gastam" to a.ondeMaisGasta, "Épocas de maior gasto" to a.epocas,
                "Padrões encontrados" to a.padroes, "Pontos de atenção" to a.alertas, "Sugestões" to a.sugestoes)
                .filter { it.second.isNotEmpty() }
                .forEach { (titulo, topicos) -> item { SecaoTopicos(titulo, topicos) } }
        }

        item {
            Secao("Gastos por mês") { GraficoMeses(d.porMes) }
        }
        if (d.porCategoria.isNotEmpty()) item {
            Secao("Por categoria") { Barras(d.porCategoria.take(10), d.totalGastos, porCategoria = true) }
        }
        if (d.topEstabelecimentos.isNotEmpty()) item {
            Secao("Onde mais gastaram") { Barras(d.topEstabelecimentos.take(10), d.totalGastos, mostrarQtd = true) }
        }
        item {
            Secao("Quando as compras acontecem") {
                Text("Por dia da semana", style = MaterialTheme.typography.labelLarge)
                Barras(d.porDiaSemana, d.porDiaSemana.sumOf { it.valor }, mostrarQtd = true)
                HorizontalDivider()
                Text("Por parte do mês", style = MaterialTheme.typography.labelLarge)
                Barras(d.porFaixaDoMes, d.porFaixaDoMes.sumOf { it.valor }, mostrarQtd = true)
                if (d.porPeriodoDoDia.isNotEmpty()) {
                    HorizontalDivider()
                    Text("Por horário (compras vindas de notificação)", style = MaterialTheme.typography.labelLarge)
                    Barras(d.porPeriodoDoDia, d.porPeriodoDoDia.sumOf { it.valor }, mostrarQtd = true)
                }
            }
        }
        if (d.recorrentes.isNotEmpty()) item {
            Secao("Gastos que se repetem todo mês") {
                d.recorrentes.forEach {
                    Row {
                        Column(Modifier.weight(1f)) {
                            Text(it.nome, style = MaterialTheme.typography.bodyMedium)
                            Text("${it.categoria} · em ${it.meses} meses", style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Text("${moeda(it.valorMedio)}/mês", fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("Total: ${moeda(d.recorrentes.sumOf { it.valorMedio })} por mês", fontWeight = FontWeight.SemiBold)
            }
        }
        if (d.maioresCompras.isNotEmpty()) item {
            Secao("Maiores compras") {
                d.maioresCompras.forEach {
                    Row {
                        Text(it.rotulo, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(moeda(it.valor), fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Botao(onClick = {
                    val texto = Relatorios.comoTexto(r, ::moeda)
                    ctx.startActivity(Intent.createChooser(
                        Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto), "Compartilhar relatório"))
                }, Modifier.fillMaxWidth()) { ConteudoBotao(Icones.Compartilhar, "Compartilhar") }
                if (temChave) {
                    BotaoContorno(enabled = !refazendo, onClick = {
                        refazendo = true
                        escopo.launch {
                            try {
                                onAtualizado(withContext(Dispatchers.IO) { Relatorios.refazerAnalise(ctx, r) })
                            } catch (e: ErroIA) {
                                Toast.makeText(ctx, e.message, Toast.LENGTH_LONG).show()
                            }
                            refazendo = false
                        }
                    }, modifier = Modifier.fillMaxWidth()) {
                        ConteudoBotao(if (a == null) Icones.Ia else Icones.Atualizar, if (refazendo) "Analisando…" else if (a == null) "Gerar análise" else "Refazer análise")
                    }
                }
                if (!r.remoto) {
                    AcaoTexto(Icones.Excluir, "Excluir relatório", { confirmarExcluir = true }, cor = VERMELHO)
                }
            }
        }
    }

    if (confirmarExcluir) {
        AlertDialog(
            onDismissRequest = { confirmarExcluir = false },
            title = { Text("Excluir relatório?") },
            text = { Text("O relatório \"${r.titulo}\" será apagado. As compras não são afetadas.") },
            confirmButton = {
                TextButton(onClick = { escopo.launch(Dispatchers.IO) { db.excluirRelatorio(r.id) }; confirmarExcluir = false; onVoltar() }) {
                    Text("Excluir", color = VERMELHO)
                }
            },
            dismissButton = { TextButton(onClick = { confirmarExcluir = false }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun Numeros(d: AnaliseDados) {
    Secao(null) {
        Row(Modifier.fillMaxWidth()) {
            Indicador("Total gasto", moeda(d.totalGastos), VERMELHO, Modifier.weight(1f))
            Indicador("Média por mês", moeda(d.mediaMensal), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            Indicador("Compras", "${d.qtdCompras}", MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
            Indicador("Valor médio", moeda(d.ticketMedio), MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            Indicador("Entradas", moeda(d.totalEntradas), VERDE, Modifier.weight(1f))
            Indicador("Parcelas a pagar", if (d.qtdParceladasAbertas > 0) moeda(d.parcelasFuturas) else "—",
                MaterialTheme.colorScheme.onSurface, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Indicador(rotulo: String, valor: String, cor: Color, modifier: Modifier) {
    Column(modifier.padding(vertical = 4.dp)) {
        Text(rotulo, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = cor)
    }
}

@Composable
private fun SecaoTopicos(titulo: String, topicos: List<Topico>) {
    Secao(titulo) {
        topicos.forEach { t ->
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (t.titulo.isNotBlank()) Text(t.titulo, fontWeight = FontWeight.SemiBold)
                Text(t.texto, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun GraficoMeses(meses: List<ValorRotulo>) {
    val max = meses.maxOfOrNull { it.valor }?.takeIf { it > 0 } ?: 1.0
    val media = meses.map { it.valor }.average()
    val mostrarValores = meses.size <= 6
    Row(Modifier.fillMaxWidth().height(180.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
        meses.forEach { m ->
            val frac = (m.valor / max).toFloat()
            val pico = m.valor >= max * 0.999 && m.valor > 0
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.Bottom, horizontalAlignment = Alignment.CenterHorizontally) {
                if (mostrarValores && m.valor > 0) {
                    Text(moeda(m.valor).replace("R$ ", "").substringBefore(","), fontSize = 10.sp, maxLines = 1)
                }
                Box(
                    Modifier.fillMaxWidth(0.5f).fillMaxHeight(frac.coerceIn(0.02f, 1f) * 0.78f)
                        .background(if (pico) VERMELHO else MaterialTheme.colorScheme.primary, RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                )
                Text(m.rotulo, fontSize = 10.sp, maxLines = 1, textAlign = TextAlign.Center)
            }
        }
    }
    Text("Média: ${moeda(media)} por mês · em destaque o mês de maior gasto", style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Barras(lista: List<ValorRotulo>, total: Double, porCategoria: Boolean = false, mostrarQtd: Boolean = false) {
    val max = lista.maxOfOrNull { it.valor }?.takeIf { it > 0 } ?: 1.0
    lista.forEach { v ->
        Column(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row {
                Text(v.rotulo, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val pct = if (total > 0) " · ${(v.valor / total * 100).toInt()}%" else ""
                val qtd = if (mostrarQtd && v.qtd > 0) " · ${v.qtd}x" else ""
                Text("${moeda(v.valor)}$pct$qtd", style = MaterialTheme.typography.bodySmall)
            }
            BarraProgresso((v.valor / max).toFloat(), if (porCategoria) corCategoria(v.rotulo) else MaterialTheme.colorScheme.primary)
        }
    }
}
