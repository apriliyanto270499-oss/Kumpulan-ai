package com.kumpulanai.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
            vm.modelsForProvider(p).any { it.label.contains(query, ignoreCase = true) || it.id.contains(query, ignoreCase = true) }
        matchCat && matchQ
    }.sortedByDescending { vm.isProviderReady(it.id) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).fillMaxHeight(0.90f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mode Paralel (maks. 3 AI)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Bandingkan jawaban beberapa AI bersamaan", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = session.parallelMode,
                            onCheckedChange = { enabled ->
                                vm.updateCurrentSession { it.copy(parallelMode = enabled) }
                            }
                        )
                    }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Cari AI atau model...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (query.isNotBlank()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, "Bersihkan", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(ProviderCategory.entries) { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label, fontSize = 12.sp, maxLines = 1) }
                        )
                    }
                }

                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(filtered, key = { it.id }) { prov ->
                        val ready = vm.isProviderReady(prov.id)
                        val provModels = vm.modelsForProvider(prov)
                        val isRefreshing = vm.refreshingModelProvider == prov.id
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
                            border = BorderStroke(
                                1.dp,
                                if (ready) KumpulanColors.Emerald.copy(alpha = 0.35f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(prov.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f))
                                    if (!ready) {
                                        TextButton(
                                            onClick = {
                                                onDismiss()
                                                vm.showApiKeysModal = true
                                            },
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                            modifier = Modifier.height(26.dp)
                                        ) {
                                            Text("Pasang Key", fontSize = 11.sp, color = KumpulanColors.Amber, fontWeight = FontWeight.Bold)
                                        }
                                    } else {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (prov.id != "anthropic") {
                                                TextButton(
                                                    onClick = { vm.refreshLiveModels(prov.id) },
                                                    enabled = !isRefreshing,
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier.height(26.dp)
                                                ) {
                                                    if (isRefreshing) {
                                                        CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.8.dp)
                                                    } else {
                                                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(13.dp), tint = KumpulanColors.SkyLight)
                                                        Spacer(Modifier.width(3.dp))
                                                        Text("Segarkan", fontSize = 11.sp, color = KumpulanColors.SkyLight)
                                                    }
                                                }
                                            }
                                            Text(
                                                "Siap",
                                                fontSize = 11.sp,
                                                color = KumpulanColors.Emerald,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                                Text(prov.description, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp)
                                provModels.forEach { m ->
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
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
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
                                            Text(
                                                m.label,
                                                fontSize = 12.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (isSelected) {
                                                Spacer(Modifier.width(8.dp))
                                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp), tint = KumpulanColors.SkyLight)
                                            }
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
    var testStatus by remember { mutableStateOf<Map<String, Pair<Boolean, String>>>(emptyMap()) }
    var testingId by remember { mutableStateOf<String?>(null) }
    var showKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var editingProviders by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedGuides by remember { mutableStateOf(setOf("gemini", "groq", "huggingface")) }
    var showBeginnerGuide by remember { mutableStateOf(vm.readyProviderCount() == 0) }
    var showServerSection by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("recommended") } // "recommended" | "free" | "all"
    var serverInput by remember { mutableStateOf(vm.serverBaseUrl) }
    var serverStatus by remember { mutableStateOf<String?>(null) }
    var endpointInput by remember { mutableStateOf(vm.customEndpoint) }
    var modelInput by remember { mutableStateOf(vm.customModel) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    fun maskKey(k: String): String {
        val t = k.trim()
        if (t.isBlank()) return "Aktif via Server"
        return if (t.length <= 8) "•••••" else "${t.take(4)}•••••${t.takeLast(4)}"
    }

    fun verifyAndActivate(
        provId: String,
        rawKey: String,
        ep: String = endpointInput,
        mod: String = modelInput,
        autoCloseOnSuccess: Boolean = true
    ) {
        val cleaned = rawKey.trim().trim('"', '\'')
        if (provId != "custom" && cleaned.isNotBlank()) {
            vm.updateApiKey(provId, cleaned)
        }
        val modelToTest = when (provId) {
            "custom" -> mod
            "huggingface" -> ""
            else -> AiCatalog.findProvider(provId).models.firstOrNull()?.id.orEmpty()
        }
        scope.launch {
            testingId = provId
            testStatus = testStatus + (provId to (true to "Memverifikasi kunci..."))
            val r = vm.apiClient.testApiKey(vm.serverBaseUrl, provId, cleaned, ep, modelToTest)
            testingId = null
            testStatus = testStatus + (provId to (r.ok to r.message))
            if (r.ok) {
                editingProviders = editingProviders - provId
                expandedGuides = expandedGuides - provId
                vm.activateVerifiedProvider(
                    providerId = provId,
                    discoveredModels = r.discoveredModels,
                    closeModal = autoCloseOnSuccess
                )
            }
        }
    }

    val recommendedIds = setOf("gemini", "groq", "openrouter", "github", "hf-chat", "custom")
    val list = AiCatalog.providers.filter { p ->
        val matchesSearch = search.isBlank() ||
            p.name.contains(search, ignoreCase = true) ||
            p.description.contains(search, ignoreCase = true)
        if (!matchesSearch) return@filter false
        when (selectedCategory) {
            "recommended" -> p.id in recommendedIds || vm.isProviderReady(p.id)
            "free" -> p.isFreeTier
            else -> true
        }
    }.sortedByDescending { vm.isProviderReady(it.id) }

    val readyCount = vm.readyProviderCount()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).fillMaxHeight(0.92f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pusat Kunci API", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            if (readyCount > 0) "$readyCount AI aktif · siap digunakan"
                            else "Pasang 1 kunci gratis untuk mulai",
                            fontSize = 11.sp,
                            color = if (readyCount > 0) KumpulanColors.Emerald else KumpulanColors.SkyLight
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showBeginnerGuide = !showBeginnerGuide }) {
                            Icon(
                                Icons.Rounded.HelpOutline,
                                "Panduan Kunci API",
                                tint = if (showBeginnerGuide) KumpulanColors.SkyLight else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                    }
                }

                // Clear beginner explanation card (auto-hidden once user has active keys)
                if (showBeginnerGuide) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = KumpulanColors.Sky.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Apa itu Kunci API? (Gratis & Aman)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = KumpulanColors.SkyLight)
                            Text(
                                "Kunci API adalah kode akses gratis dari Google/Groq agar HP Anda terhubung langsung ke server AI. Hanya tersimpan di HP Anda dan otomatis tertutup setelah aktif.",
                                fontSize = 11.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Cara cepat: ketuk 'Ambil Key' → salin → ketuk ikon Tempel (otomatis terverifikasi & kembali ke chat).",
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Quick Pick Tabs
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == "recommended" && search.isBlank(),
                            onClick = { selectedCategory = "recommended"; search = "" },
                            label = { Text("Rekomendasi", fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedCategory == "free" && search.isBlank(),
                            onClick = { selectedCategory = "free"; search = "" },
                            label = { Text("Semua Gratis", fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = selectedCategory == "all" && search.isBlank(),
                            onClick = { selectedCategory = "all"; search = "" },
                            label = { Text("Semua (${AiCatalog.providers.size})", fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                }

                OutlinedTextField(
                    value = search,
                    onValueChange = { search = it },
                    placeholder = { Text("Cari penyedia (mis. Gemini, Groq, OpenRouter)...") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (search.isNotBlank()) {
                        {
                            IconButton(onClick = { search = "" }) {
                                Icon(Icons.Rounded.Close, "Bersihkan", modifier = Modifier.size(18.dp))
                            }
                        }
                    } else null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp)
                )

                LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(list, key = { it.id }) { prov ->
                        val keyVal = vm.apiKeys[prov.id].orEmpty()
                        val visible = prov.id in showKeys
                        val ready = vm.isProviderReady(prov.id)
                        val isEditing = prov.id in editingProviders || !ready
                        val guideOpen = prov.id in expandedGuides
                        val isTesting = testingId == prov.id

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (ready && !isEditing) {
                                KumpulanColors.Emerald.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (ready) KumpulanColors.Emerald.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (ready && !isEditing) {
                                // Compact connected state: hides raw key input & guides once key is verified/active
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = null,
                                                tint = KumpulanColors.Emerald,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Column {
                                                Text(prov.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                                Text(
                                                    "Terhubung · ${maskKey(keyVal)}",
                                                    fontSize = 11.sp,
                                                    color = KumpulanColors.Emerald
                                                )
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(
                                                onClick = {
                                                    vm.activateVerifiedProvider(prov.id, closeModal = true)
                                                },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("Pakai", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.SkyLight)
                                            }
                                            IconButton(
                                                onClick = { editingProviders = editingProviders + prov.id },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(Icons.Rounded.Edit, "Ubah Kunci", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            if (keyVal.isNotBlank()) {
                                                IconButton(
                                                    onClick = {
                                                        vm.updateApiKey(prov.id, "")
                                                        testStatus = testStatus - prov.id
                                                        vm.showToast("Kunci ${prov.shortName} dihapus.")
                                                    },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Rounded.DeleteOutline, "Hapus Kunci", modifier = Modifier.size(16.dp), tint = KumpulanColors.Rose)
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(prov.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                            Text(
                                                when {
                                                    ready -> "Aktif · Siap dipakai langsung dari HP"
                                                    prov.tierNote.isNotBlank() -> prov.tierNote
                                                    prov.isFreeTier -> "Kuota Gratis Tersedia"
                                                    else -> "Perlu Kunci API Penyedia"
                                                },
                                                fontSize = 11.sp,
                                                color = if (ready) KumpulanColors.Emerald else KumpulanColors.SkyLight
                                            )
                                        }
                                        if (ready) {
                                            TextButton(
                                                onClick = { editingProviders = editingProviders - prov.id },
                                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("Sembunyikan", fontSize = 11.sp)
                                            }
                                        } else if (prov.keyHelpUrl.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(prov.keyHelpUrl)))
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Text("Ambil Key", fontSize = 11.sp, color = KumpulanColors.SkyLight, fontWeight = FontWeight.SemiBold)
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(13.dp), tint = KumpulanColors.SkyLight)
                                            }
                                        }
                                    }

                                    Text(
                                        prov.description,
                                        fontSize = 11.sp,
                                        lineHeight = 16.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )

                                    if (prov.keySteps.isNotEmpty() && !ready) {
                                        TextButton(
                                            onClick = {
                                                expandedGuides = if (guideOpen) expandedGuides - prov.id else expandedGuides + prov.id
                                            },
                                            contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                            modifier = Modifier.height(28.dp)
                                        ) {
                                            Text(
                                                if (guideOpen) "Sembunyikan cara dapat kunci" else "Lihat 3 langkah cara dapat kunci",
                                                fontSize = 11.sp,
                                                color = KumpulanColors.SkyLight,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Spacer(Modifier.width(4.dp))
                                            Icon(
                                                if (guideOpen) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                                null,
                                                modifier = Modifier.size(15.dp),
                                                tint = KumpulanColors.SkyLight
                                            )
                                        }
                                        if (guideOpen) {
                                            Surface(
                                                shape = RoundedCornerShape(10.dp),
                                                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    prov.keySteps.forEachIndexed { idx, stepText ->
                                                        Text(
                                                            "${idx + 1}. $stepText",
                                                            fontSize = 11.sp,
                                                            lineHeight = 16.sp,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                    }
                                                }
                                            }
                                        }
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
                                        placeholder = { Text("Tempel kunci API ${prov.shortName} di sini...") },
                                        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            Row {
                                                IconButton(onClick = {
                                                    val pasted = clipboard.getText()?.text?.trim()?.trim('"', '\'').orEmpty()
                                                    if (pasted.isNotBlank()) {
                                                        verifyAndActivate(prov.id, pasted, autoCloseOnSuccess = true)
                                                    } else {
                                                        vm.showToast("Clipboard kosong. Salin kunci terlebih dahulu.")
                                                    }
                                                }) {
                                                    Icon(Icons.Rounded.ContentPaste, "Tempel & Verifikasi")
                                                }
                                                IconButton(onClick = {
                                                    showKeys = if (visible) showKeys - prov.id else showKeys + prov.id
                                                }) {
                                                    Icon(if (visible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                                                }
                                            }
                                        },
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Button(
                                            onClick = {
                                                verifyAndActivate(prov.id, keyVal, autoCloseOnSuccess = true)
                                            },
                                            enabled = !isTesting && (prov.id == "custom" || keyVal.isNotBlank() || prov.id == "gemini"),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            if (isTesting) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Menguji...", fontSize = 12.sp)
                                            } else {
                                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("Verifikasi & Gunakan", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        testStatus[prov.id]?.let { (ok, msg) ->
                                            Text(
                                                msg,
                                                fontSize = 11.sp,
                                                color = if (ok) KumpulanColors.Emerald else KumpulanColors.Rose,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Hugging Face token for Image / Video / Kokoro TTS
                    item {
                        val hfVal = vm.apiKeys["huggingface"].orEmpty()
                        val hfReady = hfVal.isNotBlank()
                        val hfEditing = "huggingface" in editingProviders || !hfReady
                        val hfVis = "huggingface" in showKeys
                        val hfGuide = "huggingface" in expandedGuides
                        val hfTesting = testingId == "huggingface"

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (hfReady && !hfEditing) {
                                KumpulanColors.Emerald.copy(alpha = 0.08f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                            },
                            border = BorderStroke(
                                1.dp,
                                if (hfReady) KumpulanColors.Emerald.copy(alpha = 0.45f)
                                else MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (hfReady && !hfEditing) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = KumpulanColors.Emerald, modifier = Modifier.size(18.dp))
                                        Column {
                                            Text("Hugging Face (Gambar & Suara)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("Terhubung · ${maskKey(hfVal)}", fontSize = 11.sp, color = KumpulanColors.Emerald)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                        IconButton(
                                            onClick = { editingProviders = editingProviders + "huggingface" },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.Edit, "Ubah Token", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        IconButton(
                                            onClick = {
                                                vm.updateApiKey("huggingface", "")
                                                testStatus = testStatus - "huggingface"
                                                vm.showToast("Token Hugging Face dihapus.")
                                            },
                                            modifier = Modifier.size(32.dp)
                                        ) {
                                            Icon(Icons.Rounded.DeleteOutline, "Hapus Token", modifier = Modifier.size(16.dp), tint = KumpulanColors.Rose)
                                        }
                                    }
                                }
                            } else {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Hugging Face Token (Studio Gambar & Suara)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                            Text("Gratis · Dipakai untuk buat gambar FLUX.1 & Kokoro TTS", fontSize = 11.sp, color = KumpulanColors.SkyLight)
                                        }
                                        if (hfReady) {
                                            TextButton(onClick = { editingProviders = editingProviders - "huggingface" }) {
                                                Text("Sembunyikan", fontSize = 11.sp)
                                            }
                                        } else {
                                            OutlinedButton(
                                                onClick = {
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://huggingface.co/settings/tokens")))
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.height(32.dp)
                                            ) {
                                                Text("Ambil Key", fontSize = 11.sp, color = KumpulanColors.SkyLight, fontWeight = FontWeight.SemiBold)
                                                Spacer(Modifier.width(4.dp))
                                                Icon(Icons.Rounded.OpenInNew, null, modifier = Modifier.size(13.dp), tint = KumpulanColors.SkyLight)
                                            }
                                        }
                                    }
                                    TextButton(
                                        onClick = {
                                            expandedGuides = if (hfGuide) expandedGuides - "huggingface" else expandedGuides + "huggingface"
                                        },
                                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 0.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text(
                                            if (hfGuide) "Sembunyikan cara dapat token" else "Lihat 3 langkah cara dapat token",
                                            fontSize = 11.sp,
                                            color = KumpulanColors.SkyLight,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    if (hfGuide) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text("1. Daftar gratis di huggingface.co → Settings → Access Tokens.", fontSize = 11.sp, lineHeight = 16.sp)
                                                Text("2. Klik 'Create new token', pilih Fine-grained dan centang 'Make calls to Inference Providers'.", fontSize = 11.sp, lineHeight = 16.sp)
                                                Text("3. Salin token berawalan 'hf_...' lalu tekan Tempel di bawah.", fontSize = 11.sp, lineHeight = 16.sp)
                                            }
                                        }
                                    }
                                    OutlinedTextField(
                                        value = hfVal,
                                        onValueChange = { vm.updateApiKey("huggingface", it) },
                                        singleLine = true,
                                        visualTransformation = if (hfVis) VisualTransformation.None else PasswordVisualTransformation(),
                                        trailingIcon = {
                                            Row {
                                                IconButton(onClick = {
                                                    val pasted = clipboard.getText()?.text?.trim()?.trim('"', '\'').orEmpty()
                                                    if (pasted.isNotBlank()) {
                                                        verifyAndActivate("huggingface", pasted, autoCloseOnSuccess = true)
                                                    } else {
                                                        vm.showToast("Clipboard kosong. Salin token terlebih dahulu.")
                                                    }
                                                }) {
                                                    Icon(Icons.Rounded.ContentPaste, "Tempel & Verifikasi")
                                                }
                                                IconButton(onClick = {
                                                    showKeys = if (hfVis) showKeys - "huggingface" else showKeys + "huggingface"
                                                }) {
                                                    Icon(if (hfVis) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility, null)
                                                }
                                            }
                                        },
                                        placeholder = { Text("hf_...") },
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = {
                                                verifyAndActivate("huggingface", hfVal, autoCloseOnSuccess = true)
                                            },
                                            enabled = !hfTesting && hfVal.isNotBlank(),
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                        ) {
                                            if (hfTesting) {
                                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                                                Spacer(Modifier.width(6.dp))
                                                Text("Menguji...", fontSize = 12.sp)
                                            } else {
                                                Icon(Icons.Rounded.Check, null, modifier = Modifier.size(15.dp))
                                                Spacer(Modifier.width(5.dp))
                                                Text("Verifikasi & Pakai", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                            }
                                        }
                                        testStatus["huggingface"]?.let { (ok, msg) ->
                                            Text(
                                                msg,
                                                fontSize = 11.sp,
                                                color = if (ok) KumpulanColors.Emerald else KumpulanColors.Rose,
                                                modifier = Modifier.weight(1f),
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Server backend config (collapsed by default so UI remains focused)
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.30f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                TextButton(
                                    onClick = { showServerSection = !showServerSection },
                                    contentPadding = PaddingValues(0.dp),
                                    modifier = Modifier.fillMaxWidth().height(30.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Pengaturan Server Lanjutan (Opsional)", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Icon(
                                            if (showServerSection) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                                            null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                if (showServerSection) {
                                    Text(vm.serverStatusText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    OutlinedTextField(
                                        value = serverInput,
                                        onValueChange = { serverInput = it },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth(),
                                        placeholder = { Text("https://...") }
                                    )
                                    Button(onClick = {
                                        vm.updateServerBaseUrl(serverInput)
                                        scope.launch {
                                            serverStatus = "Menguji server..."
                                            val r = vm.apiClient.checkServerStatus(serverInput)
                                            serverStatus = r.message
                                        }
                                    }) { Text("Simpan & Tes Server", fontSize = 12.sp) }
                                    if (serverStatus != null) {
                                        Text(serverStatus!!, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(
                        if (readyCount > 0) "Selesai & Mulai ($readyCount Aktif)" else "Tutup",
                        fontWeight = FontWeight.SemiBold
                    )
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).fillMaxHeight(0.84f),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Template Prompt", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Tutup") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(cats) { c ->
                        FilterChip(selected = cat == c, onClick = { cat = c }, label = { Text(c, fontSize = 12.sp, maxLines = 1) })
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
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)),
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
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
                    modifier = Modifier.fillMaxWidth().height(46.dp),
                    shape = RoundedCornerShape(12.dp)
                ) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}
