package com.controlecartoes.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import com.controlecartoes.app.ui.Navegacao
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import com.controlecartoes.app.atualizacao.Atualizador
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Eventos
import com.controlecartoes.app.ia.Configuracoes
import com.controlecartoes.app.ui.AjustesTela
import com.controlecartoes.app.ui.ExtratoTela
import com.controlecartoes.app.ui.ImportarTela
import com.controlecartoes.app.ui.RevisarTela
import com.controlecartoes.app.ui.TemaApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ATUALIZAR = "abrir_atualizacao"
        const val ABA_EXTRATO = 0
        const val ABA_REVISAR = 1
        const val ABA_IMPORTAR = 2
        const val ABA_AJUSTES = 3
    }

    private var aba by mutableIntStateOf(ABA_EXTRATO)
    private var compartilhados by mutableStateOf<List<Uri>>(emptyList())
    private var tema by mutableStateOf("sistema")

    private val pedirNotificacao = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val config = Configuracoes(this)
        tema = config.tema
        tratarIntent(intent)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            pedirNotificacao.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        thread { runCatching { Atualizador.verificar(this, avisar = true) } }

        setContent {
            TemaApp(tema) {
                val mud by Eventos.mudancas.collectAsState()
                val destino by Navegacao.destino.collectAsState()
                LaunchedEffect(destino) { if (destino != null) aba = ABA_EXTRATO }
                val qtdRevisar by produceState(0, mud) {
                    value = withContext(Dispatchers.IO) { BancoDados.get(this@MainActivity).contarRevisar() }
                }
                Scaffold(
                    bottomBar = {
                        NavigationBar {
                            NavigationBarItem(aba == ABA_EXTRATO, { aba = ABA_EXTRATO }, icon = { Text("📋") }, label = { Text("Extrato") })
                            NavigationBarItem(aba == ABA_REVISAR, { aba = ABA_REVISAR }, icon = {
                                BadgedBox(badge = { if (qtdRevisar > 0) Badge { Text("$qtdRevisar") } }) { Text("✅") }
                            }, label = { Text("Revisar") })
                            NavigationBarItem(aba == ABA_IMPORTAR, { aba = ABA_IMPORTAR }, icon = { Text("📥") }, label = { Text("Importar") })
                            NavigationBarItem(aba == ABA_AJUSTES, { aba = ABA_AJUSTES }, icon = { Text("⚙️") }, label = { Text("Ajustes") })
                        }
                    }
                ) { pad ->
                    val m = Modifier.padding(pad)
                    when (aba) {
                        ABA_EXTRATO -> ExtratoTela(m, irParaAjustes = { aba = ABA_AJUSTES })
                        ABA_REVISAR -> RevisarTela(m)
                        ABA_IMPORTAR -> ImportarTela(m, compartilhados, onConsumirCompartilhados = { compartilhados = emptyList() })
                        else -> AjustesTela(m, tema, onTema = { tema = it; config.tema = it })
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarIntent(intent)
    }

    private fun tratarIntent(intent: Intent?) {
        intent ?: return
        if (intent.getBooleanExtra(EXTRA_ATUALIZAR, false)) {
            aba = ABA_AJUSTES
            return
        }
        val uris = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
            else -> emptyList()
        }
        if (uris.isNotEmpty()) {
            compartilhados = uris
            aba = ABA_IMPORTAR
        }
    }
}
