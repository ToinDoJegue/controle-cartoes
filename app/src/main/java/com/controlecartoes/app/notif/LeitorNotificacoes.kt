package com.controlecartoes.app.notif

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.ia.Configuracoes
import com.controlecartoes.app.tarefas.Agendador

/** Lê as notificações dos apps de banco escolhidos e guarda para a IA processar. */
class LeitorNotificacoes : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        try {
            val pacote = sbn.packageName ?: return
            if (pacote == packageName) return
            val n = sbn.notification ?: return
            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return

            val extras = n.extras
            val titulo = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val texto = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
            if (titulo.isBlank() && texto.isBlank()) return

            val config = Configuracoes(this)
            if (config.acompanhamento) return // celular que só acompanha não lê notificações
            val nomeApp = runCatching {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pacote, 0)).toString()
            }.getOrDefault(pacote)
            if (config.appsVistos.none { it.startsWith("$pacote|") }) {
                config.appsVistos = config.appsVistos + "$pacote|$nomeApp"
            }
            if (pacote !in config.appsMonitorados) return

            val conteudo = "$titulo $texto"
            // só o que parece movimentação de dinheiro
            if (!Regex("R\\$|\\d+,\\d{2}").containsMatchIn(conteudo)) return
            if (config.jaVista("$pacote|$titulo|$texto")) return

            BancoDados.get(this).adicionarPendente(pacote, nomeApp, titulo, texto)
            Agendador.processarNotificacoes(this)
        } catch (_: Exception) {
            // nunca derrubar o serviço por causa de uma notificação estranha
        }
    }
}
