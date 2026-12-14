@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Normalizador
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.importacao.Importador
import com.controlecartoes.app.importacao.ResultadoImportacao
import com.controlecartoes.app.importacao.Situacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun ImportarTela(modifier: Modifier, compartilhados: List<Uri>, onConsumirCompartilhados: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()

    var processando by remember { mutableStateOf<String?>(null) }
    var erro by remember { mutableStateOf<String?>(null) }
    var resultado by remember { mutableStateOf<ResultadoImportacao?>(null) }
    var cartoes by remember { mutableStateOf(emptyList<Cartao>()) }
    var categorias by remember { mutableStateOf(emptyList<String>()) }
    var cartaoId by remember { mutableStateOf<Long?>(null) }
    var fatura by remember { mutableStateOf<YearMonth?>(null) }
    var alteradas by remember { mutableStateOf(setOf<Int>()) }
    var manual by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { cartoes = db.cartoes(); categorias = db.categorias() } }

    fun processar(uris: List<Uri>) {
        if (uris.isEmpty()) return
        erro = null; resultado = null; alteradas = emptySet()
        processando = "Lendo ${if (uris.size == 1) "o arquivo" else "${uris.size} arquivos"}…"
        escopo.launch {
            try {
                val arquivos = withContext(Dispatchers.IO) { uris.map { Importador.lerArquivo(ctx, it) } }
                val planilha = arquivos.firstOrNull { Importador.ehPlanilhaAntiga(it) }
                if (planilha != null) {
                    processando = "Importando a planilha antiga…"
                    val n = withContext(Dispatchers.IO) { Importador.importarPlanilha(ctx, planilha) }
                    Toast.makeText(ctx, "$n movimentações importadas da planilha", Toast.LENGTH_LONG).show()
                } else {
                    processando = "A IA está lendo a fatura… (pode levar até 1 minuto)"
                    val bruto = withContext(Dispatchers.IO) { Importador.lerComIA(ctx, arquivos) }
                    val ks = withContext(Dispatchers.IO) { db.cartoes() }
                    cartoes = ks
                    val k = if (bruto.itens.any { it.tipo == Tipos.CARTAO }) db.cartaoDoBanco(bruto.banco) else null
                    val f = bruto.vencimento?.let { YearMonth.from(it) }
                        ?: bruto.itens.maxOfOrNull { it.data }?.let { Normalizador.faturaDe(it, k) }
                    cartaoId = k?.id; fatura = f
                    resultado = withContext(Dispatchers.IO) { Importador.conferirDuplicados(db, bruto, k?.id, f) }
                }
            } catch (e: Exception) {
                erro = e.message ?: e.toString()
            } finally {
                processando = null
            }
        }
    }

    LaunchedEffect(compartilhados) {
        if (compartilhados.isNotEmpty()) {
            val u = compartilhados
            onConsumirCompartilhados()
            processar(u)
        }
    }

    val abrirPdf = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> processar(listOf(u)) } }
    val abrirPrints = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { processar(it) }
    val abrirCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let { u -> processar(listOf(u)) } }

    val res = resultado
    if (processando != null) {
        Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Text(processando!!, Modifier.padding(top = 16.dp))
        }
        return
    }

    if (res == null) {
        LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Text("Importar", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }
            if (erro != null) item {
                Secao("⚠️ Não deu certo") { Text(erro!!) }
            }
            item {
                Secao("Fatura do cartão") {
                    Text("O jeito mais completo: a fatura em PDF traz todas as compras com o nome inteiro do estabelecimento.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick = { abrirPdf.launch(arrayOf("application/pdf")) }, Modifier.fillMaxWidth()) { Text("📄 Escolher fatura em PDF") }
                    OutlinedButton(onClick = { abrirPrints.launch(arrayOf("image/*")) }, Modifier.fillMaxWidth()) { Text("📷 Escolher prints (pode marcar vários)") }
                    OutlinedButton(onClick = { abrirCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream")) }, Modifier.fillMaxWidth()) {
                        Text("📊 Extrato ou fatura em CSV")
                    }
                }
            }
            item {
                Secao("Atalho pelo app do Inter") {
                    Text("No app do Inter, abra a fatura → Compartilhar/Baixar PDF → escolha \"Controle de Cartões\". O app abre aqui e já começa a ler. Funciona também com prints: tire o print e use Compartilhar.",
                        style = MaterialTheme.typography.bodyMedium)
                }
            }
            item {
                Secao("Outros") {
                    OutlinedButton(onClick = { manual = true }, Modifier.fillMaxWidth()) { Text("✍️ Lançamento manual") }
                    OutlinedButton(onClick = { abrirCsv.launch(arrayOf("text/*", "text/csv", "text/comma-separated-values", "application/octet-stream")) }, Modifier.fillMaxWidth()) {
                        Text("📗 Trazer dados da planilha antiga (CSV)")
                    }
                    Text("Na planilha do Google: abra a aba Transações → Arquivo → Fazer download → Valores separados por vírgula (.csv). Depois escolha o arquivo aqui. As categorias que você já usava viram memória do app.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (manual) EditarDialogo(null) { manual = false }
        return
    }

    // ---------------- revisão do que a IA leu ----------------
    val selecionados = res.itens.filter { it.selecionado }
    val total = selecionados.sumOf { it.valor }
    val temCartao = res.itens.any { it.tipo == Tipos.CARTAO }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Secao("${if (res.documento == "extrato") "Extrato" else "Fatura"} · ${res.banco}") {
                res.vencimento?.let { Text("Vencimento: ${dataCurta(it)}") }
                res.aviso?.let { Text("⚠️ $it", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall) }
                if (temCartao) {
                    if (cartoes.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cartoes.forEach { k -> FilterChip(cartaoId == k.id, {
                                cartaoId = k.id
                                escopo.launch { resultado = withContext(Dispatchers.IO) { Importador.conferirDuplicados(db, res, k.id, fatura) } }
                            }, label = { Text(k.nome) }) }
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Lançar na fatura de:", Modifier.weight(1f))
                        TextButton(onClick = { fatura = fatura?.minusMonths(1) }) { Text("‹") }
                        Text(fatura?.let { nomeMes(it) } ?: "-", fontWeight = FontWeight.SemiBold)
                        TextButton(onClick = { fatura = fatura?.plusMonths(1) }) { Text("›") }
                    }
                }
                val novas = res.itens.count { it.situacao == Situacao.NOVA }
                val notif = res.itens.count { it.situacao == Situacao.IGUAL_NOTIFICACAO }
                val existe = res.itens.count { it.situacao == Situacao.JA_EXISTE }
                Text("${res.itens.size} lançamentos encontrados: $novas novos" +
                    (if (notif > 0) ", $notif já vieram por notificação (serão atualizados)" else "") +
                    (if (existe > 0) ", $existe já estavam no app (desmarcados)" else ""),
                    style = MaterialTheme.typography.bodySmall)
                Text("Selecionados: ${selecionados.size} · Total ${moeda(total)}", fontWeight = FontWeight.SemiBold)
            }
        }
        itemsIndexed(res.itens) { i, item ->
            Secao(null) {
                Row(verticalAlignment = Alignment.Top) {
                    Checkbox(item.selecionado, { marcado ->
                        resultado = res.copy(itens = res.itens.toMutableList().also { it[i] = item.copy(selecionado = marcado) })
                    })
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.estabelecimento, fontWeight = FontWeight.SemiBold)
                        Text(
                            dataCurta(item.data) +
                                (if (item.parcelaAtual != null && item.parcelaTotal != null) " · parcela ${item.parcelaAtual}/${item.parcelaTotal}" else "") +
                                (if (item.tipo != Tipos.CARTAO) " · ${Tipos.rotulo(item.tipo)}" else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            ChipCategoria(item.categoria, categorias) { c ->
                                alteradas = alteradas + i
                                resultado = res.copy(itens = res.itens.toMutableList().also { it[i] = item.copy(categoria = c, revisar = false) })
                            }
                            if (item.revisar) Etiqueta("novo estabelecimento", MaterialTheme.colorScheme.primary)
                        }
                        when (item.situacao) {
                            Situacao.JA_EXISTE -> Etiqueta("já está no app", VERMELHO)
                            Situacao.IGUAL_NOTIFICACAO -> Etiqueta("igual à notificação de ${item.existente?.let { dataCurta(it.data) }}", VERDE)
                            Situacao.NOVA -> {}
                        }
                    }
                    Text((if (item.valor < 0) "+ " else "") + moeda(abs(item.valor)), fontWeight = FontWeight.Bold,
                        color = if (item.valor < 0) VERDE else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
                OutlinedButton(onClick = { resultado = null }, Modifier.weight(1f)) { Text("Cancelar") }
                Button(onClick = {
                    val r = res; val k = cartaoId; val f = fatura; val mudadas = alteradas
                    escopo.launch {
                        val n = withContext(Dispatchers.IO) {
                            mudadas.forEach { idx -> r.itens.getOrNull(idx)?.let { Memoria.aprender(db, it.estabelecimento, it.categoria, null) } }
                            Importador.salvar(db, r, k, f)
                        }
                        val salvos = r.itens.filter { it.selecionado }
                        val noCartao = salvos.any { it.tipo == Tipos.CARTAO } && k != null && f != null
                        val ondeFoi = if (noCartao) "na fatura de ${nomeMes(f!!)}"
                            else "em ${dataCurta(salvos.minOf { it.data })} a ${dataCurta(salvos.maxOf { it.data })}"
                        Toast.makeText(ctx, "$n lançamentos salvos $ondeFoi", Toast.LENGTH_LONG).show()
                        resultado = null
                        Navegacao.destino.value = if (noCartao) Destino(cartaoId = k, fatura = f)
                            else Destino(inicio = salvos.minOf { it.data }, fim = salvos.maxOf { it.data })
                    }
                }, Modifier.weight(1f), enabled = selecionados.isNotEmpty()) { Text("Salvar ${selecionados.size}") }
            }
        }
    }
}
