package com.controlecartoes.app.alertas

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.controlecartoes.app.App
import com.controlecartoes.app.MainActivity
import com.controlecartoes.app.R
import com.controlecartoes.app.dados.BancoDados
import com.controlecartoes.app.dados.Limite
import com.controlecartoes.app.dados.Transacao
import com.controlecartoes.app.relatorio.Analise
import java.text.NumberFormat
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.Executors

/** Quanto já foi gasto numa categoria com limite, no mês. */
data class UsoLimite(val limite: Limite, val gasto: Double) {
    val pct: Int get() = if (limite.valor > 0) (gasto / limite.valor * 100).toInt() else 0
    val restante: Double get() = limite.valor - gasto
    /** 0 = tranquilo, 1 = perto do limite, 2 = passou */
    val nivel: Int get() = when {
        limite.valor <= 0 -> 0
        gasto > limite.valor -> 2
        gasto >= limite.valor * limite.avisoPct / 100.0 -> 1
        else -> 0
    }
}

object Limites {
    private val fila = Executors.newSingleThreadExecutor()
    private val BR = Locale.forLanguageTag("pt-BR")

    /**
     * Mês em que o gasto conta para o limite: o mês da compra. Parcelas (2/10, 3/10...)
     * contam no mês da fatura em que aparecem.
     */
    fun mesDoGasto(t: Transacao): YearMonth =
        if ((t.parcelaAtual ?: 1) > 1) Analise.mesReferencia(t) else YearMonth.from(t.data)

    fun calcular(transacoes: List<Transacao>, limites: List<Limite>, mes: YearMonth): List<UsoLimite> {
        val doMes = transacoes.filter { it.valor > 0 && mesDoGasto(it) == mes }
        return limites.map { l -> UsoLimite(l, doMes.filter { it.categoria.equals(l.categoria, ignoreCase = true) }.sumOf { it.valor }) }
    }

    /** Confere os limites do mês atual em segundo plano e notifica quando mudar de nível. */
    fun verificarEmSegundoPlano(ctx: Context) {
        val app = ctx.applicationContext
        fila.execute { runCatching { verificar(app) } }
    }

    fun verificar(ctx: Context) {
        val db = BancoDados.get(ctx)
        val limites = db.limites()
        if (limites.isEmpty()) return
        val mes = YearMonth.now()
        val prefs = ctx.getSharedPreferences("alertas_limites", Context.MODE_PRIVATE)
        calcular(db.todas(), limites, mes).forEach { uso ->
            val chave = "${uso.limite.categoria}|$mes"
            val avisado = prefs.getInt(chave, 0)
            if (uso.nivel > avisado) {
                notificar(ctx, uso, mes)
                prefs.edit().putInt(chave, uso.nivel).apply()
            } else if (uso.nivel < avisado) {
                // limite aumentou ou compra foi apagada: permite avisar de novo depois
                prefs.edit().putInt(chave, uso.nivel).apply()
            }
        }
    }

    private fun moeda(v: Double) = NumberFormat.getCurrencyInstance(BR).format(v).replace(' ', ' ')

    private fun notificar(ctx: Context, uso: UsoLimite, mes: YearMonth) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nomeMes = mes.month.getDisplayName(TextStyle.FULL, BR)
        val cat = uso.limite.categoria
        val (titulo, texto) = if (uso.nivel == 2) {
            "🔴 $cat passou do limite" to
                "${moeda(uso.gasto)} de ${moeda(uso.limite.valor)} em $nomeMes — ${moeda(-uso.restante)} acima (${uso.pct}%)."
        } else {
            "🟠 $cat perto do limite" to
                "${moeda(uso.gasto)} de ${moeda(uso.limite.valor)} em $nomeMes (${uso.pct}%). Restam ${moeda(uso.restante)}."
        }
        val abrir = PendingIntent.getActivity(
            ctx, cat.hashCode(), Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(ctx, App.CANAL_LIMITES)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle(titulo)
            .setContentText(texto)
            .setStyle(NotificationCompat.BigTextStyle().bigText(texto))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(2000 + (cat.lowercase().hashCode() and 0xffff), n)
    }
}
