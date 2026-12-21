package com.controlecartoes.app.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.backup.Backup
import com.controlecartoes.app.ia.Configuracoes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

fun dataHora(ms: Long): String = SimpleDateFormat("dd/MM/yyyy 'às' HH:mm", BR).format(Date(ms))

/** Primeira abertura: o app é o principal ou só acompanha? */
@Composable
fun EscolherModoTela(onEscolher: (String) -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(64.dp).background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icones.Cartao, null, Modifier.size(30.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer) }
        Text("Controle de Cartões", style = MaterialTheme.typography.headlineSmall)
        Text("Como este celular vai usar o app?", textAlign = TextAlign.Center)
        Secao("Celular principal") {
            Text("Lê as notificações do banco, importa as faturas e organiza tudo. Use no celular de quem tem o cartão.",
                style = MaterialTheme.typography.bodyMedium)
            Botao(onClick = { onEscolher(Configuracoes.MODO_PRINCIPAL) }, Modifier.fillMaxWidth()) { Text("Este é o celular principal") }
        }
        Secao("Só acompanhar") {
            Text("Mostra os gastos, as faturas e os relatórios do celular principal, sem poder alterar nada. Ideal para a família acompanhar.",
                style = MaterialTheme.typography.bodyMedium)
            BotaoContorno(onClick = { onEscolher(Configuracoes.MODO_ACOMPANHAMENTO) }, Modifier.fillMaxWidth()) { Text("Quero só acompanhar") }
        }
        Text("Dá para trocar depois em Ajustes.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ajustes → origem dos dados (celular que acompanha). */
@Composable
fun SecaoOrigemDados() {
    val ctx = LocalContext.current
    val config = remember { Configuracoes(ctx) }
    val escopo = rememberCoroutineScope()
    var atualizar by remember { mutableIntStateOf(0) }
    var sincronizando by remember { mutableStateOf(false) }
    val uri = remember(atualizar) { config.uriEspelho }
    val geradoEm = remember(atualizar) { config.dadosGeradosEm }
    val erro = remember(atualizar) { config.erroSincronizacao }

    fun sincronizar() {
        sincronizando = true
        escopo.launch {
            val n = withContext(Dispatchers.IO) { Backup.sincronizarEspelho(ctx) }
            sincronizando = false
            atualizar++
            Toast.makeText(ctx, if (n != null) "Dados atualizados ($n movimentações)" else "Não deu para atualizar: ${config.erroSincronizacao}", Toast.LENGTH_LONG).show()
        }
    }

    val escolher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) {
            runCatching { ctx.contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            config.uriEspelho = u.toString()
            sincronizar()
        }
    }

    Secao("Dados do celular principal") {
        if (uri == null) {
            Text("Escolha o arquivo de dados que o celular principal compartilhou com você no Google Drive (controle-cartoes-compartilhado.json).",
                style = MaterialTheme.typography.bodyMedium)
            Text("Dica: no app do Google Drive, abra \"Compartilhados comigo\", toque no menu de três pontos do arquivo → \"Organizar\" → \"Adicionar atalho\" e coloque em \"Meu Drive\". Assim ele aparece na lista abaixo.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Text(if (geradoEm > 0) "Dados de ${dataHora(geradoEm)}" else "Ainda sem dados")
            erro?.let { Text("Erro na última atualização: $it", color = VERMELHO, style = MaterialTheme.typography.bodySmall) }
            Text("O app atualiza sozinho ao abrir e a cada hora.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Botao(enabled = !sincronizando, onClick = { sincronizar() }, modifier = Modifier.fillMaxWidth()) {
                ConteudoBotao(Icones.Atualizar, if (sincronizando) "Atualizando…" else "Atualizar agora")
            }
        }
        BotaoContorno(onClick = { escolher.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) }, Modifier.fillMaxWidth()) {
            Text(if (uri == null) "Escolher arquivo no Drive" else "Trocar arquivo")
        }
        Text("Também dá para receber o arquivo pelo WhatsApp: abra o arquivo recebido e escolha \"Controle de Cartões\".",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ajustes do celular principal → como deixar outra pessoa acompanhar. */
@Composable
fun SecaoCompartilharAcompanhamento() {
    val ctx = LocalContext.current
    val config = remember { Configuracoes(ctx) }
    val escopo = rememberCoroutineScope()
    var atualizar by remember { mutableIntStateOf(0) }
    val uriCompartilhado = remember(atualizar) { config.uriCompartilhado }
    val temBackup = remember(atualizar) { config.uriBackup != null }
    val erro = remember(atualizar) { config.erroCompartilhado }

    val criar = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            }
            config.uriCompartilhado = uri.toString()
            escopo.launch {
                withContext(Dispatchers.IO) { Backup.automaticoCompartilhado(ctx) }
                Toast.makeText(ctx, config.erroCompartilhado?.let { "Erro: $it" } ?: "Arquivo compartilhado salvo", Toast.LENGTH_LONG).show()
                atualizar++
            }
        }
    }

    Secao("Deixar alguém acompanhar") {
        Text("Outra pessoa pode instalar o app no celular dela, escolher \"Só acompanhar\" e ver os gastos e relatórios, sem poder alterar nada.",
            style = MaterialTheme.typography.bodyMedium)
        if (temBackup && uriCompartilhado == null) {
            Text("Atenção: você tem um backup completo, mas ainda não escolheu o arquivo compartilhado. Não compartilhe o arquivo de backup: ele contém os cartões ocultos. Crie o arquivo compartilhado abaixo.",
                style = MaterialTheme.typography.bodySmall, color = VERMELHO, fontWeight = FontWeight.SemiBold)
        }
        Text(
            "1. Toque em \"" + (if (uriCompartilhado == null) "Escolher onde salvar o arquivo compartilhado" else "Trocar local do arquivo compartilhado") + "\" e escolha uma pasta do Google Drive.\n" +
                "2. No app do Google Drive, compartilhe ESTE arquivo (controle-cartoes-compartilhado.json) com o e-mail dela, como Leitor.\n" +
                "3. No celular dela, escolha esse arquivo no app.\n\n" +
                "O arquivo é atualizado uns 2 minutos depois de cada compra nova e não leva os cartões marcados como ocultos. Não compartilhe o arquivo de backup completo: ele contém os cartões ocultos.",
            style = MaterialTheme.typography.bodySmall,
        )
        if (uriCompartilhado != null) {
            Text("Arquivo compartilhado definido", color = VERDE, style = MaterialTheme.typography.bodySmall)
            erro?.let { Text("Erro ao gravar: $it", color = VERMELHO, style = MaterialTheme.typography.bodySmall) }
        }
        Botao(onClick = { criar.launch("controle-cartoes-compartilhado.json") }, Modifier.fillMaxWidth()) {
            Text(if (uriCompartilhado == null) "Escolher onde salvar o arquivo compartilhado" else "Trocar local do arquivo compartilhado")
        }
        if (uriCompartilhado != null) {
            BotaoContorno(onClick = {
                escopo.launch {
                    withContext(Dispatchers.IO) { Backup.automaticoCompartilhado(ctx) }
                    Toast.makeText(ctx, config.erroCompartilhado?.let { "Erro: $it" } ?: "Arquivo atualizado", Toast.LENGTH_SHORT).show()
                    atualizar++
                }
            }, Modifier.fillMaxWidth()) { Text("Atualizar arquivo agora") }
        }
        Text("Manual:", fontWeight = FontWeight.SemiBold)
        BotaoContorno(onClick = {
            escopo.launch {
                val uri: Uri = withContext(Dispatchers.IO) { Backup.arquivoParaCompartilhar(ctx) }
                ctx.startActivity(Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("application/json").putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), "Enviar dados"))
            }
        }, Modifier.fillMaxWidth()) { Text("Enviar os dados agora (WhatsApp…)") }
        Text("O arquivo enviado não leva os cartões ocultos, mas tem as demais movimentações. Envie só para quem você confia.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Ajustes → trocar o modo do app (com aviso). */
@Composable
fun SecaoModo(modo: String, onTrocarModo: (String) -> Unit) {
    var confirmar by remember { mutableStateOf<String?>(null) }
    val acompanhamento = modo == Configuracoes.MODO_ACOMPANHAMENTO
    Secao("Modo do app") {
        Text(if (acompanhamento) "Este celular só acompanha os dados do celular principal." else "Este é o celular principal.")
        TextButton(onClick = { confirmar = if (acompanhamento) Configuracoes.MODO_PRINCIPAL else Configuracoes.MODO_ACOMPANHAMENTO }) {
            Text(if (acompanhamento) "Transformar em celular principal" else "Transformar em celular que só acompanha")
        }
    }
    confirmar?.let { novo ->
        AlertDialog(
            onDismissRequest = { confirmar = null },
            title = { Text("Trocar o modo?") },
            text = {
                Text(
                    if (novo == Configuracoes.MODO_ACOMPANHAMENTO)
                        "Este celular vai parar de ler notificações e importar faturas. Ao escolher o arquivo do celular principal, os dados daqui serão SUBSTITUÍDOS pelos dele. Faça um backup antes se quiser guardar."
                    else
                        "Este celular passa a ler as notificações e a importar faturas, e deixa de receber os dados do outro celular. Os dados que estão aqui agora continuam."
                )
            },
            confirmButton = { TextButton(onClick = { onTrocarModo(novo); confirmar = null }) { Text("Trocar") } },
            dismissButton = { TextButton(onClick = { confirmar = null }) { Text("Cancelar") } },
        )
    }
}

