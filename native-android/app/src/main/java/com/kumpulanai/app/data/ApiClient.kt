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
    val sources: List<WebSource> = emptyList(),
    val usedModelId: String = ""
)

data class TestKeyResult(
    val ok: Boolean,
    val message: String,
    val discoveredModels: List<AiModelOption> = emptyList()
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
        val lower = extracted.lowercase()
        if (providerName.contains("Hugging Face", ignoreCase = true) || providerName.contains("Kokoro", ignoreCase = true)) {
            if (code == 401) {
                return "Token Hugging Face tidak valid (HTTP 401). Periksa token hf_... di Pusat Kunci API."
            }
            if (code == 403 && (lower.contains("permission") || lower.contains("inference") || lower.contains("scope"))) {
                return "Token Hugging Face belum punya izin Inference Providers. Buka huggingface.co/settings/tokens → Fine-grained → centang 'Make calls to Inference Providers'."
            }
            if (code == 402) {
                return "Kredit gratis bulanan Hugging Face habis (HTTP 402). Ganti ke mesin Gemini Image atau Suara HP/Gemini TTS."
            }
        }
        return when (code) {
            401, 403 -> "Kunci API $providerName tidak valid atau ditolak (HTTP $code). Periksa kunci di Pusat Kunci API."
            402 -> "Kuota/saldo $providerName habis (HTTP 402). Pilih model gratis atau ganti ke Gemini."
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

    private fun isModelUnavailableError(msg: String): Boolean {
        val lower = msg.lowercase()
        return lower.contains("does not exist") ||
            lower.contains("do not have access") ||
            lower.contains("model_not_found") ||
            lower.contains("not_found") ||
            lower.contains("decommissioned") ||
            lower.contains("deprecated") ||
            lower.contains("not found") ||
            lower.contains("unknown model") ||
            lower.contains("invalid model") ||
            lower.contains("unsupported model") ||
            lower.contains("model unavailable") ||
            (lower.contains("model") && lower.contains("tidak ditemukan")) ||
            lower.contains("no endpoints found")
    }

    private fun isChatCapableModelId(id: String): Boolean {
        val lower = id.lowercase()
        val blocked = listOf(
            "whisper", "guard", "embed", "tts", "moderation",
            "dall-e", "audio", "realtime", "transcribe", "speech",
            "imagen", "veo", "aqa", "bison", "gecko"
        )
        return id.isNotBlank() && blocked.none { lower.contains(it) }
    }

    suspend fun fetchLiveModels(
        providerId: String,
        apiKey: String,
        customEndpoint: String = ""
    ): List<AiModelOption> = withContext(Dispatchers.IO) {
        val trimmedKey = apiKey.trim()
        if (providerId == "anthropic") return@withContext emptyList()
        if (providerId == "gemini") {
            if (trimmedKey.isBlank()) return@withContext emptyList()
            return@withContext runCatching {
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models?key=$trimmedKey")
                    .get()
                    .build()
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@use emptyList()
                    val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("models") ?: return@use emptyList()
                    val out = mutableListOf<AiModelOption>()
                    for (i in 0 until arr.length()) {
                        val m = arr.optJSONObject(i) ?: continue
                        val rawName = m.optString("name", "").removePrefix("models/")
                        val methods = m.optJSONArray("supportedGenerationMethods")?.toString().orEmpty()
                        if (rawName.contains("gemini", ignoreCase = true) &&
                            methods.contains("generateContent") &&
                            isChatCapableModelId(rawName)
                        ) {
                            val label = m.optString("displayName", rawName).ifBlank { rawName }
                            out.add(AiModelOption(rawName, label))
                        }
                    }
                    out.take(15)
                }
            }.getOrDefault(emptyList())
        }

        val baseUrl = if (providerId == "custom") {
            customEndpoint.trim().trimEnd('/')
        } else {
            AiCatalog.findProvider(providerId).baseUrl.trimEnd('/')
        }
        if (baseUrl.isBlank() || (trimmedKey.isBlank() && providerId != "custom")) return@withContext emptyList()

        runCatching {
            val reqBuilder = Request.Builder().url("$baseUrl/models").get()
            if (trimmedKey.isNotBlank()) reqBuilder.header("Authorization", "Bearer $trimmedKey")
            if (providerId == "openrouter") {
                reqBuilder.header("HTTP-Referer", "https://kumpulan-ai.app")
                reqBuilder.header("X-Title", "Kumpulan AI Android")
            }
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val arr = JSONObject(res.body?.string().orEmpty()).optJSONArray("data") ?: return@use emptyList()
                val rawList = mutableListOf<AiModelOption>()
                for (i in 0 until arr.length()) {
                    val m = arr.optJSONObject(i) ?: continue
                    val id = m.optString("id", "").trim()
                    if (!isChatCapableModelId(id)) continue
                    if (providerId == "openrouter" && !id.endsWith(":free") && id != "openrouter/free") continue
                    val label = m.optString("name", "").ifBlank { id.substringAfterLast('/') }
                    rawList.add(AiModelOption(id, label))
                }
                if (providerId == "openrouter" && rawList.none { it.id == "openrouter/free" }) {
                    rawList.add(0, AiModelOption("openrouter/free", "Auto Free Router (Gratis)"))
                }
                rawList.distinctBy { it.id }.take(24)
            }
        }.getOrDefault(emptyList())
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
                        val live = runCatching {
                            val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                            val list = mutableListOf<AiModelOption>()
                            for (i in 0 until arr.length()) {
                                val id = arr.optJSONObject(i)?.optString("id", "")?.trim().orEmpty()
                                if (isChatCapableModelId(id)) {
                                    if (providerId == "openrouter" && !id.endsWith(":free") && id != "openrouter/free") continue
                                    list.add(AiModelOption(id, id.substringAfterLast('/')))
                                }
                            }
                            list.take(20)
                        }.getOrDefault(emptyList())
                        val count = live.size
                        val msg = if (count > 0) "Terhubung langsung! $count model chat aktif." else "Terhubung langsung & siap dipakai!"
                        return@withContext TestKeyResult(true, msg, live)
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

        val initialModel = resolvePublicGeminiModel(modelId)
        val fallbackOrder = listOf(initialModel, "gemini-2.5-flash", "gemini-2.5-flash-lite", "gemini-2.0-flash").distinct()
        var lastError: Exception? = null

        for ((attemptIdx, targetModel) in fallbackOrder.withIndex()) {
            val req = Request.Builder()
                .url("https://generativelanguage.googleapis.com/v1beta/models/$targetModel:streamGenerateContent?alt=sse&key=$apiKey")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()

            val call = client.newCall(req)
            withContext(Dispatchers.Main) { onRegisterCall(call) }

            val accumulated = StringBuilder()
            val sources = mutableListOf<WebSource>()
            val seenUrls = mutableSetOf<String>()

            try {
                call.execute().use { res ->
                    if (!res.isSuccessful) {
                        val errBody = res.body?.string().orEmpty()
                        throw RuntimeException(parseReadableError(errBody, res.code, "Gemini"))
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
                return@withContext ChatStreamResult(accumulated.toString(), sources.take(8), usedModelId = targetModel)
            } catch (e: Exception) {
                val msg = e.message.orEmpty()
                lastError = if (e is java.io.IOException) {
                    RuntimeException(friendlyNetworkException(e, "Gemini", "generativelanguage.googleapis.com"))
                } else {
                    e
                }
                if (attemptIdx < fallbackOrder.lastIndex && isModelUnavailableError(msg)) {
                    withContext(Dispatchers.Main) { onChunk("") }
                    continue
                }
                throw lastError
            }
        }
        throw (lastError ?: RuntimeException("Gagal menghubungi Gemini."))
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

        val provName = AiCatalog.findProvider(providerId).shortName
        try {
            return@withContext executeOpenAiStreamAttempt(
                baseUrl = baseUrl,
                apiKey = apiKey,
                providerId = providerId,
                provName = provName,
                modelId = modelId,
                formatted = formatted,
                onRegisterCall = onRegisterCall,
                onChunk = onChunk
            )
        } catch (firstErr: Exception) {
            val errMsg = firstErr.message.orEmpty()
            if (isModelUnavailableError(errMsg) && providerId != "custom") {
                val liveModels = fetchLiveModels(providerId, apiKey, baseUrl)
                val preferredFallback = liveModels.firstOrNull {
                    it.id != modelId && (
                        it.id.contains("llama", ignoreCase = true) ||
                            it.id.contains("gpt-oss", ignoreCase = true) ||
                            it.id.contains("qwen", ignoreCase = true) ||
                            it.id == "openrouter/free"
                        )
                } ?: liveModels.firstOrNull { it.id != modelId }

                if (preferredFallback != null) {
                    withContext(Dispatchers.Main) { onChunk("") }
                    return@withContext executeOpenAiStreamAttempt(
                        baseUrl = baseUrl,
                        apiKey = apiKey,
                        providerId = providerId,
                        provName = provName,
                        modelId = preferredFallback.id,
                        formatted = formatted,
                        onRegisterCall = onRegisterCall,
                        onChunk = onChunk
                    )
                }
            }
            throw firstErr
        }
    }

    private suspend fun executeOpenAiStreamAttempt(
        baseUrl: String,
        apiKey: String,
        providerId: String,
        provName: String,
        modelId: String,
        formatted: JSONArray,
        onRegisterCall: (Call) -> Unit,
        onChunk: (String) -> Unit
    ): ChatStreamResult = withContext(Dispatchers.IO) {
        val payload = JSONObject()
            .put("model", modelId)
            .put("messages", formatted)
            .put("stream", true)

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
            if (e is RuntimeException && (e.message?.contains("HTTP") == true || isModelUnavailableError(e.message.orEmpty()))) throw e
            if (e is java.io.IOException) {
                throw RuntimeException(friendlyNetworkException(e, provName, baseUrl))
            }
            throw e
        }
        ChatStreamResult(accumulated.toString(), emptyList(), usedModelId = modelId)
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

    private fun resolveHfProviderRoutes(modelId: String, token: String): List<Pair<String, String>> {
        return runCatching {
            val reqBuilder = Request.Builder()
                .url("https://huggingface.co/api/models/$modelId?expand[]=inferenceProviderMapping")
                .get()
            if (token.isNotBlank()) reqBuilder.header("Authorization", "Bearer $token")
            client.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return@use emptyList()
                val obj = JSONObject(res.body?.string().orEmpty())
                val mapping = obj.optJSONObject("inferenceProviderMapping") ?: return@use emptyList()
                val priority = listOf("fal-ai", "deepinfra", "together", "replicate", "wavespeed", "hf-inference")
                val found = mutableListOf<Pair<String, String>>()
                val keys = mapping.keys()
                while (keys.hasNext()) {
                    val prov = keys.next()
                    val info = mapping.optJSONObject(prov) ?: continue
                    val status = info.optString("status", "")
                    val providerId = info.optString("providerId", "").trim()
                    if (status == "live" && providerId.isNotBlank()) {
                        found.add(prov to providerId)
                    }
                }
                found.sortedBy { (prov, _) ->
                    val idx = priority.indexOf(prov)
                    if (idx == -1) 99 else idx
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun downloadMediaUrl(url: String, fallbackMime: String): Pair<ByteArray, String> {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw RuntimeException("Gagal mengunduh media hasil (HTTP ${res.code}).")
            val bytes = res.body?.bytes() ?: throw RuntimeException("File media hasil kosong.")
            if (bytes.isEmpty()) throw RuntimeException("File media hasil kosong.")
            val ct = res.header("Content-Type").orEmpty().ifBlank { fallbackMime }
            return bytes to ct
        }
    }

    suspend fun generateImage(
        serverBaseUrl: String,
        hfToken: String,
        geminiKey: String,
        engine: String,
        model: String,
        prompt: String,
        width: Int,
        height: Int
    ): GeneratedImage = withContext(Dispatchers.IO) {
        val gKey = geminiKey.trim()
        val token = hfToken.trim()
        val aspectRatio = when {
            width > height -> "16:9"
            height > width -> "9:16"
            else -> "1:1"
        }

        val useGemini = engine == "gemini" || (engine == "auto" && token.isBlank())

        if (useGemini) {
            if (gKey.isNotBlank()) {
                val geminiCandidates = listOf("gemini-2.5-flash-image", "gemini-2.0-flash-preview-image-generation")
                var lastErr: Exception? = null
                for ((idx, gModel) in geminiCandidates.withIndex()) {
                    val payload = JSONObject()
                        .put(
                            "contents",
                            JSONArray().put(
                                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                            )
                        )
                        .put(
                            "generationConfig",
                            JSONObject()
                                .put("responseModalities", JSONArray().put("TEXT").put("IMAGE"))
                                .put("imageConfig", JSONObject().put("aspectRatio", aspectRatio))
                        )
                    val req = Request.Builder()
                        .url("https://generativelanguage.googleapis.com/v1beta/models/$gModel:generateContent?key=$gKey")
                        .post(payload.toString().toRequestBody(jsonMedia))
                        .build()
                    try {
                        client.newCall(req).execute().use { res ->
                            val body = res.body?.string().orEmpty()
                            if (!res.isSuccessful) {
                                val msg = parseReadableError(body, res.code, "Gemini Image")
                                if ((res.code == 404 || res.code == 400 || isModelUnavailableError(msg)) && idx < geminiCandidates.lastIndex) {
                                    throw IllegalStateException("MODEL_FALLBACK")
                                }
                                throw RuntimeException(msg)
                            }
                            val root = JSONObject(body)
                            val parts = root.optJSONArray("candidates")?.optJSONObject(0)
                                ?.optJSONObject("content")?.optJSONArray("parts")
                            var inlineObj: JSONObject? = null
                            if (parts != null) {
                                for (i in 0 until parts.length()) {
                                    val p = parts.optJSONObject(i)
                                    val cInline = p?.optJSONObject("inlineData") ?: p?.optJSONObject("inline_data")
                                    if (cInline != null && cInline.optString("data", "").isNotBlank()) {
                                        inlineObj = cInline
                                        break
                                    }
                                }
                            }
                            val imgB64 = inlineObj?.optString("data", "").orEmpty()
                            if (imgB64.isBlank()) throw RuntimeException("Gemini Image tidak mengembalikan gambar.")
                            val mime = inlineObj?.optString("mimeType", "").orEmpty()
                                .ifBlank { inlineObj?.optString("mime_type", "image/png").orEmpty() }
                            return@withContext GeneratedImage(
                                id = "img_${System.currentTimeMillis()}",
                                prompt = prompt,
                                model = gModel,
                                mimeType = mime,
                                base64Data = imgB64
                            )
                        }
                    } catch (e: Exception) {
                        if (e.message == "MODEL_FALLBACK" && idx < geminiCandidates.lastIndex) continue
                        lastErr = if (e is java.io.IOException) {
                            RuntimeException(friendlyNetworkException(e, "Gemini Image", "generativelanguage.googleapis.com"))
                        } else {
                            e
                        }
                        throw lastErr
                    }
                }
                throw (lastErr ?: RuntimeException("Gagal membuat gambar dengan Gemini."))
            }

            // Fallback to server proxy Gemini Image if user hasn't entered personal Gemini key
            val payload = JSONObject()
                .put("model", "gemini-image")
                .put("prompt", prompt)
                .put("width", width)
                .put("height", height)
                .put("aspectRatio", aspectRatio)
            val req = Request.Builder()
                .url("${serverBaseUrl.trimEnd('/')}/api/generate-image")
                .post(payload.toString().toRequestBody(jsonMedia))
                .build()
            try {
                client.newCall(req).execute().use { res ->
                    val body = res.body?.string().orEmpty()
                    if (!res.isSuccessful || body.trimStart().startsWith("<")) {
                        throw RuntimeException(parseReadableError(body, res.code, "Gemini Image"))
                    }
                    val obj = JSONObject(body)
                    val imgB64 = obj.optString("imageBase64", "")
                    if (imgB64.isBlank()) throw RuntimeException("Server tidak mengembalikan gambar.")
                    return@withContext GeneratedImage(
                        id = "img_${System.currentTimeMillis()}",
                        prompt = prompt,
                        model = obj.optString("model", "gemini-3.1-flash-lite-image"),
                        mimeType = obj.optString("mimeType", "image/png"),
                        base64Data = imgB64
                    )
                }
            } catch (e: java.io.IOException) {
                throw RuntimeException(friendlyNetworkException(e, "Server Kumpulan AI", serverBaseUrl))
            }
        }

        if (token.isBlank()) {
            throw RuntimeException("Token Hugging Face gratis (hf_...) belum diisi. Pilih mesin 'Gemini Image' atau isi token HF di Pusat Kunci API.")
        }

        val defaultRoutesByModel = mapOf(
            "black-forest-labs/FLUX.1-schnell" to listOf("fal-ai" to "fal-ai/flux/schnell", "replicate" to "black-forest-labs/flux-schnell"),
            "stabilityai/stable-diffusion-xl-base-1.0" to listOf("fal-ai" to "fal-ai/fast-sdxl"),
            "black-forest-labs/FLUX.1-dev" to listOf("fal-ai" to "fal-ai/flux/dev", "replicate" to "black-forest-labs/flux-dev")
        )
        val discovered = resolveHfProviderRoutes(model, token)
        val routes = (discovered + defaultRoutesByModel[model].orEmpty() + defaultRoutesByModel["black-forest-labs/FLUX.1-schnell"].orEmpty())
            .distinctBy { it.first to it.second }

        var lastErr: Exception? = null
        for ((prov, providerId) in routes) {
            try {
                when (prov) {
                    "fal-ai" -> {
                        val payload = JSONObject()
                            .put("prompt", prompt)
                            .put("image_size", JSONObject().put("width", width).put("height", height))
                        val req = Request.Builder()
                            .url("https://router.huggingface.co/fal-ai/$providerId")
                            .header("Authorization", "Bearer $token")
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        client.newCall(req).execute().use { res ->
                            val ct = res.header("Content-Type").orEmpty()
                            if (!res.isSuccessful) {
                                val err = res.body?.string().orEmpty()
                                val msg = parseReadableError(err, res.code, "Hugging Face")
                                if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                throw IllegalStateException(msg)
                            }
                            if (ct.contains("application/json", ignoreCase = true)) {
                                val obj = JSONObject(res.body?.string().orEmpty())
                                val imgObj = obj.optJSONArray("images")?.optJSONObject(0) ?: obj.optJSONObject("image")
                                val imgUrl = imgObj?.optString("url").orEmpty().ifBlank { obj.optString("url", "") }
                                val fallbackMime = imgObj?.optString("content_type", "image/jpeg").orEmpty().ifBlank { "image/jpeg" }
                                if (imgUrl.startsWith("http")) {
                                    val (bytes, mime) = downloadMediaUrl(imgUrl, fallbackMime)
                                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                    return@withContext GeneratedImage("img_${System.currentTimeMillis()}", prompt, model, mime, b64)
                                }
                            } else {
                                val bytes = res.body?.bytes() ?: byteArrayOf()
                                if (bytes.isNotEmpty()) {
                                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                    return@withContext GeneratedImage("img_${System.currentTimeMillis()}", prompt, model, ct.ifBlank { "image/png" }, b64)
                                }
                            }
                        }
                    }
                    "replicate" -> {
                        val payload = JSONObject().put(
                            "input",
                            JSONObject().put("prompt", prompt).put("aspect_ratio", aspectRatio)
                        )
                        val req = Request.Builder()
                            .url("https://router.huggingface.co/replicate/v1/models/$providerId/predictions")
                            .header("Authorization", "Bearer $token")
                            .header("Prefer", "wait")
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        client.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) {
                                val err = res.body?.string().orEmpty()
                                val msg = parseReadableError(err, res.code, "Hugging Face")
                                if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                throw IllegalStateException(msg)
                            }
                            val obj = JSONObject(res.body?.string().orEmpty())
                            val outArr = obj.optJSONArray("output")
                            val outUrl = outArr?.optString(0).orEmpty().ifBlank { obj.optString("output", "") }
                            if (outUrl.startsWith("http")) {
                                val (bytes, mime) = downloadMediaUrl(outUrl, "image/webp")
                                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                return@withContext GeneratedImage("img_${System.currentTimeMillis()}", prompt, model, mime, b64)
                            }
                        }
                    }
                    "wavespeed" -> {
                        val payload = JSONObject()
                            .put("prompt", prompt)
                            .put("size", "${width}*${height}")
                            .put("enable_sync_mode", true)
                        val req = Request.Builder()
                            .url("https://router.huggingface.co/wavespeed/api/v3/$providerId")
                            .header("Authorization", "Bearer $token")
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        client.newCall(req).execute().use { res ->
                            if (!res.isSuccessful) {
                                val err = res.body?.string().orEmpty()
                                val msg = parseReadableError(err, res.code, "Hugging Face")
                                if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                throw IllegalStateException(msg)
                            }
                            val obj = JSONObject(res.body?.string().orEmpty())
                            val outUrl = obj.optJSONObject("data")?.optJSONArray("outputs")?.optString(0).orEmpty()
                                .ifBlank { obj.optJSONArray("outputs")?.optString(0).orEmpty() }
                            if (outUrl.startsWith("http")) {
                                val (bytes, mime) = downloadMediaUrl(outUrl, "image/jpeg")
                                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                return@withContext GeneratedImage("img_${System.currentTimeMillis()}", prompt, model, mime, b64)
                            }
                        }
                    }
                    else -> {
                        val payload = JSONObject()
                            .put("inputs", prompt)
                            .put("parameters", JSONObject().put("width", width).put("height", height))
                        val req = Request.Builder()
                            .url("https://router.huggingface.co/hf-inference/models/$providerId")
                            .header("Authorization", "Bearer $token")
                            .post(payload.toString().toRequestBody(jsonMedia))
                            .build()
                        client.newCall(req).execute().use { res ->
                            val ct = res.header("Content-Type").orEmpty()
                            if (!res.isSuccessful || ct.contains("application/json", ignoreCase = true)) {
                                val err = res.body?.string().orEmpty()
                                val msg = parseReadableError(err, res.code, "Hugging Face")
                                if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                throw IllegalStateException(msg)
                            }
                            val bytes = res.body?.bytes() ?: byteArrayOf()
                            if (bytes.isNotEmpty()) {
                                val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                return@withContext GeneratedImage("img_${System.currentTimeMillis()}", prompt, model, ct.ifBlank { "image/png" }, b64)
                            }
                        }
                    }
                }
            } catch (e: RuntimeException) {
                lastErr = e
                if (e !is IllegalStateException) throw e
            } catch (e: java.io.IOException) {
                lastErr = RuntimeException(friendlyNetworkException(e, "Hugging Face", "router.huggingface.co"))
            }
        }
        throw (lastErr ?: RuntimeException("Gagal membuat gambar dari Hugging Face Router. Coba pakai mesin Gemini Image."))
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
            val kokoroVoice = if (Regex("^[a-z]{2}_[a-z]+$", RegexOption.IGNORE_CASE).matches(voice.trim())) voice.trim() else "af_heart"
            val discovered = resolveHfProviderRoutes("hexgrad/Kokoro-82M", token)
            val routes = (discovered + listOf(
                "deepinfra" to "hexgrad/Kokoro-82M",
                "fal-ai" to "fal-ai/kokoro/american-english",
                "together" to "hexgrad/kokoro-82m"
            )).distinctBy { it.first }

            var lastErr: Exception? = null
            for ((prov, providerId) in routes) {
                try {
                    when (prov) {
                        "deepinfra", "together" -> {
                            val payload = JSONObject()
                                .put("model", providerId)
                                .put("input", text)
                                .put("voice", kokoroVoice)
                                .put("response_format", "mp3")
                            val req = Request.Builder()
                                .url("https://router.huggingface.co/$prov/v1/audio/speech")
                                .header("Authorization", "Bearer $token")
                                .post(payload.toString().toRequestBody(jsonMedia))
                                .build()
                            client.newCall(req).execute().use { res ->
                                val ct = res.header("Content-Type").orEmpty()
                                if (!res.isSuccessful || ct.contains("application/json", ignoreCase = true)) {
                                    val err = res.body?.string().orEmpty()
                                    val msg = parseReadableError(err, res.code, "Kokoro-82M")
                                    if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                    throw IllegalStateException(msg)
                                }
                                val bytes = res.body?.bytes() ?: byteArrayOf()
                                if (bytes.isNotEmpty()) {
                                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                    return@withContext b64 to ct.ifBlank { "audio/mpeg" }
                                }
                            }
                        }
                        "fal-ai" -> {
                            val payload = JSONObject()
                                .put("prompt", text)
                                .put("voice", kokoroVoice)
                            val req = Request.Builder()
                                .url("https://router.huggingface.co/fal-ai/$providerId")
                                .header("Authorization", "Bearer $token")
                                .post(payload.toString().toRequestBody(jsonMedia))
                                .build()
                            client.newCall(req).execute().use { res ->
                                val ct = res.header("Content-Type").orEmpty()
                                if (!res.isSuccessful) {
                                    val err = res.body?.string().orEmpty()
                                    val msg = parseReadableError(err, res.code, "Kokoro-82M")
                                    if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                    throw IllegalStateException(msg)
                                }
                                if (ct.contains("application/json", ignoreCase = true)) {
                                    val obj = JSONObject(res.body?.string().orEmpty())
                                    val audioObj = obj.optJSONObject("audio")
                                    val audioUrl = audioObj?.optString("url").orEmpty().ifBlank { obj.optString("url", "") }
                                    val fallbackMime = audioObj?.optString("content_type", "audio/wav").orEmpty().ifBlank { "audio/wav" }
                                    if (audioUrl.startsWith("http")) {
                                        val (bytes, mime) = downloadMediaUrl(audioUrl, fallbackMime)
                                        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                        return@withContext b64 to mime
                                    }
                                } else {
                                    val bytes = res.body?.bytes() ?: byteArrayOf()
                                    if (bytes.isNotEmpty()) {
                                        val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                        return@withContext b64 to ct.ifBlank { "audio/wav" }
                                    }
                                }
                            }
                        }
                        "replicate" -> {
                            val payload = JSONObject().put(
                                "input",
                                JSONObject().put("text", text).put("voice", kokoroVoice)
                            )
                            val req = Request.Builder()
                                .url("https://router.huggingface.co/replicate/v1/models/$providerId/predictions")
                                .header("Authorization", "Bearer $token")
                                .header("Prefer", "wait")
                                .post(payload.toString().toRequestBody(jsonMedia))
                                .build()
                            client.newCall(req).execute().use { res ->
                                if (!res.isSuccessful) {
                                    val err = res.body?.string().orEmpty()
                                    val msg = parseReadableError(err, res.code, "Kokoro-82M")
                                    if (res.code == 401 || res.code == 402 || res.code == 403) throw RuntimeException(msg)
                                    throw IllegalStateException(msg)
                                }
                                val obj = JSONObject(res.body?.string().orEmpty())
                                val outUrl = obj.optJSONArray("output")?.optString(0).orEmpty().ifBlank { obj.optString("output", "") }
                                if (outUrl.startsWith("http")) {
                                    val (bytes, mime) = downloadMediaUrl(outUrl, "audio/wav")
                                    val b64 = android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
                                    return@withContext b64 to mime
                                }
                            }
                        }
                    }
                } catch (e: RuntimeException) {
                    lastErr = e
                    if (e !is IllegalStateException) throw e
                } catch (e: java.io.IOException) {
                    lastErr = RuntimeException(friendlyNetworkException(e, "Kokoro-82M", "router.huggingface.co"))
                }
            }
            throw (lastErr ?: RuntimeException("Gagal menghubungi Kokoro-82M di Hugging Face Router. Gunakan Gemini TTS atau Suara HP (Offline)."))
        }

        if (engine == "gemini-lite" && geminiKey.isNotBlank()) {
            val gKey = geminiKey.trim()
            val promptText = if (style.isNotBlank()) "Bacakan dengan gaya ($style): $text" else text
            val ttsModels = listOf("gemini-2.5-flash-preview-tts", "gemini-2.5-pro-preview-tts")
            var lastErr: Exception? = null
            for ((idx, ttsModel) in ttsModels.withIndex()) {
                val payload = JSONObject()
                    .put(
                        "contents",
                        JSONArray().put(
                            JSONObject().put("parts", JSONArray().put(JSONObject().put("text", promptText)))
                        )
                    )
                    .put(
                        "generationConfig",
                        JSONObject()
                            .put("responseModalities", JSONArray().put("AUDIO"))
                            .put(
                                "speechConfig",
                                JSONObject().put(
                                    "voiceConfig",
                                    JSONObject().put(
                                        "prebuiltVoiceConfig",
                                        JSONObject().put("voiceName", voice.ifBlank { "Kore" })
                                    )
                                )
                            )
                    )
                val req = Request.Builder()
                    .url("https://generativelanguage.googleapis.com/v1beta/models/$ttsModel:generateContent?key=$gKey")
                    .post(payload.toString().toRequestBody(jsonMedia))
                    .build()
                try {
                    client.newCall(req).execute().use { res ->
                        val body = res.body?.string().orEmpty()
                        if (!res.isSuccessful) {
                            val msg = parseReadableError(body, res.code, "Gemini TTS")
                            if ((res.code == 404 || isModelUnavailableError(msg)) && idx < ttsModels.lastIndex) {
                                throw IllegalStateException("MODEL_FALLBACK")
                            }
                            throw RuntimeException(msg)
                        }
                        val root = JSONObject(body)
                        val parts = root.optJSONArray("candidates")?.optJSONObject(0)
                            ?.optJSONObject("content")?.optJSONArray("parts")
                        var inlineObj: JSONObject? = null
                        if (parts != null) {
                            for (i in 0 until parts.length()) {
                                val p = parts.optJSONObject(i)
                                val candidateInline = p?.optJSONObject("inlineData") ?: p?.optJSONObject("inline_data")
                                if (candidateInline != null && candidateInline.optString("data", "").isNotBlank()) {
                                    inlineObj = candidateInline
                                    break
                                }
                            }
                        }
                        val audioB64 = inlineObj?.optString("data", "").orEmpty()
                        if (audioB64.isBlank()) throw RuntimeException("Gemini TTS tidak mengembalikan data audio.")
                        val mime = inlineObj?.optString("mimeType", "").orEmpty()
                            .ifBlank { inlineObj?.optString("mime_type", "audio/L16;rate=24000").orEmpty() }
                        if (mime.contains("L16", ignoreCase = true) || mime.contains("pcm", ignoreCase = true)) {
                            val sampleRate = Regex("rate=(\\d+)").find(mime)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 24000
                            val pcmBytes = android.util.Base64.decode(audioB64, android.util.Base64.DEFAULT)
                            val wavBytes = wrapPcmAsWav(pcmBytes, sampleRate)
                            val wavB64 = android.util.Base64.encodeToString(wavBytes, android.util.Base64.NO_WRAP)
                            return@withContext wavB64 to "audio/wav"
                        }
                        return@withContext audioB64 to mime
                    }
                } catch (e: Exception) {
                    if (e.message == "MODEL_FALLBACK" && idx < ttsModels.lastIndex) continue
                    lastErr = if (e is java.io.IOException) {
                        RuntimeException(friendlyNetworkException(e, "Gemini TTS", "generativelanguage.googleapis.com"))
                    } else {
                        e
                    }
                    throw lastErr
                }
            }
            throw (lastErr ?: RuntimeException("Gagal menghasilkan suara Gemini TTS."))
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

    private fun wrapPcmAsWav(pcmData: ByteArray, sampleRate: Int, channels: Int = 1, bitsPerSample: Int = 16): ByteArray {
        val totalDataLen = pcmData.size + 36
        val byteRate = sampleRate * channels * bitsPerSample / 8
        val header = ByteArray(44)
        header[0] = 'R'.code.toByte(); header[1] = 'I'.code.toByte(); header[2] = 'F'.code.toByte(); header[3] = 'F'.code.toByte()
        header[4] = (totalDataLen and 0xff).toByte()
        header[5] = ((totalDataLen shr 8) and 0xff).toByte()
        header[6] = ((totalDataLen shr 16) and 0xff).toByte()
        header[7] = ((totalDataLen shr 24) and 0xff).toByte()
        header[8] = 'W'.code.toByte(); header[9] = 'A'.code.toByte(); header[10] = 'V'.code.toByte(); header[11] = 'E'.code.toByte()
        header[12] = 'f'.code.toByte(); header[13] = 'm'.code.toByte(); header[14] = 't'.code.toByte(); header[15] = ' '.code.toByte()
        header[16] = 16; header[17] = 0; header[18] = 0; header[19] = 0
        header[20] = 1; header[21] = 0
        header[22] = channels.toByte(); header[23] = 0
        header[24] = (sampleRate and 0xff).toByte()
        header[25] = ((sampleRate shr 8) and 0xff).toByte()
        header[26] = ((sampleRate shr 16) and 0xff).toByte()
        header[27] = ((sampleRate shr 24) and 0xff).toByte()
        header[28] = (byteRate and 0xff).toByte()
        header[29] = ((byteRate shr 8) and 0xff).toByte()
        header[30] = ((byteRate shr 16) and 0xff).toByte()
        header[31] = ((byteRate shr 24) and 0xff).toByte()
        header[32] = (channels * bitsPerSample / 8).toByte(); header[33] = 0
        header[34] = bitsPerSample.toByte(); header[35] = 0
        header[36] = 'd'.code.toByte(); header[37] = 'a'.code.toByte(); header[38] = 't'.code.toByte(); header[39] = 'a'.code.toByte()
        header[40] = (pcmData.size and 0xff).toByte()
        header[41] = ((pcmData.size shr 8) and 0xff).toByte()
        header[42] = ((pcmData.size shr 16) and 0xff).toByte()
        header[43] = ((pcmData.size shr 24) and 0xff).toByte()
        return header + pcmData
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
                if (!res.isSuccessful) throw RuntimeException(parseReadableError(body, res.code, "Gemini"))
                val root = JSONObject(body)
                val rawText = root.optJSONArray("candidates")?.optJSONObject(0)
                    ?.optJSONObject("content")?.optJSONArray("parts")
                    ?.optJSONObject(0)?.optString("text", "{}").orEmpty()
                val cleanedJson = rawText.trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()
                val parsed = JSONObject(cleanedJson)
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
