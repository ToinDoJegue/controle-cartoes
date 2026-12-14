@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Cartao
import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Normalizador
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Criar (original = null) ou editar uma movimentação. */
@Composable
fun EditarDialogo(original: Transacao?, onFechar: () -> Unit) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()

    var categorias by remember { mutableStateOf(emptyList<String>()) }
    var cartoes by remember { mutableStateOf(emptyList<Cartao>()) }
    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) { categorias = db.categorias(); cartoes = db.cartoes() }
    }

    var estab by remember { mutableStateOf(original?.estabelecimento ?: "") }
    var valorTxt by remember { mutableStateOf(original?.let { "%.2f".format(abs(it.valor)).replace('.', ',') } ?: "") }
    var entrada by remember { mutableStateOf(original?.entrada ?: false) }
    var tipo by remember { mutableStateOf(original?.tipo ?: Tipos.CARTAO) }
    var categoria by remember { mutableStateOf(original?.categoria ?: "") }
    var data by remember { mutableStateOf(original?.data ?: LocalDate.now()) }
    var banco by remember { mutableStateOf(original?.banco ?: "Inter") }
    var cartaoId by remember { mutableStateOf(original?.cartaoId) }
    var parcAtual by remember { mutableStateOf(original?.parcelaAtual?.toString() ?: "") }
    var parcTotal by remember { mutableStateOf(original?.parcelaTotal?.toString() ?: "") }
    var fatura by remember { mutableStateOf(original?.fatura) }
    var faturaManual by remember { mutableStateOf(original?.fonte in listOf(Fontes.PDF, Fontes.PRINT, Fontes.CSV)) }
    var nomeAmigavel by remember { mutableStateOf("") }
    var nomeInicial by remember { mutableStateOf("") }
    var confirmarExclusao by remember { mutableStateOf(false) }
    var aplicarOutras by remember { mutableStateOf<Pair<List<Long>, String>?>(null) }

    LaunchedEffect(estab) {
        val r = withContext(Dispatchers.IO) { Memoria.buscar(db, estab) }
        if (nomeAmigavel.isBlank()) { nomeAmigavel = r?.nomeAmigavel ?: ""; nomeInicial = nomeAmigavel }
        if (original == null && categoria.isBlank() && r != null) categoria = r.categoria
    }

    val cartaoSel = cartoes.firstOrNull { it.id == cartaoId } ?: cartoes.firstOrNull()
    // fatura automática pela data, a não ser que tenha vindo de uma fatura importada
    LaunchedEffect(data, cartaoSel, tipo) {
        if (tipo == Tipos.CARTAO && cartaoSel != null && (!faturaManual || fatura == null)) {
            fatura = Normalizador.faturaDe(data, cartaoSel)
        }
    }

    if (aplicarOutras != null) {
        val (ids, cat) = aplicarOutras!!
        DialogoAplicarOutras(ids.size, estab, cat,
            onSim = { escopo.launch(Dispatchers.IO) { db.definirCategoria(ids, cat) }; aplicarOutras = null; onFechar() },
            onNao = { aplicarOutras = null; onFechar() })
        return
    }

    if (confirmarExclusao && original != null) {
        AlertDialog(
            onDismissRequest = { confirmarExclusao = false },
            title = { Text("Excluir movimentação?") },
            text = { Text("\"${original.estabelecimento}\" — ${moeda(abs(original.valor))}") },
            confirmButton = {
                TextButton(onClick = { escopo.launch(Dispatchers.IO) { db.excluir(original.id) }; onFechar() }) { Text("Excluir") }
            },
            dismissButton = { TextButton(onClick = { confirmarExclusao = false }) { Text("Cancelar") } },
        )
        return
    }

    fun salvar() {
        val v = Normalizador.valor(valorTxt)?.let { abs(it) }
        if (estab.isBlank() || v == null || v == 0.0) {
            Toast.makeText(ctx, "Preencha o estabelecimento e o valor", Toast.LENGTH_SHORT).show()
            return
        }
        val cat = categoria.trim().ifBlank { if (entrada) "Receita" else "Geral" }
        val ehCartao = tipo == Tipos.CARTAO
        val t = Transacao(
            id = original?.id ?: 0,
            data = data,
            hora = original?.hora,
            banco = banco.ifBlank { "Inter" },
            cartaoId = if (ehCartao) cartaoSel?.id else null,
            estabelecimento = estab.trim(),
            valor = if (entrada) -v else v,
            categoria = cat,
            tipo = tipo,
            fonte = original?.fonte ?: Fontes.MANUAL,
            parcelaAtual = if (ehCartao) parcAtual.toIntOrNull() else null,
            parcelaTotal = if (ehCartao) parcTotal.toIntOrNull() else null,
            fatura = if (ehCartao) fatura else null,
            revisar = false,
            textoOriginal = original?.textoOriginal,
        )
        val categoriaMudou = original == null || original.categoria != cat || original.revisar ||
            nomeAmigavel.trim() != nomeInicial.trim()
        escopo.launch {
            val outras = withContext(Dispatchers.IO) {
                if (t.id == 0L) db.inserir(t) else db.atualizar(t)
                if (categoriaMudou) Memoria.aprender(db, t.estabelecimento, cat, nomeAmigavel)
                    .filter { it.id != t.id }.map { it.id }
                else emptyList()
            }
            if (outras.isNotEmpty()) aplicarOutras = outras to cat else onFechar()
        }
    }

    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (original == null) "Nova movimentação" else "Editar movimentação") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(!entrada, { entrada = false }, label = { Text("🔴 Gasto") })
                    FilterChip(entrada, { entrada = true; if (categoria.isBlank() || categoria == "Geral") categoria = "Receita" }, label = { Text("🟢 Entrada") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Tipos.CARTAO, Tipos.PIX, Tipos.CONTA).forEach { tp ->
                        FilterChip(tipo == tp, { tipo = tp }, label = { Text(Tipos.rotulo(tp)) })
                    }
                }
                OutlinedTextField(estab, { estab = it }, label = { Text("Estabelecimento (como aparece na fatura)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(nomeAmigavel, { nomeAmigavel = it }, label = { Text("Nome amigável (opcional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    valorTxt, { valorTxt = it }, label = { Text("Valor (R$)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth(),
                )
                CampoCategoria(categoria, categorias, { categoria = it }, Modifier.fillMaxWidth())
                OutlinedButton(onClick = { escolherData(ctx, data) { data = it } }, modifier = Modifier.fillMaxWidth()) {
                    Text("Data: ${dataCurta(data)}")
                }
                OutlinedTextField(banco, { banco = it }, label = { Text("Banco") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (tipo == Tipos.CARTAO) {
                    if (cartoes.size > 1) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            cartoes.forEach { k -> FilterChip(cartaoSel?.id == k.id, { cartaoId = k.id }, label = { Text(k.nome) }) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(parcAtual, { parcAtual = it.filter(Char::isDigit) }, label = { Text("Parcela") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                        OutlinedTextField(parcTotal, { parcTotal = it.filter(Char::isDigit) }, label = { Text("de") }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Fatura:", modifier = Modifier.weight(1f))
                        TextButton(onClick = { fatura = (fatura ?: YearMonth.now()).minusMonths(1); faturaManual = true }) { Text("‹") }
                        Text(fatura?.let { nomeMes(it) } ?: "-", style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { fatura = (fatura ?: YearMonth.now()).plusMonths(1); faturaManual = true }) { Text("›") }
                    }
                }
                original?.textoOriginal?.let {
                    Text("Texto original:", style = MaterialTheme.typography.labelMedium)
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (original != null) {
                    Text("Lido por: ${Fontes.rotulo(original.fonte)}", style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { confirmarExclusao = true }) { Text("🗑️ Excluir", color = VERMELHO) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { salvar() }) { Text("Salvar") } },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}
