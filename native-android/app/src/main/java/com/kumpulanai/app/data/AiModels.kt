package com.kumpulanai.app.data

enum class AppScreen(val label: String) {
    CHAT("Chat"),
    IMAGE("Gambar"),
    VOICE("Suara"),
    ANIMATION("Animasi")
}

enum class ChatFolder(val id: String, val label: String) {
    UMUM("umum", "Umum"),
    KERJA("kerja", "Kerja"),
    CODING("coding", "Coding"),
    BELAJAR("belajar", "Belajar"),
    KONTEN("konten", "Konten");

    companion object {
        fun fromId(id: String?): ChatFolder =
            entries.firstOrNull { it.id == id } ?: UMUM
    }
}

enum class ProviderCategory(val label: String) {
    ALL("Semua"),
    FREE("Gratis"),
    OPEN("Terbuka"),
    PAID("Premium"),
    CUSTOM("Kustom")
}

data class AiModelOption(
    val id: String,
    val label: String
)

data class AiProvider(
    val id: String,
    val name: String,
    val shortName: String,
    val category: ProviderCategory,
    val baseUrl: String,
    val description: String,
    val models: List<AiModelOption>,
    val isFreeTier: Boolean = false,
    val isOpenWeights: Boolean = false,
    val supportsVision: Boolean = false,
    val keyHelpUrl: String = "",
    val tierNote: String = "",
    val keySteps: List<String> = emptyList()
)

data class ModelTarget(
    val providerId: String,
    val modelId: String
)

data class WebSource(
    val url: String,
    val title: String = ""
)

data class ChatAttachment(
    val id: String,
    val name: String,
    val mimeType: String,
    val type: String, // "image" | "document" | "file" | "audio" | "video"
    val base64Data: String,
    val textContent: String? = null,
    val sizeBytes: Long = 0L
)

data class ParallelReply(
    val providerId: String,
    val modelId: String,
    val label: String,
    val content: String = "",
    val error: String? = null,
    val streaming: Boolean = false,
    val sources: List<WebSource> = emptyList()
)

data class ChatMessage(
    val id: String,
    val role: String, // "user" | "assistant"
    val content: String,
    val timestamp: Long = System.currentTimeMillis(),
    val providerId: String? = null,
    val modelId: String? = null,
    val attachments: List<ChatAttachment> = emptyList(),
    val parallelReplies: List<ParallelReply> = emptyList(),
    val sources: List<WebSource> = emptyList(),
    val fallbackFrom: String? = null,
    val isError: Boolean = false
)

data class ChatSession(
    val id: String,
    val title: String,
    val providerId: String = "gemini",
    val modelId: String = "gemini-helium",
    val parallelMode: Boolean = false,
    val selectedTargets: List<ModelTarget> = listOf(
        ModelTarget("gemini", "gemini-helium"),
        ModelTarget("groq", "llama-3.3-70b-versatile")
    ),
    val systemInstruction: String = "Anda adalah Kumpulan AI, asisten cerdas yang ramah, jelas, dan ringkas dalam Bahasa Indonesia.",
    val folder: ChatFolder = ChatFolder.UMUM,
    val messages: List<ChatMessage> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)

data class UserProfile(
    val name: String = "",
    val role: String = "",
    val language: String = "Bahasa Indonesia",
    val tone: String = "Jelas, ringkas, dan praktis",
    val extraNotes: String = ""
) {
    fun buildSystemPrompt(sessionInstruction: String): String {
        val parts = mutableListOf<String>()
        if (sessionInstruction.isNotBlank()) parts.add(sessionInstruction.trim())
        val profileLines = mutableListOf<String>()
        if (name.isNotBlank()) profileLines.add("Nama pengguna: ${name.trim()}")
        if (role.isNotBlank()) profileLines.add("Peran/pekerjaan: ${role.trim()}")
        if (language.isNotBlank()) profileLines.add("Bahasa utama: ${language.trim()}")
        if (tone.isNotBlank()) profileLines.add("Gaya jawaban: ${tone.trim()}")
        if (extraNotes.isNotBlank()) profileLines.add("Catatan tambahan: ${extraNotes.trim()}")
        if (profileLines.isNotEmpty()) {
            parts.add("Profil pengguna:\n" + profileLines.joinToString("\n"))
        }
        return parts.joinToString("\n\n")
    }
}

data class PromptTemplate(
    val id: String,
    val category: String,
    val title: String,
    val description: String,
    val prompt: String
)

data class GeneratedImage(
    val id: String,
    val prompt: String,
    val model: String,
    val mimeType: String,
    val base64Data: String,
    val createdAt: Long = System.currentTimeMillis()
)

data class GeneratedAnimation(
    val id: String,
    val title: String,
    val summary: String,
    val narrationScript: String,
    val code: String,
    val durationSec: Int = 6
)

data class CustomPreset(
    val name: String,
    val endpoint: String,
    val model: String,
    val note: String
)

data class OpenSourceResource(
    val name: String,
    val url: String,
    val summary: String,
    val command: String? = null
)

object AiCatalog {
    val providers: List<AiProvider> = listOf(
        AiProvider(
            id = "gemini",
            name = "Google Gemini",
            shortName = "Gemini",
            category = ProviderCategory.FREE,
            baseUrl = "https://generativelanguage.googleapis.com",
            description = "Siap pakai bawaan server, dukung foto, PDF, audio, video & Web Search.",
            models = listOf(
                AiModelOption("gemini-helium", "Gemini Helium (Seimbang)"),
                AiModelOption("gemini-3.5-flash-lite", "Gemini 3.5 Flash Lite (Cepat)"),
                AiModelOption("gemini-2.5-flash", "Gemini 2.5 Flash")
            ),
            isFreeTier = true,
            supportsVision = true,
            keyHelpUrl = "https://aistudio.google.com/apikey",
            tierNote = "Gratis tanpa kartu kredit · Paling disarankan",
            keySteps = listOf(
                "Ketuk tombol 'Ambil Key' untuk membuka Google AI Studio dan masuk dengan akun Google Anda.",
                "Tekan 'Create API key' lalu pilih proyek (atau 'Create API key in new project').",
                "Salin kunci berawalan 'AIza...', lalu tekan tombol Tempel di kolom bawah."
            )
        ),
        AiProvider(
            id = "groq",
            name = "Groq",
            shortName = "Groq",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.groq.com/openai/v1",
            description = "Inferensi super cepat dengan kuota gratis harian.",
            models = listOf(
                AiModelOption("llama-3.3-70b-versatile", "Llama 3.3 70B"),
                AiModelOption("openai/gpt-oss-120b", "GPT-OSS 120B"),
                AiModelOption("openai/gpt-oss-20b", "GPT-OSS 20B"),
                AiModelOption("llama-3.1-8b-instant", "Llama 3.1 8B Instant")
            ),
            isFreeTier = true,
            keyHelpUrl = "https://console.groq.com/keys",
            tierNote = "Gratis harian tanpa kartu kredit · Super cepat",
            keySteps = listOf(
                "Ketuk 'Ambil Key' untuk membuka Groq Console dan login dengan akun Google atau GitHub.",
                "Tekan tombol 'Create API Key', beri nama bebas (mis. KumpulanAI), lalu klik Submit.",
                "Salin kunci berawalan 'gsk_...' dan tempel di kolom kunci di bawah."
            )
        ),
        AiProvider(
            id = "openrouter",
            name = "OpenRouter",
            shortName = "OpenRouter",
            category = ProviderCategory.OPEN,
            baseUrl = "https://openrouter.ai/api/v1",
            description = "Akses ratusan model gratis & open-weights termasuk Dolphin Venice.",
            models = listOf(
                AiModelOption("openrouter/free", "Auto Free Router (Gratis)"),
                AiModelOption("meta-llama/llama-3.3-70b-instruct:free", "Llama 3.3 70B (Free)"),
                AiModelOption("cognitivecomputations/dolphin-mistral-24b-venice-edition:free", "Dolphin Mistral 24B Venice (Free)"),
                AiModelOption("deepseek/deepseek-r1:free", "DeepSeek R1 (Free)")
            ),
            isFreeTier = true,
            isOpenWeights = true,
            keyHelpUrl = "https://openrouter.ai/keys",
            tierNote = "Banyak model :free tanpa saldo · Cocok model terbuka",
            keySteps = listOf(
                "Buka OpenRouter lewat tombol 'Ambil Key' dan login memakai Google/GitHub.",
                "Klik 'Create Key', masukkan nama kunci, lalu konfirmasi.",
                "Salin kunci berawalan 'sk-or-...' dan tempelkan ke kolom di bawah."
            )
        ),
        AiProvider(
            id = "venice",
            name = "Venice AI",
            shortName = "Venice AI",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.venice.ai/api/v1",
            description = "Platform open-weights privat & minim filter.",
            models = listOf(
                AiModelOption("venice-uncensored", "Venice Uncensored"),
                AiModelOption("llama-3.3-70b", "Llama 3.3 70B"),
                AiModelOption("mistral-31-24b", "Mistral Small 3.1 24B")
            ),
            isOpenWeights = true,
            keyHelpUrl = "https://venice.ai/settings/api",
            tierNote = "Open-weights privat · Akun Pro / kredit API",
            keySteps = listOf(
                "Masuk ke akun Venice AI lalu buka Settings → API.",
                "Klik 'Generate New API Key' untuk membuat token baru.",
                "Salin token yang muncul lalu tempel di kolom bawah."
            )
        ),
        AiProvider(
            id = "nvidia",
            name = "NVIDIA NIM",
            shortName = "NVIDIA",
            category = ProviderCategory.FREE,
            baseUrl = "https://integrate.api.nvidia.com/v1",
            description = "Kredit gratis pengembang NVIDIA untuk Llama, Nemotron & DeepSeek.",
            models = listOf(
                AiModelOption("meta/llama-3.3-70b-instruct", "Llama 3.3 70B"),
                AiModelOption("nvidia/llama-3.1-nemotron-70b-instruct", "Nemotron 70B")
            ),
            isFreeTier = true,
            isOpenWeights = true,
            keyHelpUrl = "https://build.nvidia.com/",
            tierNote = "Kredit gratis developer NVIDIA",
            keySteps = listOf(
                "Buka build.nvidia.com dan masuk/daftar akun NVIDIA gratis.",
                "Pilih salah satu model lalu klik 'Get API Key' → 'Generate Key'.",
                "Salin kunci berawalan 'nvapi-...' dan tempel di bawah."
            )
        ),
        AiProvider(
            id = "cerebras",
            name = "Cerebras",
            shortName = "Cerebras",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.cerebras.ai/v1",
            description = "Kecepatan token sangat tinggi dengan tier gratis.",
            models = listOf(
                AiModelOption("llama-3.3-70b", "Llama 3.3 70B"),
                AiModelOption("llama3.1-8b", "Llama 3.1 8B")
            ),
            isFreeTier = true,
            keyHelpUrl = "https://cloud.cerebras.ai/",
            tierNote = "Gratis kuota harian · Token super cepat",
            keySteps = listOf(
                "Masuk ke cloud.cerebras.ai dengan akun Google Anda.",
                "Buka menu 'API Keys' di sidebar lalu klik 'Generate API Key'.",
                "Salin kunci dan tempelkan di kolom bawah."
            )
        ),
        AiProvider(
            id = "sambanova",
            name = "SambaNova Cloud",
            shortName = "SambaNova",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.sambanova.ai/v1",
            description = "Akses cepat Llama & DeepSeek dengan kuota gratis.",
            models = listOf(
                AiModelOption("Meta-Llama-3.3-70B-Instruct", "Llama 3.3 70B"),
                AiModelOption("DeepSeek-R1-Distill-Llama-70B", "DeepSeek R1 Distill 70B")
            ),
            isFreeTier = true,
            keyHelpUrl = "https://cloud.sambanova.ai/apis",
            tierNote = "Kuota developer gratis",
            keySteps = listOf(
                "Buka SambaNova Cloud dan masuk dengan akun Google/email.",
                "Masuk ke menu APIs lalu buat API Key baru.",
                "Salin kunci dan tempelkan ke kolom di bawah."
            )
        ),
        AiProvider(
            id = "github",
            name = "GitHub Models",
            shortName = "GitHub",
            category = ProviderCategory.FREE,
            baseUrl = "https://models.inference.ai.azure.com",
            description = "Pakai Personal Access Token GitHub untuk GPT-4o & Llama.",
            models = listOf(
                AiModelOption("gpt-4o-mini", "GPT-4o Mini"),
                AiModelOption("gpt-4o", "GPT-4o"),
                AiModelOption("Meta-Llama-3.1-70B-Instruct", "Llama 3.1 70B")
            ),
            isFreeTier = true,
            supportsVision = true,
            keyHelpUrl = "https://github.com/settings/tokens",
            tierNote = "Gratis pakai akun GitHub · Mendukung GPT-4o",
            keySteps = listOf(
                "Login ke GitHub lalu buka Settings → Developer settings → Personal access tokens (Fine-grained).",
                "Buat token baru dan pastikan izin 'Models: Read-only' diaktifkan.",
                "Salin token berawalan 'github_pat_...' dan tempel di sini."
            )
        ),
        AiProvider(
            id = "hf-chat",
            name = "Hugging Face Router",
            shortName = "HF Chat",
            category = ProviderCategory.OPEN,
            baseUrl = "https://router.huggingface.co/v1",
            description = "Token gratis hf_... untuk model open-source Hugging Face.",
            models = listOf(
                AiModelOption("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B"),
                AiModelOption("Qwen/Qwen2.5-72B-Instruct", "Qwen 2.5 72B")
            ),
            isFreeTier = true,
            isOpenWeights = true,
            keyHelpUrl = "https://huggingface.co/settings/tokens",
            tierNote = "Gratis pakai token hf_... (sama dengan Studio Gambar)",
            keySteps = listOf(
                "Buat akun gratis di huggingface.co lalu buka Settings → Access Tokens.",
                "Klik 'Create new token', pilih tipe Fine-grained, dan centang 'Make calls to Inference Providers'.",
                "Salin token berawalan 'hf_...' lalu tempel di kolom bawah."
            )
        ),
        AiProvider(
            id = "deepseek",
            name = "DeepSeek",
            shortName = "DeepSeek",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.deepseek.com",
            description = "Model penalaran & coding hemat biaya (V3 & R1).",
            models = listOf(
                AiModelOption("deepseek-chat", "DeepSeek V3"),
                AiModelOption("deepseek-reasoner", "DeepSeek R1")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "openai",
            name = "OpenAI",
            shortName = "OpenAI",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.openai.com/v1",
            description = "GPT-4o & GPT-4o Mini dengan dukungan analisis gambar.",
            models = listOf(
                AiModelOption("gpt-4o-mini", "GPT-4o Mini"),
                AiModelOption("gpt-4o", "GPT-4o")
            ),
            supportsVision = true
        ),
        AiProvider(
            id = "anthropic",
            name = "Anthropic Claude",
            shortName = "Claude",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.anthropic.com/v1",
            description = "Model Claude unggul untuk penulisan panjang, analisis PDF & kode.",
            models = listOf(
                AiModelOption("claude-3-5-sonnet-20241022", "Claude 3.5 Sonnet"),
                AiModelOption("claude-3-5-haiku-20241022", "Claude 3.5 Haiku")
            ),
            supportsVision = true
        ),
        AiProvider(
            id = "xai",
            name = "xAI Grok",
            shortName = "Grok",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.x.ai/v1",
            description = "Model Grok dengan gaya lugas & kontekstual.",
            models = listOf(
                AiModelOption("grok-2-latest", "Grok 2"),
                AiModelOption("grok-beta", "Grok Beta")
            )
        ),
        AiProvider(
            id = "perplexity",
            name = "Perplexity",
            shortName = "Perplexity",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.perplexity.ai",
            description = "Model Sonar dengan pencarian web bawaan.",
            models = listOf(
                AiModelOption("sonar", "Sonar"),
                AiModelOption("sonar-pro", "Sonar Pro")
            )
        ),
        AiProvider(
            id = "mistral",
            name = "Mistral AI",
            shortName = "Mistral",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.mistral.ai/v1",
            description = "Model cepat Eropa dengan tier eksperimen gratis.",
            models = listOf(
                AiModelOption("mistral-small-latest", "Mistral Small"),
                AiModelOption("mistral-large-latest", "Mistral Large")
            ),
            isFreeTier = true,
            isOpenWeights = true,
            keyHelpUrl = "https://console.mistral.ai/api-keys"
        ),
        AiProvider(
            id = "cohere",
            name = "Cohere",
            shortName = "Cohere",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.cohere.ai/compatibility/v1",
            description = "Command R+ cocok untuk RAG & dokumen panjang.",
            models = listOf(
                AiModelOption("command-r-plus-08-2024", "Command R+"),
                AiModelOption("command-r-08-2024", "Command R")
            ),
            isFreeTier = true
        ),
        AiProvider(
            id = "qwen",
            name = "Alibaba Qwen",
            shortName = "Qwen",
            category = ProviderCategory.OPEN,
            baseUrl = "https://dashscope-intl.aliyuncs.com/compatible-mode/v1",
            description = "Seri Qwen unggul untuk multibahasa & matematika.",
            models = listOf(
                AiModelOption("qwen-plus", "Qwen Plus"),
                AiModelOption("qwen-turbo", "Qwen Turbo")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "moonshot",
            name = "Moonshot Kimi",
            shortName = "Kimi",
            category = ProviderCategory.PAID,
            baseUrl = "https://api.moonshot.ai/v1",
            description = "Jendela konteks sangat panjang untuk analisis dokumen.",
            models = listOf(
                AiModelOption("moonshot-v1-8k", "Moonshot 8K"),
                AiModelOption("moonshot-v1-32k", "Moonshot 32K")
            )
        ),
        AiProvider(
            id = "zhipu",
            name = "Zhipu GLM",
            shortName = "GLM",
            category = ProviderCategory.FREE,
            baseUrl = "https://open.bigmodel.cn/api/paas/v4",
            description = "Seri GLM-4 Flash tersedia gratis untuk percakapan cepat.",
            models = listOf(
                AiModelOption("glm-4-flash", "GLM-4 Flash"),
                AiModelOption("glm-4-plus", "GLM-4 Plus")
            ),
            isFreeTier = true
        ),
        AiProvider(
            id = "together",
            name = "Together AI",
            shortName = "Together",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.together.xyz/v1",
            description = "Hosting model open-weights cepat dan lengkap.",
            models = listOf(
                AiModelOption("meta-llama/Llama-3.3-70B-Instruct-Turbo", "Llama 3.3 70B Turbo")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "fireworks",
            name = "Fireworks AI",
            shortName = "Fireworks",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.fireworks.ai/inference/v1",
            description = "Server inferensi latensi rendah untuk model open-weights.",
            models = listOf(
                AiModelOption("accounts/fireworks/models/llama-v3p3-70b-instruct", "Llama 3.3 70B")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "siliconflow",
            name = "SiliconFlow",
            shortName = "SiliconFlow",
            category = ProviderCategory.FREE,
            baseUrl = "https://api.siliconflow.com/v1",
            description = "Banyak model open-weights Qwen & DeepSeek.",
            models = listOf(
                AiModelOption("Qwen/Qwen2.5-7B-Instruct", "Qwen 2.5 7B"),
                AiModelOption("deepseek-ai/DeepSeek-V3", "DeepSeek V3")
            ),
            isFreeTier = true,
            isOpenWeights = true
        ),
        AiProvider(
            id = "deepinfra",
            name = "DeepInfra",
            shortName = "DeepInfra",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.deepinfra.com/v1/openai",
            description = "Bayar sesuai pakai untuk ratusan model open-source.",
            models = listOf(
                AiModelOption("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "hyperbolic",
            name = "Hyperbolic",
            shortName = "Hyperbolic",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.hyperbolic.xyz/v1",
            description = "Inferensi GPU terjangkau untuk model terbuka.",
            models = listOf(
                AiModelOption("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "novita",
            name = "Novita AI",
            shortName = "Novita",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.novita.ai/v3/openai",
            description = "API OpenAI-compatible untuk model open-weights.",
            models = listOf(
                AiModelOption("meta-llama/llama-3.3-70b-instruct", "Llama 3.3 70B")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "nebius",
            name = "Nebius AI Studio",
            shortName = "Nebius",
            category = ProviderCategory.OPEN,
            baseUrl = "https://api.studio.nebius.ai/v1",
            description = "Studio cloud GPU untuk Llama, Qwen & DeepSeek.",
            models = listOf(
                AiModelOption("meta-llama/Llama-3.3-70B-Instruct", "Llama 3.3 70B")
            ),
            isOpenWeights = true
        ),
        AiProvider(
            id = "custom",
            name = "Endpoint Kustom / Lokal",
            shortName = "Kustom",
            category = ProviderCategory.CUSTOM,
            baseUrl = "http://localhost:11434/v1",
            description = "Sambungkan ke Ollama, LM Studio, vLLM, atau server OpenAI-compatible sendiri.",
            models = listOf(
                AiModelOption("dolphin3", "Ollama Dolphin 3"),
                AiModelOption("huihui_ai/hermes-3-abliterated", "Hermes 3 Abliterated")
            ),
            isOpenWeights = true
        )
    )

    val customPresets = listOf(
        CustomPreset("Ollama Lokal (Dolphin 3)", "http://192.168.1.10:11434/v1", "dolphin3", "Jalankan di PC dalam 1 WiFi"),
        CustomPreset("LM Studio Lokal", "http://192.168.1.10:1234/v1", "local-model", "Server lokal OpenAI-compatible"),
        CustomPreset("Venice AI Open-Weights", "https://api.venice.ai/api/v1", "llama-3.3-70b", "API privat minim filter")
    )

    val openSourceResources = listOf(
        OpenSourceResource("p-e-w/heretic", "https://github.com/p-e-w/heretic", "Tool abliteration open-source di GitHub.", null),
        OpenSourceResource("ollama/ollama", "https://github.com/ollama/ollama", "Jalankan model AI lokal dengan mudah.", "ollama run dolphin3"),
        OpenSourceResource("ggml-org/llama.cpp", "https://github.com/ggml-org/llama.cpp", "Inferensi LLM cepat di CPU/GPU lokal.", null),
        OpenSourceResource("huihui-ai (Hugging Face)", "https://huggingface.co/huihui-ai", "Koleksi model open-weights abliterated.", "ollama run huihui_ai/hermes-3-abliterated"),
        OpenSourceResource("dphn / Dolphin", "https://huggingface.co/dphn", "Keluarga model Dolphin open-source.", "ollama run dolphin-llama3")
    )

    val geminiImageModels = listOf(
        AiModelOption("gemini-2.5-flash-image", "Gemini Image Flash (Cepat)")
    )

    val imageModels = listOf(
        AiModelOption("black-forest-labs/FLUX.1-schnell", "FLUX.1 Schnell (Cepat)"),
        AiModelOption("stabilityai/stable-diffusion-xl-base-1.0", "SDXL Base 1.0"),
        AiModelOption("black-forest-labs/FLUX.1-dev", "FLUX.1 Dev (Detail)")
    )

    val geminiVoices = listOf(
        AiModelOption("Kore", "Kore · Jernih"),
        AiModelOption("Puck", "Puck · Ceria"),
        AiModelOption("Zephyr", "Zephyr · Hangat"),
        AiModelOption("Charon", "Charon · Tenang"),
        AiModelOption("Fenrir", "Fenrir · Kuat")
    )

    val kokoroVoices = listOf(
        AiModelOption("af_heart", "Heart (US Wanita)"),
        AiModelOption("af_bella", "Bella (US Jernih)"),
        AiModelOption("am_adam", "Adam (US Pria)"),
        AiModelOption("bf_emma", "Emma (UK Wanita)"),
        AiModelOption("bm_george", "George (UK Pria)")
    )

    val videoModels = listOf(
        AiModelOption("Wan-AI/Wan2.2-TI2V-5B", "Wan 2.2 TI2V 5B"),
        AiModelOption("Lightricks/LTX-Video", "LTX-Video"),
        AiModelOption("THUDM/CogVideoX-5b", "CogVideoX 5B"),
        AiModelOption("tencent/HunyuanVideo", "HunyuanVideo")
    )

    val promptTemplates = listOf(
        PromptTemplate("tpl_sum", "Belajar", "Ringkas Dokumen", "Ubah teks panjang jadi poin inti.", "Ringkas teks berikut menjadi 5 poin utama yang mudah dipahami:\n\n[Tempel teks di sini]"),
        PromptTemplate("tpl_code", "Coding", "Review & Perbaiki Kode", "Cari bug dan optimalkan kode.", "Analisis kode berikut, temukan potensi bug, dan berikan versi yang lebih rapi dan cepat:\n\n```\n[Tempel kode]\n```"),
        PromptTemplate("tpl_email", "Kerja", "Tulis Email Profesional", "Buat email rapi & sopan.", "Tuliskan email profesional dalam Bahasa Indonesia untuk [tujuan], ditujukan kepada [penerima], dengan nada sopan dan ringkas."),
        PromptTemplate("tpl_caption", "Konten", "Caption Media Sosial", "Hook menarik + hashtag.", "Buat 3 variasi caption Instagram/TikTok yang menarik tentang [topik], lengkap dengan hook pembuka dan 5 hashtag relevan."),
        PromptTemplate("tpl_explain", "Belajar", "Jelaskan Seperti ke Pemula", "Analogi sederhana & jelas.", "Jelaskan konsep [topik] dengan bahasa sederhana dan analogi sehari-hari seperti menjelaskan ke pemula."),
        PromptTemplate("tpl_plan", "Kerja", "Rencana Kerja 7 Hari", "Jadwal terstruktur harian.", "Buatkan rencana aksi 7 hari yang realistis untuk mencapai target: [target Anda]."),
        PromptTemplate("tpl_translate", "Kerja", "Terjemahkan Natural", "ID ↔ EN tanpa kaku.", "Terjemahkan teks berikut ke Bahasa Inggris yang natural dan profesional:\n\n[Tempel teks]"),
        PromptTemplate("tpl_script", "Konten", "Naskah Video Pendek 30 Detik", "Hook, isi, CTA.", "Tuliskan naskah video pendek 30 detik tentang [topik] lengkap dengan hook 3 detik pertama, isi padat, dan CTA."),
        PromptTemplate("tpl_sql", "Coding", "Buat Query SQL", "Dari kebutuhan bahasa biasa.", "Buatkan query SQL yang efisien untuk kebutuhan berikut beserta penjelasan singkat:\n\n[Jelaskan tabel dan hasil yang diinginkan]"),
        PromptTemplate("tpl_quiz", "Belajar", "Kuis Latihan", "5 soal pilihan ganda.", "Buatkan 5 soal latihan pilihan ganda tentang [topik] beserta kunci jawaban dan pembahasan singkat.")
    )

    fun findProvider(id: String): AiProvider =
        providers.firstOrNull { it.id == id } ?: providers.first()

    fun modelLabel(providerId: String, modelId: String, customModel: String = ""): String {
        if (providerId == "custom" && customModel.isNotBlank()) return customModel
        val prov = findProvider(providerId)
        return prov.models.firstOrNull { it.id == modelId }?.label ?: modelId
    }

    fun estimateTokens(text: String, attachments: List<ChatAttachment>): Int {
        val textTokens = (text.trim().length + 3) / 4
        val attTokens = attachments.sumOf {
            when {
                it.type == "image" -> 258
                !it.textContent.isNullOrBlank() -> (it.textContent.length + 3) / 4
                else -> 120
            }
        }
        return textTokens + attTokens
    }
}
