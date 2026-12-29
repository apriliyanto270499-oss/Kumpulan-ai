package com.kumpulanai.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit

data class ChatStreamResult(
    val text: String,
    val sources: List<WebSource> = emptyList()
)

data class TestKeyResult(
    val ok: Boolean,
    val message: String
)

class ApiClient {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(25, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun checkServerStatus(serverBaseUrl: String): TestKeyResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/status")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) {
                    return@withContext TestKeyResult(false, "HTTP ${res.code}: $body")
                }
                val obj = JSONObject(body)
                val hasKey = obj.optBoolean("hasServerGeminiKey", false)
                TestKeyResult(true, if (hasKey) "Server aktif & Gemini bawaan siap!" else "Server aktif (tambahkan kunci API pribadi).")
            }
        } catch (e: Exception) {
            TestKeyResult(false, e.message ?: "Gagal menghubungi server.")
        }
    }

    suspend fun testApiKey(
        serverBaseUrl: String,
        providerId: String,
        apiKey: String,
        customEndpoint: String,
        model: String
    ): TestKeyResult = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("provider", providerId)
                put("apiKey", apiKey)
                if (providerId == "custom") put("customEndpoint", customEndpoint)
                put("model", model)
            }
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/test-key")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                val obj = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
                val ok = obj.optBoolean("ok", res.isSuccessful)
                val msg = obj.optString("message", if (ok) "Terhubung." else "Koneksi gagal (HTTP ${res.code}).")
                TestKeyResult(ok, msg)
            }
        } catch (e: Exception) {
            TestKeyResult(false, e.message ?: "Gagal menguji kunci API.")
        }
    }

    suspend fun streamChat(
        serverBaseUrl: String,
        providerId: String,
        modelId: String,
        messages: List<ChatMessage>,
        systemInstruction: String,
        apiKeys: Map<String, String>,
        customEndpoint: String,
        useWebSearch: Boolean,
        onRegisterCall: (Call) -> Unit,
        onChunk: (String) -> Unit
    ): ChatStreamResult = withContext(Dispatchers.IO) {
        val msgArray = JSONArray()
        messages.forEach { m ->
            val obj = JSONObject()
            obj.put("role", m.role)
            if (m.attachments.isEmpty()) {
                val textContent = if (m.parallelReplies.isNotEmpty()) {
                    m.parallelReplies.firstOrNull { it.error.isNullOrBlank() }?.content
                        ?: m.parallelReplies.first().content
                } else {
                    m.content
                }
                obj.put("content", textContent)
            } else {
                val parts = JSONArray()
                if (m.content.isNotBlank()) {
                    parts.put(JSONObject().put("type", "text").put("text", m.content))
                }
                m.attachments.forEach { att ->
                    val p = JSONObject()
                        .put("type", att.type)
                        .put("mime_type", att.mimeType)
                        .put("name", att.name)
                        .put("data", att.base64Data)
                    if (!att.textContent.isNullOrBlank()) p.put("textContent", att.textContent)
                    parts.put(p)
                }
                obj.put("content", parts)
            }
            msgArray.put(obj)
        }

        val bodyJson = JSONObject().apply {
            put("provider", providerId)
            put("model", modelId)
            put("messages", msgArray)
            put("systemInstruction", systemInstruction)
            put("stream", true)
            put("useWebSearch", useWebSearch)
        }

        val reqBuilder = Request.Builder()
            .url("${serverBaseUrl.trimEnd('/')}/api/chat")
            .header("Content-Type", "application/json")
            .post(bodyJson.toString().toRequestBody(jsonMedia))

        val key = apiKeys[providerId].orEmpty().trim()
        when (providerId) {
            "gemini" -> if (key.isNotBlank()) reqBuilder.header("x-gemini-key", key)
            "openai" -> if (key.isNotBlank()) reqBuilder.header("x-openai-key", key)
            "anthropic" -> if (key.isNotBlank()) reqBuilder.header("x-anthropic-key", key)
            "groq" -> if (key.isNotBlank()) reqBuilder.header("x-groq-key", key)
            "deepseek" -> if (key.isNotBlank()) reqBuilder.header("x-deepseek-key", key)
            "hf-chat" -> {
                val hf = apiKeys["huggingface"].orEmpty().ifBlank { key }
                if (hf.isNotBlank()) reqBuilder.header("x-hf-token", hf)
            }
            "custom" -> {
                if (key.isNotBlank()) reqBuilder.header("x-custom-key", key)
                if (customEndpoint.isNotBlank()) reqBuilder.header("x-custom-endpoint", customEndpoint.trim())
            }
            else -> if (key.isNotBlank()) reqBuilder.header("x-provider-key", key)
        }

        val call = client.newCall(reqBuilder.build())
        withContext(Dispatchers.Main) { onRegisterCall(call) }

        val accumulated = StringBuilder()
        val sources = mutableListOf<WebSource>()

        call.execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                val msg = try {
                    JSONObject(errBody).optString("error", errBody)
                } catch (_: Exception) {
                    errBody.ifBlank { "HTTP ${res.code}" }
                }
                throw RuntimeException(msg)
            }
            val stream = res.body?.byteStream() ?: throw RuntimeException("Respons server kosong.")
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val dataStr = trimmed.removePrefix("data:").trim()
                    if (dataStr.isBlank() || dataStr == "[DONE]") continue
                    val parsed = try { JSONObject(dataStr) } catch (_: Exception) { continue }
                    if (parsed.has("error")) {
                        throw RuntimeException(parsed.optString("error", "Kesalahan streaming AI."))
                    }
                    val text = parsed.optString("text", "")
                    if (text.isNotEmpty()) {
                        accumulated.append(text)
                        val snapshot = accumulated.toString()
                        withContext(Dispatchers.Main) { onChunk(snapshot) }
                    }
                    val srcArr = parsed.optJSONArray("sources")
                    if (srcArr != null) {
                        sources.clear()
                        for (i in 0 until srcArr.length()) {
                            val s = srcArr.optJSONObject(i) ?: continue
                            val u = s.optString("url", "")
                            if (u.isNotBlank()) sources.add(WebSource(u, s.optString("title", "")))
                        }
                    }
                }
            }
        }
        ChatStreamResult(accumulated.toString(), sources)
    }

    suspend fun generateImage(
        serverBaseUrl: String,
        hfToken: String,
        model: String,
        prompt: String,
        width: Int,
        height: Int
    ): GeneratedImage = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("model", model)
            put("prompt", prompt)
            put("width", width)
            put("height", height)
        }
        val reqBuilder = Request.Builder()
            .url("${serverBaseUrl.trimEnd('/')}/api/generate-image")
            .post(payload.toString().toRequestBody(jsonMedia))
        if (hfToken.isNotBlank()) reqBuilder.header("x-hf-token", hfToken.trim())

        client.newCall(reqBuilder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            val obj = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
            if (!res.isSuccessful) {
                throw RuntimeException(obj.optString("error", "Gagal membuat gambar (HTTP ${res.code})."))
            }
            GeneratedImage(
                id = "img_${System.currentTimeMillis()}",
                prompt = prompt,
                model = obj.optString("model", model),
                mimeType = obj.optString("mimeType", "image/png"),
                base64Data = obj.optString("imageBase64", "")
            )
        }
    }

    suspend fun generateTts(
        serverBaseUrl: String,
        engine: String,
        text: String,
        voice: String,
        style: String,
        geminiKey: String,
        hfToken: String
    ): Pair<String, String> = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("engine", engine)
            put("text", text)
            put("voice", voice)
            put("language", "id-ID")
            put("style", style)
        }
        val reqBuilder = Request.Builder()
            .url("${serverBaseUrl.trimEnd('/')}/api/tts")
            .post(payload.toString().toRequestBody(jsonMedia))
        if (geminiKey.isNotBlank()) reqBuilder.header("x-gemini-key", geminiKey.trim())
        if (hfToken.isNotBlank()) reqBuilder.header("x-hf-token", hfToken.trim())

        client.newCall(reqBuilder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            val obj = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
            if (!res.isSuccessful) {
                throw RuntimeException(obj.optString("error", "Gagal membuat suara (HTTP ${res.code})."))
            }
            obj.optString("audioBase64", "") to obj.optString("mimeType", "audio/wav")
        }
    }

    suspend fun generateAnimation(
        serverBaseUrl: String,
        prompt: String,
        style: String,
        durationSec: Int,
        geminiKey: String
    ): GeneratedAnimation = withContext(Dispatchers.IO) {
        val payload = JSONObject().apply {
            put("prompt", prompt)
            put("style", style)
            put("duration", durationSec)
        }
        val reqBuilder = Request.Builder()
            .url("${serverBaseUrl.trimEnd('/')}/api/generate-animation")
            .post(payload.toString().toRequestBody(jsonMedia))
        if (geminiKey.isNotBlank()) reqBuilder.header("x-gemini-key", geminiKey.trim())

        client.newCall(reqBuilder.build()).execute().use { res ->
            val body = res.body?.string().orEmpty()
            val obj = try { JSONObject(body) } catch (_: Exception) { JSONObject() }
            if (!res.isSuccessful) {
                throw RuntimeException(obj.optString("error", "Gagal membuat animasi (HTTP ${res.code})."))
            }
            GeneratedAnimation(
                id = "anim_${System.currentTimeMillis()}",
                title = obj.optString("title", "Animasi AI"),
                summary = obj.optString("summary", ""),
                narrationScript = obj.optString("narrationScript", ""),
                code = obj.optString("code", ""),
                durationSec = durationSec
            )
        }
    }
}
