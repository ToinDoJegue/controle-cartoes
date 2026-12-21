package com.controlecartoes.app.ia

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Preferências do app. A chave do Gemini fica criptografada pelo Android Keystore. */
class Configuracoes(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("config", Context.MODE_PRIVATE)

    companion object {
        private const val ALIAS = "chave_gemini"
        const val PACOTE_INTER = "br.com.intermedium"
        const val MODO_PRINCIPAL = "principal"
        const val MODO_ACOMPANHAMENTO = "acompanhamento"
        const val MODELOS_PADRAO = "gemini-flash-latest, gemini-flash-lite-latest, gemini-2.5-flash"
    }

    private fun chaveKeystore(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gen.generateKey()
    }

    var chaveGemini: String
        get() {
            val salvo = prefs.getString("gemini_cifrado", null) ?: return ""
            return try {
                val bytes = Base64.decode(salvo, Base64.NO_WRAP)
                val iv = bytes.copyOfRange(0, 12)
                val c = Cipher.getInstance("AES/GCM/NoPadding")
                c.init(Cipher.DECRYPT_MODE, chaveKeystore(), GCMParameterSpec(128, iv))
                String(c.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
            } catch (e: Exception) { "" }
        }
        set(valor) {
            if (valor.isBlank()) { prefs.edit().remove("gemini_cifrado").apply(); return }
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.ENCRYPT_MODE, chaveKeystore())
            val saida = c.iv + c.doFinal(valor.trim().toByteArray(Charsets.UTF_8))
            prefs.edit().putString("gemini_cifrado", Base64.encodeToString(saida, Base64.NO_WRAP)).apply()
        }

    var modelos: String
        get() = prefs.getString("modelos", MODELOS_PADRAO) ?: MODELOS_PADRAO
        set(v) = prefs.edit().putString("modelos", v).apply()

    /** Apps de banco cujas notificações são lidas. */
    var appsMonitorados: Set<String>
        get() = prefs.getStringSet("apps_monitorados", setOf(PACOTE_INTER)) ?: setOf(PACOTE_INTER)
        set(v) = prefs.edit().putStringSet("apps_monitorados", v).apply()

    /** Apps que já mandaram notificação (para escolher nos Ajustes): "pacote|Nome". */
    var appsVistos: Set<String>
        get() = prefs.getStringSet("apps_vistos", emptySet()) ?: emptySet()
        set(v) = prefs.edit().putStringSet("apps_vistos", v).apply()

    var tema: String
        get() = prefs.getString("tema", "sistema") ?: "sistema"
        set(v) = prefs.edit().putString("tema", v).apply()

    var uriBackup: String?
        get() = prefs.getString("uri_backup", null)
        set(v) = prefs.edit().putString("uri_backup", v).apply()

    /** Arquivo separado, sem os cartões ocultos, para compartilhar com quem acompanha. */
    var uriCompartilhado: String?
        get() = prefs.getString("uri_compartilhado", null)
        set(v) = prefs.edit().putString("uri_compartilhado", v).apply()

    var erroCompartilhado: String?
        get() = prefs.getString("erro_compartilhado", null)
        set(v) = prefs.edit().putString("erro_compartilhado", v).apply()

    var ultimoBackup: Long
        get() = prefs.getLong("ultimo_backup", 0)
        set(v) = prefs.edit().putLong("ultimo_backup", v).apply()

    var erroBackup: String?
        get() = prefs.getString("erro_backup", null)
        set(v) = prefs.edit().putString("erro_backup", v).apply()

    var versaoDisponivel: String?
        get() = prefs.getString("versao_disponivel", null)
        set(v) = prefs.edit().putString("versao_disponivel", v).apply()

    var urlApk: String?
        get() = prefs.getString("url_apk", null)
        set(v) = prefs.edit().putString("url_apk", v).apply()

    var notasVersao: String?
        get() = prefs.getString("notas_versao", null)
        set(v) = prefs.edit().putString("notas_versao", v).apply()

    var versaoNotificada: String?
        get() = prefs.getString("versao_notificada", null)
        set(v) = prefs.edit().putString("versao_notificada", v).apply()

    /** "principal" (lê notificações e faturas) ou "acompanhamento" (só visualiza o que vem do principal). */
    var modo: String?
        get() = prefs.getString("modo", null)
        set(v) = prefs.edit().putString("modo", v).apply()

    val acompanhamento: Boolean get() = modo == MODO_ACOMPANHAMENTO

    /** Arquivo do celular principal que este celular acompanha. */
    var uriEspelho: String?
        get() = prefs.getString("uri_espelho", null)
        set(v) = prefs.edit().putString("uri_espelho", v).apply()

    var ultimaSincronizacao: Long
        get() = prefs.getLong("ultima_sinc", 0)
        set(v) = prefs.edit().putLong("ultima_sinc", v).apply()

    /** Quando o celular principal gerou os dados que estão aqui. */
    var dadosGeradosEm: Long
        get() = prefs.getLong("dados_gerados_em", 0)
        set(v) = prefs.edit().putLong("dados_gerados_em", v).apply()

    var erroSincronizacao: String?
        get() = prefs.getString("erro_sinc", null)
        set(v) = prefs.edit().putString("erro_sinc", v).apply()

    /** Evita processar a mesma notificação duas vezes. */
    fun jaVista(assinatura: String): Boolean {
        val agora = System.currentTimeMillis()
        val lista = (prefs.getString("recentes", "") ?: "").split("\n").filter { it.isNotBlank() }
            .mapNotNull { l -> l.split("|", limit = 2).takeIf { it.size == 2 }?.let { it[0].toLongOrNull()?.to(it[1]) } }
            .filter { agora - it.first < 6 * 60 * 60 * 1000L }
        if (lista.any { it.second == assinatura }) return true
        val nova = (lista + (agora to assinatura)).takeLast(80)
        prefs.edit().putString("recentes", nova.joinToString("\n") { "${it.first}|${it.second}" }).apply()
        return false
    }
}
