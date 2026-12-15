package com.controlecartoes.app.tarefas

import android.app.job.JobParameters
import android.app.job.JobService
import com.controlecartoes.app.atualizacao.Atualizador
import com.controlecartoes.app.backup.Backup
import com.controlecartoes.app.notif.ProcessadorNotificacoes
import kotlin.concurrent.thread

class TarefasJobService : JobService() {

    override fun onStartJob(params: JobParameters): Boolean {
        thread(name = "tarefa-${params.jobId}") {
            var repetir = false
            try {
                when (params.jobId) {
                    Agendador.JOB_NOTIFICACOES -> repetir = ProcessadorNotificacoes.processar(this)
                    Agendador.JOB_BACKUP, Agendador.JOB_BACKUP_RAPIDO -> Backup.automatico(this)
                    Agendador.JOB_SINCRONIZAR -> Backup.sincronizarEspelho(this)
                    Agendador.JOB_ATUALIZACAO -> Atualizador.verificar(this, avisar = true)
                }
            } catch (_: Exception) {
            }
            jobFinished(params, repetir)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true
}
