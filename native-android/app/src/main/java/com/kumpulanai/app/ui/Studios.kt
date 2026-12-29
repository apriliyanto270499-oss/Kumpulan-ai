package com.kumpulanai.app.ui

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import android.webkit.WebView
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kumpulanai.app.data.AiCatalog
import com.kumpulanai.app.data.AppScreen
import com.kumpulanai.app.data.GeneratedImage
import com.kumpulanai.app.viewmodel.AppViewModel
import java.io.File
import kotlin.math.roundToInt

@Composable
fun ImageStudioScreen(vm: AppViewModel) {
    val hasHfToken = !vm.apiKeys["huggingface"].isNullOrBlank()
    val hasGemini = vm.isProviderReady("gemini")

    var engine by remember {
        mutableStateOf(if (hasHfToken) "hf" else "gemini")
    }
    var prompt by remember { mutableStateOf("") }
    var selectedHfModel by remember { mutableStateOf(AiCatalog.imageModels.first().id) }
    var styleSuffix by remember { mutableStateOf("") }
    var aspect by remember { mutableStateOf("1:1") }
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(hasHfToken, hasGemini) {
        if (engine == "hf" && !hasHfToken && hasGemini) {
            engine = "gemini"
        } else if (engine == "gemini" && !hasGemini && hasHfToken) {
            engine = "hf"
        }
        if ((engine == "hf" && hasHfToken) || (engine == "gemini" && hasGemini)) {
            vm.clearImageError()
        }
    }

    val styles = listOf(
        "Bebas" to "",
        "Futuristik" to ", futuristic sci-fi cinematic lighting, ultra detailed",
        "Realistis" to ", photorealistic 8k dslr photography",
        "Anime" to ", anime illustration vibrant studio quality",
        "3D Render" to ", sleek 3d octane render isometric"
    )

    val quickIdeas = listOf(
        "Perpustakaan Kaca" to "Arsitektur perpustakaan masa depan dengan cahaya pagi menembus kaca melengkung, bersih dan hangat",
        "Kopi Minimalis" to "Foto produk cangkir keramik espresso di atas meja batu travertine dengan bayangan pagi lembut",
        "Pulau 3D" to "Pulau tropis mini melayang di langit biru dengan air terjun kecil, render 3D isometrik halus",
        "Kota Cyber" to "Jalanan kota neon futuristik setelah hujan malam hari, pantulan cahaya biru cyan dan oranye"
    )

    val dims = when (aspect) {
        "16:9" -> 1024 to 576
        "9:16" -> 576 to 1024
        else -> 1024 to 1024
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val ready = if (engine == "gemini") hasGemini else hasHfToken
            val statusText = when {
                engine == "gemini" && hasGemini -> "Gemini Image Siap"
                engine == "hf" && hasHfToken -> "Hugging Face Router Siap"
                engine == "gemini" -> "Butuh Kunci Gemini"
                else -> "Butuh Token Hugging Face"
            }
            StudioHeaderCard(
                icon = Icons.Rounded.Image,
                accentColor = KumpulanColors.Sky,
                title = "Studio Gambar AI",
                subtitle = "Buat gambar detail tinggi lewat Gemini Image atau FLUX.1 & SDXL open-source.",
                statusText = statusText,
                isReady = ready
            )
        }

        item {
            SegmentedEngineBar(
                options = listOf(
                    "gemini" to "Gemini Image",
                    "hf" to "HF Open-Source"
                ),
                selected = engine,
                onSelect = {
                    engine = it
                    vm.clearImageError()
                }
            )
        }

        if (engine == "hf" && !hasHfToken) {
            item {
                MissingKeyHelperCard(
                    title = "Token Hugging Face Belum Diisi",
                    description = "Pilih 'Gemini Image' jika Anda sudah memasang kunci Gemini, atau buat token Fine-grained HF (izin Inference Providers).",
                    actionLabel = "Buka Pusat Kunci API →",
                    secondaryLabel = if (hasGemini) "Pakai Gemini Image" else null,
                    onAction = { vm.showApiKeysModal = true },
                    onSecondary = if (hasGemini) ({ engine = "gemini"; vm.clearImageError() }) else null
                )
            }
        } else if (engine == "gemini" && !hasGemini) {
            item {
                MissingKeyHelperCard(
                    title = "Kunci Gemini Belum Tersedia",
                    description = "Pasang kunci Google Gemini gratis (AIza...) di Pusat Kunci API, atau pakai token Hugging Face Anda.",
                    actionLabel = "Pasang Kunci Gemini →",
                    secondaryLabel = if (hasHfToken) "Pakai HF Open-Source" else null,
                    onAction = { vm.showApiKeysModal = true },
                    onSecondary = if (hasHfToken) ({ engine = "hf"; vm.clearImageError() }) else null
                )
            }
        }

        if (engine == "hf") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "Model Open-Source",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AiCatalog.imageModels) { m ->
                            FilterChip(
                                selected = selectedHfModel == m.id,
                                onClick = { selectedHfModel = m.id },
                                label = { Text(m.label, fontSize = 12.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("Deskripsikan gambar yang diinginkan") },
                    placeholder = { Text("Misal: Arsitektur rumah kaca minimalis di tepi danau pagi hari...") },
                    minLines = 3,
                    maxLines = 5,
                    trailingIcon = if (prompt.isNotBlank()) {
                        {
                            IconButton(onClick = { prompt = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(quickIdeas) { (label, ideaPrompt) ->
                        AssistChip(
                            onClick = { prompt = ideaPrompt },
                            label = { Text("+ $label", fontSize = 11.sp, maxLines = 1) },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Gaya & Rasio",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(styles) { (label, suffix) ->
                        FilterChip(
                            selected = styleSuffix == suffix,
                            onClick = { styleSuffix = suffix },
                            label = { Text(label, fontSize = 12.sp, maxLines = 1) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("1:1" to "1:1 Persegi", "16:9" to "16:9 Lanskap", "9:16" to "9:16 Potret").forEach { (ratio, label) ->
                        FilterChip(
                            selected = aspect == ratio,
                            onClick = { aspect = ratio },
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        item {
            val activeModel = if (engine == "gemini") AiCatalog.geminiImageModels.first().id else selectedHfModel
            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    vm.generateImage(prompt + styleSuffix, activeModel, dims.first, dims.second, engine)
                },
                enabled = !vm.isGeneratingImage && prompt.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (vm.isGeneratingImage) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(10.dp))
                    Text("Sedang Membuat Gambar...", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (engine == "gemini") "Buat Gambar (Gemini)" else "Buat Gambar (Open-Source)",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        if (vm.imageError != null) {
            item {
                StudioErrorCard(
                    message = vm.imageError!!,
                    onOpenKeys = { vm.showApiKeysModal = true },
                    fallbackLabel = if (engine == "hf") "Coba Gemini Image" else null,
                    onFallback = if (engine == "hf") ({
                        engine = "gemini"
                        vm.clearImageError()
                        if (prompt.isNotBlank()) {
                            vm.generateImage(prompt + styleSuffix, AiCatalog.geminiImageModels.first().id, dims.first, dims.second, "gemini")
                        }
                    }) else null
                )
            }
        }

        items(vm.imageGallery, key = { it.id }) { img ->
            val bitmap = remember(img.base64Data) {
                runCatching {
                    val bytes = Base64.decode(img.base64Data, Base64.DEFAULT)
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                }.getOrNull()
            }
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = img.prompt,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 200.dp, max = 400.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(KumpulanColors.Obsidian)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(img.prompt, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            img.model.substringAfterLast('/'),
                            fontSize = 11.sp,
                            color = KumpulanColors.SkyLight
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { vm.sendImageToChat(img) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Chat, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Chat", fontSize = 12.sp, maxLines = 1)
                        }
                        Button(
                            onClick = { saveGeneratedImageToGallery(context, img, vm) },
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Simpan", fontSize = 12.sp, maxLines = 1)
                        }
                        IconButton(
                            onClick = { vm.imageGallery.removeAll { it.id == img.id } },
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

private fun saveGeneratedImageToGallery(context: Context, img: GeneratedImage, vm: AppViewModel) {
    runCatching {
        val bytes = Base64.decode(img.base64Data, Base64.DEFAULT)
        val ext = when {
            img.mimeType.contains("jpeg") || img.mimeType.contains("jpg") -> "jpg"
            img.mimeType.contains("webp") -> "webp"
            else -> "png"
        }
        val fileName = "kumpulan_ai_${img.createdAt}.$ext"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, img.mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/KumpulanAI")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Gagal membuat file galeri")
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            vm.showToast("Gambar disimpan ke Galeri (Pictures/KumpulanAI)")
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            vm.showToast("Gambar disimpan: ${outFile.name}")
        }
    }.onFailure {
        vm.showToast("Gagal menyimpan gambar: ${it.message ?: "error"}")
    }
}

private fun saveGeneratedAudioToDevice(context: Context, b64: String, mime: String, vm: AppViewModel) {
    runCatching {
        val bytes = Base64.decode(b64, Base64.DEFAULT)
        val ext = when {
            mime.contains("flac", ignoreCase = true) -> "flac"
            mime.contains("mp3", ignoreCase = true) || mime.contains("mpeg", ignoreCase = true) -> "mp3"
            else -> "wav"
        }
        val fileName = "kumpulan_suara_${System.currentTimeMillis()}.$ext"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Audio.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Audio.Media.MIME_TYPE, mime.ifBlank { "audio/wav" })
                put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_MUSIC + "/KumpulanAI")
                put(MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = context.contentResolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Gagal membuat file audio")
            context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Audio.Media.IS_PENDING, 0)
            context.contentResolver.update(uri, values, null, null)
            vm.showToast("Audio disimpan ke Music/KumpulanAI")
        } else {
            val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
            val outFile = File(dir, fileName)
            outFile.writeBytes(bytes)
            vm.showToast("Audio disimpan: ${outFile.name}")
        }
    }.onFailure {
        vm.showToast("Gagal menyimpan audio: ${it.message ?: "error"}")
    }
}

@Composable
fun VoiceStudioScreen(vm: AppViewModel) {
    var script by remember(vm.voiceDraftScript) {
        mutableStateOf(
            vm.voiceDraftScript.ifBlank {
                "Selamat datang di Kumpulan AI. Sekarang teks apa saja bisa langsung diubah menjadi suara alami."
            }
        )
    }
    val hasGemini = vm.isProviderReady("gemini")
    val hasHf = !vm.apiKeys["huggingface"].isNullOrBlank()
    var engine by remember {
        mutableStateOf(
            when {
                hasGemini -> "gemini-lite"
                hasHf -> "kokoro"
                else -> "native"
            }
        )
    }
    var geminiVoice by remember { mutableStateOf(AiCatalog.geminiVoices.first().id) }
    var kokoroVoice by remember { mutableStateOf(AiCatalog.kokoroVoices.first().id) }
    var style by remember { mutableStateOf("Natural, jelas, dan bersahabat") }
    var speechRate by remember { mutableFloatStateOf(1.0f) }
    var speechPitch by remember { mutableFloatStateOf(1.0f) }

    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }
    var isPlayerPlaying by remember { mutableStateOf(false) }

    LaunchedEffect(hasGemini, hasHf) {
        if (engine == "kokoro" && !hasHf && hasGemini) {
            engine = "gemini-lite"
        } else if (engine == "gemini-lite" && !hasGemini && hasHf) {
            engine = "kokoro"
        }
        if ((engine == "kokoro" && hasHf) || (engine == "gemini-lite" && hasGemini)) {
            vm.clearTtsError()
        }
    }

    val sampleScripts = listOf(
        "Intro App" to "Selamat datang di Kumpulan AI. Sekarang teks apa saja bisa langsung diubah menjadi suara alami.",
        "Berita AI" to "Teknologi kecerdasan buatan terbaru memudahkan kreator menghasilkan gambar dan suara berkualitas studio langsung dari ponsel.",
        "English (Kokoro)" to "Welcome to Kumpulan AI Studio. Neural speech synthesis runs seamlessly from your mobile device."
    )

    val stylePresets = listOf(
        "Natural, jelas, dan bersahabat",
        "Pembawa berita profesional",
        "Narator dokumenter tenang",
        "Ceria & antusias"
    )

    DisposableEffect(Unit) {
        onDispose {
            runCatching { mediaPlayer?.release() }
            mediaPlayer = null
        }
    }

    LaunchedEffect(vm.lastAudioBase64) {
        val pair = vm.lastAudioBase64 ?: return@LaunchedEffect
        val (b64, mime) = pair
        runCatching {
            val ext = if (mime.contains("flac")) "flac" else if (mime.contains("mp3") || mime.contains("mpeg")) "mp3" else "wav"
            val f = File(context.cacheDir, "kumpulan_tts.$ext")
            f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
            runCatching { mediaPlayer?.stop() }
            runCatching { mediaPlayer?.release() }
            isPlayerPlaying = false
            mediaPlayer = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                setOnCompletionListener {
                    isPlayerPlaying = false
                }
                prepare()
                start()
                isPlayerPlaying = true
            }
        }.onFailure {
            isPlayerPlaying = false
            vm.showToast("Gagal memutar audio: ${it.message ?: "format tidak didukung"}")
        }
    }

    val isAnythingPlaying = isPlayerPlaying || vm.isSpeakingNative

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            val ready = when (engine) {
                "native" -> vm.nativeTtsReady
                "kokoro" -> hasHf
                else -> hasGemini
            }
            val statusText = when {
                engine == "native" && vm.nativeTtsReady -> "Suara HP Siap (Offline)"
                engine == "native" -> "Menyiapkan TTS HP"
                engine == "kokoro" && hasHf -> "Kokoro-82M (HF Router)"
                engine == "kokoro" -> "Butuh Token HF"
                hasGemini -> "Gemini TTS Siap"
                else -> "Butuh Kunci Gemini"
            }
            StudioHeaderCard(
                icon = Icons.Rounded.GraphicEq,
                accentColor = KumpulanColors.CyanGlow,
                title = "Studio Suara AI",
                subtitle = "Teks ke suara alami lewat Gemini TTS, Kokoro-82M open-source, atau suara HP offline.",
                statusText = statusText,
                isReady = ready
            )
        }

        item {
            SegmentedEngineBar(
                options = listOf(
                    "native" to "Suara HP",
                    "kokoro" to "Kokoro-82M",
                    "gemini-lite" to "Gemini TTS"
                ),
                selected = engine,
                onSelect = {
                    engine = it
                    vm.clearTtsError()
                }
            )
        }

        if (engine == "kokoro" && !hasHf) {
            item {
                MissingKeyHelperCard(
                    title = "Kokoro-82M Memerlukan Token Hugging Face",
                    description = "Pilih 'Suara HP' agar langsung berbicara offline tanpa kunci, atau pasang token HF Fine-grained (Inference Providers).",
                    actionLabel = "Buka Pusat Kunci API →",
                    secondaryLabel = "Pakai Suara HP",
                    onAction = { vm.showApiKeysModal = true },
                    onSecondary = { engine = "native"; vm.clearTtsError() }
                )
            }
        }
        if (engine == "gemini-lite" && !hasGemini) {
            item {
                MissingKeyHelperCard(
                    title = "Gemini TTS Memerlukan Kunci Gemini",
                    description = "Pilih 'Suara HP' untuk berbicara gratis tanpa kunci, atau pasang kunci Google Gemini gratis (AIza...).",
                    actionLabel = "Pasang Kunci Gemini →",
                    secondaryLabel = "Pakai Suara HP",
                    onAction = { vm.showApiKeysModal = true },
                    onSecondary = { engine = "native"; vm.clearTtsError() }
                )
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = script,
                    onValueChange = { script = it },
                    label = { Text("Naskah / Teks Suara") },
                    minLines = 4,
                    maxLines = 7,
                    trailingIcon = if (script.isNotBlank()) {
                        {
                            IconButton(onClick = { script = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Hapus", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp)
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(sampleScripts) { (label, sample) ->
                        AssistChip(
                            onClick = { script = sample },
                            label = { Text("+ $label", fontSize = 11.sp, maxLines = 1) },
                            shape = RoundedCornerShape(10.dp)
                        )
                    }
                }
            }
        }

        if (engine == "gemini-lite") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Karakter & Gaya Suara Gemini",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AiCatalog.geminiVoices) { v ->
                            FilterChip(
                                selected = geminiVoice == v.id,
                                onClick = { geminiVoice = v.id },
                                label = { Text(v.label, fontSize = 12.sp, maxLines = 1) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = style,
                        onValueChange = { style = it },
                        label = { Text("Gaya & Intonasi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(stylePresets) { preset ->
                            FilterChip(
                                selected = style == preset,
                                onClick = { style = preset },
                                label = { Text(preset, fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        if (engine == "kokoro") {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Karakter Suara Kokoro-82M (Optimal Bahasa Inggris)",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(AiCatalog.kokoroVoices) { v ->
                            FilterChip(
                                selected = kokoroVoice == v.id,
                                onClick = { kokoroVoice = v.id },
                                label = { Text(v.label, fontSize = 12.sp, maxLines = 1) }
                            )
                        }
                    }
                }
            }
        }

        if (engine == "native") {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Kecepatan Bicara", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("${(speechRate * 10).roundToInt() / 10f}x", fontSize = 12.sp, color = KumpulanColors.SkyLight)
                        }
                        Slider(
                            value = speechRate,
                            onValueChange = { speechRate = it },
                            valueRange = 0.6f..1.7f
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Nada Suara (Pitch)", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text("${(speechPitch * 10).roundToInt() / 10f}", fontSize = 12.sp, color = KumpulanColors.SkyLight)
                        }
                        Slider(
                            value = speechPitch,
                            onValueChange = { speechPitch = it },
                            valueRange = 0.6f..1.5f
                        )
                        if (vm.nativeTtsNote.isNotBlank()) {
                            Text(
                                vm.nativeTtsNote,
                                fontSize = 11.sp,
                                color = KumpulanColors.Amber,
                                lineHeight = 16.sp
                            )
                            TextButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent("com.android.settings.TTS_SETTINGS"))
                                    }
                                },
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Text("Buka Setelan TTS Android →", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        focusManager.clearFocus()
                        keyboardController?.hide()
                        if (engine == "native") {
                            vm.speakNative(script, speechRate, speechPitch)
                        } else {
                            val chosenVoice = if (engine == "kokoro") kokoroVoice else geminiVoice
                            vm.generateTtsAudio(engine, script, chosenVoice, style)
                        }
                    },
                    enabled = !vm.isGeneratingTts && script.isNotBlank(),
                    modifier = Modifier.weight(1f).height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    if (vm.isGeneratingTts) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Membuat Suara...", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (engine == "native") "Bicara Sekarang" else "Buat & Putar",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                OutlinedButton(
                    onClick = {
                        vm.stopNativeSpeech()
                        runCatching { mediaPlayer?.stop() }
                        isPlayerPlaying = false
                    },
                    modifier = Modifier.height(50.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Stop", fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }

        if (vm.ttsError != null) {
            item {
                StudioErrorCard(
                    message = vm.ttsError!!,
                    onOpenKeys = { vm.showApiKeysModal = true },
                    fallbackLabel = if (engine != "native") "Pakai Suara HP (Gratis)" else null,
                    onFallback = if (engine != "native") ({
                        engine = "native"
                        vm.clearTtsError()
                        vm.speakNative(script, speechRate, speechPitch)
                    }) else null
                )
            }
        }

        // Animated Live Audio Player Card
        item {
            AnimatedEqualizerPlayerCard(
                isPlaying = isAnythingPlaying,
                hasAudioFile = vm.lastAudioBase64 != null,
                audioMime = vm.lastAudioBase64?.second.orEmpty(),
                isCloudPlaying = isPlayerPlaying,
                onToggleCloudPlay = {
                    val mp = mediaPlayer
                    if (mp != null) {
                        runCatching {
                            if (isPlayerPlaying) {
                                mp.pause()
                                isPlayerPlaying = false
                            } else {
                                mp.start()
                                isPlayerPlaying = true
                            }
                        }
                    } else if (vm.lastAudioBase64 != null) {
                        val (b64, mime) = vm.lastAudioBase64!!
                        runCatching {
                            val ext = if (mime.contains("flac")) "flac" else if (mime.contains("mp3") || mime.contains("mpeg")) "mp3" else "wav"
                            val f = File(context.cacheDir, "kumpulan_tts.$ext")
                            f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
                            mediaPlayer = MediaPlayer().apply {
                                setDataSource(f.absolutePath)
                                setOnCompletionListener { isPlayerPlaying = false }
                                prepare()
                                start()
                                isPlayerPlaying = true
                            }
                        }
                    }
                },
                onSaveAudio = {
                    vm.lastAudioBase64?.let { (b64, mime) ->
                        saveGeneratedAudioToDevice(context, b64, mime, vm)
                    }
                }
            )
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AnimationStudioScreen(vm: AppViewModel) {
    var prompt by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("Futuristik Sinematik") }
    var replayNonce by remember { mutableIntStateOf(0) }
    val styles = listOf("Futuristik Sinematik", "Neon Cyber", "Minimalis Elegan", "Partikel Kosmik")
    val hasGemini = vm.isProviderReady("gemini")
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LaunchedEffect(hasGemini) {
        if (hasGemini) {
            vm.clearAnimError()
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            StudioHeaderCard(
                icon = Icons.Rounded.SlowMotionVideo,
                accentColor = KumpulanColors.Indigo,
                title = "Studio Animasi 60fps",
                subtitle = "Buat animasi Canvas 2D interaktif & naskah narasi otomatis dari teks.",
                statusText = if (hasGemini) "Gemini Animasi Siap" else "Butuh Kunci Gemini",
                isReady = hasGemini
            )
        }
        if (!hasGemini) {
            item {
                MissingKeyHelperCard(
                    title = "Butuh Kunci Gemini Gratis",
                    description = "Pasang kunci Google Gemini gratis di Pusat Kunci API untuk membuat animasi 60fps langsung dari HP.",
                    actionLabel = "Buka Pusat Kunci API →",
                    onAction = { vm.showApiKeysModal = true }
                )
            }
        }
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Deskripsikan animasi") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp)
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(styles) { st ->
                    FilterChip(selected = style == st, onClick = { style = st }, label = { Text(st, fontSize = 12.sp, maxLines = 1) })
                }
            }
        }
        item {
            Button(
                onClick = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                    vm.generateAnimation(prompt, style, 6)
                },
                enabled = !vm.isGeneratingAnim && prompt.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (vm.isGeneratingAnim) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    Spacer(Modifier.width(8.dp))
                    Text("Membuat Animasi...", fontWeight = FontWeight.SemiBold)
                } else {
                    Icon(Icons.Rounded.SlowMotionVideo, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buat Animasi", fontWeight = FontWeight.SemiBold)
                }
            }
        }
        if (vm.animError != null) {
            item {
                StudioErrorCard(
                    message = vm.animError!!,
                    onOpenKeys = { vm.showApiKeysModal = true }
                )
            }
        }
        vm.currentAnimation?.let { anim ->
            item {
                val cleanBody = remember(anim.id) {
                    val trimmed = anim.code.trim()
                    val fnMatch = Regex("^function\\s+drawFrame\\s*\\([^)]*\\)\\s*\\{([\\s\\S]*)\\}\\s*$").find(trimmed)
                    fnMatch?.groupValues?.getOrNull(1)?.trim() ?: trimmed
                }
                val renderKey = "${anim.id}_$replayNonce"
                val htmlDoc = remember(renderKey) {
                    """
                    <!doctype html><html><body style="margin:0;background:#05080f;overflow:hidden;">
                    <canvas id="c"></canvas>
                    <script>
                    const canvas=document.getElementById('c');
                    const ctx=canvas.getContext('2d');
                    function resize(){canvas.width=window.innerWidth;canvas.height=window.innerHeight;}
                    resize();window.addEventListener('resize',resize);
                    const duration=${anim.durationSec};
                    function drawFrame(ctx,w,h,t,duration){
                    $cleanBody
                    }
                    const start=performance.now();
                    function loop(now){
                      const t=((now-start)/1000)%duration;
                      try{drawFrame(ctx,canvas.width,canvas.height,t,duration);}catch(e){}
                      requestAnimationFrame(loop);
                    }
                    requestAnimationFrame(loop);
                    </script></body></html>
                    """.trimIndent()
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(anim.title, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = true
                                    settings.allowFileAccess = false
                                    tag = renderKey
                                    loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                                }
                            },
                            update = { webView ->
                                if (webView.tag != renderKey) {
                                    webView.tag = renderKey
                                    webView.loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(240.dp).clip(RoundedCornerShape(12.dp))
                        )
                        if (anim.summary.isNotBlank()) {
                            Text(anim.summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { replayNonce++ }, shape = RoundedCornerShape(11.dp)) {
                                Icon(Icons.Rounded.Replay, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Putar Ulang", fontSize = 12.sp)
                            }
                            if (anim.narrationScript.isNotBlank()) {
                                OutlinedButton(
                                    onClick = {
                                        vm.voiceDraftScript = anim.narrationScript
                                        vm.activeScreen = AppScreen.VOICE
                                    },
                                    shape = RoundedCornerShape(11.dp)
                                ) {
                                    Icon(Icons.Rounded.RecordVoiceOver, null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Kirim ke Suara", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioHeaderCard(
    icon: ImageVector,
    accentColor: Color,
    title: String,
    subtitle: String,
    statusText: String,
    isReady: Boolean
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.25f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            accentColor.copy(alpha = 0.14f),
                            Color.Transparent
                        )
                    )
                )
                .padding(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = accentColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, accentColor.copy(alpha = 0.35f))
                        ) {
                            Icon(
                                icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.padding(8.dp).size(20.dp)
                            )
                        }
                        Text(title, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = (if (isReady) KumpulanColors.Emerald else KumpulanColors.Amber).copy(alpha = 0.14f),
                        border = BorderStroke(
                            1.dp,
                            (if (isReady) KumpulanColors.Emerald else KumpulanColors.Amber).copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(if (isReady) KumpulanColors.Emerald else KumpulanColors.Amber)
                            )
                            Text(
                                statusText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isReady) KumpulanColors.Emerald else KumpulanColors.Amber,
                                maxLines = 1
                            )
                        }
                    }
                }
                Text(
                    subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SegmentedEngineBar(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            options.forEach { (id, label) ->
                val isSelected = selected == id
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSelect(id) }
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 9.dp, horizontal = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            label,
                            fontSize = 12.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnimatedEqualizerPlayerCard(
    isPlaying: Boolean,
    hasAudioFile: Boolean,
    audioMime: String,
    isCloudPlaying: Boolean,
    onToggleCloudPlay: () -> Unit,
    onSaveAudio: () -> Unit
) {
    val infiniteTransition = rememberInfiniteTransition(label = "eq")
    val phase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 6.283f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1100, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (isPlaying) KumpulanColors.CyanGlow.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    if (isPlaying) "Sedang Memutar Suara..." else if (hasAudioFile) "File Audio Siap" else "Monitor Audio",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (hasAudioFile) {
                    Text(
                        audioMime.substringAfter('/', "wav").uppercase(),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = KumpulanColors.SkyLight
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                val barCount = 18
                for (i in 0 until barCount) {
                    val rawWave = kotlin.math.abs(kotlin.math.sin((phase + i * 0.45f).toDouble())).toFloat()
                    val fraction = if (isPlaying) 0.22f + 0.74f * rawWave else 0.16f + (i % 3) * 0.06f
                    Box(
                        modifier = Modifier
                            .width(5.dp)
                            .fillMaxHeight(fraction)
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (isPlaying) KumpulanColors.CyanGlow else KumpulanColors.Sky.copy(alpha = 0.35f))
                    )
                }
            }

            if (hasAudioFile) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = onToggleCloudPlay,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Icon(if (isCloudPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (isCloudPlaying) "Jeda" else "Putar Ulang", fontSize = 12.sp, maxLines = 1)
                    }
                    Button(
                        onClick = onSaveAudio,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(11.dp)
                    ) {
                        Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Simpan Audio", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioErrorCard(
    message: String,
    onOpenKeys: () -> Unit,
    fallbackLabel: String? = null,
    onFallback: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = KumpulanColors.Rose.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, KumpulanColors.Rose.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = KumpulanColors.Rose, modifier = Modifier.size(18.dp))
                Text(message, fontSize = 12.sp, lineHeight = 17.sp, color = KumpulanColors.Rose)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = onOpenKeys,
                    colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Rose),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.Key, null, modifier = Modifier.size(14.dp))
                    Spacer(Modifier.width(5.dp))
                    Text("Cek Kunci API", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
                if (fallbackLabel != null && onFallback != null) {
                    OutlinedButton(
                        onClick = onFallback,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(fallbackLabel, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingKeyHelperCard(
    title: String,
    description: String,
    actionLabel: String = "Buka Pusat Kunci API →",
    secondaryLabel: String? = null,
    onAction: () -> Unit,
    onSecondary: (() -> Unit)? = null
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = KumpulanColors.Amber.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, KumpulanColors.Amber.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Rounded.Key, null, tint = KumpulanColors.Amber, modifier = Modifier.size(16.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = KumpulanColors.Amber)
            }
            Text(description, fontSize = 11.sp, lineHeight = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                    Text(actionLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.SkyLight)
                }
                if (secondaryLabel != null && onSecondary != null) {
                    TextButton(onClick = onSecondary, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                        Text(secondaryLabel, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.Emerald)
                    }
                }
            }
        }
    }
}
