package com.kumpulanai.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.kumpulanai.app.data.*
import com.kumpulanai.app.viewmodel.AppViewModel
import kotlinx.coroutines.launch

@Composable
fun ModelPickerDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val session = vm.currentSession()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ProviderCategory.ALL) }
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    val filtered = AiCatalog.providers.filter { p ->
        val matchCat = when (category) {
            ProviderCategory.ALL -> true
            ProviderCategory.FREE -> p.isFreeTier
            ProviderCategory.OPEN -> p.isOpenWeights
            ProviderCategory.PAID -> !p.isFreeTier && !p.isOpenWeights && p.category != ProviderCategory.CUSTOM
            ProviderCategory.CUSTOM -> p.category == ProviderCategory.CUSTOM
        }
        val matchQ = query.isBlank() ||
            p.name.contains(query, ignoreCase = true) ||
            p.description.contains(query, ignoreCase = true) ||
            p.models.any { it.label.contains(query, ignoreCase = true) }
        matchCat && matchQ
    }.sortedByDescending { vm.isProviderReady(it.id) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pilih Model AI (${AiCatalog.providers.size})", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                }

                // Parallel mode toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Mode Paralel (maks. 3 AI)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                        Text("Bandingkan jawaban berdampingan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(
                        checked = session.parallelMode,
                        onCheckedChange = { enabled ->
                            vm.updateCurrentSession { it.copy(parallelMode = enabled) }
                        }
                    )
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari AI atau model...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProviderCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label, fontSize = 12.sp) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { prov ->
                        val ready = vm.isProviderReady(prov.id)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(prov.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                    Text(
                                        if (ready) "Siap" else "Perlu Key",
                                        fontSize = 11.sp,
                                        color = if (ready) KumpulanColors.Emerald else KumpulanColors.Amber,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                Text(prov.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                prov.models.forEach { m ->
                                    val isSelected = if (session.parallelMode) {
                                        session.selectedTargets.any { it.providerId == prov.id && it.modelId == m.id }
                                    } else {
                                        session.providerId == prov.id && session.modelId == m.id
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            if (session.parallelMode) {
                                                val cur = session.selectedTargets.toMutableList()
                                                val exists = cur.indexOfFirst { it.providerId == prov.id && it.modelId == m.id }
                                                if (exists >= 0 && cur.size > 1) {
                                                    cur.removeAt(exists)
                                                } else if (exists < 0 && cur.size < 3) {
                                                    cur.add(ModelTarget(prov.id, m.id))
                                                }
                                                vm.updateCurrentSession { it.copy(selectedTargets = cur) }
                                            } else {
                                                vm.updateCurrentSession {
                                                    it.copy(providerId = prov.id, modelId = m.id, parallelMode = false)
                                                }
                                                onDismiss()
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = if (isSelected) KumpulanColors.Sky.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surface
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(m.label, fontSize = 12.sp)
                                            if (isSelected) Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (category == ProviderCategory.OPEN) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                                Text("Sumber Open-Source / Uncensored", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                Text(
                                    "API komersial tetap mengikuti kebijakan keamanan masing-masing penyedia. Gunakan Venice AI, OpenRouter Dolphin, atau Ollama lokal untuk model open-weights.",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                AiCatalog.openSourceResources.forEach { res ->
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(10.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(res.name, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                                Text(res.summary, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (res.command != null) {
                                                TextButton(onClick = {
                                                    clipboard.setText(AnnotatedString(res.command))
                                                    vm.showToast("Perintah disalin: ${res.command}")
                                                }) { Text("Salin", fontSize = 11.sp) }
                                            }
                                            TextButton(onClick = {
                                                runCatching {
                                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(res.url)))
                                                }
                                            }) { Text("Buka", fontSize = 11.sp) }
                                        }
                                    }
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
fun ApiKeysDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var search by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var showKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var serverInput by remember { mutableStateOf(vm.serverBaseUrl) }
    var serverStatus by remember { mutableStateOf<String?>(null) }
    var endpointInput by remember { mutableStateOf(vm.customEndpoint) }
    var modelInput by remember { mutableStateOf(vm.customModel) }
    val scope = rememberCoroutineScope()

    val list = AiCatalog.providers.filter {
        search.isBlank() || it.name.contains(search, ignoreCase = true)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.9f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pusat Kunci API", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Cari penyedia AI...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Server backend config
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = KumpulanColors.Sky.copy(alpha = 0.08f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("URL Server Backend", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                OutlinedTextField(
                                    value = serverInput,
                                    onValueChange = { serverInput = it },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                    placeholder = { Text("https://...") }
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(onClick = {
                                        vm.updateServerBaseUrl(serverInput)
                                        scope.launch {
                                            serverStatus = "Menguji server..."
                                            val r = vm.apiClient.checkServerStatus(serverInput)
                                            serverStatus = r.message
                                        }
                                    }) { Text("Simpan & Tes", fontSize = 12.sp) }
                                }
                                if (serverStatus != null) {
                                    Text(serverStatus!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }

                    // Hugging Face token for Image / Video / Kokoro TTS
                    item {
                        val hfVal = vm.apiKeys["huggingface"].orEmpty()
                        val hfVis = "huggingface" in showKeys
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Hugging Face Token (Gambar, Video & Kokoro TTS)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                OutlinedTextField(
                                    value = hfVal,
                                    onValueChange = { vm.updateApiKey("huggingface", it) },
                                    singleLine = true,
                                    visualTransformation = if (hfVis) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            showKeys = if (hfVis) showKeys - "huggingface" else showKeys + "huggingface"
                                        }) {
                                            Icon(if (hfVis) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                                        }
                                    },
                                    placeholder = { Text("hf_...") },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            testStatus = testStatus + ("huggingface" to "Menguji...")
                                            val r = vm.apiClient.testApiKey(vm.serverBaseUrl, "huggingface", hfVal, "", "")
                                            testStatus = testStatus + ("huggingface" to r.message)
                                        }
                                    }) { Text("Tes Token", fontSize = 12.sp) }
                                    testStatus["huggingface"]?.let { Text(it, fontSize = 11.sp, modifier = Modifier.weight(1f)) }
                                }
                            }
                        }
                    }

                    items(list, key = { it.id }) { prov ->
                        val keyVal = vm.apiKeys[prov.id].orEmpty()
                        val visible = prov.id in showKeys
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(prov.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text(
                                        if (vm.isProviderReady(prov.id)) "Aktif" else "Kosong",
                                        fontSize = 11.sp,
                                        color = if (vm.isProviderReady(prov.id)) KumpulanColors.Emerald else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if (prov.id == "custom") {
                                    OutlinedTextField(
                                        value = endpointInput,
                                        onValueChange = {
                                            endpointInput = it
                                            vm.updateCustomConfig(endpointInput, modelInput)
                                        },
                                        label = { Text("Endpoint URL") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = modelInput,
                                        onValueChange = {
                                            modelInput = it
                                            vm.updateCustomConfig(endpointInput, modelInput)
                                        },
                                        label = { Text("Nama Model") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(AiCatalog.customPresets) { p ->
                                            AssistChip(
                                                onClick = {
                                                    endpointInput = p.endpoint
                                                    modelInput = p.model
                                                    vm.updateCustomConfig(endpointInput, modelInput)
                                                },
                                                label = { Text(p.name, fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                                OutlinedTextField(
                                    value = keyVal,
                                    onValueChange = { vm.updateApiKey(prov.id, it) },
                                    singleLine = true,
                                    placeholder = { Text(if (prov.id == "gemini") "Opsional (bawaan server tersedia)" else "Tempel kunci API") },
                                    visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = {
                                            showKeys = if (visible) showKeys - prov.id else showKeys + prov.id
                                        }) {
                                            Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                                        }
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(onClick = {
                                        scope.launch {
                                            testStatus = testStatus + (prov.id to "Menguji...")
                                            val r = vm.apiClient.testApiKey(
                                                vm.serverBaseUrl,
                                                prov.id,
                                                keyVal,
                                                endpointInput,
                                                if (prov.id == "custom") modelInput else prov.models.first().id
                                            )
                                            testStatus = testStatus + (prov.id to r.message)
                                        }
                                    }) { Text("Tes Koneksi", fontSize = 12.sp) }
                                    testStatus[prov.id]?.let { Text(it, fontSize = 11.sp, modifier = Modifier.weight(1f)) }
                                }
                            }
                        }
                    }
                }

                Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
                    Text("Selesai")
                }
            }
        }
    }
}

@Composable
fun TemplatesDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    var cat by remember { mutableStateOf("Semua") }
    val cats = listOf("Semua", "Kerja", "Coding", "Belajar", "Konten")
    val list = AiCatalog.promptTemplates.filter { cat == "Semua" || it.category == cat }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().fillMaxHeight(0.8f),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Template Prompt", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cats) { c ->
                        FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, fontSize = 12.sp) })
                    }
                }
                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.id }) { tpl ->
                        Surface(
                            onClick = {
                                vm.inputMessage = tpl.prompt
                                vm.activeScreen = AppScreen.CHAT
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(tpl.title, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(tpl.description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ProfileDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val session = vm.currentSession()
    var sessionPrompt by remember { mutableStateOf(session.systemInstruction) }
    var name by remember { mutableStateOf(vm.userProfile.name) }
    var role by remember { mutableStateOf(vm.userProfile.role) }
    var language by remember { mutableStateOf(vm.userProfile.language) }
    var tone by remember { mutableStateOf(vm.userProfile.tone) }
    var notes by remember { mutableStateOf(vm.userProfile.extraNotes) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier.padding(16.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Instruksi & Profil Global", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                }
                OutlinedTextField(value = sessionPrompt, onValueChange = { sessionPrompt = it }, label = { Text("Instruksi Sesi Ini") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                HorizontalDivider()
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nama Anda") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = role, onValueChange = { role = it }, label = { Text("Peran / Pekerjaan") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = language, onValueChange = { language = it }, label = { Text("Bahasa Utama") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = tone, onValueChange = { tone = it }, label = { Text("Gaya Jawaban") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Catatan Memori Global") }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Button(
                    onClick = {
                        vm.updateCurrentSession { it.copy(systemInstruction = sessionPrompt) }
                        vm.saveUserProfile(UserProfile(name, role, language, tone, notes))
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Simpan") }
            }
        }
    }
}
