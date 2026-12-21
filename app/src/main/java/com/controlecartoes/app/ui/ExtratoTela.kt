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
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clip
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
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.ia.Configuracoes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun ExtratoTela(modifier: Modifier, irParaAjustes: () -> Unit, irParaCartoes: () -> Unit = irParaAjustes, somenteLeitura: Boolean = false) {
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
    var listaBruta by remember { mutableStateOf(emptyList<Transacao>()) }
    var filtroOrigem by rememberSaveable { mutableStateOf<String?>(null) } // null = tudo, "pix" = Pix e conta, senão id do cartão
    var qtdRevisar by remember { mutableStateOf(0) }
    var revisando by rememberSaveable { mutableStateOf(false) }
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
        revisando = false
        Navegacao.destino.value = null
    }

    var usosLimites by remember { mutableStateOf(emptyList<com.controlecartoes.app.alertas.UsoLimite>()) }
    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) {
            cartoes = db.cartoes()
            qtdRevisar = db.contarRevisar()
            usosLimites = com.controlecartoes.app.alertas.Limites.calcular(db.todas(), db.limites(), YearMonth.now())
        }
    }
    LaunchedEffect(mud, modoFatura, cartao?.id, fatura, inicio, fim) {
        withContext(Dispatchers.IO) {
            regras = db.regras()
            listaBruta = if (modoFatura) cartao?.let { db.porFatura(it.id, fatura) } ?: emptyList() else db.porPeriodo(inicio, fim)
            faturasComDados = cartao?.let { db.faturasExistentes(it.id) } ?: emptyList()
        }
    }

    val lista = if (modoFatura || filtroOrigem == null) listaBruta else listaBruta.filter { t ->
        if (filtroOrigem == "pix") t.tipo != Tipos.CARTAO else t.tipo == Tipos.CARTAO && t.cartaoId?.toString() == filtroOrigem
    }
    val gastos = lista.filter { !it.entrada }.sumOf { it.valor }
    val entradas = lista.filter { it.entrada }.sumOf { -it.valor }
    val porCategoria = lista.filter { !it.entrada }.groupBy { it.categoria }
        .mapValues { (_, v) -> v.sumOf { it.valor } }.toList().sortedByDescending { it.second }
    val visiveis = lista.filter { (!ocultarEntradas || !it.entrada) && (filtroCategoria == null || it.categoria == filtroCategoria) }

    if (revisando) {
        androidx.activity.compose.BackHandler { revisando = false }
        Column(modifier.fillMaxSize()) {
            AcaoTexto(Icones.Voltar, "Extrato", { revisando = false }, Modifier.padding(horizontal = 8.dp))
            RevisarTela(Modifier.weight(1f))
        }
        return
    }

    val totalHero = if (modoFatura) gastos - entradas else gastos

    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // número principal
                    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Sobretitulo(if (modoFatura) "Total da fatura · ${nomeMes(fatura)}" else "Gastos · ${dataCurta(inicio)} a ${dataCurta(fim)}")
                        Text(moeda(totalHero), style = MaterialTheme.typography.displaySmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                            ItemResumo("Gastos", moeda(gastos), MaterialTheme.colorScheme.onSurface)
                            ItemResumo(if (modoFatura) "Estornos" else "Entradas", moeda(entradas), VERDE)
                        }
                    }

                    Segmentado(listOf("Por fatura", "Por período"), if (modoFatura) 0 else 1) { i ->
                        modoFatura = i == 0; filtroCategoria = null
                    }

                    if (modoFatura) {
                        if (cartoes.size > 1) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(cartoes) { k -> FilterChip(cartao?.id == k.id, { cartaoId = k.id; faturaTxt = null }, label = { Text(k.nome) }) }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            BotaoIcone(Icones.Voltar, "Fatura anterior", { faturaTxt = fatura.minusMonths(1).toString() })
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Fatura de ${nomeMes(fatura)}", style = MaterialTheme.typography.titleMedium)
                                if (cartao != null && cartao.diaVencimento > 0) {
                                    val venc = fatura.atDay(minOf(cartao.diaVencimento, fatura.lengthOfMonth()))
                                    Text("${cartao.nome} · vence ${dataCurta(venc)}", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            BotaoIcone(Icones.Avancar, "Próxima fatura", { faturaTxt = fatura.plusMonths(1).toString() })
                        }
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item { FilterChip(filtroOrigem == null, { filtroOrigem = null; filtroCategoria = null }, label = { Text("Tudo") }) }
                            items(cartoes) { k -> FilterChip(filtroOrigem == k.id.toString(), { filtroOrigem = k.id.toString(); filtroCategoria = null }, label = { Text(k.nome) }) }
                            item { FilterChip(filtroOrigem == "pix", { filtroOrigem = "pix"; filtroCategoria = null }, label = { Text("Pix e conta") }) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            BotaoContorno(onClick = { escolherData(ctx, inicio) { inicioTxt = it.toString() } }, modifier = Modifier.weight(1f)) {
                                Icon(Icones.Calendario, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("De ${dataCurta(inicio)}")
                            }
                            BotaoContorno(onClick = { escolherData(ctx, fim) { fimTxt = it.toString() } }, modifier = Modifier.weight(1f)) {
                                Icon(Icones.Calendario, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Até ${dataCurta(fim)}")
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val ym = YearMonth.from(inicio)
                            AcaoTexto(Icones.Voltar, "Mês anterior", { val m = ym.minusMonths(1); inicioTxt = m.atDay(1).toString(); fimTxt = m.atEndOfMonth().toString() })
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { val m = ym.plusMonths(1); inicioTxt = m.atDay(1).toString(); fimTxt = m.atEndOfMonth().toString() }) {
                                Text("Próximo mês"); Spacer(Modifier.width(8.dp)); Icon(Icones.Avancar, null, Modifier.size(18.dp))
                            }
                        }
                    }

                    if (somenteLeitura) {
                        val geradoEm = remember(mud) { Configuracoes(ctx).dadosGeradosEm }
                        val erroSinc = remember(mud) { Configuracoes(ctx).erroSincronizacao }
                        Aviso(Icones.Olho, MaterialTheme.colorScheme.primary) {
                            Text("Acompanhando o celular principal", fontWeight = FontWeight.Medium)
                            Text(if (geradoEm > 0) "Dados de ${dataHora(geradoEm)}" else "Escolha o arquivo de dados em Ajustes",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            erroSinc?.let { Text("Falha ao atualizar: $it", style = MaterialTheme.typography.bodySmall, color = VERMELHO) }
                            AcaoTexto(Icones.Atualizar, "Atualizar", {
                                if (Configuracoes(ctx).uriEspelho == null) irParaAjustes()
                                else escopo.launch(Dispatchers.IO) { com.controlecartoes.app.backup.Backup.sincronizarEspelho(ctx) }
                            })
                        }
                    }

                    if (versaoNova != null) {
                        Aviso(Icones.Importar, MaterialTheme.colorScheme.primary) {
                            Text("Versão $versaoNova disponível", fontWeight = FontWeight.Medium)
                            AcaoTexto(Icones.Atualizar, "Atualizar", irParaAjustes)
                        }
                    }
                    if (!somenteLeitura && modoFatura && cartao != null && cartao.diaFechamento == 0) {
                        Aviso(Icones.Alerta, LARANJA) {
                            Text("Configure o dia de fechamento e vencimento do ${cartao.nome} para as compras caírem na fatura certa.",
                                style = MaterialTheme.typography.bodyMedium)
                            AcaoTexto(Icones.Cartao, "Configurar cartão", irParaCartoes)
                        }
                    }

                    CartaoLimites(usosLimites, YearMonth.now())

                    if (!somenteLeitura && qtdRevisar > 0) {
                        Aviso(Icones.Revisar, MaterialTheme.colorScheme.primary, Modifier.clickable { revisando = true }) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("$qtdRevisar ${if (qtdRevisar == 1) "compra para revisar" else "compras para revisar"}", fontWeight = FontWeight.Medium)
                                    Text("Confirme as categorias para o app aprender.", style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Icon(Icones.Avancar, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary)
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
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (sel) corCategoria(cat).copy(alpha = 0.10f) else androidx.compose.ui.graphics.Color.Transparent)
                                        .clickable { filtroCategoria = if (sel) null else cat }
                                        .padding(vertical = 6.dp, horizontal = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Row {
                                        Text(cat, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal)
                                        Text("${moeda(v)}  ·  ${(frac * 100).toInt()}%", style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    BarraProgresso(frac, corCategoria(cat))
                                }
                            }
                            if (filtroCategoria != null) TextButton(onClick = { filtroCategoria = null }) { Text("Mostrar todas as categorias") }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Sobretitulo("Movimentações · ${visiveis.size}", Modifier.weight(1f))
                        FilterChip(ocultarEntradas, { ocultarEntradas = !ocultarEntradas }, label = { Text("Ocultar entradas") })
                    }
                    if (visiveis.isNotEmpty() && !somenteLeitura) {
                        AcaoTexto(Icones.Excluir, "Excluir as ${visiveis.size} movimentações mostradas", { confirmarExcluirTodas = true }, cor = VERMELHO)
                    }
                }
            }

            if (visiveis.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Vazio(Icones.Extrato, if (modoFatura) "Sem compras nesta fatura." else "Sem movimentações neste período.")
                        val outras = faturasComDados.filter { it != fatura }.takeLast(6).reversed()
                        if (modoFatura && outras.isNotEmpty()) {
                            Text("Faturas que têm lançamentos", style = MaterialTheme.typography.labelLarge)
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
                    Sobretitulo(dataTitulo(dia), Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp))
                }
                items(txs, key = { it.id }) { t ->
                    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
                        TransacaoLinha(t, Memoria.nomeAmigavel(t.estabelecimento, regras)) { if (somenteLeitura) detalhe = t else editando = t }
                        HorizontalDivider(Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }

        if (!somenteLeitura) FloatingActionButton(
            onClick = { novo = true },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            shape = RoundedCornerShape(16.dp),
            containerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onPrimary,
            elevation = FloatingActionButtonDefaults.elevation(2.dp, 2.dp, 2.dp, 2.dp),
        ) {
            Icon(Icones.Adicionar, "Nova movimentação")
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

@Composable
private fun ItemResumo(rotulo: String, valor: String, cor: androidx.compose.ui.graphics.Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(rotulo, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(valor, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = cor)
    }
}
