@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.alertas.Limites
import com.controlecartoes.app.alertas.UsoLimite
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.Limite
import com.controlecartoes.app.dados.Normalizador
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.YearMonth

val LARANJA = Color(0xFFF59E0B)

fun corNivel(nivel: Int): Color = when (nivel) { 2 -> VERMELHO; 1 -> LARANJA; else -> VERDE }

/** Barras de progresso dos limites do mês (Extrato). */
@Composable
fun CartaoLimites(usos: List<UsoLimite>, mes: YearMonth) {
    if (usos.isEmpty()) return
    Secao("🎯 Limites de ${nomeMes(mes)}") {
        usos.sortedByDescending { it.pct }.forEach { u ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(u.limite.categoria, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                    Text("${moeda(u.gasto)} de ${moeda(u.limite.valor)}", style = MaterialTheme.typography.bodySmall)
                }
                Box(Modifier.fillMaxWidth().height(10.dp).background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))) {
                    Box(Modifier.fillMaxWidth((u.pct / 100f).coerceIn(0.01f, 1f)).fillMaxHeight()
                        .background(corNivel(u.nivel), RoundedCornerShape(5.dp)))
                }
                Text(
                    when (u.nivel) {
                        2 -> "Passou ${moeda(-u.restante)} do limite (${u.pct}%)"
                        1 -> "Perto do limite: ${u.pct}% · restam ${moeda(u.restante)}"
                        else -> "${u.pct}% usado · restam ${moeda(u.restante)}"
                    },
                    style = MaterialTheme.typography.labelSmall, color = corNivel(u.nivel),
                )
            }
        }
    }
}

/** Ajustes → limites por categoria (celular principal). */
@Composable
fun SecaoLimites() {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    val mud by Eventos.mudancas.collectAsState()
    var limites by remember { mutableStateOf(emptyList<Limite>()) }
    var usos by remember { mutableStateOf(emptyList<UsoLimite>()) }
    var categorias by remember { mutableStateOf(emptyList<String>()) }
    var editando by remember { mutableStateOf<Limite?>(null) }

    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) {
            limites = db.limites(); categorias = db.categorias()
            usos = Limites.calcular(db.todas(), limites, YearMonth.now())
        }
    }

    Secao("🎯 Limites de gastos por mês") {
        Text("Defina quanto querem gastar por mês em cada categoria. O app avisa quando chegar perto e quando passar do limite.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        limites.forEach { l ->
            val u = usos.firstOrNull { it.limite.categoria == l.categoria }
            Row(Modifier.fillMaxWidth().clickable { editando = l }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(l.categoria, fontWeight = FontWeight.SemiBold)
                    Text("${moeda(l.valor)} por mês · avisa em ${l.avisoPct}%", style = MaterialTheme.typography.bodySmall)
                }
                if (u != null) Text("${u.pct}%", color = corNivel(u.nivel), fontWeight = FontWeight.Bold)
            }
        }
        TextButton(onClick = { editando = Limite("", 0.0, 80) }) { Text("+ Adicionar limite") }
    }

    editando?.let { l ->
        DialogoLimite(l, categorias, limites,
            onSalvar = { novo ->
                escopo.launch(Dispatchers.IO) {
                    if (l.categoria.isNotBlank() && l.categoria != novo.categoria) db.excluirLimite(l.categoria)
                    db.salvarLimite(novo)
                }
                editando = null
            },
            onExcluir = if (l.categoria.isBlank()) null else ({ escopo.launch(Dispatchers.IO) { db.excluirLimite(l.categoria) }; editando = null }),
            onFechar = { editando = null })
    }
}

@Composable
private fun DialogoLimite(
    l: Limite, categorias: List<String>, existentes: List<Limite>,
    onSalvar: (Limite) -> Unit, onExcluir: (() -> Unit)?, onFechar: () -> Unit,
) {
    val ctx = LocalContext.current
    var categoria by remember { mutableStateOf(l.categoria) }
    var valor by remember { mutableStateOf(if (l.valor > 0) "%.2f".format(l.valor).replace('.', ',') else "") }
    var aviso by remember { mutableStateOf(l.avisoPct) }
    AlertDialog(
        onDismissRequest = onFechar,
        title = { Text(if (l.categoria.isBlank()) "Novo limite" else "Limite de ${l.categoria}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                CampoCategoria(categoria, categorias.filter { c -> c == l.categoria || existentes.none { it.categoria == c } }, { categoria = it })
                OutlinedTextField(valor, { valor = it }, label = { Text("Limite por mês (R$)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth())
                Text("Avisar quando chegar em:", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(70, 80, 90).forEach { p -> FilterChip(aviso == p, { aviso = p }, label = { Text("$p%") }) }
                }
                Text("Você também recebe um aviso se passar de 100%.", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (onExcluir != null) TextButton(onClick = onExcluir) { Text("🗑️ Remover limite", color = VERMELHO) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val v = Normalizador.valor(valor)
                if (categoria.isBlank() || v == null || v <= 0) {
                    Toast.makeText(ctx, "Escolha a categoria e o valor", Toast.LENGTH_SHORT).show()
                } else onSalvar(Limite(categoria.trim(), v, aviso))
            }) { Text("Salvar") }
        },
        dismissButton = { TextButton(onClick = onFechar) { Text("Cancelar") } },
    )
}
