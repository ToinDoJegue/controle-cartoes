package com.controlecartoes.app.ui

import android.app.DatePickerDialog
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.controlecartoes.app.dados.Tipos
import com.controlecartoes.app.dados.Transacao
import java.time.LocalDate

fun escolherData(ctx: Context, atual: LocalDate, onEscolher: (LocalDate) -> Unit) {
    DatePickerDialog(ctx, { _, a, m, d -> onEscolher(LocalDate.of(a, m + 1, d)) }, atual.year, atual.monthValue - 1, atual.dayOfMonth).show()
}

/** Seção: superfície plana com borda fina e título pequeno em caixa alta. */
@Composable
fun Secao(titulo: String?, modifier: Modifier = Modifier, conteudo: @Composable () -> Unit) {
    val forma = RoundedCornerShape(16.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .then(modifier)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, forma)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (titulo != null) Sobretitulo(titulo)
        conteudo()
    }
}

/** Título pequeno em caixa alta usado no topo de seções e grupos. */
@Composable
fun Sobretitulo(texto: String, modifier: Modifier = Modifier) {
    Text(
        texto.uppercase(),
        modifier,
        style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.8.sp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
fun Etiqueta(texto: String, cor: Color) {
    Text(
        texto,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
        color = cor,
        maxLines = 1,
        modifier = Modifier
            .background(cor.copy(alpha = 0.12f), RoundedCornerShape(6.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    )
}

/** Faixa de aviso discreta: superfície levemente tingida, ícone e texto. */
@Composable
fun Aviso(icone: ImageVector, cor: Color, modifier: Modifier = Modifier, conteudo: @Composable ColumnScope.() -> Unit) {
    val forma = RoundedCornerShape(14.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(forma)
            .then(modifier)
            .background(cor.copy(alpha = 0.07f))
            .border(1.dp, cor.copy(alpha = 0.22f), forma)
            .padding(14.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icone, null, Modifier.padding(top = 1.dp).size(20.dp), tint = cor)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp), content = conteudo)
    }
}

/** Estado vazio: um ícone e uma linha. */
@Composable
fun Vazio(icone: ImageVector, texto: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(icone, null, Modifier.size(28.dp), tint = MaterialTheme.colorScheme.outline)
        Text(texto, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
    }
}

/** Barra fina e arredondada. */
@Composable
fun BarraProgresso(fracao: Float, cor: Color, modifier: Modifier = Modifier, altura: androidx.compose.ui.unit.Dp = 6.dp) {
    Box(modifier.fillMaxWidth().height(altura).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(fracao.coerceIn(0.01f, 1f)).fillMaxHeight().clip(CircleShape).background(cor))
    }
}

/** Linha de status: ícone + texto, verde quando ok, vermelho quando não. */
@Composable
fun Estado(ok: Boolean, textoOk: String, textoErro: String, modifier: Modifier = Modifier) {
    val cor = if (ok) VERDE else VERMELHO
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(if (ok) Icones.Check else Icones.Alerta, null, Modifier.size(18.dp), tint = cor)
        Text(if (ok) textoOk else textoErro, color = cor, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Botao(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable RowScope.() -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        elevation = ButtonDefaults.buttonElevation(0.dp, 0.dp, 0.dp, 0.dp, 0.dp),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = conteudo,
    )
}

@Composable
fun BotaoContorno(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, conteudo: @Composable RowScope.() -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
        content = conteudo,
    )
}

@Composable
fun BotaoIcone(icone: ImageVector, descricao: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    IconButton(onClick = onClick, modifier = modifier) { Icon(icone, descricao, Modifier.size(22.dp)) }
}

/** Botão de texto com ícone à esquerda. */
@Composable
fun AcaoTexto(icone: ImageVector, texto: String, onClick: () -> Unit, modifier: Modifier = Modifier, cor: Color = Color.Unspecified) {
    TextButton(
        onClick = onClick,
        modifier = modifier,
        colors = if (cor == Color.Unspecified) ButtonDefaults.textButtonColors() else ButtonDefaults.textButtonColors(contentColor = cor),
    ) {
        Icon(icone, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(texto)
    }
}

/** Controle segmentado em forma de pílula (duas ou mais opções). */
@Composable
fun Segmentado(opcoes: List<String>, selecionada: Int, modifier: Modifier = Modifier, onMudar: (Int) -> Unit) {
    val externa = RoundedCornerShape(12.dp)
    val interna = RoundedCornerShape(9.dp)
    Row(
        modifier.fillMaxWidth().clip(externa).background(MaterialTheme.colorScheme.surfaceVariant).padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        opcoes.forEachIndexed { i, texto ->
            val sel = i == selecionada
            Box(
                Modifier
                    .weight(1f)
                    .clip(interna)
                    .background(if (sel) MaterialTheme.colorScheme.surface else Color.Transparent)
                    .then(if (sel) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, interna) else Modifier)
                    .clickable { onMudar(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    texto,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (sel) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun TransacaoLinha(t: Transacao, nomeAmigavel: String?, onClick: () -> Unit) {
    val tom = corCategoria(t.categoria)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(38.dp).background(tom.copy(alpha = 0.13f), RoundedCornerShape(11.dp)),
            contentAlignment = Alignment.Center,
        ) {
            when (t.tipo) {
                Tipos.PIX -> Icon(Icones.Pix, null, Modifier.size(20.dp), tint = tom)
                Tipos.CONTA -> Icon(Icones.Conta, null, Modifier.size(20.dp), tint = tom)
                else -> Text(inicial(t.estabelecimento), color = tom, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                t.estabelecimento,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val secundaria = listOfNotNull(
                nomeAmigavel?.takeIf { it.isNotBlank() },
                t.categoria,
                if (t.tipo != Tipos.CARTAO) Tipos.rotulo(t.tipo) else null,
                if (t.parcelaAtual != null && t.parcelaTotal != null) "${t.parcelaAtual}/${t.parcelaTotal}" else null,
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    secundaria,
                    Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (t.revisar) Etiqueta("revisar", MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                (if (t.entrada) "+ " else "− ") + moeda(kotlin.math.abs(t.valor)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (t.entrada) VERDE else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            if (t.hora != null) Text(t.hora, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun inicial(nome: String): String =
    nome.firstOrNull { it.isLetterOrDigit() }?.uppercaseChar()?.toString() ?: "·"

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
            trailingIcon = { BotaoIcone(Icones.ChevronBaixo, "Escolher categoria", { aberto = true }) },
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
    val tom = corCategoria(valor)
    Box {
        Row(
            Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(tom.copy(alpha = 0.12f))
                .clickable { aberto = true }
                .padding(start = 10.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(valor, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = tom, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icones.ChevronBaixo, null, Modifier.size(16.dp), tint = tom)
        }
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

/** Conteúdo de botão: ícone + texto. */
@Composable
fun RowScope.ConteudoBotao(icone: ImageVector, texto: String) {
    Icon(icone, null, Modifier.size(18.dp))
    Spacer(Modifier.width(10.dp))
    Text(texto)
}
