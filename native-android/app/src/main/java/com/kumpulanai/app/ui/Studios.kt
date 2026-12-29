package com.kumpulanai.app.ui

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.media.MediaPlayer
import android.util.Base64
import android.webkit.WebView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.kumpulanai.app.data.AiCatalog
import com.kumpulanai.app.data.AppScreen
import com.kumpulanai.app.viewmodel.AppViewModel
import java.io.File

@Composable
fun ImageStudioScreen(vm: AppViewModel) {
    var prompt by remember { mutableStateOf("") }
    var selectedModel by remember { mutableStateOf(AiCatalog.imageModels.first().id) }
    var styleSuffix by remember { mutableStateOf("") }
    var aspect by remember { mutableStateOf("1:1") }
    val hasHfToken = !vm.apiKeys["huggingface"].isNullOrBlank()

    val styles = listOf(
        "Bebas" to "",
        "Futuristik" to ", futuristic sci-fi cinematic lighting, ultra detailed",
        "Realistis" to ", photorealistic 8k dslr photography",
        "Anime" to ", anime illustration vibrant studio quality",
        "3D Render" to ", sleek 3d octane render isometric"
    )

    val dims = when (aspect) {
        "16:9" -> 1024 to 576
        "9:16" -> 576 to 1024
        else -> 1024 to 1024
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Studio Gambar AI (Open-Source)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("FLUX.1 & SDXL menggunakan token Hugging Face gratis.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!hasHfToken) {
            item {
                MissingKeyHelperCard(
                    title = "Butuh Token Hugging Face (Gratis)",
                    description = "Buat token gratis hf_... di Hugging Face lalu tempel di Pusat Kunci API agar dapat membuat gambar langsung dari HP.",
                    onAction = { vm.showApiKeysModal = true }
                )
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AiCatalog.imageModels) { m ->
                    FilterChip(
                        selected = selectedModel == m.id,
                        onClick = { selectedModel = m.id },
                        label = { Text(m.label, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }
        }
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = { prompt = it },
                label = { Text("Deskripsikan gambar yang diinginkan") },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(styles) { (label, suffix) ->
                    FilterChip(
                        selected = styleSuffix == suffix,
                        onClick = { styleSuffix = suffix },
                        label = { Text(label, fontSize = 12.sp, maxLines = 1) }
                    )
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    items(listOf("1:1", "16:9", "9:16")) { ratio ->
                        FilterChip(
                            selected = aspect == ratio,
                            onClick = { aspect = ratio },
                            label = { Text("Rasio $ratio", fontSize = 12.sp, maxLines = 1) }
                        )
                    }
                }
                Button(
                    onClick = { vm.generateImage(prompt + styleSuffix, selectedModel, dims.first, dims.second) },
                    enabled = !vm.isGeneratingImage && prompt.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (vm.isGeneratingImage) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Membuat Gambar...", fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Buat Gambar", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        if (vm.imageError != null) {
            item {
                Text(vm.imageError!!, color = KumpulanColors.Rose, fontSize = 12.sp)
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
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (bitmap != null) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = img.prompt,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp, max = 380.dp)
                        )
                    }
                    Text(img.prompt, fontSize = 12.sp, maxLines = 2)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { vm.sendImageToChat(img) }) {
                            Icon(Icons.Rounded.Chat, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analisis di Chat", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VoiceStudioScreen(vm: AppViewModel) {
    var script by remember(vm.voiceDraftScript) { mutableStateOf(vm.voiceDraftScript) }
    var engine by remember { mutableStateOf("native") } // "native" | "gemini-lite" | "kokoro"
    var voice by remember { mutableStateOf("Kore") }
    var style by remember { mutableStateOf("Natural, jelas, dan bersahabat") }
    val context = LocalContext.current
    var mediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    DisposableEffect(Unit) {
        onDispose { mediaPlayer?.release() }
    }

    LaunchedEffect(vm.lastAudioBase64) {
        val pair = vm.lastAudioBase64 ?: return@LaunchedEffect
        val (b64, mime) = pair
        runCatching {
            val ext = if (mime.contains("flac")) "flac" else if (mime.contains("mp3") || mime.contains("mpeg")) "mp3" else "wav"
            val f = File(context.cacheDir, "kumpulan_tts.$ext")
            f.writeBytes(Base64.decode(b64, Base64.DEFAULT))
            mediaPlayer?.release()
            mediaPlayer = MediaPlayer().apply {
                setDataSource(f.absolutePath)
                prepare()
                start()
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Studio Suara (Text-to-Speech)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Ubah teks jadi suara HP offline (gratis tanpa kunci), Gemini TTS, atau Kokoro-82M.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    FilterChip(selected = engine == "native", onClick = { engine = "native" }, label = { Text("Suara HP (Offline)") })
                }
                item {
                    FilterChip(selected = engine == "kokoro", onClick = { engine = "kokoro" }, label = { Text("Kokoro-82M") })
                }
                item {
                    FilterChip(selected = engine == "gemini-lite", onClick = { engine = "gemini-lite" }, label = { Text("Gemini TTS (Server)") })
                }
            }
        }
        if (engine == "kokoro" && vm.apiKeys["huggingface"].isNullOrBlank()) {
            item {
                MissingKeyHelperCard(
                    title = "Kokoro-82M Memerlukan Token Hugging Face",
                    description = "Pilih 'Suara HP (Offline)' agar langsung berbunyi tanpa kunci, atau pasang token HF gratis.",
                    onAction = { vm.showApiKeysModal = true }
                )
            }
        }
        item {
            OutlinedTextField(
                value = script,
                onValueChange = { script = it },
                label = { Text("Teks / Naskah Suara") },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp)
            )
        }
        if (engine == "gemini-lite") {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Kore", "Puck", "Charon", "Fenrir", "Aoede").forEach { v ->
                        item {
                            FilterChip(selected = voice == v, onClick = { voice = v }, label = { Text(v) })
                        }
                    }
                }
            }
            item {
                OutlinedTextField(
                    value = style,
                    onValueChange = { style = it },
                    label = { Text("Gaya Bicara") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        if (engine == "native") {
                            vm.speakNative(script)
                        } else {
                            vm.generateTtsAudio(engine, script, voice, style)
                        }
                    },
                    enabled = !vm.isGeneratingTts && script.isNotBlank(),
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (vm.isGeneratingTts) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Putar Suara", fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
                OutlinedButton(
                    onClick = {
                        vm.stopNativeSpeech()
                        mediaPlayer?.stop()
                    },
                    modifier = Modifier.weight(1f).height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Berhenti", fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
        if (vm.ttsError != null) {
            item { Text(vm.ttsError!!, color = KumpulanColors.Rose, fontSize = 12.sp) }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AnimationStudioScreen(vm: AppViewModel) {
    var prompt by remember { mutableStateOf("") }
    var style by remember { mutableStateOf("Futuristik Sinematik") }
    val styles = listOf("Futuristik Sinematik", "Neon Cyber", "Minimalis Elegan", "Partikel Kosmik")
    val hasGemini = vm.isProviderReady("gemini")

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Studio Animasi 60fps", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Text("Buat animasi Canvas 2D interaktif & naskah narasi dari teks.", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (!hasGemini) {
            item {
                MissingKeyHelperCard(
                    title = "Butuh Kunci Gemini Gratis",
                    description = "Pasang kunci Google Gemini gratis di Pusat Kunci API untuk membuat animasi 60fps langsung dari HP.",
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
                shape = RoundedCornerShape(14.dp)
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
                onClick = { vm.generateAnimation(prompt, style, 6) },
                enabled = !vm.isGeneratingAnim && prompt.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(46.dp),
                shape = RoundedCornerShape(12.dp)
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
            item { Text(vm.animError!!, color = KumpulanColors.Rose, fontSize = 12.sp) }
        }
        vm.currentAnimation?.let { anim ->
            item {
                val htmlDoc = remember(anim.id) {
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
                    ${anim.code}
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
                    shape = RoundedCornerShape(16.dp),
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
                                    loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                                }
                            },
                            update = { webView ->
                                webView.loadDataWithBaseURL(null, htmlDoc, "text/html", "utf-8", null)
                            },
                            modifier = Modifier.fillMaxWidth().height(240.dp)
                        )
                        if (anim.summary.isNotBlank()) {
                            Text(anim.summary, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (anim.narrationScript.isNotBlank()) {
                            OutlinedButton(onClick = {
                                vm.voiceDraftScript = anim.narrationScript
                                vm.activeScreen = AppScreen.VOICE
                            }) {
                                Icon(Icons.Rounded.RecordVoiceOver, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Narasi ke Studio Suara", fontSize = 12.sp)
                            }
                        }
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
    onAction: () -> Unit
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
            TextButton(onClick = onAction, contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)) {
                Text("Buka Pusat Kunci API →", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.SkyLight)
            }
        }
    }
}
