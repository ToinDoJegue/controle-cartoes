package com.controlecartoes.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.Normalizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

private data class ResumoCartao(val cartao: Cartao, val fatura: YearMonth, val total: Double, val qtd: Int)

// Fundos sólidos e sóbrios; cada cartão fica sempre com o mesmo (pelo id).
private val FundosCartao = listOf(Color(0xFF1C1F23), Color(0xFF0F766E), Color(0xFF334155), Color(0xFF3D3935))

@Composable
fun CartoesTela(modifier: Modifier, somenteLeitura: Boolean = false) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val mud by Eventos.mudancas.collectAsState()
    var resumos by remember { mutableStateOf(emptyList<ResumoCartao>()) }
    var temTransacoes by remember { mutableStateOf(emptySet<Long>()) }
    var editando by remember { mutableStateOf<Cartao?>(null) }

    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) {
            val hoje = LocalDate.now()
            val cartoes = db.cartoes()
            resumos = cartoes.map { k ->
                val fatura = Normalizador.faturaDe(hoje, k)
                val tx = db.porFatura(k.id, fatura)
                ResumoCartao(k, fatura, tx.sumOf { it.valor }, tx.size)
            }
            temTransacoes = db.todas().mapNotNull { it.cartaoId }.toSet()
        }
    }

    LazyColumn(modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Cartões", style = MaterialTheme.typography.headlineSmall)
                if (!somenteLeitura) {
                    Text("Cada cartão tem a sua fatura. Cartões ocultos não aparecem para quem acompanha.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (resumos.isEmpty()) {
            item { Vazio(Icones.Cartao, "Nenhum cartão por aqui.") }
        }
        items(resumos, key = { it.cartao.id }) { r ->
            val k = r.cartao
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CartaoVisual(r, if (somenteLeitura) null else ({ editando = k }))
                Row(Modifier.padding(horizontal = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (k.diaFechamento == 0) "Fechamento não configurado"
                        else "Fecha dia ${k.diaFechamento} · vence dia ${k.diaVencimento}",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (k.diaFechamento == 0) VERMELHO else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text("${r.qtd} lançamentos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (!somenteLeitura) {
            item {
                BotaoContorno(onClick = { editando = Cartao(0, "", "", 0, 0) }, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icones.Adicionar, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Adicionar cartão")
                }
            }
        }
    }

    editando?.let { k ->
        DialogoCartao(k, podeExcluir = k.id != 0L && resumos.size > 1, temTransacoes = k.id in temTransacoes, onFechar = { editando = null })
    }
}

/** Cartão com cara de cartão: fundo sólido, nome, final e total da fatura. */
@Composable
private fun CartaoVisual(r: ResumoCartao, onEditar: (() -> Unit)?) {
    val k = r.cartao
    val fundo = FundosCartao[(k.id % FundosCartao.size).toInt()]
    val tinta = Color.White
    val forma = RoundedCornerShape(20.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .background(fundo)
            .then(if (onEditar != null) Modifier.clickable(onClick = onEditar) else Modifier)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(k.nome.ifBlank { "Cartão" }, style = MaterialTheme.typography.titleMedium, color = tinta)
                if (k.banco.isNotBlank()) Text(k.banco, style = MaterialTheme.typography.bodySmall, color = tinta.copy(alpha = 0.65f))
            }
            if (k.oculto) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icones.Oculto, "Oculto", Modifier.size(16.dp), tint = tinta.copy(alpha = 0.8f))
                    Text("Oculto", style = MaterialTheme.typography.labelMedium, color = tinta.copy(alpha = 0.8f))
                }
            }
        }
        Text(
            "••••  " + (k.final?.takeIf { it.isNotBlank() } ?: "••••"),
            style = MaterialTheme.typography.titleMedium.copy(letterSpacing = 2.sp),
            color = tinta.copy(alpha = 0.9f),
        )
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "FATURA · " + nomeMes(r.fatura).uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
                    color = tinta.copy(alpha = 0.6f),
                )
                Text(moeda(r.total), style = MaterialTheme.typography.headlineSmall, color = tinta)
            }
            val borda = RoundedCornerShape(10.dp)
            Text(
                "Ver fatura",
                Modifier
                    .clip(borda)
                    .border(1.dp, tinta.copy(alpha = 0.35f), borda)
                    .clickable { Navegacao.destino.value = Destino(cartaoId = k.id, fatura = r.fatura) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                style = MaterialTheme.typography.labelLarge,
                color = tinta,
            )
        }
    }
}

@Composable
private fun DialogoCartao(k: Cartao, podeExcluir: Boolean, temTransacoes: Boolean, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    var nome by remember { mutableStateOf(k.nome) }
    var banco by remember { mutableStateOf(k.banco) }
    var fim by remember { mutableStateOf(k.final ?: "") }
    var fech by remember { mutableStateOf(if (k.diaFechamento > 0) k.diaFechamento.toString() else "") }
    var venc by remember { mutableStateOf(if (k.diaVencimento > 0) k.diaVencimento.toString() else "") }
    var oculto by remember { mutableStateOf(k.oculto) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (k.id == 0L) "Novo cartão" else "Editar cartão") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(nome, { nome = it }, label = { Text("Nome") }, singleLine = true)
                OutlinedTextField(banco, { banco = it }, label = { Text("Banco") }, singleLine = true)
                OutlinedTextField(fim, { fim = it.filter(Char::isDigit).take(4) }, label = { Text("Final (4 dígitos, opcional)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(fech, { fech = it.filter(Char::isDigit).take(2) }, label = { Text("Dia do fechamento") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(venc, { venc = it.filter(Char::isDigit).take(2) }, label = { Text("Dia do vencimento") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                Text("No app do banco: Cartões, Fatura mostra a data de fechamento e de vencimento. Compras feitas no dia do fechamento já entram na fatura seguinte. O final ajuda a achar o cartão certo nas notificações.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Ocultar de quem acompanha")
                        Text("O cartão, as compras e os valores dele não são enviados para o celular que acompanha.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(oculto, { oculto = it })
                }
                if (podeExcluir) AcaoTexto(Icones.Excluir, "Excluir cartão", {
                    if (temTransacoes) {
                        Toast.makeText(ctx, "Este cartão tem compras. Exclua ou mova as compras antes de excluir o cartão.", Toast.LENGTH_LONG).show()
                    } else {
                        escopo.launch(Dispatchers.IO) { db.excluirCartao(k.id) }
                        onFechar()
                    }
                }, cor = VERMELHO)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val f = fech.toIntOrNull()?.coerceIn(1, 31) ?: 0
                val v = venc.toIntOrNull()?.coerceIn(1, 31) ?: 0
                val novo = k.copy(
                    nome = nome.ifBlank { "Cartão" }, banco = banco.ifBlank { "Inter" },
                    diaFechamento = f, diaVencimento = v,
                    final = fim.takeIf { it.length == 4 }, oculto = oculto,
                )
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
