package com.controlecartoes.app.tarefas

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import com.controlecartoes.app.ia.Configuracoes

object Agendador {
    const val JOB_NOTIFICACOES = 1
    const val JOB_BACKUP = 2
    const val JOB_ATUALIZACAO = 3
    const val JOB_BACKUP_RAPIDO = 4
    const val JOB_SINCRONIZAR = 5

    private fun js(ctx: Context) = ctx.getSystemService(JobScheduler::class.java)
    private fun comp(ctx: Context) = ComponentName(ctx, TarefasJobService::class.java)

    fun processarNotificacoes(ctx: Context) {
        js(ctx).schedule(
            JobInfo.Builder(JOB_NOTIFICACOES, comp(ctx))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setBackoffCriteria(30_000, JobInfo.BACKOFF_POLICY_EXPONENTIAL)
                .build()
        )
    }

    /**
     * No celular principal: faz o backup uns 2 minutos depois da última mudança, para o
     * celular que acompanha ver as compras quase na hora. Agendar de novo só adia.
     */
    fun backupEmBreve(ctx: Context) {
        val config = Configuracoes(ctx)
        if (config.acompanhamento || (config.uriBackup == null && config.uriCompartilhado == null)) return
        js(ctx).schedule(
            JobInfo.Builder(JOB_BACKUP_RAPIDO, comp(ctx))
                .setMinimumLatency(2 * 60 * 1000L)
                .setOverrideDeadline(15 * 60 * 1000L)
                .build()
        )
    }

    /** Agenda as tarefas certas para o modo do app (chamar ao abrir e ao trocar de modo). */
    fun agendarPeriodicos(ctx: Context) {
        val s = js(ctx)
        val acompanhamento = Configuracoes(ctx).acompanhamento
        if (acompanhamento) {
            s.cancel(JOB_BACKUP); s.cancel(JOB_BACKUP_RAPIDO); s.cancel(JOB_NOTIFICACOES)
            if (s.getPendingJob(JOB_SINCRONIZAR) == null) {
                s.schedule(
                    JobInfo.Builder(JOB_SINCRONIZAR, comp(ctx))
                        .setPeriodic(60 * 60 * 1000L)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .build()
                )
            }
        } else {
            s.cancel(JOB_SINCRONIZAR)
            if (s.getPendingJob(JOB_BACKUP) == null) {
                s.schedule(
                    JobInfo.Builder(JOB_BACKUP, comp(ctx))
                        .setPeriodic(24 * 60 * 60 * 1000L)
                        .setPersisted(true)
                        .build()
                )
            }
        }
        if (s.getPendingJob(JOB_ATUALIZACAO) == null) {
            s.schedule(
                JobInfo.Builder(JOB_ATUALIZACAO, comp(ctx))
                    .setPeriodic(24 * 60 * 60 * 1000L)
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPersisted(true)
                    .build()
            )
        }
    }
}
