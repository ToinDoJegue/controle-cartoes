package com.controlecartoes.app.tarefas

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context

object Agendador {
    const val JOB_NOTIFICACOES = 1
    const val JOB_BACKUP = 2
    const val JOB_ATUALIZACAO = 3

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

    fun agendarPeriodicos(ctx: Context) {
        val s = js(ctx)
        if (s.getPendingJob(JOB_BACKUP) == null) {
            s.schedule(
                JobInfo.Builder(JOB_BACKUP, comp(ctx))
                    .setPeriodic(24 * 60 * 60 * 1000L)
                    .setPersisted(true)
                    .build()
            )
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
