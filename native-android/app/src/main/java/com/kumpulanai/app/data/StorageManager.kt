package com.kumpulanai.app.data

import android.content.Context
import com.kumpulanai.app.BuildConfig
import org.json.JSONArray
import org.json.JSONObject

class StorageManager(context: Context) {
    private val prefs = context.getSharedPreferences("kumpulan_ai_native_v1", Context.MODE_PRIVATE)

    fun loadApiKeys(): Map<String, String> {
        val raw = prefs.getString("api_keys", "{}") ?: "{}"
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, String>()
            obj.keys().forEach { key -> map[key] = obj.optString(key, "") }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun saveApiKeys(keys: Map<String, String>) {
        val obj = JSONObject()
        keys.forEach { (k, v) -> if (v.isNotBlank()) obj.put(k, v.trim()) }
        prefs.edit().putString("api_keys", obj.toString()).apply()
    }

    fun loadCustomEndpoint(): String =
        prefs.getString("custom_endpoint", "http://localhost:11434/v1") ?: "http://localhost:11434/v1"

    fun saveCustomEndpoint(endpoint: String) {
        prefs.edit().putString("custom_endpoint", endpoint.trim()).apply()
    }

    fun loadCustomModel(): String =
        prefs.getString("custom_model", "dolphin3") ?: "dolphin3"

    fun saveCustomModel(model: String) {
        prefs.edit().putString("custom_model", model.trim()).apply()
    }

    fun loadServerBaseUrl(): String =
        prefs.getString("server_base_url", BuildConfig.DEFAULT_API_BASE_URL)
            ?.trim()
            ?.trimEnd('/')
            ?.ifBlank { BuildConfig.DEFAULT_API_BASE_URL }
            ?: BuildConfig.DEFAULT_API_BASE_URL

    fun saveServerBaseUrl(url: String) {
        val cleaned = url.trim().trimEnd('/')
        prefs.edit().putString(
            "server_base_url",
            cleaned.ifBlank { BuildConfig.DEFAULT_API_BASE_URL }
        ).apply()
    }

    fun loadDarkMode(): Boolean = prefs.getBoolean("dark_mode", true)
    fun saveDarkMode(dark: Boolean) = prefs.edit().putBoolean("dark_mode", dark).apply()

    fun loadUseWebSearch(): Boolean = prefs.getBoolean("web_search", false)
    fun saveUseWebSearch(enabled: Boolean) = prefs.edit().putBoolean("web_search", enabled).apply()

    fun loadAutoFallback(): Boolean = prefs.getBoolean("auto_fallback", true)
    fun saveAutoFallback(enabled: Boolean) = prefs.edit().putBoolean("auto_fallback", enabled).apply()

    fun loadProfile(): UserProfile {
        val raw = prefs.getString("user_profile", "{}") ?: "{}"
        return try {
            val obj = JSONObject(raw)
            UserProfile(
                name = obj.optString("name", ""),
                role = obj.optString("role", ""),
                language = obj.optString("language", "Bahasa Indonesia"),
                tone = obj.optString("tone", "Jelas, ringkas, dan praktis"),
                extraNotes = obj.optString("extraNotes", "")
            )
        } catch (_: Exception) {
            UserProfile()
        }
    }

    fun saveProfile(profile: UserProfile) {
        val obj = JSONObject().apply {
            put("name", profile.name)
            put("role", profile.role)
            put("language", profile.language)
            put("tone", profile.tone)
            put("extraNotes", profile.extraNotes)
        }
        prefs.edit().putString("user_profile", obj.toString()).apply()
    }

    fun loadSessions(): List<ChatSession> {
        val raw = prefs.getString("sessions", null) ?: return emptyList()
        return try {
            parseSessionsJson(JSONArray(raw))
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveSessions(sessions: List<ChatSession>) {
        prefs.edit().putString("sessions", serializeSessions(sessions).toString()).apply()
    }

    fun exportBackupJson(sessions: List<ChatSession>, profile: UserProfile): String {
        return JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            put("sessions", serializeSessions(sessions))
            put("userProfile", JSONObject().apply {
                put("name", profile.name)
                put("role", profile.role)
                put("language", profile.language)
                put("tone", profile.tone)
                put("extraNotes", profile.extraNotes)
            })
        }.toString(2)
    }

    fun importBackupJson(json: String): Pair<List<ChatSession>, UserProfile?>? {
        return try {
            val root = JSONObject(json)
            val arr = root.optJSONArray("sessions") ?: return null
            val parsedSessions = parseSessionsJson(arr)
            val pObj = root.optJSONObject("userProfile")
            val parsedProfile = pObj?.let {
                UserProfile(
                    name = it.optString("name", ""),
                    role = it.optString("role", ""),
                    language = it.optString("language", "Bahasa Indonesia"),
                    tone = it.optString("tone", "Jelas, ringkas, dan praktis"),
                    extraNotes = it.optString("extraNotes", "")
                )
            }
            parsedSessions to parsedProfile
        } catch (_: Exception) {
            null
        }
    }

    private fun serializeSessions(sessions: List<ChatSession>): JSONArray {
        val arr = JSONArray()
        sessions.take(50).forEach { s ->
            val obj = JSONObject().apply {
                put("id", s.id)
                put("title", s.title)
                put("providerId", s.providerId)
                put("modelId", s.modelId)
                put("parallelMode", s.parallelMode)
                put("systemInstruction", s.systemInstruction)
                put("folder", s.folder.id)
                put("createdAt", s.createdAt)
                put("updatedAt", s.updatedAt)

                val tArr = JSONArray()
                s.selectedTargets.forEach { t ->
                    tArr.put(JSONObject().put("providerId", t.providerId).put("modelId", t.modelId))
                }
                put("selectedTargets", tArr)

                val mArr = JSONArray()
                s.messages.takeLast(120).forEach { m ->
                    val mObj = JSONObject().apply {
                        put("id", m.id)
                        put("role", m.role)
                        put("content", m.content)
                        put("timestamp", m.timestamp)
                        if (m.providerId != null) put("providerId", m.providerId)
                        if (m.modelId != null) put("modelId", m.modelId)
                        if (m.fallbackFrom != null) put("fallbackFrom", m.fallbackFrom)
                        if (m.isError) put("isError", true)

                        val sArr = JSONArray()
                        m.sources.forEach { src ->
                            sArr.put(JSONObject().put("url", src.url).put("title", src.title))
                        }
                        put("sources", sArr)

                        val pArr = JSONArray()
                        m.parallelReplies.forEach { pr ->
                            val prObj = JSONObject().apply {
                                put("providerId", pr.providerId)
                                put("modelId", pr.modelId)
                                put("label", pr.label)
                                put("content", pr.content)
                                if (pr.error != null) put("error", pr.error)
                                val prSources = JSONArray()
                                pr.sources.forEach { src ->
                                    prSources.put(JSONObject().put("url", src.url).put("title", src.title))
                                }
                                put("sources", prSources)
                            }
                            pArr.put(prObj)
                        }
                        put("parallelReplies", pArr)
                    }
                    mArr.put(mObj)
                }
                put("messages", mArr)
            }
            arr.put(obj)
        }
        return arr
    }

    private fun parseSessionsJson(arr: JSONArray): List<ChatSession> {
        val list = mutableListOf<ChatSession>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val tArr = o.optJSONArray("selectedTargets") ?: JSONArray()
            val targets = mutableListOf<ModelTarget>()
            for (j in 0 until tArr.length()) {
                val t = tArr.optJSONObject(j) ?: continue
                targets.add(ModelTarget(t.optString("providerId", "gemini"), t.optString("modelId", "gemini-helium")))
            }
            val mArr = o.optJSONArray("messages") ?: JSONArray()
            val messages = mutableListOf<ChatMessage>()
            for (j in 0 until mArr.length()) {
                val m = mArr.optJSONObject(j) ?: continue
                val sources = parseSources(m.optJSONArray("sources"))
                val pArr = m.optJSONArray("parallelReplies") ?: JSONArray()
                val pReplies = mutableListOf<ParallelReply>()
                for (k in 0 until pArr.length()) {
                    val pr = pArr.optJSONObject(k) ?: continue
                    pReplies.add(
                        ParallelReply(
                            providerId = pr.optString("providerId", "gemini"),
                            modelId = pr.optString("modelId", ""),
                            label = pr.optString("label", ""),
                            content = pr.optString("content", ""),
                            error = pr.optString("error").ifBlank { null },
                            streaming = false,
                            sources = parseSources(pr.optJSONArray("sources"))
                        )
                    )
                }
                val contentText = m.optString("content", "")
                val isErr = m.optBoolean("isError", false) ||
                    contentText.startsWith("**Gagal memproses permintaan:**")
                messages.add(
                    ChatMessage(
                        id = m.optString("id", "msg_${System.currentTimeMillis()}_$j"),
                        role = m.optString("role", "user"),
                        content = contentText,
                        timestamp = m.optLong("timestamp", System.currentTimeMillis()),
                        providerId = m.optString("providerId").ifBlank { null },
                        modelId = m.optString("modelId").ifBlank { null },
                        parallelReplies = pReplies,
                        sources = sources,
                        fallbackFrom = m.optString("fallbackFrom").ifBlank { null },
                        isError = isErr
                    )
                )
            }
            list.add(
                ChatSession(
                    id = o.optString("id", "session_${System.currentTimeMillis()}_$i"),
                    title = o.optString("title", "Obrolan Baru"),
                    providerId = o.optString("providerId", "gemini"),
                    modelId = o.optString("modelId", "gemini-helium"),
                    parallelMode = o.optBoolean("parallelMode", false),
                    selectedTargets = targets.ifEmpty {
                        listOf(ModelTarget("gemini", "gemini-helium"), ModelTarget("groq", "llama-3.3-70b-versatile"))
                    },
                    systemInstruction = o.optString("systemInstruction", "Anda adalah Kumpulan AI, asisten cerdas dalam Bahasa Indonesia."),
                    folder = ChatFolder.fromId(o.optString("folder", "umum")),
                    messages = messages,
                    createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                    updatedAt = o.optLong("updatedAt", System.currentTimeMillis())
                )
            )
        }
        return list
    }

    private fun parseSources(arr: JSONArray?): List<WebSource> {
        if (arr == null) return emptyList()
        val list = mutableListOf<WebSource>()
        for (i in 0 until arr.length()) {
            val s = arr.optJSONObject(i) ?: continue
            val url = s.optString("url", "")
            if (url.isNotBlank()) list.add(WebSource(url = url, title = s.optString("title", "")))
        }
        return list
    }
}
