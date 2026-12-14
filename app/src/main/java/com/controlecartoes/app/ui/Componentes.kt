package com.controlecartoes.app.ui

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.controlecartoes.app.dados.Fontes
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import java.time.LocalDate

fun escolherData(ctx: Context, atual: LocalDate, onEscolher: (LocalDate) -> Unit) {
    DatePickerDialog(ctx, { _, a, m, d -> onEscolher(LocalDate.of(a, m + 1, d)) }, atual.year, atual.monthValue - 1, atual.dayOfMonth).show()
}

@Composable
fun Secao(titulo: String?, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(1.dp),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (titulo != null) Text(titulo, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            conteudo()
        }
    }
}

@Composable
fun Etiqueta(texto: String, cor: androidx.compose.ui.graphics.Color) {
    Text(
        texto,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        color = cor,
        modifier = Modifier
            .background(cor.copy(alpha = 0.14f), RoundedCornerShape(50))
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun TransacaoLinha(t: Transacao, nomeAmigavel: String?, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier.size(36.dp).background(corCategoria(t.categoria).copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(Fontes.icone(t.fonte), fontSize = 16.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(t.estabelecimento, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodyMedium)
            if (!nomeAmigavel.isNullOrBlank()) {
                Text(nomeAmigavel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Etiqueta(t.categoria, corCategoria(t.categoria))
                if (t.tipo != Tipos.CARTAO) Etiqueta(Tipos.rotulo(t.tipo), MaterialTheme.colorScheme.secondary)
                if (t.parcelaAtual != null && t.parcelaTotal != null) Etiqueta("${t.parcelaAtual}/${t.parcelaTotal}", MaterialTheme.colorScheme.secondary)
                if (t.revisar) Etiqueta("a revisar", MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                (if (t.entrada) "+ " else "− ") + moeda(kotlin.math.abs(t.valor)),
                fontWeight = FontWeight.Bold,
                color = if (t.entrada) VERDE else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (t.hora != null) Text(t.hora, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Campo de categoria: escolhe da lista ou digita uma nova. */
@Composable
fun CampoCategoria(valor: String, categorias: List<String>, onMudar: (String) -> Unit, modifier: Modifier = Modifier) {
    var aberto by remember { mutableStateOf(false) }
    Box(modifier) {
        OutlinedTextField(
            value = valor,
            onValueChange = onMudar,
            label = { Text("Categoria") },
            singleLine = true,
            trailingIcon = { TextButton(onClick = { aberto = true }) { Text("▾", fontSize = 18.sp) } },
            modifier = Modifier.fillMaxWidth(),
        )
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            categorias.forEach { c ->
                DropdownMenuItem(
                    text = { Text(c) },
                    leadingIcon = { Box(Modifier.size(10.dp).background(corCategoria(c), CircleShape)) },
                    onClick = { onMudar(c); aberto = false },
                )
            }
        }
    }
}

/** Seletor compacto de categoria (chip que abre um menu). */
@Composable
fun ChipCategoria(valor: String, categorias: List<String>, onMudar: (String) -> Unit) {
    var aberto by remember { mutableStateOf(false) }
    Box {
        Text(
            "$valor ▾",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = corCategoria(valor),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .background(corCategoria(valor).copy(alpha = 0.14f), RoundedCornerShape(50))
                .clickable { aberto = true }
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
        DropdownMenu(expanded = aberto, onDismissRequest = { aberto = false }) {
            categorias.forEach { c ->
                DropdownMenuItem(text = { Text(c) }, onClick = { onMudar(c); aberto = false })
            }
        }
    }
}

@Composable
fun DialogoAplicarOutras(qtd: Int, nome: String, categoria: String, onSim: () -> Unit, onNao: () -> Unit) {
    AlertDialog(
        onDismissRequest = onNao,
        title = { Text("Aplicar às outras compras?") },
        text = {
            Text("Existem mais $qtd compra(s) de \"$nome\" com outra categoria ou para revisar. Quer colocar todas como \"$categoria\"?\n\nDaqui em diante, novas compras desse estabelecimento já entram como \"$categoria\".")
        },
        confirmButton = { TextButton(onClick = onSim) { Text("Aplicar a todas") } },
        dismissButton = { TextButton(onClick = onNao) { Text("Só esta") } },
    )
}
