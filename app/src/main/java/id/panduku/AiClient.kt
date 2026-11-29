package id.panduku

import android.content.Context
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Klien AI PanduKu: BYO API key user sendiri.
 *  Provider: Gemini (generativelanguage.googleapis.com), ChatGPT (api.openai.com),
 *  Grok (api.x.ai). Rotasi key cadangan saat 429/401/403. Tanpa server perantara. */
object AiClient {

    private val main = Handler(Looper.getMainLooper())

    fun ask(
        ctx: Context,
        system: String,
        userText: String,
        imageBase64: String? = null,
        imageMime: String = "image/jpeg",
        callback: (text: String?, error: String?) -> Unit
    ) {
        val provider = Prefs.provider(ctx)
        val keys = Prefs.allKeys(ctx, provider)
        if (keys.isEmpty()) {
            callback(null, "API key belum diisi. Isi dulu di aplikasi utama PanduKu.")
            return
        }
        val fullSystem = system + Prefs.styleSuffix(ctx)
        val model = Prefs.model(ctx, provider)
        val timeoutMs = Prefs.timeoutSec(ctx) * 1000
        Thread {
            var lastError = "Tidak ada respons."
            for (key in keys) {
                try {
                    val result = when (provider) {
                        Prefs.PROVIDER_GEMINI -> callGemini(key, model, fullSystem, userText, imageBase64, imageMime, timeoutMs)
                        Prefs.PROVIDER_GROK -> callOpenAiCompatible(
                            "https://api.x.ai/v1/chat/completions", key, model, fullSystem, userText, imageBase64, imageMime, timeoutMs
                        )
                        else -> callOpenAiCompatible(
                            "https://api.openai.com/v1/chat/completions", key, model, fullSystem, userText, imageBase64, imageMime, timeoutMs
                        )
                    }
                    if (result != null) {
                        main.post { callback(result, null) }
                        return@Thread
                    }
                    lastError = "Respons AI kosong."
                } catch (e: HttpError) {
                    lastError = e.message ?: "HTTP error"
                    // 429/401/403 -> coba key berikutnya; error lain berhenti.
                    if (e.code !in listOf(429, 401, 403)) break
                } catch (e: Exception) {
                    lastError = e.message ?: e.javaClass.simpleName
                    break
                }
            }
            val err = lastError
            main.post { callback(null, err) }
        }.start()
    }

    private class HttpError(val code: Int, message: String) : Exception(message)

    private fun postJson(urlStr: String, headers: Map<String, String>, body: String, timeoutMs: Int): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.doOutput = true
        conn.setRequestProperty("Content-Type", "application/json")
        headers.forEach { (k, v) -> conn.setRequestProperty(k, v) }
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: ""
        if (code !in 200..299) {
            val hint = when (code) {
                429 -> "LIMIT (429): kuota/rate-limit key ini habis, coba key cadangan."
                401, 403 -> "KEY DITOLAK ($code): periksa API key dan model."
                404 -> "MODEL TIDAK DITEMUKAN (404): periksa nama model."
                else -> "HTTP $code"
            }
            throw HttpError(code, "$hint ${text.take(200)}")
        }
        return text
    }

    private fun getText(urlStr: String, timeoutMs: Int): String {
        val conn = URL(urlStr).openConnection() as HttpURLConnection
        conn.requestMethod = "GET"
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.setRequestProperty("User-Agent", "PanduKu/1.0")
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.let { BufferedReader(InputStreamReader(it, Charsets.UTF_8)).readText() } ?: ""
        if (code !in 200..299) throw HttpError(code, "HTTP $code ${text.take(200)}")
        return text
    }

    private fun callGemini(
        key: String, model: String, system: String, userText: String,
        imageBase64: String?, imageMime: String, timeoutMs: Int
    ): String? {
        val parts = JSONArray()
        parts.put(JSONObject().put("text", userText))
        if (!imageBase64.isNullOrBlank()) {
            parts.put(
                JSONObject().put(
                    "inline_data",
                    JSONObject().put("mime_type", imageMime).put("data", imageBase64)
                )
            )
        }
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .toString()
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
        val resp = postJson(url, mapOf("x-goog-api-key" to key), body, timeoutMs)
        val json = JSONObject(resp)
        val candidates = json.optJSONArray("candidates") ?: return null
        if (candidates.length() == 0) return null
        val content = candidates.getJSONObject(0).optJSONObject("content") ?: return null
        val outParts = content.optJSONArray("parts") ?: return null
        val sb = StringBuilder()
        for (i in 0 until outParts.length()) {
            val t = outParts.getJSONObject(i).optString("text", "")
            if (t.isNotEmpty()) sb.append(t)
        }
        return sb.toString().ifBlank { null }
    }

    private fun callOpenAiCompatible(
        endpoint: String, key: String, model: String, system: String, userText: String,
        imageBase64: String?, imageMime: String, timeoutMs: Int
    ): String? {
        val userContent: Any = if (imageBase64.isNullOrBlank()) {
            userText
        } else {
            JSONArray()
                .put(JSONObject().put("type", "text").put("text", userText))
                .put(
                    JSONObject().put("type", "image_url").put(
                        "image_url",
                        JSONObject().put("url", "data:$imageMime;base64,$imageBase64")
                    )
                )
        }
        val body = JSONObject()
            .put("model", model)
            .put(
                "messages", JSONArray()
                    .put(JSONObject().put("role", "system").put("content", system))
                    .put(JSONObject().put("role", "user").put("content", userContent))
            )
            .toString()
        val resp = postJson(endpoint, mapOf("Authorization" to "Bearer $key"), body, timeoutMs)
        val json = JSONObject(resp)
        val choices = json.optJSONArray("choices") ?: return null
        if (choices.length() == 0) return null
        val msg = choices.getJSONObject(0).optJSONObject("message") ?: return null
        return msg.optString("content", "").ifBlank { null }
    }

    /** Terjemahan gratis tanpa API key: Google Translate gtx, cadangan MyMemory. */
    fun translate(ctx: Context, text: String, target: String, callback: (text: String?, error: String?) -> Unit) {
        val timeoutMs = 30000
        Thread {
            try {
                val q = URLEncoder.encode(text.take(4000), "UTF-8")
                val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t&q=$q"
                val resp = getText(url, timeoutMs)
                val arr = JSONArray(resp)
                val segs = arr.optJSONArray(0)
                val sb = StringBuilder()
                if (segs != null) {
                    for (i in 0 until segs.length()) {
                        sb.append(segs.getJSONArray(i).optString(0, ""))
                    }
                }
                val out = sb.toString()
                if (out.isNotBlank()) {
                    main.post { callback(out, null) }
                    return@Thread
                }
                throw Exception("Hasil terjemahan kosong")
            } catch (e: Exception) {
                // Cadangan MyMemory (butuh pasangan bahasa eksplisit).
                try {
                    val q = URLEncoder.encode(text.take(500), "UTF-8")
                    val resp = getText(
                        "https://api.mymemory.translated.net/get?q=$q&langpair=en|$target", timeoutMs
                    )
                    val out = JSONObject(resp).optJSONObject("responseData")?.optString("translatedText", "") ?: ""
                    if (out.isNotBlank()) {
                        main.post { callback(out, null) }
                        return@Thread
                    }
                    throw Exception("MyMemory kosong")
                } catch (e2: Exception) {
                    main.post { callback(null, "Gagal menerjemahkan: ${e2.message}") }
                }
            }
        }.start()
    }
}
