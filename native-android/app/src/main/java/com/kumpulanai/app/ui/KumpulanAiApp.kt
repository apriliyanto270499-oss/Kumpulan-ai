package com.kumpulanai.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kumpulanai.app.data.*
import com.kumpulanai.app.viewmodel.AppViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun KumpulanAiApp(vm: AppViewModel) {
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val session = vm.currentSession()

    LaunchedEffect(vm.statusToast) {
        val msg = vm.statusToast ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        vm.clearToast()
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { vm.attachUri(context, it) }
    }

    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(vm.exportBackupJson().toByteArray(Charsets.UTF_8))
                }
                vm.showToast("Backup JSON berhasil disimpan!")
            }.onFailure {
                vm.showToast("Gagal menyimpan file backup.")
            }
        }
    }

    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                vm.restoreBackupJson(text)
            }.onFailure {
                vm.showToast("Gagal membaca file backup.")
            }
        }
    }

    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) {
                vm.inputMessage = if (vm.inputMessage.isBlank()) spoken else "${vm.inputMessage.trim()} $spoken"
            }
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(300.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Kumpulan AI", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = KumpulanColors.Sky)
                        IconButton(onClick = { scope.launch { drawerState.close() } }) {
                            Icon(Icons.Rounded.Close, "Tutup menu")
                        }
                    }

                    Button(
                        onClick = {
                            vm.createNewChat()
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Obrolan Baru")
                    }

                    // 4 Studio Switcher
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppScreen.entries.forEach { screen ->
                            val selected = vm.activeScreen == screen
                            val icon = when (screen) {
                                AppScreen.CHAT -> Icons.Rounded.Chat
                                AppScreen.IMAGE -> Icons.Rounded.Image
                                AppScreen.VOICE -> Icons.Rounded.VolumeUp
                                AppScreen.ANIMATION -> Icons.Rounded.Movie
                            }
                            Surface(
                                onClick = {
                                    vm.activeScreen = screen
                                    scope.launch { drawerState.close() }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (selected) KumpulanColors.Sky.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(icon, screen.label, modifier = Modifier.size(18.dp), tint = if (selected) KumpulanColors.Sky else MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text(screen.label, fontSize = 10.sp, maxLines = 1)
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = vm.searchQuery,
                        onValueChange = { vm.searchQuery = it },
                        placeholder = { Text("Cari obrolan...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        item {
                            FilterChip(
                                selected = vm.folderFilter == null,
                                onClick = { vm.folderFilter = null },
                                label = { Text("Semua", fontSize = 11.sp) }
                            )
                        }
                        items(ChatFolder.entries) { f ->
                            FilterChip(
                                selected = vm.folderFilter == f,
                                onClick = { vm.folderFilter = f },
                                label = { Text(f.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(vm.filteredSessions(), key = { it.id }) { s ->
                            val active = s.id == vm.currentSessionId && vm.activeScreen == AppScreen.CHAT
                            Surface(
                                onClick = {
                                    vm.selectSession(s.id)
                                    scope.launch { drawerState.close() }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) KumpulanColors.Sky.copy(alpha = 0.16f) else Color.Transparent,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(s.title, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal)
                                        Text("${AiCatalog.findProvider(s.providerId).shortName} · ${s.messages.size} pesan", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { vm.deleteSession(s.id) }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Hapus", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    TextButton(onClick = { vm.showApiKeysModal = true; scope.launch { drawerState.close() } }, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pusat Kunci API (${vm.readyProviderCount()}/${AiCatalog.providers.size})", modifier = Modifier.weight(1f), fontSize = 12.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { backupExport.launch("kumpulan-ai-backup.json") }, modifier = Modifier.weight(1f)) {
                            Text("Backup", fontSize = 11.sp)
                        }
                        OutlinedButton(onClick = { backupImport.launch(arrayOf("application/json")) }, modifier = Modifier.weight(1f)) {
                            Text("Pulihkan", fontSize = 11.sp)
                        }
                        IconButton(onClick = { vm.toggleDarkMode() }) {
                            Icon(if (vm.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode, "Tema")
                        }
                    }
                }
            }
        }
    ) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Rounded.Menu, "Menu")
                        }
                    },
                    title = {
                        if (vm.activeScreen == AppScreen.CHAT) {
                            Surface(
                                onClick = { vm.showModelPicker = true },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (session.parallelMode) {
                                            "Paralel · ${session.selectedTargets.size} AI"
                                        } else {
                                            AiCatalog.modelLabel(session.providerId, session.modelId, vm.customModel)
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(16.dp))
                                }
                            }
                        } else {
                            Text("Studio ${vm.activeScreen.label}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    },
                    actions = {
                        if (vm.activeScreen == AppScreen.CHAT) {
                            IconButton(onClick = { vm.showTemplatesModal = true }) {
                                Icon(Icons.Rounded.MenuBook, "Template")
                            }
                            IconButton(onClick = { vm.showProfileModal = true }) {
                                Icon(Icons.Rounded.Tune, "Profil & Instruksi")
                            }
                            IconButton(onClick = {
                                val md = vm.exportCurrentSessionMarkdown()
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, session.title)
                                    putExtra(Intent.EXTRA_TEXT, md)
                                }
                                context.startActivity(Intent.createChooser(share, "Bagikan Obrolan"))
                            }) {
                                Icon(Icons.Rounded.Share, "Bagikan")
                            }
                        }
                    }
                )
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (vm.activeScreen) {
                    AppScreen.CHAT -> ChatScreenContent(
                        vm = vm,
                        onAttach = { filePicker.launch(arrayOf("*/*")) },
                        onVoiceDictate = {
                            runCatching {
                                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Ucapkan pesan Anda...")
                                }
                                speechLauncher.launch(intent)
                            }.onFailure {
                                vm.showToast("Layanan pengenalan suara tidak tersedia di perangkat ini.")
                            }
                        }
                    )
                    AppScreen.IMAGE -> ImageStudioScreen(vm)
                    AppScreen.VOICE -> VoiceStudioScreen(vm)
                    AppScreen.ANIMATION -> AnimationStudioScreen(vm)
                }
            }
        }
    }

    if (vm.showModelPicker) ModelPickerDialog(vm) { vm.showModelPicker = false }
    if (vm.showApiKeysModal) ApiKeysDialog(vm) { vm.showApiKeysModal = false }
    if (vm.showTemplatesModal) TemplatesDialog(vm) { vm.showTemplatesModal = false }
    if (vm.showProfileModal) ProfileDialog(vm) { vm.showProfileModal = false }
}

@Composable
private fun ChatScreenContent(
    vm: AppViewModel,
    onAttach: () -> Unit,
    onVoiceDictate: () -> Unit
) {
    val session = vm.currentSession()
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    LaunchedEffect(session.messages.size, vm.streamingText.length) {
        if (session.messages.isNotEmpty() || vm.isGenerating) {
            runCatching {
                listState.animateScrollToItem(maxOf(0, session.messages.size))
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(vertical = 12.dp)
        ) {
            if (session.messages.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp, horizontal = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Kumpulan AI", fontWeight = FontWeight.Bold, fontSize = 26.sp, color = KumpulanColors.Sky)
                        Text(
                            "27+ model AI, Mode Paralel, Web Search, Analisis File, Studio Gambar, Suara & Animasi dalam satu aplikasi Android.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.showModelPicker = true }) { Text("Pilih AI", fontSize = 12.sp) }
                            OutlinedButton(onClick = { vm.showTemplatesModal = true }) { Text("Template", fontSize = 12.sp) }
                            OutlinedButton(onClick = { vm.showApiKeysModal = true }) { Text("Kunci API", fontSize = 12.sp) }
                        }
                    }
                }
            }

            items(session.messages, key = { it.id }) { msg ->
                if (msg.role == "user") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 310.dp)) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = KumpulanColors.Sky
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (msg.attachments.isNotEmpty()) {
                                        Text("${msg.attachments.size} file terlampir", fontSize = 11.sp, color = Color.White.copy(alpha = 0.85f))
                                    }
                                    Text(msg.content, color = Color.White, fontSize = 14.sp)
                                }
                            }
                            TextButton(onClick = { vm.editAndResend(msg) }) {
                                Text("Edit & Kirim Ulang", fontSize = 11.sp)
                            }
                        }
                    }
                } else if (msg.parallelReplies.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        msg.parallelReplies.forEach { reply ->
                            ParallelReplyCard(reply, context, clipboard, vm)
                        }
                        if (msg.parallelReplies.count { it.error.isNullOrBlank() && it.content.isNotBlank() } >= 2) {
                            OutlinedButton(onClick = { vm.summarizeParallel(msg.parallelReplies) }) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rangkum & Bandingkan Semua AI", fontSize = 12.sp)
                            }
                        }
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    AiCatalog.modelLabel(msg.providerId ?: session.providerId, msg.modelId ?: session.modelId, vm.customModel) +
                                        (if (msg.fallbackFrom != null) " · Cadangan dari ${msg.fallbackFrom}" else ""),
                                    fontSize = 11.sp,
                                    color = KumpulanColors.SkyLight,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(msg.content, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                if (msg.sources.isNotEmpty()) {
                                    HorizontalDivider()
                                    Text("Sumber Web:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(msg.sources) { src ->
                                            AssistChip(
                                                onClick = {
                                                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url))) }
                                                },
                                                label = { Text(src.title.ifBlank { src.url }.take(28), fontSize = 10.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            item {
                                TextButton(onClick = {
                                    clipboard.setText(AnnotatedString(msg.content))
                                    vm.showToast("Jawaban disalin.")
                                }) { Text("Salin", fontSize = 11.sp) }
                            }
                            item { TextButton(onClick = { vm.regenerateReply(msg) }) { Text("Ulangi", fontSize = 11.sp) } }
                            item { TextButton(onClick = { vm.quickSummarize(msg.content) }) { Text("Ringkas", fontSize = 11.sp) } }
                            item { TextButton(onClick = { vm.quickTranslate(msg.content) }) { Text("Terjemah", fontSize = 11.sp) } }
                            item { TextButton(onClick = { vm.speakNative(msg.content) }) { Text("Dengarkan", fontSize = 11.sp) } }
                        }
                    }
                }
            }

            if (vm.isGenerating) {
                item {
                    if (vm.parallelLiveReplies.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            vm.parallelLiveReplies.forEach { reply ->
                                ParallelReplyCard(reply, context, clipboard, vm)
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                vm.streamingText.ifBlank { "Berpikir..." },
                                modifier = Modifier.padding(12.dp),
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }
        }

        // Composer
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    item {
                        FilterChip(
                            selected = vm.useWebSearch,
                            onClick = { vm.toggleWebSearch() },
                            label = { Text("Web Search", fontSize = 11.sp) },
                            leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = vm.autoFallback,
                            onClick = { vm.toggleAutoFallback() },
                            label = { Text("Fallback", fontSize = 11.sp) }
                        )
                    }
                    item {
                        val est = AiCatalog.estimateTokens(vm.inputMessage, vm.pendingAttachments)
                        if (est > 0) {
                            Text("~$est token", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp))
                        }
                    }
                }

                if (vm.pendingAttachments.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(vm.pendingAttachments, key = { it.id }) { att ->
                            InputChip(
                                selected = false,
                                onClick = { vm.pendingAttachments.remove(att) },
                                label = { Text(att.name.take(18), fontSize = 11.sp) },
                                trailingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(14.dp)) }
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(onClick = onAttach) { Icon(Icons.Rounded.AttachFile, "Lampiran") }
                    IconButton(onClick = onVoiceDictate) { Icon(Icons.Rounded.Mic, "Suara") }
                    OutlinedTextField(
                        value = vm.inputMessage,
                        onValueChange = { vm.inputMessage = it },
                        placeholder = { Text("Tulis pesan...", fontSize = 13.sp) },
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    if (vm.isGenerating) {
                        IconButton(
                            onClick = { vm.stopGeneration() },
                            modifier = Modifier.background(KumpulanColors.Rose, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Rounded.Stop, "Hentikan", tint = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = { vm.sendMessage() },
                            modifier = Modifier.background(KumpulanColors.Sky, RoundedCornerShape(12.dp))
                        ) {
                            Icon(Icons.Rounded.Send, "Kirim", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ParallelReplyCard(
    reply: ParallelReply,
    context: android.content.Context,
    clipboard: androidx.compose.ui.platform.ClipboardManager,
    vm: AppViewModel
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(
                    reply.label + if (reply.streaming) " · Menjawab..." else "",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 12.sp,
                    color = KumpulanColors.SkyLight
                )
                if (reply.content.isNotBlank()) {
                    IconButton(onClick = {
                        clipboard.setText(AnnotatedString(reply.content))
                        vm.showToast("Jawaban disalin.")
                    }, modifier = Modifier.size(24.dp)) {
                        Icon(Icons.Rounded.ContentCopy, "Salin", modifier = Modifier.size(14.dp))
                    }
                }
            }
            if (!reply.error.isNullOrBlank()) {
                Text(reply.error, color = KumpulanColors.Rose, fontSize = 12.sp)
            } else {
                Text(reply.content.ifBlank { "Menunggu respons..." }, fontSize = 13.sp)
            }
            if (reply.sources.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(reply.sources) { src ->
                        AssistChip(
                            onClick = {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url))) }
                            },
                            label = { Text(src.title.ifBlank { src.url }.take(24), fontSize = 10.sp) }
                        )
                    }
                }
            }
        }
    }
}
