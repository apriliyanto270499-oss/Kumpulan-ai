package com.kumpulanai.app.viewmodel

import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kumpulanai.app.data.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import okhttp3.Call
import java.io.ByteArrayOutputStream
import java.util.Locale

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val storage = StorageManager(application)
    val apiClient = ApiClient()

    var activeScreen by mutableStateOf(AppScreen.CHAT)
    var darkMode by mutableStateOf(storage.loadDarkMode())
        private set
    var useWebSearch by mutableStateOf(storage.loadUseWebSearch())
        private set
    var autoFallback by mutableStateOf(storage.loadAutoFallback())
        private set
    var hasServerGeminiKey by mutableStateOf(false)
        private set
    var isServerReachable by mutableStateOf<Boolean?>(null)
        private set
    var serverStatusText by mutableStateOf("Memeriksa koneksi...")
        private set

    var apiKeys by mutableStateOf(storage.loadApiKeys())
        private set
    var customEndpoint by mutableStateOf(storage.loadCustomEndpoint())
        private set
    var customModel by mutableStateOf(storage.loadCustomModel())
        private set
    var serverBaseUrl by mutableStateOf(storage.loadServerBaseUrl())
        private set
    var userProfile by mutableStateOf(storage.loadProfile())
        private set

    val sessions = mutableStateListOf<ChatSession>()
    var currentSessionId by mutableStateOf("")
        private set
    var folderFilter by mutableStateOf<ChatFolder?>(null)
    var searchQuery by mutableStateOf("")

    var inputMessage by mutableStateOf("")
    val pendingAttachments = mutableStateListOf<ChatAttachment>()
    var isGenerating by mutableStateOf(false)
        private set
    var streamingText by mutableStateOf("")
        private set
    var parallelLiveReplies by mutableStateOf<List<ParallelReply>>(emptyList())
        private set

    var statusToast by mutableStateOf<String?>(null)
    var voiceDraftScript by mutableStateOf("")

    // Image Studio state
    val imageGallery = mutableStateListOf<GeneratedImage>()
    var isGeneratingImage by mutableStateOf(false)
        private set
    var imageError by mutableStateOf<String?>(null)

    // Voice Studio state
    var isGeneratingTts by mutableStateOf(false)
        private set
    var ttsError by mutableStateOf<String?>(null)
    var lastAudioBase64 by mutableStateOf<Pair<String, String>?>(null)

    // Animation Studio state
    var isGeneratingAnim by mutableStateOf(false)
        private set
    var animError by mutableStateOf<String?>(null)
    var currentAnimation by mutableStateOf<GeneratedAnimation?>(null)

    // Modal states
    var showApiKeysModal by mutableStateOf(false)
    var showModelPicker by mutableStateOf(false)
    var showTemplatesModal by mutableStateOf(false)
    var showProfileModal by mutableStateOf(false)

    var liveModelsByProvider by mutableStateOf<Map<String, List<AiModelOption>>>(emptyMap())
        private set
    var refreshingModelProvider by mutableStateOf<String?>(null)
        private set

    var nativeTtsReady by mutableStateOf(false)
        private set
    var nativeTtsNote by mutableStateOf("")
        private set
    var isSpeakingNative by mutableStateOf(false)
        private set

    private val activeCalls = mutableListOf<Call>()
    private var nativeTts: TextToSpeech? = null
    private var pendingNativeSpeak: Triple<String, Float, Float>? = null

    init {
        val loaded = storage.loadSessions()
        if (loaded.isNotEmpty()) {
            sessions.addAll(loaded)
            currentSessionId = loaded.first().id
        } else {
            val fresh = ChatSession(id = "session_${System.currentTimeMillis()}", title = "Obrolan Baru")
            sessions.add(fresh)
            currentSessionId = fresh.id
        }
        autoSelectReadyProviderIfIdle()
        checkServer()
        initNativeTts(application)
    }

    private fun autoSelectReadyProviderIfIdle() {
        val cur = currentSession()
        if (isProviderReady(cur.providerId)) return
        val firstReady = AiCatalog.providers.firstOrNull { isProviderReady(it.id) } ?: return
        val modelId = modelsForProvider(firstReady).firstOrNull()?.id ?: firstReady.models.firstOrNull()?.id ?: cur.modelId
        updateCurrentSession {
            it.copy(providerId = firstReady.id, modelId = modelId)
        }
    }

    fun isNetworkAvailable(): Boolean {
        val app = getApplication<Application>()
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun initNativeTts(context: Context) {
        runCatching { nativeTts?.shutdown() }
        nativeTts = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val candidates = listOf(
                    Locale("id", "ID"),
                    Locale("in", "ID"),
                    Locale.getDefault(),
                    Locale.US
                )
                var chosenNote = ""
                var ready = false
                for (loc in candidates) {
                    val res = nativeTts?.setLanguage(loc) ?: TextToSpeech.LANG_NOT_SUPPORTED
                    if (res != TextToSpeech.LANG_MISSING_DATA && res != TextToSpeech.LANG_NOT_SUPPORTED) {
                        ready = true
                        chosenNote = if (loc.language == "id" || loc.language == "in") "" else "Suara lokal memakai bahasa ${loc.displayLanguage}"
                        break
                    }
                }
                if (!ready) {
                    // Engine exists even if strict locale lookup returned missing; still allow speak attempt
                    ready = true
                    chosenNote = "Paket bahasa Indonesia belum terpasang, menggunakan suara standar HP."
                }
                nativeTtsReady = ready
                nativeTtsNote = chosenNote
                nativeTts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        viewModelScope.launch { isSpeakingNative = true }
                    }

                    override fun onDone(utteranceId: String?) {
                        viewModelScope.launch { isSpeakingNative = false }
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        viewModelScope.launch { isSpeakingNative = false }
                    }

                    override fun onError(utteranceId: String?, errorCode: Int) {
                        viewModelScope.launch { isSpeakingNative = false }
                    }
                })
                pendingNativeSpeak?.let { (txt, r, p) ->
                    pendingNativeSpeak = null
                    viewModelScope.launch { speakNative(txt, r, p) }
                }
            } else {
                nativeTtsReady = false
                nativeTtsNote = "Mesin Text-to-Speech Android belum aktif di perangkat ini."
                pendingNativeSpeak = null
            }
        }
    }

    override fun onCleared() {
        isSpeakingNative = false
        nativeTts?.stop()
        nativeTts?.shutdown()
        super.onCleared()
    }

    fun currentSession(): ChatSession =
        sessions.firstOrNull { it.id == currentSessionId }
            ?: sessions.firstOrNull()
            ?: ChatSession(id = "session_default", title = "Obrolan Baru").also {
                sessions.add(it)
                currentSessionId = it.id
            }

    fun filteredSessions(): List<ChatSession> {
        val q = searchQuery.trim().lowercase()
        return sessions.filter { s ->
            val matchFolder = folderFilter == null || s.folder == folderFilter
            val matchQuery = q.isEmpty() || s.title.lowercase().contains(q)
            matchFolder && matchQuery
        }
    }

    fun isProviderReady(providerId: String): Boolean {
        if (providerId == "gemini") {
            return hasServerGeminiKey || !apiKeys["gemini"].isNullOrBlank()
        }
        if (providerId == "custom") {
            val ep = customEndpoint.trim()
            val isDefaultLocalhost = ep.equals("http://localhost:11434/v1", ignoreCase = true) ||
                ep.equals("http://127.0.0.1:11434/v1", ignoreCase = true)
            return ep.isNotBlank() && !isDefaultLocalhost
        }
        if (providerId == "hf-chat") return !apiKeys["huggingface"].isNullOrBlank() || !apiKeys["hf-chat"].isNullOrBlank()
        return !apiKeys[providerId].isNullOrBlank()
    }

    fun readyProviderCount(): Int = AiCatalog.providers.count { isProviderReady(it.id) }

    fun showToast(msg: String) {
        statusToast = msg
    }

    fun clearToast() {
        statusToast = null
    }

    fun toggleDarkMode() {
        darkMode = !darkMode
        storage.saveDarkMode(darkMode)
    }

    fun toggleWebSearch() {
        useWebSearch = !useWebSearch
        storage.saveUseWebSearch(useWebSearch)
        showToast(if (useWebSearch) "Pencarian Web aktif" else "Pencarian Web dimatikan")
    }

    fun toggleAutoFallback() {
        autoFallback = !autoFallback
        storage.saveAutoFallback(autoFallback)
        showToast(if (autoFallback) "Cadangan AI otomatis aktif" else "Cadangan otomatis dimatikan")
    }

    fun updateApiKey(providerId: String, value: String) {
        val cleaned = value.trim().trim('"', '\'')
        val next = apiKeys.toMutableMap()
        if (cleaned.isBlank()) next.remove(providerId) else next[providerId] = cleaned
        apiKeys = next
        storage.saveApiKeys(next)
    }

    fun clearMissingKeyErrors(providerId: String? = null) {
        val cur = currentSession()
        val updatedMessages = cur.messages.filterNot { msg ->
            if (!msg.isError && !msg.content.startsWith("**Gagal memproses permintaan:**")) return@filterNot false
            val targetProv = msg.providerId ?: cur.providerId
            val isKeyRelated = msg.content.contains("kunci api", ignoreCase = true) ||
                msg.content.contains("belum diisi", ignoreCase = true) ||
                msg.content.contains("401") ||
                msg.content.contains("403") ||
                msg.content.contains("token", ignoreCase = true) ||
                !isProviderReady(targetProv)
            isKeyRelated && (providerId == null || targetProv == providerId || isProviderReady(targetProv))
        }
        if (updatedMessages.size != cur.messages.size) {
            updateCurrentSession { it.copy(messages = updatedMessages) }
        }
        if (providerId == null || providerId == "gemini" || providerId == "huggingface") {
            imageError = null
            ttsError = null
            if (providerId == "gemini" || providerId == null) animError = null
        }
    }

    fun activateVerifiedProvider(
        providerId: String,
        discoveredModels: List<AiModelOption> = emptyList(),
        closeModal: Boolean = true
    ) {
        if (discoveredModels.isNotEmpty()) {
            setDiscoveredModels(providerId, discoveredModels)
        }
        val chatProvId = if (providerId == "huggingface") "hf-chat" else providerId
        val prov = AiCatalog.findProvider(chatProvId)
        val cur = currentSession()
        val currentProvReady = if (cur.parallelMode) {
            cur.selectedTargets.all { isProviderReady(it.providerId) }
        } else {
            isProviderReady(cur.providerId)
        }

        val shouldSwitchChat = !currentProvReady || cur.providerId == chatProvId
        if (shouldSwitchChat && providerId != "huggingface") {
            val bestModel = when {
                chatProvId == "custom" && customModel.isNotBlank() -> customModel
                discoveredModels.isNotEmpty() -> discoveredModels.first().id
                else -> modelsForProvider(prov).firstOrNull()?.id ?: prov.models.firstOrNull()?.id ?: cur.modelId
            }
            updateCurrentSession {
                it.copy(
                    providerId = chatProvId,
                    modelId = bestModel,
                    parallelMode = false
                )
            }
        } else if (providerId == "huggingface" && !currentProvReady) {
            val hfBest = modelsForProvider(prov).firstOrNull()?.id ?: prov.models.firstOrNull()?.id ?: cur.modelId
            updateCurrentSession {
                it.copy(providerId = "hf-chat", modelId = hfBest, parallelMode = false)
            }
        }

        clearMissingKeyErrors()
        if (closeModal) {
            showApiKeysModal = false
        }
        val displayName = if (providerId == "huggingface") "Hugging Face" else prov.shortName
        showToast("$displayName terhubung & siap digunakan!")
    }

    fun dismissMessage(messageId: String) {
        val cur = currentSession()
        val next = cur.messages.filterNot { it.id == messageId }
        if (next.size != cur.messages.size) {
            updateCurrentSession { it.copy(messages = next) }
        }
    }

    fun updateCustomConfig(endpoint: String, model: String) {
        customEndpoint = endpoint.trim()
        customModel = model.trim()
        storage.saveCustomEndpoint(customEndpoint)
        storage.saveCustomModel(customModel)
    }

    fun updateServerBaseUrl(url: String) {
        storage.saveServerBaseUrl(url)
        serverBaseUrl = storage.loadServerBaseUrl()
        checkServer()
    }

    fun saveUserProfile(profile: UserProfile) {
        userProfile = profile
        storage.saveProfile(profile)
        showToast("Profil & memori global tersimpan.")
    }

    fun setDiscoveredModels(providerId: String, models: List<AiModelOption>) {
        if (models.isEmpty()) return
        liveModelsByProvider = liveModelsByProvider + (providerId to models)
    }

    fun modelsForProvider(prov: AiProvider): List<AiModelOption> {
        val live = liveModelsByProvider[prov.id].orEmpty()
        if (live.isEmpty()) return prov.models
        val merged = (live + prov.models).distinctBy { it.id }
        return merged
    }

    fun refreshLiveModels(providerId: String) {
        if (refreshingModelProvider == providerId) return
        val key = when (providerId) {
            "hf-chat" -> apiKeys["huggingface"].orEmpty().ifBlank { apiKeys["hf-chat"].orEmpty() }
            else -> apiKeys[providerId].orEmpty()
        }
        viewModelScope.launch {
            refreshingModelProvider = providerId
            try {
                val found = apiClient.fetchLiveModels(providerId, key, customEndpoint)
                if (found.isNotEmpty()) {
                    liveModelsByProvider = liveModelsByProvider + (providerId to found)
                    showToast("${found.size} model aktif dimuat.")
                } else {
                    showToast("Menggunakan daftar model standar.")
                }
            } finally {
                refreshingModelProvider = null
            }
        }
    }

    fun checkServer() {
        viewModelScope.launch {
            val res = apiClient.checkServerStatus(serverBaseUrl)
            isServerReachable = res.ok
            hasServerGeminiKey = res.ok && res.message.contains("Gemini bawaan")
            serverStatusText = res.message
        }
    }

    fun createNewChat() {
        val cur = currentSession()
        val s = ChatSession(
            id = "session_${System.currentTimeMillis()}",
            title = "Obrolan Baru",
            providerId = cur.providerId,
            modelId = cur.modelId
        )
        sessions.add(0, s)
        currentSessionId = s.id
        activeScreen = AppScreen.CHAT
        persistSessions()
    }

    fun selectSession(id: String) {
        currentSessionId = id
        activeScreen = AppScreen.CHAT
    }

    fun deleteSession(id: String) {
        if (sessions.size <= 1) {
            val fresh = ChatSession(id = "session_${System.currentTimeMillis()}", title = "Obrolan Baru")
            sessions.clear()
            sessions.add(fresh)
            currentSessionId = fresh.id
        } else {
            sessions.removeAll { it.id == id }
            if (currentSessionId == id) currentSessionId = sessions.first().id
        }
        persistSessions()
    }

    fun updateCurrentSession(transform: (ChatSession) -> ChatSession) {
        val idx = sessions.indexOfFirst { it.id == currentSessionId }
        if (idx >= 0) {
            sessions[idx] = transform(sessions[idx])
            persistSessions()
        }
    }

    private fun persistSessions() {
        storage.saveSessions(sessions.toList())
    }

    fun attachUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            try {
                val cr = context.contentResolver
                val mime = cr.getType(uri) ?: "application/octet-stream"
                val name = uri.lastPathSegment?.substringAfterLast('/') ?: "lampiran"
                val bytes = cr.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    var n: Int
                    while (input.read(buf).also { n = it } != -1) {
                        out.write(buf, 0, n)
                        if (out.size() > 15 * 1024 * 1024) {
                            throw IllegalArgumentException("Ukuran file maksimal 15 MB.")
                        }
                    }
                    out.toByteArray()
                } ?: return@launch

                val type = when {
                    mime.startsWith("image/") -> "image"
                    mime.startsWith("audio/") -> "audio"
                    mime.startsWith("video/") -> "video"
                    mime == "application/pdf" -> "document"
                    else -> "file"
                }
                val ext = name.substringAfterLast('.', "").lowercase()
                val textExts = setOf("txt", "md", "json", "xml", "csv", "kt", "java", "py", "js", "ts", "tsx", "jsx", "html", "css", "sql", "sh", "yaml", "yml", "log", "ini", "toml")
                val isText = mime.startsWith("text/") ||
                    mime in setOf("application/json", "application/xml", "application/csv", "application/javascript") ||
                    ext in textExts
                val textContent = if (isText) bytes.toString(Charsets.UTF_8).take(120_000) else null
                pendingAttachments.add(
                    ChatAttachment(
                        id = "att_${System.currentTimeMillis()}_${pendingAttachments.size}",
                        name = name,
                        mimeType = mime,
                        type = type,
                        base64Data = Base64.encodeToString(bytes, Base64.NO_WRAP),
                        textContent = textContent,
                        sizeBytes = bytes.size.toLong()
                    )
                )
            } catch (e: Exception) {
                showToast(e.message ?: "Gagal membaca file lampiran.")
            }
        }
    }

    fun stopGeneration() {
        activeCalls.forEach { it.cancel() }
        activeCalls.clear()
        isGenerating = false
    }

    fun sendMessage(
        overrideText: String? = null,
        hiddenLabel: String? = null,
        baseMessages: List<ChatMessage>? = null
    ) {
        if (isGenerating) return
        val rawText = (overrideText ?: inputMessage).trim()
        val atts = if (overrideText == null) pendingAttachments.toList() else emptyList()
        if (rawText.isEmpty() && atts.isEmpty()) return

        if (!isNetworkAvailable()) {
            showToast("Tidak ada koneksi internet. Periksa Wi-Fi atau data seluler Anda.")
            return
        }

        val session = currentSession()
        val userMsg = ChatMessage(
            id = "msg_${System.currentTimeMillis()}",
            role = "user",
            content = hiddenLabel ?: rawText,
            attachments = atts
        )
        val historyForApi = (baseMessages ?: session.messages) + ChatMessage(
            id = userMsg.id,
            role = "user",
            content = rawText,
            attachments = atts
        )
        val newTitle = if (session.messages.isEmpty()) {
            (hiddenLabel ?: rawText).take(38).ifBlank { "Lampiran File" }
        } else {
            session.title
        }
        updateCurrentSession {
            it.copy(
                title = newTitle,
                messages = (baseMessages ?: it.messages) + userMsg,
                updatedAt = System.currentTimeMillis()
            )
        }
        if (overrideText == null) {
            inputMessage = ""
            pendingAttachments.clear()
        }

        val effectiveSystem = userProfile.buildSystemPrompt(session.systemInstruction)
        isGenerating = true
        streamingText = ""
        activeCalls.clear()

        viewModelScope.launch {
            if (!session.parallelMode) {
                val primaryTarget = ModelTarget(session.providerId, session.modelId)
                val candidates = mutableListOf(primaryTarget)
                if (autoFallback) {
                    AiCatalog.providers
                        .filter { it.id != "custom" && it.id != primaryTarget.providerId && isProviderReady(it.id) }
                        .take(2)
                        .forEach { candidates.add(ModelTarget(it.id, it.models.first().id)) }
                }

                var finalReply: ChatMessage? = null
                var primaryErr: String? = null
                var lastErr: String? = null
                for ((idx, target) in candidates.withIndex()) {
                    try {
                        val resolvedModel = if (target.providerId == "custom" && customModel.isNotBlank()) customModel else target.modelId
                        val result = apiClient.streamChat(
                            serverBaseUrl = serverBaseUrl,
                            providerId = target.providerId,
                            modelId = resolvedModel,
                            messages = historyForApi,
                            systemInstruction = effectiveSystem,
                            apiKeys = apiKeys,
                            customEndpoint = customEndpoint,
                            useWebSearch = useWebSearch,
                            onRegisterCall = { activeCalls.add(it) },
                            onChunk = { streamingText = it }
                        )
                        val fallbackFrom = if (idx > 0) AiCatalog.findProvider(primaryTarget.providerId).shortName else null
                        val actualModelId = result.usedModelId.ifBlank { resolvedModel }
                        if (idx == 0 && actualModelId != session.modelId && !session.parallelMode && session.providerId != "custom") {
                            updateCurrentSession { it.copy(modelId = actualModelId) }
                        }
                        finalReply = ChatMessage(
                            id = "msg_${System.currentTimeMillis() + 1}",
                            role = "assistant",
                            content = result.text.ifBlank { "Tidak ada respons." },
                            providerId = target.providerId,
                            modelId = actualModelId,
                            sources = result.sources,
                            fallbackFrom = fallbackFrom
                        )
                        break
                    } catch (e: Exception) {
                        val msg = e.message ?: "Gagal menghubungi AI."
                        if (idx == 0) primaryErr = msg
                        lastErr = msg
                    }
                }
                val replyMsg = finalReply ?: ChatMessage(
                    id = "msg_${System.currentTimeMillis() + 1}",
                    role = "assistant",
                    content = (primaryErr ?: lastErr)?.ifBlank { null }
                        ?: "Gagal menghubungi penyedia AI. Periksa kunci API atau koneksi internet Anda.",
                    providerId = primaryTarget.providerId,
                    modelId = primaryTarget.modelId,
                    isError = true
                )
                updateCurrentSession {
                    it.copy(messages = it.messages + replyMsg, updatedAt = System.currentTimeMillis())
                }
                streamingText = ""
                isGenerating = false
                activeCalls.clear()
            } else {
                val targets = session.selectedTargets.take(3).ifEmpty {
                    listOf(ModelTarget(session.providerId, session.modelId))
                }
                val live = targets.map {
                    ParallelReply(
                        providerId = it.providerId,
                        modelId = it.modelId,
                        label = AiCatalog.modelLabel(it.providerId, it.modelId, customModel),
                        streaming = true
                    )
                }.toMutableList()
                parallelLiveReplies = live.toList()

                targets.mapIndexed { idx, target ->
                    async {
                        try {
                            val resolvedModel = if (target.providerId == "custom" && customModel.isNotBlank()) customModel else target.modelId
                            val result = apiClient.streamChat(
                                serverBaseUrl = serverBaseUrl,
                                providerId = target.providerId,
                                modelId = resolvedModel,
                                messages = historyForApi,
                                systemInstruction = effectiveSystem,
                                apiKeys = apiKeys,
                                customEndpoint = customEndpoint,
                                useWebSearch = useWebSearch,
                                onRegisterCall = { activeCalls.add(it) },
                                onChunk = { acc ->
                                    live[idx] = live[idx].copy(content = acc, streaming = true)
                                    parallelLiveReplies = live.toList()
                                }
                            )
                            live[idx] = live[idx].copy(
                                content = result.text.ifBlank { "Tidak ada respons." },
                                sources = result.sources,
                                streaming = false
                            )
                        } catch (e: Exception) {
                            live[idx] = live[idx].copy(
                                streaming = false,
                                error = e.message ?: "Gagal menghubungi AI."
                            )
                        }
                        parallelLiveReplies = live.toList()
                    }
                }.awaitAll()

                val msg = ChatMessage(
                    id = "msg_${System.currentTimeMillis() + 1}",
                    role = "assistant",
                    content = "",
                    parallelReplies = live.map { it.copy(streaming = false) }
                )
                updateCurrentSession {
                    it.copy(messages = it.messages + msg, updatedAt = System.currentTimeMillis())
                }
                parallelLiveReplies = emptyList()
                isGenerating = false
                activeCalls.clear()
            }
        }
    }

    fun editAndResend(msg: ChatMessage) {
        val session = currentSession()
        val idx = session.messages.indexOfFirst { it.id == msg.id }
        if (idx < 0) return
        updateCurrentSession { it.copy(messages = it.messages.take(idx)) }
        inputMessage = msg.content
    }

    fun regenerateReply(assistantMsg: ChatMessage) {
        val session = currentSession()
        val idx = session.messages.indexOfFirst { it.id == assistantMsg.id }
        if (idx <= 0) return
        val prevUser = session.messages[idx - 1]
        if (prevUser.role != "user") return
        sendMessage(overrideText = prevUser.content, baseMessages = session.messages.take(idx - 1))
    }

    fun summarizeParallel(replies: List<ParallelReply>) {
        val valid = replies.filter { it.content.isNotBlank() && it.error.isNullOrBlank() }
        if (valid.isEmpty()) return
        val combined = valid.mapIndexed { i, r -> "Jawaban ${i + 1} (${r.label}):\n${r.content}" }.joinToString("\n\n---\n\n")
        sendMessage(
            overrideText = "Bandingkan dan rangkum jawaban AI berikut dalam Bahasa Indonesia (persamaan, perbedaan, dan kesimpulan terbaik):\n\n$combined",
            hiddenLabel = "Rangkum hasil dari ${valid.size} AI"
        )
    }

    fun quickTranslate(text: String) {
        if (text.isBlank()) return
        sendMessage(
            overrideText = "Terjemahkan teks berikut ke Bahasa Inggris/Indonesia secara natural tanpa komentar tambahan:\n\n$text",
            hiddenLabel = "Terjemahkan jawaban"
        )
    }

    fun quickSummarize(text: String) {
        if (text.isBlank()) return
        sendMessage(
            overrideText = "Ringkas jawaban berikut menjadi poin-poin singkat yang mudah dipahami:\n\n$text",
            hiddenLabel = "Ringkas jawaban"
        )
    }

    fun speakNative(text: String, rate: Float = 1.0f, pitch: Float = 1.0f) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        if (!nativeTtsReady) {
            pendingNativeSpeak = Triple(clean, rate, pitch)
            initNativeTts(getApplication())
            showToast("Menyiapkan mesin suara perangkat...")
            return
        }
        ttsError = null
        nativeTts?.stop()
        nativeTts?.setSpeechRate(rate.coerceIn(0.5f, 2.0f))
        nativeTts?.setPitch(pitch.coerceIn(0.5f, 2.0f))
        val res = nativeTts?.speak(clean.take(2500), TextToSpeech.QUEUE_FLUSH, null, "kumpulan_tts_${System.currentTimeMillis()}")
        if (res == TextToSpeech.ERROR) {
            isSpeakingNative = false
            ttsError = "Mesin Text-to-Speech HP tidak merespons. Pastikan Google Speech Services aktif di Setelan HP, atau gunakan Gemini TTS."
        }
    }

    fun stopNativeSpeech() {
        isSpeakingNative = false
        nativeTts?.stop()
    }

    fun clearImageError() {
        imageError = null
    }

    fun clearTtsError() {
        ttsError = null
    }

    fun clearAnimError() {
        animError = null
    }

    fun generateImage(prompt: String, model: String, width: Int, height: Int, engine: String = "auto") {
        if (prompt.isBlank() || isGeneratingImage) return
        if (!isNetworkAvailable()) {
            imageError = "Tidak ada koneksi internet. Aktifkan Wi-Fi atau data seluler untuk membuat gambar."
            return
        }
        isGeneratingImage = true
        imageError = null
        viewModelScope.launch {
            try {
                val img = apiClient.generateImage(
                    serverBaseUrl = serverBaseUrl,
                    hfToken = apiKeys["huggingface"].orEmpty(),
                    geminiKey = apiKeys["gemini"].orEmpty(),
                    engine = engine,
                    model = model,
                    prompt = prompt.trim(),
                    width = width,
                    height = height
                )
                imageGallery.add(0, img)
                showToast("Gambar berhasil dibuat!")
            } catch (e: Exception) {
                imageError = e.message ?: "Gagal membuat gambar."
            } finally {
                isGeneratingImage = false
            }
        }
    }

    fun sendImageToChat(img: GeneratedImage) {
        pendingAttachments.add(
            ChatAttachment(
                id = "att_img_${System.currentTimeMillis()}",
                name = "gambar-ai.png",
                mimeType = img.mimeType,
                type = "image",
                base64Data = img.base64Data
            )
        )
        inputMessage = "Analisis gambar yang baru saya buat ini: \"${img.prompt}\""
        activeScreen = AppScreen.CHAT
    }

    fun generateTtsAudio(engine: String, text: String, voice: String, style: String) {
        if (text.isBlank() || isGeneratingTts) return
        if (!isNetworkAvailable()) {
            ttsError = "Tidak ada koneksi internet. Gunakan 'Suara HP' untuk suara offline atau aktifkan internet."
            return
        }
        isGeneratingTts = true
        ttsError = null
        viewModelScope.launch {
            try {
                val pair = apiClient.generateTts(
                    serverBaseUrl = serverBaseUrl,
                    engine = engine,
                    text = text.trim(),
                    voice = voice,
                    style = style,
                    geminiKey = apiKeys["gemini"].orEmpty(),
                    hfToken = apiKeys["huggingface"].orEmpty()
                )
                lastAudioBase64 = pair
                showToast("Audio suara siap diputar!")
            } catch (e: Exception) {
                ttsError = e.message ?: "Gagal menghasilkan suara."
            } finally {
                isGeneratingTts = false
            }
        }
    }

    fun generateAnimation(prompt: String, style: String, durationSec: Int) {
        if (prompt.isBlank() || isGeneratingAnim) return
        if (!isNetworkAvailable()) {
            animError = "Tidak ada koneksi internet. Aktifkan Wi-Fi atau data seluler untuk membuat animasi."
            return
        }
        isGeneratingAnim = true
        animError = null
        viewModelScope.launch {
            try {
                val anim = apiClient.generateAnimation(
                    serverBaseUrl = serverBaseUrl,
                    prompt = prompt.trim(),
                    style = style,
                    durationSec = durationSec,
                    geminiKey = apiKeys["gemini"].orEmpty()
                )
                currentAnimation = anim
                showToast("Animasi siap diputar!")
            } catch (e: Exception) {
                animError = e.message ?: "Gagal membuat animasi."
            } finally {
                isGeneratingAnim = false
            }
        }
    }

    fun exportBackupJson(): String = storage.exportBackupJson(sessions.toList(), userProfile)

    fun restoreBackupJson(json: String) {
        val result = storage.importBackupJson(json)
        if (result == null) {
            showToast("File backup JSON tidak valid.")
            return
        }
        val (loadedSessions, loadedProfile) = result
        if (loadedSessions.isNotEmpty()) {
            sessions.clear()
            sessions.addAll(loadedSessions)
            currentSessionId = loadedSessions.first().id
            persistSessions()
        }
        if (loadedProfile != null) {
            userProfile = loadedProfile
            storage.saveProfile(loadedProfile)
        }
        showToast("Backup berhasil dipulihkan!")
    }

    fun exportCurrentSessionMarkdown(): String {
        val s = currentSession()
        val sb = StringBuilder("# ${s.title}\n\n")
        s.messages.forEach { m ->
            val who = if (m.role == "user") "Anda" else AiCatalog.modelLabel(m.providerId ?: s.providerId, m.modelId ?: s.modelId, customModel)
            sb.append("### $who\n")
            if (m.parallelReplies.isNotEmpty()) {
                m.parallelReplies.forEach { pr ->
                    sb.append("#### ${pr.label}\n${pr.content.ifBlank { pr.error.orEmpty() }}\n\n")
                }
            } else {
                sb.append("${m.content}\n")
            }
            if (m.sources.isNotEmpty()) {
                sb.append("\n**Sumber Web:**\n")
                m.sources.forEach { sb.append("- [${it.title.ifBlank { it.url }}](${it.url})\n") }
            }
            sb.append("\n")
        }
        return sb.toString()
    }
}
