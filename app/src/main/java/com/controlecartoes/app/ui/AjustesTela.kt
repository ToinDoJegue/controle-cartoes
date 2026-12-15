@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.controlecartoes.app.BuildConfig
import com.controlecartoes.app.atualizacao.Atualizador
import com.controlecartoes.app.backup.Backup
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.RegraEstabelecimento
import com.controlecartoes.app.ia.Configuracoes
import com.controlecartoes.app.tarefas.Agendador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

@Composable
fun AjustesTela(modifier: Modifier, tema: String, onTema: (String) -> Unit, modo: String, onTrocarModo: (String) -> Unit) {
    val acomp = modo == Configuracoes.MODO_ACOMPANHAMENTO
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val config = remember { Configuracoes(ctx) }
    val escopo = rememberCoroutineScope()
    val mud by Eventos.mudancas.collectAsState()

    var atualizar by remember { mutableIntStateOf(0) } // força releitura das preferências
    var chave by remember { mutableStateOf("") }
    var temChave by remember { mutableStateOf(false) }
    var modelos by remember { mutableStateOf(config.modelos) }
    var cartoes by remember { mutableStateOf(emptyList<Cartao>()) }
    var categorias by remember { mutableStateOf(emptyList<String>()) }
    var regras by remember { mutableStateOf(emptyList<RegraEstabelecimento>()) }
    var pendentes by remember { mutableIntStateOf(0) }
    var novaCategoria by remember { mutableStateOf("") }
    var editandoCartao by remember { mutableStateOf<Cartao?>(null) }
    var verMemoria by remember { mutableStateOf(false) }
    var confirmarRestaurar by remember { mutableStateOf<Uri?>(null) }
    var progressoDownload by remember { mutableStateOf<Int?>(null) }
    var verificando by remember { mutableStateOf(false) }

    LaunchedEffect(mud, atualizar) {
        withContext(Dispatchers.IO) {
            temChave = config.chaveGemini.isNotBlank()
            cartoes = db.cartoes(); categorias = db.categorias(); regras = db.regras(); pendentes = db.pendentes().size
        }
    }
    val leituraAtiva = remember(atualizar, mud) { NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName) }
    val monitorados = remember(atualizar) { config.appsMonitorados }
    val vistos = remember(atualizar, mud) {
        (config.appsVistos.map { it.substringBefore("|") to it.substringAfter("|") } + (Configuracoes.PACOTE_INTER to "Inter"))
            .distinctBy { it.first }.sortedBy { it.second.lowercase() }
    }

    val criarBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            config.uriBackup = uri.toString()
            escopo.launch {
                withContext(Dispatchers.IO) { Backup.automatico(ctx) }
                Toast.makeText(ctx, config.erroBackup?.let { "Erro no backup: $it" } ?: "Backup feito ✔", Toast.LENGTH_LONG).show()
                atualizar++
            }
        }
    }
    val abrirBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> confirmarRestaurar = uri }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { Text("Ajustes", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold) }

        if (acomp) item { SecaoOrigemDados() }

        // ---------- Atualizações ----------
        item {
            val disponivel = remember(atualizar, mud) { config.versaoDisponivel }
            Secao("Atualizações") {
                Text("Versão instalada: ${BuildConfig.VERSION_NAME}")
                if (Atualizador.repositorio.isBlank()) {
                    Text("Esta é uma versão de teste, sem ligação com o GitHub.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else if (disponivel != null) {
                    Text("🚀 Nova versão $disponivel disponível", fontWeight = FontWeight.SemiBold)
                    config.notasVersao?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    if (progressoDownload != null) {
                        LinearProgressIndicator(progress = { (progressoDownload ?: 0) / 100f }, modifier = Modifier.fillMaxWidth())
                    } else {
                        Button(onClick = {
                            if (!Atualizador.podeInstalar(ctx)) {
                                Toast.makeText(ctx, "Permita instalar apps desta fonte e toque em Atualizar de novo", Toast.LENGTH_LONG).show()
                                Atualizador.pedirPermissaoInstalar(ctx)
                            } else {
                                progressoDownload = 0
                                escopo.launch {
                                    try {
                                        withContext(Dispatchers.IO) { Atualizador.baixarEInstalar(ctx) { p -> progressoDownload = p } }
                                    } catch (e: Exception) {
                                        Toast.makeText(ctx, "Falha ao baixar: ${e.message}", Toast.LENGTH_LONG).show()
                                    }
                                    progressoDownload = null
                                }
                            }
                        }, Modifier.fillMaxWidth()) { Text("Atualizar para $disponivel") }
                    }
                } else {
                    OutlinedButton(enabled = !verificando, onClick = {
                        verificando = true
                        escopo.launch {
                            val v = withContext(Dispatchers.IO) { runCatching { Atualizador.verificar(ctx, avisar = false) }.getOrNull() }
                            verificando = false
                            if (v == null) Toast.makeText(ctx, "Você já está na versão mais nova", Toast.LENGTH_SHORT).show()
                            atualizar++
                        }
                    }) { Text(if (verificando) "Verificando…" else "Verificar agora") }
                }
            }
        }

        // ---------- IA ----------
        item {
            Secao("Inteligência artificial (Gemini)") {
                Text(if (temChave) "✔ Chave cadastrada (guardada criptografada no celular)" else "⚠️ Nenhuma chave cadastrada",
                    color = if (temChave) VERDE else VERMELHO)
                OutlinedTextField(chave, { chave = it }, label = { Text(if (temChave) "Trocar chave" else "Chave da API") },
                    singleLine = true, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(enabled = chave.isNotBlank(), onClick = {
                        config.chaveGemini = chave; chave = ""; atualizar++
                        Agendador.processarNotificacoes(ctx)
                        Toast.makeText(ctx, "Chave salva", Toast.LENGTH_SHORT).show()
                    }) { Text("Salvar chave") }
                    TextButton(onClick = {
                        ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://aistudio.google.com/apikey")))
                    }) { Text("Gerar chave") }
                }
                OutlinedTextField(modelos, { modelos = it }, label = { Text("Modelos (em ordem de preferência)") },
                    modifier = Modifier.fillMaxWidth())
                if (modelos != config.modelos) TextButton(onClick = { config.modelos = modelos }) { Text("Salvar modelos") }
            }
        }

        if (!acomp) {
        // ---------- Notificações ----------
        item {
            Secao("Leitura das notificações do banco") {
                Text(if (leituraAtiva) "✔ Leitura de notificações ativada" else "⚠️ Leitura de notificações desativada",
                    color = if (leituraAtiva) VERDE else VERMELHO)
                OutlinedButton(onClick = {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }, Modifier.fillMaxWidth()) { Text(if (leituraAtiva) "Abrir configuração do Android" else "Permitir leitura de notificações") }
                Text("Apps lidos (os outros são ignorados):", style = MaterialTheme.typography.labelLarge)
                vistos.forEach { (pacote, nome) ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        config.appsMonitorados = if (pacote in monitorados) monitorados - pacote else monitorados + pacote
                        atualizar++
                    }) {
                        Checkbox(pacote in monitorados, null)
                        Column {
                            Text(nome)
                            Text(pacote, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Text("Outros apps aparecem aqui depois que mandarem alguma notificação.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (pendentes > 0) {
                    Text("$pendentes notificação(ões) esperando a IA (sem internet ou sem chave).")
                    TextButton(onClick = { Agendador.processarNotificacoes(ctx) }) { Text("Tentar agora") }
                }
            }
        }

        // ---------- Cartões ----------
        item {
            Secao("Cartões") {
                cartoes.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { editandoCartao = k }) {
                        Column(Modifier.weight(1f)) {
                            Text(k.nome, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (k.diaFechamento == 0) "⚠️ Fechamento não configurado"
                                else "Fecha dia ${k.diaFechamento} · vence dia ${k.diaVencimento}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        Text("Editar", color = MaterialTheme.colorScheme.primary)
                    }
                    HorizontalDivider()
                }
                TextButton(onClick = { editandoCartao = Cartao(0, "", "Inter", 0, 0) }) { Text("+ Adicionar cartão") }
            }
        }

        item { SecaoLimites() }

        // ---------- Categorias ----------
        item {
            Secao("Categorias") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(categorias) { c ->
                        InputChip(selected = false, onClick = {}, label = { Text(c) },
                            trailingIcon = { Text("✕", Modifier.clickable { escopo.launch(Dispatchers.IO) { db.removerCategoria(c) } }) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(novaCategoria, { novaCategoria = it }, label = { Text("Nova categoria") }, singleLine = true, modifier = Modifier.weight(1f))
                    Button(enabled = novaCategoria.isNotBlank(), onClick = {
                        val n = novaCategoria; novaCategoria = ""
                        escopo.launch(Dispatchers.IO) { db.adicionarCategoria(n) }
                    }) { Text("Adicionar") }
                }
            }
        }

        // ---------- Memória ----------
        item {
            Secao("Memória de estabelecimentos") {
                Text("${regras.size} estabelecimentos aprendidos. Quando uma compra de um deles chega, a categoria é aplicada sozinha.")
                OutlinedButton(onClick = { verMemoria = true }, Modifier.fillMaxWidth()) { Text("Ver e editar") }
            }
        }

        // ---------- Backup ----------
        item {
            val ultimo = remember(atualizar) { config.ultimoBackup }
            val erroB = remember(atualizar) { config.erroBackup }
            val uri = remember(atualizar) { config.uriBackup }
            Secao("Backup") {
                Text("O app salva uma cópia de tudo uma vez por dia no arquivo que você escolher. Escolha uma pasta do Google Drive para não perder nada se trocar de celular.",
                    style = MaterialTheme.typography.bodySmall)
                if (uri == null) {
                    Text("⚠️ Backup automático desligado", color = VERMELHO)
                } else {
                    Text(if (ultimo > 0) "Último backup: ${SimpleDateFormat("dd/MM/yyyy HH:mm", BR).format(Date(ultimo))}" else "Ainda sem backup")
                    erroB?.let { Text("Erro no último backup: $it", color = VERMELHO, style = MaterialTheme.typography.bodySmall) }
                }
                Button(onClick = { criarBackup.launch("controle-cartoes-backup.json") }, Modifier.fillMaxWidth()) {
                    Text(if (uri == null) "Escolher onde salvar o backup" else "Trocar local do backup")
                }
                if (uri != null) {
                    OutlinedButton(onClick = {
                        escopo.launch {
                            withContext(Dispatchers.IO) { Backup.automatico(ctx) }
                            Toast.makeText(ctx, config.erroBackup?.let { "Erro: $it" } ?: "Backup feito ✔", Toast.LENGTH_SHORT).show()
                            atualizar++
                        }
                    }, Modifier.fillMaxWidth()) { Text("Fazer backup agora") }
                }
                OutlinedButton(onClick = { abrirBackup.launch(arrayOf("application/json", "application/octet-stream", "*/*")) }, Modifier.fillMaxWidth()) {
                    Text("Restaurar de um backup")
                }
            }
        }

        item { SecaoCompartilharAcompanhamento(temBackup = config.uriBackup != null) }
        }

        item { SecaoModo(modo, onTrocarModo) }

        // ---------- Aparência ----------
        item {
            Secao("Aparência") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("sistema" to "Automático", "claro" to "☀️ Claro", "escuro" to "🌙 Escuro").forEach { (v, r) ->
                        FilterChip(tema == v, { onTema(v) }, label = { Text(r) })
                    }
                }
            }
        }
    }

    // ---------- diálogos ----------
    editandoCartao?.let { k -> DialogoCartao(k, podeExcluir = k.id != 0L && cartoes.size > 1, onFechar = { editandoCartao = null }) }
    if (verMemoria) DialogoMemoria(regras, categorias) { verMemoria = false }
    confirmarRestaurar?.let { u ->
        AlertDialog(
            onDismissRequest = { confirmarRestaurar = null },
            title = { Text("Restaurar backup?") },
            text = { Text("Tudo o que está no app agora será substituído pelo conteúdo do backup. Isso não pode ser desfeito.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmarRestaurar = null
                    escopo.launch {
                        val msg = withContext(Dispatchers.IO) {
                            runCatching { "${Backup.restaurar(ctx, u)} movimentações restauradas" }.getOrElse { "Erro: ${it.message}" }
                        }
                        Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
                    }
                }) { Text("Restaurar") }
            },
            dismissButton = { TextButton(onClick = { confirmarRestaurar = null }) { Text("Cancelar") } },
        )
    }
}

@Composable
private fun DialogoCartao(k: Cartao, podeExcluir: Boolean, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    var nome by remember { mutableStateOf(k.nome) }
    var banco by remember { mutableStateOf(k.banco) }
    var fech by remember { mutableStateOf(if (k.diaFechamento > 0) k.diaFechamento.toString() else "") }
    var venc by remember { mutableStateOf(if (k.diaVencimento > 0) k.diaVencimento.toString() else "") }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (k.id == 0L) "Novo cartão" else "Editar cartão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nome, { nome = it }, label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(banco, { banco = it }, label = { Text("Banco") }, singleLine = true)
                OutlinedTextField(fech, { fech = it.filter(Char::isDigit).take(2) }, label = { Text("Dia do fechamento") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(venc, { venc = it.filter(Char::isDigit).take(2) }, label = { Text("Dia do vencimento") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("No app do Inter: Cartões → Fatura mostra a data de fechamento e de vencimento. Compras feitas no dia do fechamento já entram na fatura seguinte.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (podeExcluir) TextButton(onClick = { escopo.launch(Dispatchers.IO) { db.excluirCartao(k.id) }; onFechar() }) {
                    Text("🗑️ Excluir cartão", color = VERMELHO)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val f = fech.toIntOrNull()?.coerceIn(1, 31) ?: 0
                val v = venc.toIntOrNull()?.coerceIn(1, 31) ?: 0
                val novo = k.copy(nome = nome.ifBlank { "Cartão" }, banco = banco.ifBlank { "Inter" }, diaFechamento = f, diaVencimento = v)
                escopo.launch(Dispatchers.IO) {
                    val id = db.salvarCartao(novo)
                    db.recalcularFaturas(novo.copy(id = id))
                }
                onFechar()
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}

@Composable
private fun DialogoMemoria(regras: List<RegraEstabelecimento>, categorias: List<String>, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    var busca by remember { mutableStateOf("") }
    var editando by remember { mutableStateOf<RegraEstabelecimento?>(null) }
    val filtradas = regras.filter {
        busca.isBlank() || it.exemplo.contains(busca, true) || it.categoria.contains(busca, true) || (it.nomeAmigavel?.contains(busca, true) == true)
    }

    val e = editando
    if (e != null) {
        var cat by remember(e) { mutableStateOf(e.categoria) }
        var nome by remember(e) { mutableStateOf(e.nomeAmigavel ?: "") }
        AlertDialog(
            onDismissRequest = { editando = null },
            title = { Text(e.exemplo) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Chave: ${e.chave}", style = MaterialTheme.typography.labelSmall)
                    CampoCategoria(cat, categorias, { cat = it })
                    OutlinedTextField(nome, { nome = it }, label = { Text("Nome amigável (opcional)") }, singleLine = true)
                    TextButton(onClick = { escopo.launch(Dispatchers.IO) { db.excluirRegra(e.chave) }; editando = null }) {
                        Text("🗑️ Esquecer este estabelecimento", color = VERMELHO)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    escopo.launch(Dispatchers.IO) {
                        db.salvarRegra(e.copy(categoria = cat.ifBlank { e.categoria }, nomeAmigavel = nome))
                        db.adicionarCategoria(cat)
                    }
                    editando = null
                }) { Text("Salvar") }
            },
            dismissButton = { TextButton(onClick = { editando = null }) { Text("Cancelar") } },
        )
        return
    }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text("Memória (${regras.size})") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(busca, { busca = it }, label = { Text("Buscar") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(filtradas, key = { it.chave }) { r ->
                        Column(Modifier.fillMaxWidth().clickable { editando = r }.padding(vertical = 8.dp)) {
                            Text(r.exemplo, fontWeight = FontWeight.SemiBold)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Etiqueta(r.categoria, corCategoria(r.categoria))
                                r.nomeAmigavel?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onFechar) { Text("Fechar") } },
    )
}
