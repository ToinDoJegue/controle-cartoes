@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material3.AlertDialog
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Normalizador
import com.controlecartoes.app.dados.RegraEstabelecimento
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.ia.Configuracoes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ExtratoTela(modifier: Modifier, irParaAjustes: () -> Unit, somenteLeitura: Boolean = false) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val mud by Eventos.mudancas.collectAsState()

    var modoFatura by rememberSaveable { mutableStateOf(true) }
    var cartoes by remember { mutableStateOf(emptyList<Cartao>()) }
    var cartaoId by rememberSaveable { mutableStateOf<Long?>(null) }
    var faturaTxt by rememberSaveable { mutableStateOf<String?>(null) }
    var inicioTxt by rememberSaveable { mutableStateOf(LocalDate.now().withDayOfMonth(1).toString()) }
    var fimTxt by rememberSaveable { mutableStateOf(YearMonth.now().atEndOfMonth().toString()) }
    var ocultarEntradas by rememberSaveable { mutableStateOf(false) }
    var filtroCategoria by rememberSaveable { mutableStateOf<String?>(null) }
    var lista by remember { mutableStateOf(emptyList<Transacao>()) }
    var regras by remember { mutableStateOf(emptyList<RegraEstabelecimento>()) }
    var editando by remember { mutableStateOf<Transacao?>(null) }
    var novo by remember { mutableStateOf(false) }
    var confirmarExcluirTodas by remember { mutableStateOf(false) }
    var detalhe by remember { mutableStateOf<Transacao?>(null) }
    val escopo = rememberCoroutineScope()
    val versaoNova = remember(mud) { Configuracoes(ctx).versaoDisponivel }

    val cartao = cartoes.firstOrNull { it.id == cartaoId } ?: cartoes.firstOrNull()
    val fatura = faturaTxt?.let { YearMonth.parse(it) } ?: Normalizador.faturaDe(LocalDate.now(), cartao)
    val inicio = LocalDate.parse(inicioTxt)
    val fim = LocalDate.parse(fimTxt)

    var faturasComDados by remember { mutableStateOf(emptyList<YearMonth>()) }

    // pedido vindo de outra tela (ex.: acabou de importar uma fatura)
    val destino by Navegacao.destino.collectAsState()
    LaunchedEffect(destino) {
        val d = destino ?: return@LaunchedEffect
        if (d.fatura != null) {
            modoFatura = true; cartaoId = d.cartaoId ?: cartaoId; faturaTxt = d.fatura.toString()
        } else if (d.inicio != null && d.fim != null) {
            modoFatura = false; inicioTxt = d.inicio.toString(); fimTxt = d.fim.toString()
        }
        filtroCategoria = null
        Navegacao.destino.value = null
    }

    var usosLimites by remember { mutableStateOf(emptyList<com.controlecartoes.app.alertas.UsoLimite>()) }
    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) {
            cartoes = db.cartoes()
            usosLimites = com.controlecartoes.app.alertas.Limites.calcular(db.todas(), db.limites(), YearMonth.now())
        }
    }
    LaunchedEffect(mud, modoFatura, cartao?.id, fatura, inicio, fim) {
        withContext(Dispatchers.IO) {
            regras = db.regras()
            lista = if (modoFatura) cartao?.let { db.porFatura(it.id, fatura) } ?: emptyList() else db.porPeriodo(inicio, fim)
            faturasComDados = cartao?.let { db.faturasExistentes(it.id) } ?: emptyList()
        }
    }

    val gastos = lista.filter { !it.entrada }.sumOf { it.valor }
    val entradas = lista.filter { it.entrada }.sumOf { -it.valor }
    val porCategoria = lista.filter { !it.entrada }.groupBy { it.categoria }
        .mapValues { (_, v) -> v.sumOf { it.valor } }.toList().sortedByDescending { it.second }
    val visiveis = lista.filter { (!ocultarEntradas || !it.entrada) && (filtroCategoria == null || it.categoria == filtroCategoria) }

    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Controle de Cartões", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    if (somenteLeitura) {
                        val geradoEm = remember(mud) { Configuracoes(ctx).dadosGeradosEm }
                        val erroSinc = remember(mud) { Configuracoes(ctx).erroSincronizacao }
                        Secao(null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text("👀 Acompanhando o celular principal", fontWeight = FontWeight.SemiBold)
                                    Text(if (geradoEm > 0) "Dados de ${dataHora(geradoEm)}" else "Escolha o arquivo de dados em Ajustes",
                                        style = MaterialTheme.typography.bodySmall)
                                    erroSinc?.let { Text("Falha ao atualizar: $it", style = MaterialTheme.typography.bodySmall, color = VERMELHO) }
                                }
                                TextButton(onClick = {
                                    if (Configuracoes(ctx).uriEspelho == null) irParaAjustes()
                                    else escopo.launch(Dispatchers.IO) { com.controlecartoes.app.backup.Backup.sincronizarEspelho(ctx) }
                                }) { Text("Atualizar") }
                            }
                        }
                    }

                    if (versaoNova != null) {
                        Secao(null) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("🚀 Versão $versaoNova disponível", Modifier.weight(1f))
                                TextButton(onClick = irParaAjustes) { Text("Atualizar") }
                            }
                        }
                    }
                    if (!somenteLeitura && modoFatura && cartao != null && cartao.diaFechamento == 0) {
                        Secao(null) {
                            Text("Configure o dia de fechamento e vencimento do ${cartao.nome} para as compras caírem na fatura certa.")
                            TextButton(onClick = irParaAjustes) { Text("Configurar cartão") }
                        }
                    }

                    CartaoLimites(usosLimites, YearMonth.now())

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(modoFatura, { modoFatura = true; filtroCategoria = null }, label = { Text("💳 Por fatura") })
                        FilterChip(!modoFatura, { modoFatura = false; filtroCategoria = null }, label = { Text("📅 Por período") })
                    }

                    if (modoFatura) {
                        if (cartoes.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(cartoes) { k -> FilterChip(cartao?.id == k.id, { cartaoId = k.id; faturaTxt = null }, label = { Text(k.nome) }) }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            TextButton(onClick = { faturaTxt = fatura.minusMonths(1).toString() }) { Text("‹", style = MaterialTheme.typography.headlineSmall) }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Fatura de ${nomeMes(fatura)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                if (cartao != null && cartao.diaVencimento > 0) {
                                    val venc = fatura.atDay(minOf(cartao.diaVencimento, fatura.lengthOfMonth()))
                                    Text("${cartao.nome} · vence ${dataCurta(venc)}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = { faturaTxt = fatura.plusMonths(1).toString() }) { Text("›", style = MaterialTheme.typography.headlineSmall) }
                        }
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(onClick = { escolherData(ctx, inicio) { inicioTxt = it.toString() } }, modifier = Modifier.weight(1f)) { Text("De ${dataCurta(inicio)}") }
                            OutlinedButton(onClick = { escolherData(ctx, fim) { fimTxt = it.toString() } }, modifier = Modifier.weight(1f)) { Text("Até ${dataCurta(fim)}") }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val ym = YearMonth.from(inicio)
                            TextButton(onClick = { val m = ym.minusMonths(1); inicioTxt = m.atDay(1).toString(); fimTxt = m.atEndOfMonth().toString() }) { Text("‹ mês anterior") }
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { val m = ym.plusMonths(1); inicioTxt = m.atDay(1).toString(); fimTxt = m.atEndOfMonth().toString() }) { Text("próximo mês ›") }
                        }
                    }

                    // Resumo
                    Secao(null) {
                        Row(Modifier.fillMaxWidth()) {
                            Column(Modifier.weight(1f)) {
                                Text("Gastos", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(moeda(gastos), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = VERMELHO)
                            }
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                                Text(if (modoFatura) "Estornos/créditos" else "Entradas", style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(moeda(entradas), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = VERDE)
                            }
                        }
                        if (modoFatura) {
                            HorizontalDivider()
                            Row(Modifier.fillMaxWidth()) {
                                Text("Total da fatura", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                                Text(moeda(gastos - entradas), fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    // Gastos por categoria
                    if (porCategoria.isNotEmpty()) {
                        Secao("Gastos por categoria") {
                            porCategoria.forEach { (cat, v) ->
                                val frac = if (gastos > 0) (v / gastos).toFloat() else 0f
                                val sel = filtroCategoria == cat
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .background(if (sel) corCategoria(cat).copy(alpha = 0.10f) else MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
                                        .clickable { filtroCategoria = if (sel) null else cat }
                                        .padding(vertical = 4.dp, horizontal = 4.dp)
                                ) {
                                    Row {
                                        Text(cat, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal)
                                        Text("${moeda(v)}  ·  ${(frac * 100).toInt()}%", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Box(Modifier.fillMaxWidth().height(8.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(4.dp))) {
                                        Box(Modifier.fillMaxWidth(frac.coerceIn(0.01f, 1f)).fillMaxHeight().background(corCategoria(cat), RoundedCornerShape(4.dp)))
                                    }
                                }
                            }
                            if (filtroCategoria != null) TextButton(onClick = { filtroCategoria = null }) { Text("Mostrar todas as categorias") }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Movimentações (${visiveis.size})", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        FilterChip(ocultarEntradas, { ocultarEntradas = !ocultarEntradas }, label = { Text("Ocultar entradas") })
                    }
                    if (visiveis.isNotEmpty() && !somenteLeitura) {
                        TextButton(onClick = { confirmarExcluirTodas = true }) {
                            Text("🗑️ Excluir as ${visiveis.size} movimentações mostradas", color = VERMELHO)
                        }
                    }
                }
            }

            if (visiveis.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            if (modoFatura) "Nenhuma compra no cartão nesta fatura." else "Nenhuma movimentação neste período.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        val outras = faturasComDados.filter { it != fatura }.takeLast(6).reversed()
                        if (modoFatura && outras.isNotEmpty()) {
                            Text("Faturas que têm lançamentos:", style = MaterialTheme.typography.labelLarge)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(outras) { ym -> FilterChip(false, { faturaTxt = ym.toString() }, label = { Text(nomeMes(ym)) }) }
                            }
                        }
                        if (modoFatura) {
                            TextButton(onClick = { modoFatura = false }) { Text("Ver tudo por período (inclui Pix e conta)") }
                        }
                    }
                }
            }

            visiveis.groupBy { it.data }.toSortedMap(compareByDescending { it }).forEach { (dia, txs) ->
                item(key = "d$dia") {
                    Text(
                        dataTitulo(dia),
                        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(horizontal = 16.dp, vertical = 6.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(txs, key = { it.id }) { t ->
                    Box(Modifier.background(MaterialTheme.colorScheme.surface)) {
                        TransacaoLinha(t, Memoria.nomeAmigavel(t.estabelecimento, regras)) { if (somenteLeitura) detalhe = t else editando = t }
                    }
                }
            }
        }

        if (!somenteLeitura) FloatingActionButton(onClick = { novo = true }, modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp)) {
            Text("＋", style = MaterialTheme.typography.headlineSmall)
        }
    }

    if (editando != null) EditarDialogo(editando) { editando = null }
    detalhe?.let { t ->
        AlertDialog(
            onDismissRequest = { detalhe = null },
            title = { Text(t.estabelecimento) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Memoria.nomeAmigavel(t.estabelecimento, regras)?.let { Text(it, fontWeight = FontWeight.SemiBold) }
                    Text("Valor: ${if (t.entrada) "+ " else ""}${moeda(kotlin.math.abs(t.valor))}")
                    Text("Data: ${dataCurta(t.data)}${t.hora?.let { " às $it" } ?: ""}")
                    Text("Categoria: ${t.categoria}")
                    Text("Tipo: ${com.controlecartoes.app.dados.Tipos.rotulo(t.tipo)} · ${t.banco}")
                    if (t.parcelaAtual != null && t.parcelaTotal != null) Text("Parcela ${t.parcelaAtual} de ${t.parcelaTotal}")
                    t.fatura?.let { Text("Fatura de ${nomeMes(it)}") }
                    Text("Lido por: ${com.controlecartoes.app.dados.Fontes.rotulo(t.fonte)}", style = MaterialTheme.typography.labelSmall)
                }
            },
            confirmButton = { TextButton(onClick = { detalhe = null }) { Text("Fechar") } },
        )
    }
    if (novo) EditarDialogo(null) { novo = false }
    if (confirmarExcluirTodas) {
        val ids = visiveis.map { it.id }
        val onde = if (modoFatura) "da fatura de ${nomeMes(fatura)}" else "de ${dataCurta(inicio)} a ${dataCurta(fim)}"
        AlertDialog(
            onDismissRequest = { confirmarExcluirTodas = false },
            title = { Text("Excluir ${ids.size} movimentações?") },
            text = {
                Text("Serão apagadas as ${ids.size} movimentações mostradas $onde" +
                    (if (filtroCategoria != null) " (só da categoria $filtroCategoria)" else "") +
                    (if (ocultarEntradas) " (sem as entradas)" else "") +
                    ".\n\nAs categorias aprendidas na memória continuam guardadas. Isso não pode ser desfeito.")
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmarExcluirTodas = false
                    escopo.launch(Dispatchers.IO) { db.excluirVarias(ids) }
                }) { Text("Excluir", color = VERMELHO) }
            },
            dismissButton = { TextButton(onClick = { confirmarExcluirTodas = false }) { Text("Cancelar") } },
        )
    }
}
