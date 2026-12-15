package com.controlecartoes.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.tarefas.Agendador

class App : Application() {
    companion object {
        const val CANAL_ATUALIZACAO = "atualizacoes"
        const val CANAL_LIMITES = "limites"
    }

    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL_ATUALIZACAO, "Atualizações do app", NotificationManager.IMPORTANCE_DEFAULT)
        )
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL_LIMITES, "Limites de gastos", NotificationManager.IMPORTANCE_HIGH)
        )
        Agendador.agendarPeriodicos(this)
        if (BancoDados.get(this).pendentes().isNotEmpty()) Agendador.processarNotificacoes(this)
    }
}
