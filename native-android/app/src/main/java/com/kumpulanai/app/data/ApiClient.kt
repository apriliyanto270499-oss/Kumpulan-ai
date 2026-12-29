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

    private fun resolvePublicGeminiModel(modelId: String): String = when (modelId.trim()) {
        "gemini-helium", "" -> "gemini-2.5-flash"
        "gemini-3.5-flash-lite" -> "gemini-2.5-flash-lite"
        else -> modelId.trim()
    }

    private fun parseReadableError(raw: String, code: Int, providerName: String = "AI"): String {
        val trimmed = raw.trim()
        if (trimmed.startsWith("<!DOCTYPE", ignoreCase = true) || trimmed.startsWith("<html", ignoreCase = true)) {
            return "Server proxy belum aktif (HTTP $code). Tempel kunci API gratis Anda di Pusat Kunci API agar berjalan langsung dari HP."
        }
        val extracted = try {
            val obj = JSONObject(trimmed)
            val errObj = obj.optJSONObject("error")
            errObj?.optString("message")?.ifBlank { null }
                ?: obj.optString("error").ifBlank { null }
                ?: obj.optString("message").ifBlank { null }
                ?: trimmed
        } catch (_: Exception) {
            trimmed
        }
        return when (code) {
            401, 403 -> "Kunci API $providerName tidak valid atau ditolak (HTTP $code). Periksa kunci di Pusat Kunci API."
            402 -> "Kuota/saldo $providerName habis (HTTP 402). Pilih model gratis atau ganti ke Gemini / Groq."
            404 -> extracted.ifBlank { "Model atau endpoint $providerName tidak ditemukan (HTTP 404). Coba pilih model lain." }
            429 -> "Batas permintaan sementara $providerName tercapai (HTTP 429). Tunggu sebentar atau ganti model lain."
            else -> extracted.ifBlank { "Kesalahan server $providerName (HTTP $code)." }
        }
    }

    private fun friendlyNetworkException(e: Exception, providerName: String, endpointHint: String = ""): String {
        val msg = e.message.orEmpty()
        return when {
            msg.contains("127.0.0.1") || msg.contains("localhost", ignoreCase = true) ->
                "Tidak ada server AI lokal aktif di HP ($endpointHint). Ganti AI ke Gemini/Groq/OpenRouter, atau masukkan IP PC Ollama Anda."
            e is java.net.ConnectException ->
                "Tidak dapat terhubung ke $providerName. Pastikan server tujuan aktif & internet lancar."
            e is java.net.UnknownHostException ->
                "Koneksi internet tidak tersedia atau server $providerName tidak terjangkau."
            e is java.net.SocketTimeoutException ->
                "Koneksi ke $providerName timeout. Coba kirim ulang atau pilih model yang lebih cepat."
            else -> msg.ifBlank { "Gagal menghubungi $providerName." }
        }
    }

    suspend fun checkServerStatus(serverBaseUrl: String): TestKeyResult = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/status")
                .get()
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful || body.trimStart().startsWith("<")) {
                    return@withContext TestKeyResult(
                        false,
                        "Server proxy belum aktif (HTTP ${res.code}). Gunakan kunci API pribadi agar berjalan langsung dari HP."
                    )
                }
                val obj = JSONObject(body)
                val hasKey = obj.optBoolean("hasServerGeminiKey", false)
                TestKeyResult(
                    true,
                    if (hasKey) "Server aktif & Gemini bawaan siap!" else "Server aktif (tambahkan kunci API pribadi)."
                )
            }
        } catch (e: Exception) {
            TestKeyResult(false, "Server tidak terjangkau (${e.message ?: "offline"}). Gunakan kunci API pribadi untuk mode langsung.")
        }
    }

    suspend fun testApiKey(
        serverBaseUrl: String,
        providerId: String,
        apiKey: String,
        customEndpoint: String,
        model: String
    ): TestKeyResult = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        try {
            // 1. Direct Gemini test when user provides a Gemini API key
            if (providerId == "gemini" && trimmedKey.isNotBlank()) {
                val targetModel = resolvePublicGeminiModel(model)
                val payload = JSONObject().put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put("parts", JSONArray().put(JSONObject().put("text", "Balas OK")))
                    )
                )
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$targetModel:generateContent?key=$trimmedKey")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext TestKeyResult(false, parseReadableError(body, res.code))
                    }
                    return@withContext TestKeyResult(true, "Kunci Gemini aktif & terverifikasi langsung!")
                }
            }

            // 2. Direct Hugging Face whoami test
            if (providerId == "huggingface") {
                if (trimmedKey.isBlank()) {
                    return@withContext TestKeyResult(false, "Masukkan token Hugging Face (hf_...) terlebih dahulu.")
                }
                val req = Request.Builder()
                    .url("https://huggingface.co/api/whoami-v2")
                    .header("Authorization", "Bearer $trimmedKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext TestKeyResult(false, parseReadableError(body, res.code))
                    }
                    val name = runCatching { JSONObject(body).optString("name", "") }.getOrDefault("")
                    val suffix = if (name.isNotBlank()) " (@$name)" else ""
                    return@withContext TestKeyResult(true, "Token Hugging Face valid$suffix!")
                }
            }

            // 3. Direct Anthropic test
            if (providerId == "anthropic") {
                if (trimmedKey.isBlank()) {
                    return@withContext TestKeyResult(false, "Masukkan kunci API Anthropic terlebih dahulu.")
                }
                val payload = JSONObject()
                    .put("model", model.ifBlank { "claude-3-5-haiku-20241022" })
                    .put("max_tokens", 5)
                    .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Hi")))
                val req = Request.Builder()
                    .url("https://api.anthropic.com/v1/messages")
                    .header("x-api-key", trimmedKey)
                    .header("anthropic-version", "2023-06-01")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        return@withContext TestKeyResult(false, parseReadableError(body, res.code))
                    }
                    return@withContext TestKeyResult(true, "Kunci Anthropic Claude valid!")
                }
            }

            // 4. Direct OpenAI-compatible & Custom endpoint test
            if (providerId != "gemini") {
                val baseUrl = if (providerId == "custom") {
                    customEndpoint.trim().trimEnd('/')
                } else {
                    AiCatalog.findProvider(providerId).baseUrl.trimEnd('/')
                }
                if (trimmedKey.isBlank() && providerId != "custom") {
                    return@withContext TestKeyResult(false, "Masukkan kunci API terlebih dahulu.")
                }
                val reqBuilder = Request.Builder().url("$baseUrl/models").get()
                if (trimmedKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $trimmedKey")
                client.newCall(reqBuilder.build()).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (res.isSuccessful) {
                        val count = runCatching { JSONObject(body).optJSONArray("data")?.length() ?: 0 }.getOrDefault(0)
                        val msg = if (count > 0) "Terhubung langsung! $count model tersedia." else "Terhubung langsung & siap dipakai!"
                        return@withContext TestKeyResult(true, msg)
                    }
                    if (res.code == 404 || res.code == 405) {
                        val chatPayload = JSONObject()
                            .put("model", model.ifBlank { "sonar" })
                            .put("max_tokens", 4)
                            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Hi")))
                        val chatReq = Request.Builder()
                            .url("$baseUrl/chat/completions")
                            .apply { if (trimmedKey.isNotBlank()) header("Authorization", "Bearer $trimmedKey") }
                            .post(chatPayload.toString().toRequestBody(jsonMedia))
                            .build()
                        client.newCall(chatReq).execute().use { cr ->
                            val cBody = cr.body?.string().orEmpty()
                            if (!cr.isSuccessful) {
                                return@withContext TestKeyResult(false, parseReadableError(cBody, cr.code))
                            }
                            return@withContext TestKeyResult(true, "Terhubung langsung & siap dipakai!")
                        }
                    }
                    return@withContext TestKeyResult(false, parseReadableError(body, res.code))
                }
            }

            // 5. Fallback to backend server status check for key-less Gemini
            val payload = JSONObject().put("provider", providerId).put("model", model)
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/test-key")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful || body.trimStart().startsWith("<")) {
                    return@withContext TestKeyResult(false, parseReadableError(body, res.code))
                }
                val obj = JSONObject(body)
                TestKeyResult(obj.optBoolean("ok", true), obj.optString("message", "Terhubung."))
            }
        } catch (e: Exception) {
            TestKeyResult(false, e.message ?: "Gagal menguji koneksi.")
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
        val directKey = when (providerId) {
            "hf-chat" -> apiKeys["huggingface"].orEmpty().ifBlank { apiKeys["hf-chat"].orEmpty() }
            else -> apiKeys[providerId].orEmpty()
        }.trim()

        // Prefer DIRECT HTTPS calls from Android whenever key is present (or provider is custom/Ollama)
        if (providerId == "gemini" && directKey.isNotBlank()) {
            return@withContext streamGeminiDirect(
                apiKey = directKey,
                modelId = modelId,
                messages = messages,
                systemInstruction = systemInstruction,
                useWebSearch = useWebSearch,
                onRegisterCall = onRegisterCall,
                onChunk = onChunk
            )
        }
        if (providerId == "anthropic" && directKey.isNotBlank()) {
            return@withContext streamAnthropicDirect(
                apiKey = directKey,
                modelId = modelId,
                messages = messages,
                systemInstruction = systemInstruction,
                onRegisterCall = onRegisterCall,
                onChunk = onChunk
            )
        }
        if (providerId != "gemini" && providerId != "anthropic" && (directKey.isNotBlank() || providerId == "custom")) {
            val baseUrl = if (providerId == "custom") {
                customEndpoint.trim().trimEnd('/')
            } else {
                AiCatalog.findProvider(providerId).baseUrl.trimEnd('/')
            }
            if (baseUrl.isBlank() || (!baseUrl.startsWith("http://") && !baseUrl.startsWith("https://"))) {
                throw RuntimeException("URL Endpoint kustom belum valid. Buka Pusat Kunci API untuk mengaturnya.")
            }
            return@withContext streamOpenAiCompatibleDirect(
                baseUrl = baseUrl,
                apiKey = directKey,
                providerId = providerId,
                modelId = modelId,
                messages = messages,
                systemInstruction = systemInstruction,
                onRegisterCall = onRegisterCall,
                onChunk = onChunk
            )
        }

        if (providerId != "gemini" && directKey.isBlank()) {
            val provName = AiCatalog.findProvider(providerId).name
            throw RuntimeException("Kunci API $provName belum diisi. Buka Pusat Kunci API untuk menempelkan kunci Anda.")
        }

        // Keyless Gemini mode via backend proxy
        streamViaBackendProxy(
            serverBaseUrl = serverBaseUrl,
            providerId = providerId,
            modelId = modelId,
            messages = messages,
            systemInstruction = systemInstruction,
            apiKeys = apiKeys,
            customEndpoint = customEndpoint,
            useWebSearch = useWebSearch,
            onRegisterCall = onRegisterCall,
            onChunk = onChunk
        )
    }

    private suspend fun streamGeminiDirect(
        apiKey: String,
        modelId: String,
        messages: List<ChatMessage>,
        systemInstruction: String,
        useWebSearch: Boolean,
        onRegisterCall: (Call) -> Unit,
        onChunk: (String) -> Unit
    ): ChatStreamResult = withContext(Dispatchers.IO) {
        val contents = JSONArray()
        messages.forEach { m ->
            val role = if (m.role == "assistant") "model" else "user"
            val parts = JSONArray()
            val textBody = if (m.parallelReplies.isNotEmpty()) {
                m.parallelReplies.firstOrNull { it.error.isNullOrBlank() }?.content ?: m.parallelReplies.first().content
            } else {
                m.content
            }
            if (textBody.isNotBlank()) parts.put(JSONObject().put("text", textBody))
            m.attachments.forEach { att ->
                if (!att.textContent.isNullOrBlank()) {
                    parts.put(JSONObject().put("text", "\n--- File: ${att.name} ---\n${att.textContent}\n"))
                } else if (att.base64Data.isNotBlank()) {
                    parts.put(
                        JSONObject().put(
                            "inline_data",
                            JSONObject().put("mime_type", att.mimeType).put("data", att.base64Data)
                        )
                    )
                }
            }
            if (parts.length() == 0) parts.put(JSONObject().put("text", ""))
            contents.put(JSONObject().put("role", role).put("parts", parts))
        }

        val payload = JSONObject().put("contents", contents)
        if (systemInstruction.isNotBlank()) {
            payload.put(
                "system_instruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", systemInstruction)))
            )
        }
        if (useWebSearch) {
            payload.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
        }

        val targetModel = resolvePublicGeminiModel(modelId)
        val req = Request.Builder()
            .url("https://generativelanguage.googleapis.com/v1beta/models/$targetModel:streamGenerateContent?alt=sse&key=$apiKey")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        val call = client.newCall(req)
        withContext(Dispatchers.Main) { onRegisterCall(call) }

        val accumulated = StringBuilder()
        val sources = mutableListOf<WebSource>()
        val seenUrls = mutableSetOf<String>()

        call.execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                throw RuntimeException(parseReadableError(errBody, res.code))
            }
            val stream = res.body?.byteStream() ?: throw RuntimeException("Respons Gemini kosong.")
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val dataStr = trimmed.removePrefix("data:").trim()
                    if (dataStr.isBlank() || dataStr == "[DONE]") continue
                    val parsed = try { JSONObject(dataStr) } catch (_: Exception) { continue }
                    val candidates = parsed.optJSONArray("candidates") ?: continue
                    val first = candidates.optJSONObject(0) ?: continue
                    val parts = first.optJSONObject("content")?.optJSONArray("parts")
                    if (parts != null) {
                        for (i in 0 until parts.length()) {
                            val chunkText = parts.optJSONObject(i)?.optString("text", "").orEmpty()
                            if (chunkText.isNotEmpty()) {
                                accumulated.append(chunkText)
                                val snap = accumulated.toString()
                                withContext(Dispatchers.Main) { onChunk(snap) }
                            }
                        }
                    }
                    val chunks = first.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
                    if (chunks != null) {
                        for (i in 0 until chunks.length()) {
                            val web = chunks.optJSONObject(i)?.optJSONObject("web") ?: continue
                            val url = web.optString("uri", "")
                            if (url.isNotBlank() && seenUrls.add(url)) {
                                sources.add(WebSource(url = url, title = web.optString("title", "")))
                            }
                        }
                    }
                }
            }
        }
        ChatStreamResult(accumulated.toString(), sources.take(8))
    }

    private suspend fun streamOpenAiCompatibleDirect(
        baseUrl: String,
        apiKey: String,
        providerId: String,
        modelId: String,
        messages: List<ChatMessage>,
        systemInstruction: String,
        onRegisterCall: (Call) -> Unit,
        onChunk: (String) -> Unit
    ): ChatStreamResult = withContext(Dispatchers.IO) {
        val formatted = JSONArray()
        if (systemInstruction.isNotBlank()) {
            formatted.put(JSONObject().put("role", "system").put("content", systemInstruction))
        }
        messages.forEach { m ->
            val textBody = if (m.parallelReplies.isNotEmpty()) {
                m.parallelReplies.firstOrNull { it.error.isNullOrBlank() }?.content ?: m.parallelReplies.first().content
            } else {
                m.content
            }
            if (m.attachments.isEmpty()) {
                formatted.put(JSONObject().put("role", m.role).put("content", textBody))
            } else {
                val parts = JSONArray()
                if (textBody.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", textBody))
                m.attachments.forEach { att ->
                    if (!att.textContent.isNullOrBlank()) {
                        parts.put(JSONObject().put("type", "text").put("text", "\n--- File: ${att.name} ---\n${att.textContent}\n"))
                    } else if (att.type == "image" && providerId != "deepseek" && att.base64Data.isNotBlank()) {
                        parts.put(
                            JSONObject()
                                .put("type", "image_url")
                                .put("image_url", JSONObject().put("url", "data:${att.mimeType};base64,${att.base64Data}"))
                        )
                    } else {
                        parts.put(JSONObject().put("type", "text").put("text", "[Lampiran: ${att.name} (${att.mimeType})]"))
                    }
                }
                formatted.put(JSONObject().put("role", m.role).put("content", parts))
            }
        }

        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", formatted)
            .put("stream", true)

        val provName = AiCatalog.findProvider(providerId).shortName
        val reqBuilder = Request.Builder()
            .url("${baseUrl.trimEnd('/')}/chat/completions")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
        if (apiKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $apiKey")
        if (providerId == "openrouter") {
            reqBuilder.header("HTTP-Referer", "https://kumpulan-ai.app")
            reqBuilder.header("X-Title", "Kumpulan AI Android")
        }

        val call = client.newCall(reqBuilder.build())
        withContext(Dispatchers.Main) { onRegisterCall(call) }

        val accumulated = StringBuilder()
        try {
            call.execute().use { res ->
                if (!res.isSuccessful) {
                    val errBody = res.body?.string().orEmpty()
                    throw RuntimeException(parseReadableError(errBody, res.code, provName))
                }
                val stream = res.body?.byteStream() ?: throw RuntimeException("Respons server $provName kosong.")
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val trimmed = line?.trim().orEmpty()
                        if (!trimmed.startsWith("data:")) continue
                        val dataStr = trimmed.removePrefix("data:").trim()
                        if (dataStr.isBlank() || dataStr == "[DONE]") continue
                        val parsed = try { JSONObject(dataStr) } catch (_: Exception) { continue }
                        if (parsed.has("error")) {
                            val errObj = parsed.optJSONObject("error")
                            val errMsg = errObj?.optString("message")?.ifBlank { null }
                                ?: parsed.optString("error").ifBlank { null }
                                ?: "Terjadi kesalahan streaming dari $provName."
                            throw RuntimeException(errMsg)
                        }
                        val choices = parsed.optJSONArray("choices") ?: continue
                        val delta = choices.optJSONObject(0)?.optJSONObject("delta")?.optString("content", "").orEmpty()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            val snap = accumulated.toString()
                            withContext(Dispatchers.Main) { onChunk(snap) }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            if (e is RuntimeException && e.message?.contains("HTTP") == true) throw e
            if (e is java.io.IOException) {
                throw RuntimeException(friendlyNetworkException(e, provName, baseUrl))
            }
            throw e
        }
        ChatStreamResult(accumulated.toString(), emptyList())
    }

    private suspend fun streamAnthropicDirect(
        apiKey: String,
        modelId: String,
        messages: List<ChatMessage>,
        systemInstruction: String,
        onRegisterCall: (Call) -> Unit,
        onChunk: (String) -> Unit
    ): ChatStreamResult = withContext(Dispatchers.IO) {
        val anthropicMsgs = JSONArray()
        messages.forEach { m ->
            val role = if (m.role == "assistant") "assistant" else "user"
            val textBody = if (m.parallelReplies.isNotEmpty()) {
                m.parallelReplies.firstOrNull { it.error.isNullOrBlank() }?.content ?: m.parallelReplies.first().content
            } else {
                m.content
            }
            if (m.attachments.isEmpty()) {
                anthropicMsgs.put(JSONObject().put("role", role).put("content", textBody))
            } else {
                val parts = JSONArray()
                if (textBody.isNotBlank()) parts.put(JSONObject().put("type", "text").put("text", textBody))
                m.attachments.forEach { att ->
                    if (att.type == "image" && att.base64Data.isNotBlank()) {
                        parts.put(
                            JSONObject().put("type", "image").put(
                                "source",
                                JSONObject().put("type", "base64").put("media_type", att.mimeType).put("data", att.base64Data)
                            )
                        )
                    } else if (!att.textContent.isNullOrBlank()) {
                        parts.put(JSONObject().put("type", "text").put("text", "\n--- File: ${att.name} ---\n${att.textContent}\n"))
                    }
                }
                anthropicMsgs.put(JSONObject().put("role", role).put("content", parts))
            }
        }

        val payload = JSONObject()
            .put("model", modelId)
            .put("max_tokens", 4096)
            .put("messages", anthropicMsgs)
            .put("stream", true)
        if (systemInstruction.isNotBlank()) payload.put("system", systemInstruction)

        val req = Request.Builder()
            .url("https://api.anthropic.com/v1/messages")
            .header("x-api-key", apiKey)
            .header("anthropic-version", "2023-06-01")
            .header("Content-Type", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        val call = client.newCall(req)
        withContext(Dispatchers.Main) { onRegisterCall(call) }

        val accumulated = StringBuilder()
        call.execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                throw RuntimeException(parseReadableError(errBody, res.code))
            }
            val stream = res.body?.byteStream() ?: throw RuntimeException("Respons Claude kosong.")
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    val trimmed = line?.trim().orEmpty()
                    if (!trimmed.startsWith("data:")) continue
                    val dataStr = trimmed.removePrefix("data:").trim()
                    if (dataStr.isBlank()) continue
                    val parsed = try { JSONObject(dataStr) } catch (_: Exception) { continue }
                    if (parsed.optString("type") == "content_block_delta") {
                        val delta = parsed.optJSONObject("delta")?.optString("text", "").orEmpty()
                        if (delta.isNotEmpty()) {
                            accumulated.append(delta)
                            val snap = accumulated.toString()
                            withContext(Dispatchers.Main) { onChunk(snap) }
                        }
                    }
                }
            }
        }
        ChatStreamResult(accumulated.toString(), emptyList())
    }

    private suspend fun streamViaBackendProxy(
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
        if (providerId == "gemini" && key.isNotBlank()) reqBuilder.header("x-gemini-key", key)
        if (providerId == "custom" && customEndpoint.isNotBlank()) reqBuilder.header("x-custom-endpoint", customEndpoint.trim())

        val call = client.newCall(reqBuilder.build())
        withContext(Dispatchers.Main) { onRegisterCall(call) }

        val accumulated = StringBuilder()
        val sources = mutableListOf<WebSource>()

        call.execute().use { res ->
            if (!res.isSuccessful) {
                val errBody = res.body?.string().orEmpty()
                throw RuntimeException(parseReadableError(errBody, res.code))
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
        val token = hfToken.trim()
        if (token.isNotBlank()) {
            val payload = JSONObject()
                .put("inputs", prompt)
                .put("parameters", JSONObject().put("width", width).put("height", height))
            val req = Request.Builder()
                .url("https://router.huggingface.co/hf-inference/models/$model")
                .header("Authorization", "Bearer $token")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val err = res.body?.string().orEmpty()
                    if (res.code == 503) {
                        throw RuntimeException("Model gambar sedang dimuat di Hugging Face. Coba tekan Buat Gambar sekali lagi.")
                    }
                    throw RuntimeException(parseReadableError(err, res.code))
                }
                val bytes = res.body?.bytes() ?: throw RuntimeException("Gambar kosong.")
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                return@withContext GeneratedImage(
                    id = "img_${System.currentTimeMillis()}",
                    prompt = prompt,
                    model = model,
                    mimeType = res.header("Content-Type") ?: "image/png",
                    base64Data = b64
                )
            }
        }
        throw RuntimeException("Token Hugging Face gratis (hf_...) belum diisi. Buka Pusat Kunci API untuk mengisinya.")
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
        if (engine == "kokoro") {
            val token = hfToken.trim()
            if (token.isBlank()) {
                throw RuntimeException("Token Hugging Face belum diisi. Gunakan Suara HP (Offline) atau isi token HF gratis di Pusat Kunci API.")
            }
            val req = Request.Builder()
                .url("https://router.huggingface.co/hf-inference/models/hexgrad/Kokoro-82M")
                .header("Authorization", "Bearer $token")
                .post(JSONObject().put("inputs", text).toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    val err = res.body?.string().orEmpty()
                    throw RuntimeException(parseReadableError(err, res.code))
                }
                val bytes = res.body?.bytes() ?: throw RuntimeException("Audio kosong.")
                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                return@withContext b64 to (res.header("Content-Type") ?: "audio/flac")
            }
        }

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
            if (!res.isSuccessful || body.trimStart().startsWith("<")) {
                throw RuntimeException(parseReadableError(body, res.code))
            }
            val obj = JSONObject(body)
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
        val gKey = geminiKey.trim()
        if (gKey.isNotBlank()) {
            val sys = """
                Anda adalah creative coder HTML5 Canvas 2D.
                Buat isi tubuh fungsi JavaScript drawFrame(ctx, w, h, t, duration) tanpa pembungkus function.
                Kembalikan HANYA JSON valid: {"title":"...","summary":"...","narrationScript":"...","code":"..."}.
            """.trimIndent()
            val payload = JSONObject()
                .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
                .put(
                    "contents",
                    JSONArray().put(
                        JSONObject().put(
                            "parts",
                            JSONArray().put(
                                JSONObject().put("text", "Buat animasi Canvas 2D durasi ${durationSec}s gaya $style: $prompt")
                            )
                        )
                    )
                )
                .put("generationConfig", JSONObject().put("responseMimeType", "application/json"))

            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$gKey")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            client.newCall(req).execute().use { res ->
                val body = res.body?.string().orEmpty()
                if (!res.isSuccessful) throw RuntimeException(parseReadableError(body, res.code))
                val root = JSONObject(body)
                val rawJson = root.optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")
                    ?.optJSONObject(0)?.optString("text", "{}").orEmpty()
                val parsed = JSONObject(rawJson)
                return@withContext GeneratedAnimation(
                    id = "anim_${System.currentTimeMillis()}",
                    title = parsed.optString("title", "Animasi AI"),
                    summary = parsed.optString("summary", ""),
                    narrationScript = parsed.optString("narrationScript", ""),
                    code = parsed.optString("code", ""),
                    durationSec = durationSec
                )
            }
        }

        val payload = JSONObject().apply {
            put("prompt", prompt)
            put("style", style)
            put("duration", durationSec)
        }
        val req = Request.Builder()
            .url("${serverBaseUrl.trimEnd('/')}/api/generate-animation")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()

        client.newCall(req).execute().use { res ->
            val body = res.body?.string().orEmpty()
            if (!res.isSuccessful || body.trimStart().startsWith("<")) {
                throw RuntimeException(parseReadableError(body, res.code))
            }
            val obj = JSONObject(body)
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
