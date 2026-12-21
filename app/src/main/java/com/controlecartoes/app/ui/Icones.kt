package com.controlecartoes.app.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import com.controlecartoes.app.dados.Fontes

/**
 * Conjunto próprio de ícones de linha: grade 24x24, traço de 1,7, pontas e junções arredondadas, sem preenchimento.
 * A cor vem do Icon(tint), então o traço aqui é só um marcador.
 */
private fun icone(nome: String, bloco: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(nome, 24.dp, 24.dp, 24f, 24f).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.7f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = bloco,
        )
    }.build()

private fun PathBuilder.circulo(cx: Float, cy: Float, r: Float) {
    moveTo(cx - r, cy)
    arcToRelative(r, r, 0f, true, true, 2 * r, 0f)
    arcToRelative(r, r, 0f, true, true, -2 * r, 0f)
    close()
}

private fun PathBuilder.retangulo(x: Float, y: Float, w: Float, h: Float, r: Float) {
    moveTo(x + r, y)
    horizontalLineTo(x + w - r)
    arcTo(r, r, 0f, false, true, x + w, y + r)
    verticalLineTo(y + h - r)
    arcTo(r, r, 0f, false, true, x + w - r, y + h)
    horizontalLineTo(x + r)
    arcTo(r, r, 0f, false, true, x, y + h - r)
    verticalLineTo(y + r)
    arcTo(r, r, 0f, false, true, x + r, y)
    close()
}

private fun PathBuilder.linha(x1: Float, y1: Float, x2: Float, y2: Float) {
    moveTo(x1, y1); lineTo(x2, y2)
}

private fun PathBuilder.olho() {
    moveTo(2.8f, 12f)
    curveTo(5.5f, 7.5f, 8.5f, 6.5f, 12f, 6.5f)
    curveTo(15.5f, 6.5f, 18.5f, 7.5f, 21.2f, 12f)
    curveTo(18.5f, 16.5f, 15.5f, 17.5f, 12f, 17.5f)
    curveTo(8.5f, 17.5f, 5.5f, 16.5f, 2.8f, 12f)
    close()
    circulo(12f, 12f, 2.6f)
}

object Icones {
    val Extrato by lazy {
        icone("extrato") {
            retangulo(4f, 3.5f, 16f, 17f, 2.5f)
            linha(8f, 9f, 16f, 9f); linha(8f, 13f, 16f, 13f); linha(8f, 17f, 12f, 17f)
        }
    }
    val Cartao by lazy {
        icone("cartao") {
            retangulo(3f, 5.5f, 18f, 13f, 2.5f)
            linha(3f, 10f, 21f, 10f); linha(7f, 15f, 10f, 15f)
        }
    }
    val Importar by lazy {
        icone("importar") {
            linha(12f, 4f, 12f, 14f)
            moveTo(8f, 10.5f); lineTo(12f, 14.5f); lineTo(16f, 10.5f)
            moveTo(4f, 15.5f); verticalLineTo(18f); arcTo(2f, 2f, 0f, false, false, 6f, 20f)
            horizontalLineTo(18f); arcTo(2f, 2f, 0f, false, false, 20f, 18f); verticalLineTo(15.5f)
        }
    }
    val Relatorio by lazy {
        icone("relatorio") {
            linha(6f, 20f, 6f, 13f); linha(12f, 20f, 12f, 5f); linha(18f, 20f, 18f, 9f)
        }
    }
    val Ajustes by lazy {
        icone("ajustes") {
            linha(4f, 7f, 6.8f, 7f); linha(11.2f, 7f, 20f, 7f); circulo(9f, 7f, 2.2f)
            linha(4f, 17f, 12.8f, 17f); linha(17.2f, 17f, 20f, 17f); circulo(15f, 17f, 2.2f)
        }
    }
    val Revisar by lazy {
        icone("revisar") {
            circulo(12f, 12f, 8.5f)
            moveTo(8.5f, 12.3f); lineTo(11f, 14.8f); lineTo(15.8f, 9.5f)
        }
    }
    val Check by lazy {
        icone("check") { moveTo(5f, 12.5f); lineTo(10f, 17f); lineTo(19f, 7.5f) }
    }
    val Adicionar by lazy {
        icone("adicionar") { linha(12f, 5f, 12f, 19f); linha(5f, 12f, 19f, 12f) }
    }
    val Voltar by lazy {
        icone("voltar") { moveTo(14.5f, 6f); lineTo(8.5f, 12f); lineTo(14.5f, 18f) }
    }
    val Avancar by lazy {
        icone("avancar") { moveTo(9.5f, 6f); lineTo(15.5f, 12f); lineTo(9.5f, 18f) }
    }
    val ChevronBaixo by lazy {
        icone("chevron_baixo") { moveTo(6f, 9.5f); lineTo(12f, 15.5f); lineTo(18f, 9.5f) }
    }
    val Fechar by lazy {
        icone("fechar") { linha(6f, 6f, 18f, 18f); linha(18f, 6f, 6f, 18f) }
    }
    val Excluir by lazy {
        icone("excluir") {
            linha(4.5f, 7f, 19.5f, 7f)
            moveTo(9.5f, 7f); verticalLineTo(4.5f); horizontalLineTo(14.5f); verticalLineTo(7f)
            moveTo(6.5f, 7f); lineTo(7.3f, 18.8f); quadTo(7.4f, 20f, 8.6f, 20f)
            horizontalLineTo(15.4f); quadTo(16.6f, 20f, 16.7f, 18.8f); lineTo(17.5f, 7f)
            linha(10.2f, 11f, 10.2f, 16f); linha(13.8f, 11f, 13.8f, 16f)
        }
    }
    val Editar by lazy {
        icone("editar") {
            moveTo(4.5f, 19.5f); lineTo(5.4f, 15.6f); lineTo(16f, 5f); quadTo(17f, 4f, 18f, 5f)
            lineTo(19f, 6f); quadTo(20f, 7f, 19f, 8f); lineTo(8.4f, 18.6f); close()
            linha(14f, 7f, 17f, 10f)
        }
    }
    val Compartilhar by lazy {
        icone("compartilhar") {
            circulo(6f, 12f, 2.3f); circulo(17.5f, 6.5f, 2.3f); circulo(17.5f, 17.5f, 2.3f)
            linha(8.1f, 10.9f, 15.4f, 7.6f); linha(8.1f, 13.1f, 15.4f, 16.4f)
        }
    }
    val Atualizar by lazy {
        icone("atualizar") {
            moveTo(20f, 12f); arcTo(8f, 8f, 0f, true, true, 12f, 4f)
            curveToRelative(2.2f, 0f, 4.2f, 0.9f, 5.7f, 2.3f); lineTo(20f, 8.6f)
            linha(20f, 4f, 20f, 8.6f); linha(20f, 8.6f, 15.4f, 8.6f)
        }
    }
    val Alerta by lazy {
        icone("alerta") {
            moveTo(12f, 4f); lineTo(21f, 19.5f); horizontalLineTo(3f); close()
            linha(12f, 10f, 12f, 14f); linha(12f, 16.8f, 12f, 16.9f)
        }
    }
    val Info by lazy {
        icone("info") {
            circulo(12f, 12f, 8.5f)
            linha(12f, 11f, 12f, 16f); linha(12f, 8f, 12f, 8.1f)
        }
    }
    val Olho by lazy { icone("olho") { olho() } }
    val Oculto by lazy {
        icone("oculto") { olho(); linha(4.5f, 4.5f, 19.5f, 19.5f) }
    }
    val Pix by lazy {
        icone("pix") {
            moveTo(12f, 3.5f); lineTo(20.5f, 12f); lineTo(12f, 20.5f); lineTo(3.5f, 12f); close()
            moveTo(12f, 8.5f); lineTo(15.5f, 12f); lineTo(12f, 15.5f); lineTo(8.5f, 12f); close()
        }
    }
    val Conta by lazy {
        icone("conta") {
            moveTo(3.5f, 9.5f); lineTo(12f, 4.5f); lineTo(20.5f, 9.5f); close()
            linha(6.5f, 12.5f, 6.5f, 17f); linha(12f, 12.5f, 12f, 17f); linha(17.5f, 12.5f, 17.5f, 17f)
            linha(4f, 20f, 20f, 20f)
        }
    }
    val Calendario by lazy {
        icone("calendario") {
            retangulo(4f, 5.5f, 16f, 14.5f, 2.5f)
            linha(4f, 10f, 20f, 10f); linha(8.5f, 3.5f, 8.5f, 7f); linha(15.5f, 3.5f, 15.5f, 7f)
        }
    }
    val Filtro by lazy {
        icone("filtro") { linha(4f, 6f, 20f, 6f); linha(7f, 12f, 17f, 12f); linha(10f, 18f, 14f, 18f) }
    }
    val Ia by lazy {
        icone("ia") {
            moveTo(12f, 4f); quadTo(12.8f, 10.2f, 19f, 12f); quadTo(12.8f, 13.8f, 12f, 20f)
            quadTo(11.2f, 13.8f, 5f, 12f); quadTo(11.2f, 10.2f, 12f, 4f); close()
        }
    }
    val Alvo by lazy {
        icone("alvo") { circulo(12f, 12f, 8.5f); circulo(12f, 12f, 4f); linha(12f, 12f, 12f, 12.1f) }
    }
    val Sino by lazy {
        icone("sino") {
            moveTo(6f, 16.5f); lineTo(6f, 11f); arcTo(6f, 6f, 0f, false, true, 18f, 11f); lineTo(18f, 16.5f)
            lineTo(19.5f, 17.5f); horizontalLineTo(4.5f); close()
            moveTo(10f, 20.2f); quadTo(12f, 22f, 14f, 20.2f)
        }
    }
    val Documento by lazy {
        icone("documento") {
            moveTo(6.5f, 3.5f); horizontalLineTo(13.5f); lineTo(18.5f, 8.5f); verticalLineTo(18f)
            arcTo(2.5f, 2.5f, 0f, false, true, 16f, 20.5f); horizontalLineTo(6.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 4f, 18f); verticalLineTo(6f)
            arcTo(2.5f, 2.5f, 0f, false, true, 6.5f, 3.5f); close()
            moveTo(13.5f, 3.5f); verticalLineTo(8.5f); horizontalLineTo(18.5f)
        }
    }
    val Camera by lazy {
        icone("camera") {
            moveTo(3.5f, 9f); arcTo(2f, 2f, 0f, false, true, 5.5f, 7f); horizontalLineTo(7.5f); lineTo(9f, 5f)
            horizontalLineTo(15f); lineTo(16.5f, 7f); horizontalLineTo(18.5f)
            arcTo(2f, 2f, 0f, false, true, 20.5f, 9f); verticalLineTo(17f)
            arcTo(2f, 2f, 0f, false, true, 18.5f, 19f); horizontalLineTo(5.5f)
            arcTo(2f, 2f, 0f, false, true, 3.5f, 17f); close()
            circulo(12f, 12.5f, 3f)
        }
    }
    val Tabela by lazy {
        icone("tabela") {
            retangulo(3.5f, 4.5f, 17f, 15f, 2.5f)
            linha(3.5f, 10f, 20.5f, 10f); linha(3.5f, 15f, 20.5f, 15f); linha(10f, 10f, 10f, 19.5f)
        }
    }
}

/** Ícone de onde veio o lançamento (notificação, PDF, print...). */
fun iconeFonte(fonte: String): ImageVector = when (fonte) {
    Fontes.NOTIFICACAO -> Icones.Sino
    Fontes.PDF -> Icones.Documento
    Fontes.PRINT -> Icones.Camera
    Fontes.CSV, Fontes.PLANILHA -> Icones.Tabela
    else -> Icones.Editar
}
