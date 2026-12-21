package com.controlecartoes.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.core.content.IntentCompat
import com.controlecartoes.app.atualizacao.Atualizador
import com.controlecartoes.app.backup.Backup
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.ia.Configuracoes
import com.controlecartoes.app.tarefas.Agendador
import com.controlecartoes.app.ui.AjustesTela
import com.controlecartoes.app.ui.EscolherModoTela
import com.controlecartoes.app.ui.ExtratoTela
import com.controlecartoes.app.ui.Icones
import com.controlecartoes.app.ui.ImportarTela
import com.controlecartoes.app.ui.Navegacao
import com.controlecartoes.app.ui.RelatorioTela
import com.controlecartoes.app.ui.CartoesTela
import com.controlecartoes.app.ui.TemaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ATUALIZAR = "abrir_atualizacao"
    }

    enum class Aba(val icone: ImageVector, val rotulo: String) {
        EXTRATO(Icones.Extrato, "Extrato"), CARTOES(Icones.Cartao, "Cartões"), IMPORTAR(Icones.Importar, "Importar"),
        RELATORIO(Icones.Relatorio, "Relatórios"), AJUSTES(Icones.Ajustes, "Ajustes"),
    }

    private var aba by mutableStateOf(Aba.EXTRATO)
    private var compartilhados by mutableStateOf<List<Uri>>(emptyList())
    private var tema by mutableStateOf("sistema")
    private var modo by mutableStateOf<String?>(null)
    private lateinit var config: Configuracoes

    private val pedirNotificacao = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        config = Configuracoes(this)
        tema = config.tema
        // quem já usava o app antes do modo existir continua como principal
        if (config.modo == null && BancoDados.get(this).contarTransacoes() > 0) config.modo = Configuracoes.MODO_PRINCIPAL
        modo = config.modo
        tratarIntent(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        thread { runCatching { Atualizador.verificar(this, avisar = true) } }

        setContent {
            TemaApp(tema) {
                val m = modo
                if (m == null) {
                    EscolherModoTela { escolhido -> trocarModo(escolhido) }
                    return@TemaApp
                }
                val acompanhamento = m == Configuracoes.MODO_ACOMPANHAMENTO
                val abas = if (acompanhamento) listOf(Aba.EXTRATO, Aba.CARTOES, Aba.RELATORIO, Aba.AJUSTES) else Aba.entries
                if (aba !in abas) aba = Aba.EXTRATO

                val mud by Eventos.mudancas.collectAsState()
                val destino by Navegacao.destino.collectAsState()
                LaunchedEffect(destino) { if (destino != null) aba = Aba.EXTRATO }
                val qtdRevisar by produceState(0, mud) {
                    value = withContext(Dispatchers.IO) { BancoDados.get(this@MainActivity).contarRevisar() }
                }
                Scaffold(
                    bottomBar = {
                        Column {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
                                abas.forEach { a ->
                                    NavigationBarItem(aba == a, { aba = a }, icon = {
                                        if (a == Aba.EXTRATO && !acompanhamento && qtdRevisar > 0) {
                                            BadgedBox(badge = { Badge(containerColor = MaterialTheme.colorScheme.primary) { Text("$qtdRevisar") } }) { Icon(a.icone, null) }
                                        } else Icon(a.icone, null)
                                    }, label = { Text(a.rotulo, style = MaterialTheme.typography.labelSmall) })
                                }
                            }
                        }
                    }
                ) { pad ->
                    val mod = Modifier.padding(pad)
                    when (aba) {
                        Aba.EXTRATO -> ExtratoTela(mod, irParaAjustes = { aba = Aba.AJUSTES }, irParaCartoes = { aba = Aba.CARTOES }, somenteLeitura = acompanhamento)
                        Aba.CARTOES -> CartoesTela(mod, somenteLeitura = acompanhamento)
                        Aba.IMPORTAR -> ImportarTela(mod, compartilhados, onConsumirCompartilhados = { compartilhados = emptyList() })
                        Aba.RELATORIO -> RelatorioTela(mod)
                        Aba.AJUSTES -> AjustesTela(mod, tema, onTema = { tema = it; config.tema = it }, modo = m, onTrocarModo = { trocarModo(it) })
                    }
                }
            }
        }
    }

    private fun trocarModo(novo: String) {
        config.modo = novo
        modo = novo
        Agendador.agendarPeriodicos(this)
        if (novo == Configuracoes.MODO_ACOMPANHAMENTO) aba = Aba.AJUSTES
    }

    override fun onResume() {
        super.onResume()
        if (::config.isInitialized && config.acompanhamento && config.uriEspelho != null) {
            thread { Backup.sincronizarEspelho(this) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarIntent(intent)
    }

    private fun ehArquivoDeDados(uri: Uri, tipo: String?): Boolean =
        tipo?.contains("json") == true || contentResolver.getType(uri)?.contains("json") == true ||
            uri.lastPathSegment?.endsWith(".json", ignoreCase = true) == true

    private fun tratarIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(EXTRA_ATUALIZAR, false)) {
            aba = Aba.AJUSTES
            return
        }
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            else -> emptyList()
        }
        if (uris.isEmpty()) return

        // arquivo de dados vindo do celular principal (ex.: pelo WhatsApp)
        val dados = uris.firstOrNull { ehArquivoDeDados(it, intent.type) }
        if (dados != null) {
            if (config.modo == null) trocarModo(Configuracoes.MODO_ACOMPANHAMENTO)
            if (!config.acompanhamento) {
                Toast.makeText(this, "Este é o celular principal. Para restaurar um backup, use Ajustes, seção Backup.", Toast.LENGTH_LONG).show()
                aba = Aba.AJUSTES
                return
            }
            thread {
                val msg = runCatching {
                    val n = Backup.importar(this, dados, espelho = true)
                    config.ultimaSincronizacao = System.currentTimeMillis()
                    "Dados recebidos: $n movimentações"
                }.getOrElse { "Não deu para abrir o arquivo: ${it.message}" }
                runOnUiThread { Toast.makeText(this, msg, Toast.LENGTH_LONG).show() }
            }
            aba = Aba.EXTRATO
            return
        }

        if (config.acompanhamento) {
            Toast.makeText(this, "Este celular só acompanha. Importe faturas no celular principal.", Toast.LENGTH_LONG).show()
            return
        }
        compartilhados = uris
        aba = Aba.IMPORTAR
    }
}
