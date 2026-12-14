package com.controlecartoes.app.ia

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

class ErroIA(mensagem: String, val tentarDeNovoDepois: Boolean) : Exception(mensagem)

/** Arquivo enviado para a IA (PDF, imagem ou texto). */
class Anexo(val mime: String, val bytes: ByteArray)

/** Chamada ao Gemini com troca automática de modelo quando um estiver sobrecarregado. */
class Gemini(ctx: Context) {
    private val config = Configuracoes(ctx)

    fun configurado() = config.chaveGemini.isNotBlank()

    fun gerar(prompt: String, anexos: List<Anexo> = emptyList()): Any {
        val chave = config.chaveGemini
        if (chave.isBlank()) throw ErroIA("Cadastre a chave do Gemini em Ajustes.", tentarDeNovoDepois = true)

        val partes = JSONArray().put(JSONObject().put("text", prompt))
        anexos.forEach { a ->
            if (a.mime.startsWith("text/")) {
                partes.put(JSONObject().put("text", "Conteúdo do arquivo:\n" + String(a.bytes, Charsets.UTF_8)))
            } else {
                partes.put(JSONObject().put("inlineData", JSONObject()
                    .put("mimeType", a.mime)
                    .put("data", Base64.encodeToString(a.bytes, Base64.NO_WRAP))))
            }
        }
        val corpo = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", partes)))
            .put("generationConfig", JSONObject().put("responseMimeType", "application/json").put("temperature", 0.1))
            .toString()

        val modelos = config.modelos.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        var ultimoErro = "sem resposta"
        for (modelo in modelos) {
            for (tentativa in 0 until 2) {
                try {
                    val (codigo, resposta) = post(modelo, chave, corpo)
                    if (codigo in 200..299) {
                        val json = JSONObject(resposta)
                        val texto = json.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")?.optJSONObject(0)?.optString("text")
                        if (texto.isNullOrBlank()) {
                            ultimoErro = "resposta vazia do modelo $modelo"
                            break
                        }
                        val limpo = texto.replace("```json", "").replace("```", "").trim()
                        return JSONTokener(limpo).nextValue()
                    }
                    val msg = runCatching { JSONObject(resposta).getJSONObject("error").getString("message") }.getOrDefault(resposta.take(300))
                    ultimoErro = "$modelo: $msg"
                    when (codigo) {
                        400, 401, 403 -> if (msg.contains("API key", true) || codigo != 400) {
                            throw ErroIA("Chave do Gemini inválida ou sem permissão: $msg", tentarDeNovoDepois = false)
                        } else break
                        404 -> break // modelo não existe: tenta o próximo
                        429, 500, 502, 503, 504 -> Thread.sleep(1500L * (tentativa + 1))
                        else -> break
                    }
                } catch (e: IOException) {
                    ultimoErro = "sem conexão (${e.message})"
                    Thread.sleep(1500)
                } catch (e: org.json.JSONException) {
                    ultimoErro = "a IA respondeu num formato inesperado"
                    break
                }
            }
        }
        throw ErroIA("Não foi possível ler com a IA agora. Detalhe: $ultimoErro", tentarDeNovoDepois = true)
    }

    private fun post(modelo: String, chave: String, corpo: String): Pair<Int, String> {
        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$modelo:generateContent")
        val con = url.openConnection() as HttpURLConnection
        try {
            con.requestMethod = "POST"
            con.connectTimeout = 20_000
            con.readTimeout = 180_000
            con.doOutput = true
            con.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            con.setRequestProperty("x-goog-api-key", chave)
            con.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
            val codigo = con.responseCode
            val stream = if (codigo in 200..299) con.inputStream else con.errorStream
            val texto = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return codigo to texto
        } finally {
            con.disconnect()
        }
    }
}
