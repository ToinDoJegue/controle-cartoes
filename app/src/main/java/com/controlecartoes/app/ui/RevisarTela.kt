@file:OptIn(ExperimentalMaterial3Api::class)

package com.controlecartoes.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Memoria
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs

/** Compras de estabelecimentos que o app ainda não conhece: você escolhe a categoria e ele aprende. */
@Composable
fun RevisarTela(modifier: Modifier) {
    val ctx = LocalContext.current
    val db = remember { BancoDados.get(ctx) }
    val escopo = rememberCoroutineScope()
    val mud by Eventos.mudancas.collectAsState()

    var lista by remember { mutableStateOf(emptyList<Transacao>()) }
    var categorias by remember { mutableStateOf(emptyList<String>()) }
    var editando by remember { mutableStateOf<Transacao?>(null) }
    var aplicar by remember { mutableStateOf<Triple<List<Long>, String, String>?>(null) }

    LaunchedEffect(mud) {
        withContext(Dispatchers.IO) { lista = db.paraRevisar(); categorias = db.categorias() }
    }

    fun escolher(t: Transacao, cat: String) {
        escopo.launch {
            val outras = withContext(Dispatchers.IO) {
                db.atualizar(t.copy(categoria = cat, revisar = false))
                Memoria.aprender(db, t.estabelecimento, cat, null).filter { it.id != t.id }.map { it.id }
            }
            if (outras.isNotEmpty()) aplicar = Triple(outras, t.estabelecimento, cat)
        }
    }

    LazyColumn(
        modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Para revisar", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Estabelecimentos que o app ainda não conhece. Escolha a categoria uma vez e, daqui em diante, ele reconhece sozinho.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (lista.isEmpty()) {
            item { Vazio(Icones.Check, "Tudo revisado.") }
        }
        items(lista, key = { it.id }) { t ->
            Secao(null) {
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(t.estabelecimento, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${dataCurta(t.data)} · ${Fontes.rotulo(t.fonte)} · ${Tipos.rotulo(t.tipo)}" +
                                (if (t.parcelaAtual != null && t.parcelaTotal != null) " · ${t.parcelaAtual}/${t.parcelaTotal}" else ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text((if (t.entrada) "+ " else "− ") + moeda(abs(t.valor)), fontWeight = FontWeight.SemiBold,
                        color = if (t.entrada) VERDE else MaterialTheme.colorScheme.onSurface)
                }
                t.textoOriginal?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                Text("Sugestão da IA: ${t.categoria}", style = MaterialTheme.typography.labelMedium)
                val ordenadas = listOf(t.categoria) + categorias.filter { it != t.categoria }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ordenadas) { c -> FilterChip(c == t.categoria, { escolher(t, c) }, label = { Text(c) }) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    Botao(onClick = { escolher(t, t.categoria) }, modifier = Modifier.weight(1f)) {
                        androidx.compose.material3.Icon(Icones.Check, null, Modifier.size(18.dp))
                        androidx.compose.foundation.layout.Spacer(Modifier.width(8.dp))
                        Text("Confirmar \"${t.categoria}\"", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    BotaoContorno(onClick = { editando = t }) { Text("Editar") }
                }
            }
        }
    }

    aplicar?.let { (ids, nome, cat) ->
        DialogoAplicarOutras(ids.size, nome, cat,
            onSim = { escopo.launch(Dispatchers.IO) { db.definirCategoria(ids, cat) }; aplicar = null },
            onNao = { aplicar = null })
    }
    if (editando != null) EditarDialogo(editando) { editando = null }
}
