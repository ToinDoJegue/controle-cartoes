package com.controlecartoes.app.atualizacao

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import com.controlecartoes.app.App
import com.controlecartoes.app.BuildConfig
import com.controlecartoes.app.MainActivity
import com.controlecartoes.app.R
import com.controlecartoes.app.ia.Configuracoes
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Procura versões novas nas Releases do GitHub e instala o APK. */
object Atualizador {

    val repositorio: String get() = BuildConfig.UPDATE_REPO

    /** "1.10.2" > "1.9.0" */
    fun maisNova(remota: String, atual: String): Boolean {
        fun partes(v: String) = v.trim().removePrefix("v").split(".", "-").map { it.toIntOrNull() ?: 0 }
        val a = partes(remota); val b = partes(atual)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    /** Retorna a versão nova, ou null se já estiver atualizado. */
    fun verificar(ctx: Context, avisar: Boolean): String? {
        if (repositorio.isBlank()) return null
        val config = Configuracoes(ctx)
        val con = URL("https://api.github.com/repos/$repositorio/releases/latest").openConnection() as HttpURLConnection
        val json = try {
            con.connectTimeout = 15_000; con.readTimeout = 20_000
            con.setRequestProperty("Accept", "application/vnd.github+json")
            if (con.responseCode != 200) return null
            JSONObject(con.inputStream.bufferedReader().use { it.readText() })
        } finally { con.disconnect() }

        val versao = json.optString("tag_name").removePrefix("v")
        val assets = json.optJSONArray("assets")
        val apk = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
            .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
        if (versao.isBlank() || apk == null || !maisNova(versao, BuildConfig.VERSION_NAME)) {
            config.versaoDisponivel = null
            return null
        }
        config.versaoDisponivel = versao
        config.urlApk = apk
        config.notasVersao = json.optString("body").take(1500)
        if (avisar && config.versaoNotificada != versao) {
            notificar(ctx, versao, config.notasVersao.orEmpty())
            config.versaoNotificada = versao
        }
        return versao
    }

    private fun notificar(ctx: Context, versao: String, notas: String) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val abrir = PendingIntent.getActivity(
            ctx, 10, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_ATUALIZAR, true),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, App.CANAL_ATUALIZACAO)
            .setSmallIcon(R.drawable.ic_notificacao)
            .setContentTitle("Nova versão $versao disponível")
            .setContentText("Toque para atualizar o Controle de Cartões")
            .setStyle(NotificationCompat.BigTextStyle().bigText(notas.ifBlank { "Toque para atualizar o Controle de Cartões" }))
            .setContentIntent(abrir)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(100, n)
    }

    fun podeInstalar(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    fun pedirPermissaoInstalar(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** Baixa o APK (chamar fora da thread principal) e abre a tela de instalação. */
    fun baixarEInstalar(ctx: Context, progresso: (Int) -> Unit) {
        val url = Configuracoes(ctx).urlApk ?: throw IllegalStateException("nenhuma versão nova encontrada")
        val pasta = File(ctx.cacheDir, "atualizacao").apply { mkdirs() }
        val arquivo = File(pasta, "controle-cartoes.apk")
        var con = URL(url).openConnection() as HttpURLConnection
        con.instanceFollowRedirects = true
        // GitHub redireciona para outro domínio
        var redirecoes = 0
        while (con.responseCode in 300..399 && redirecoes < 5) {
            val destino = con.getHeaderField("Location")
            con.disconnect()
            con = URL(destino).openConnection() as HttpURLConnection
            redirecoes++
        }
        try {
            val total = con.contentLengthLong
            con.inputStream.use { entrada ->
                arquivo.outputStream().use { saida ->
                    val buf = ByteArray(64 * 1024)
                    var lido = 0L
                    while (true) {
                        val n = entrada.read(buf)
                        if (n < 0) break
                        saida.write(buf, 0, n)
                        lido += n
                        if (total > 0) progresso((lido * 100 / total).toInt())
                    }
                }
            }
        } finally { con.disconnect() }

        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.arquivos", arquivo)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
