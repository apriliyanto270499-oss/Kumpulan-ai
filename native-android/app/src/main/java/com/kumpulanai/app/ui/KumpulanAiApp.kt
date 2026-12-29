package com.kumpulanai.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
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

    val activeReady = if (session.parallelMode) {
        session.selectedTargets.all { vm.isProviderReady(it.providerId) }
    } else {
        vm.isProviderReady(session.providerId)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.width(304.dp)
            ) {
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Brush.linearGradient(listOf(KumpulanColors.Sky, KumpulanColors.Indigo))),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                            Text("Kumpulan AI", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        }
                        IconButton(onClick = { scope.launch { drawerState.close() } }) {
                            Icon(Icons.Rounded.Close, "Tutup menu")
                        }
                    }

                    Button(
                        onClick = {
                            vm.createNewChat()
                            scope.launch { drawerState.close() }
                        },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Obrolan Baru", fontWeight = FontWeight.SemiBold)
                    }

                    OutlinedTextField(
                        value = vm.searchQuery,
                        onValueChange = { vm.searchQuery = it },
                        placeholder = { Text("Cari riwayat obrolan...", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = vm.folderFilter == null,
                                onClick = { vm.folderFilter = null },
                                label = { Text("Semua", fontSize = 11.sp, maxLines = 1) }
                            )
                        }
                        items(ChatFolder.entries) { f ->
                            FilterChip(
                                selected = vm.folderFilter == f,
                                onClick = { vm.folderFilter = f },
                                label = { Text(f.label, fontSize = 11.sp, maxLines = 1) }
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
                                border = if (active) BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.35f)) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            s.title,
                                            fontSize = 13.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
                                        )
                                        Text(
                                            "${AiCatalog.findProvider(s.providerId).shortName} · ${s.messages.size} pesan",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(onClick = { vm.deleteSession(s.id) }, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Rounded.DeleteOutline, "Hapus", modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                    Surface(
                        onClick = {
                            vm.showApiKeysModal = true
                            scope.launch { drawerState.close() }
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = KumpulanColors.Sky.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp), tint = KumpulanColors.SkyLight)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Pusat Kunci API",
                                modifier = Modifier.weight(1f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                "${vm.readyProviderCount()}/${AiCatalog.providers.size}",
                                fontSize = 11.sp,
                                color = KumpulanColors.SkyLight,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { backupExport.launch("kumpulan-ai-backup.json") }, modifier = Modifier.weight(1f)) {
                            Text("Backup", fontSize = 11.sp, maxLines = 1)
                        }
                        OutlinedButton(onClick = { backupImport.launch(arrayOf("application/json")) }, modifier = Modifier.weight(1f)) {
                            Text("Pulihkan", fontSize = 11.sp, maxLines = 1)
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
                Column {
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
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(if (activeReady) KumpulanColors.Emerald else KumpulanColors.Amber)
                                        )
                                        Text(
                                            text = if (session.parallelMode) {
                                                "Paralel · ${session.selectedTargets.size} AI"
                                            } else {
                                                AiCatalog.modelLabel(session.providerId, session.modelId, vm.customModel)
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.widthIn(max = 150.dp)
                                        )
                                        Icon(Icons.Rounded.KeyboardArrowDown, null, modifier = Modifier.size(16.dp))
                                    }
                                }
                            } else {
                                Text("Studio ${vm.activeScreen.label}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        actions = {
                            if (!activeReady && vm.activeScreen == AppScreen.CHAT) {
                                IconButton(onClick = { vm.showApiKeysModal = true }) {
                                    Icon(Icons.Rounded.Key, "Pasang Kunci API", tint = KumpulanColors.Amber)
                                }
                            }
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
                            } else {
                                IconButton(onClick = { vm.showApiKeysModal = true }) {
                                    Icon(Icons.Rounded.Key, "Pusat Kunci API")
                                }
                            }
                        }
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                }
            },
            bottomBar = {
                Column {
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp,
                        modifier = Modifier.height(64.dp)
                    ) {
                        AppScreen.entries.forEach { screen ->
                            val selected = vm.activeScreen == screen
                            val icon = when (screen) {
                                AppScreen.CHAT -> Icons.Rounded.Chat
                                AppScreen.IMAGE -> Icons.Rounded.Image
                                AppScreen.VOICE -> Icons.Rounded.VolumeUp
                                AppScreen.ANIMATION -> Icons.Rounded.Movie
                            }
                            NavigationBarItem(
                                selected = selected,
                                onClick = { vm.activeScreen = screen },
                                icon = { Icon(icon, screen.label, modifier = Modifier.size(20.dp)) },
                                label = { Text(screen.label, fontSize = 11.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = KumpulanColors.SkyLight,
                                    selectedTextColor = KumpulanColors.SkyLight,
                                    indicatorColor = KumpulanColors.Sky.copy(alpha = 0.16f),
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize().padding(padding)) {
                when (vm.activeScreen) {
                    AppScreen.CHAT -> ChatScreenContent(
                        vm = vm,
                        activeReady = activeReady,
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
    activeReady: Boolean,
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(vertical = 14.dp)
        ) {
            if (session.messages.isEmpty()) {
                item {
                    EmptyChatOnboarding(vm = vm, activeReady = activeReady)
                }
            }

            items(session.messages, key = { it.id }) { msg ->
                if (msg.role == "user") {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        Column(horizontalAlignment = Alignment.End, modifier = Modifier.widthIn(max = 315.dp)) {
                            Surface(
                                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 4.dp),
                                color = KumpulanColors.Sky
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (msg.attachments.isNotEmpty()) {
                                        Text("${msg.attachments.size} file terlampir", fontSize = 11.sp, color = Color.White.copy(alpha = 0.88f), fontWeight = FontWeight.Medium)
                                    }
                                    Text(msg.content, color = Color.White, fontSize = 14.sp, lineHeight = 20.sp)
                                }
                            }
                            TextButton(
                                onClick = { vm.editAndResend(msg) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                            ) {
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
                            OutlinedButton(
                                onClick = { vm.summarizeParallel(msg.parallelReplies) },
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Rangkum & Bandingkan Semua AI", fontSize = 12.sp)
                            }
                        }
                    }
                } else if (msg.isError || msg.content.startsWith("**Gagal memproses permintaan:**")) {
                    ErrorRecoveryBubble(msg = msg, vm = vm, session = session)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Surface(
                            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp, bottomEnd = 18.dp, bottomStart = 4.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    AiCatalog.modelLabel(msg.providerId ?: session.providerId, msg.modelId ?: session.modelId, vm.customModel) +
                                        (if (msg.fallbackFrom != null) " · Cadangan dari ${msg.fallbackFrom}" else ""),
                                    fontSize = 11.sp,
                                    color = KumpulanColors.SkyLight,
                                    fontWeight = FontWeight.SemiBold
                                )
                                FormattedMessageText(
                                    text = msg.content,
                                    onCopyCode = { code ->
                                        clipboard.setText(AnnotatedString(code))
                                        vm.showToast("Kode disalin.")
                                    }
                                )
                                if (msg.sources.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
                                    Text("Sumber Web:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
                            border = BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = KumpulanColors.SkyLight)
                                    Text("Menjawab secara real-time...", fontSize = 11.sp, color = KumpulanColors.SkyLight, fontWeight = FontWeight.Medium)
                                }
                                if (vm.streamingText.isNotBlank()) {
                                    FormattedMessageText(text = vm.streamingText, onCopyCode = {})
                                }
                            }
                        }
                    }
                }
            }
        }

        // Composer Dock
        Surface(
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                // Proactive missing-key banner so beginner users never hit blind HTTP 404
                if (!activeReady) {
                    val activeProv = AiCatalog.findProvider(session.providerId)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = KumpulanColors.Amber.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, KumpulanColors.Amber.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Key, null, tint = KumpulanColors.Amber, modifier = Modifier.size(16.dp))
                            Text(
                                "${activeProv.shortName} butuh kunci API gratis agar berjalan langsung dari HP.",
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f),
                                lineHeight = 15.sp
                            )
                            TextButton(
                                onClick = { vm.showApiKeysModal = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Pasang", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.Amber)
                            }
                        }
                    }
                }

                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    item {
                        FilterChip(
                            selected = vm.useWebSearch,
                            onClick = { vm.toggleWebSearch() },
                            label = { Text("Web Search", fontSize = 11.sp, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Rounded.Public, null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                    item {
                        FilterChip(
                            selected = vm.autoFallback,
                            onClick = { vm.toggleAutoFallback() },
                            label = { Text("Cadangan Otomatis", fontSize = 11.sp, maxLines = 1) },
                            leadingIcon = { Icon(Icons.Rounded.Shield, null, modifier = Modifier.size(14.dp)) }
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
                    IconButton(onClick = onAttach, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.AttachFile, "Lampiran", tint = KumpulanColors.SkyLight)
                    }
                    IconButton(onClick = onVoiceDictate, modifier = Modifier.size(44.dp)) {
                        Icon(Icons.Rounded.Mic, "Suara", tint = KumpulanColors.SkyLight)
                    }
                    OutlinedTextField(
                        value = vm.inputMessage,
                        onValueChange = { vm.inputMessage = it },
                        placeholder = { Text("Ketik pertanyaan Anda di sini...", fontSize = 13.sp) },
                        maxLines = 4,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    if (vm.isGenerating) {
                        IconButton(
                            onClick = { vm.stopGeneration() },
                            modifier = Modifier.size(46.dp).background(KumpulanColors.Rose, RoundedCornerShape(14.dp))
                        ) {
                            Icon(Icons.Rounded.Stop, "Hentikan", tint = Color.White)
                        }
                    } else {
                        IconButton(
                            onClick = { vm.sendMessage() },
                            enabled = vm.inputMessage.isNotBlank() || vm.pendingAttachments.isNotEmpty(),
                            modifier = Modifier
                                .size(46.dp)
                                .background(
                                    if (vm.inputMessage.isNotBlank() || vm.pendingAttachments.isNotEmpty())
                                        KumpulanColors.Sky
                                    else
                                        MaterialTheme.colorScheme.surfaceVariant,
                                    RoundedCornerShape(14.dp)
                                )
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
private fun EmptyChatOnboarding(vm: AppViewModel, activeReady: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Futuristic Hero Surface
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(
                    Brush.verticalGradient(
                        listOf(
                            KumpulanColors.Sky.copy(alpha = 0.22f),
                            KumpulanColors.Indigo.copy(alpha = 0.14f),
                            MaterialTheme.colorScheme.surface
                        )
                    )
                )
                .border(1.dp, KumpulanColors.Sky.copy(alpha = 0.35f), RoundedCornerShape(20.dp))
                .padding(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.linearGradient(listOf(KumpulanColors.Sky, KumpulanColors.Indigo))),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    Column {
                        Text("Kumpulan AI", fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        Text(
                            if (activeReady) "Mode Langsung HP Siap Digunakan" else "Langkah Awal: Pasang 1 Kunci Gratis",
                            fontSize = 11.sp,
                            color = if (activeReady) KumpulanColors.Emerald else KumpulanColors.Amber,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Text(
                    "Semua model AI terbaik (Gemini, Groq, OpenRouter, DeepSeek, Ollama), Studio Gambar, Suara & Animasi dalam satu genggaman.",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    lineHeight = 19.sp
                )
                if (!activeReady) {
                    Button(
                        onClick = { vm.showApiKeysModal = true },
                        modifier = Modifier.fillMaxWidth().height(46.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Sky)
                    ) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pasang Kunci API Gratis Sekarang", fontWeight = FontWeight.SemiBold)
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { vm.showModelPicker = true },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Pilih AI (${AiCatalog.providers.size})", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { vm.showTemplatesModal = true },
                        modifier = Modifier.weight(1f).height(42.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("Template Prompt", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }

        // Quick Start 3-Step Card
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Cara Pakai Cepat", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.SkyLight)
                QuickStepRow("1", "Tempel Kunci API Gratis", "Ambil gratis dari Google AI Studio atau Groq lalu tempel di Pusat Kunci API.")
                QuickStepRow("2", "Pilih Model AI Favorit", "Pakai 1 AI atau nyalakan Mode Paralel untuk bandingkan 3 AI sekaligus.")
                QuickStepRow("3", "Tanya atau Lampirkan File", "Kirim teks, foto, dokumen PDF, atau pakai mikrofon suara.")
            }
        }

        // Starter Prompts
        Text("Contoh Pertanyaan Cepat", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val starters = listOf(
            "Jelaskan apa itu Termux dan 5 perintah dasarnya untuk pemula",
            "Buatkan ringkasan rencana belajar coding Android Kotlin dalam 7 hari",
            "Buat ide konten pendek 30 detik yang menarik untuk media sosial"
        )
        starters.forEach { promptText ->
            Surface(
                onClick = {
                    if (!activeReady) {
                        vm.inputMessage = promptText
                        vm.showApiKeysModal = true
                    } else {
                        vm.sendMessage(overrideText = promptText)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Rounded.Bolt, null, tint = KumpulanColors.SkyLight, modifier = Modifier.size(16.dp))
                    Text(promptText, fontSize = 12.sp, modifier = Modifier.weight(1f), lineHeight = 17.sp)
                }
            }
        }
    }
}

@Composable
private fun QuickStepRow(num: String, title: String, desc: String) {
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(KumpulanColors.Sky.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Text(num, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.SkyLight)
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(desc, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun ErrorRecoveryBubble(msg: ChatMessage, vm: AppViewModel, session: ChatSession) {
    val cleanMsg = msg.content
        .removePrefix("**Gagal memproses permintaan:**")
        .trim()
        .ifBlank { "Gagal menghubungi penyedia AI." }
    val modelName = AiCatalog.modelLabel(msg.providerId ?: session.providerId, msg.modelId ?: session.modelId, vm.customModel)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KumpulanColors.Rose.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, KumpulanColors.Rose.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = KumpulanColors.Rose, modifier = Modifier.size(18.dp))
                Text("Koneksi $modelName Terkendala", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = KumpulanColors.Rose)
            }
            Text(cleanMsg, fontSize = 13.sp, lineHeight = 18.sp, color = MaterialTheme.colorScheme.onSurface)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    Button(
                        onClick = { vm.showApiKeysModal = true },
                        colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Sky),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pasang Kunci API", fontSize = 12.sp)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { vm.showModelPicker = true },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ganti AI", fontSize = 12.sp)
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { vm.regenerateReply(msg) },
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Coba Lagi", fontSize = 12.sp)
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
        border = BorderStroke(
            1.dp,
            if (!reply.error.isNullOrBlank()) KumpulanColors.Rose.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    }, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.ContentCopy, "Salin", modifier = Modifier.size(14.dp))
                    }
                }
            }
            if (!reply.error.isNullOrBlank()) {
                Text(reply.error, color = KumpulanColors.Rose, fontSize = 12.sp, lineHeight = 17.sp)
                TextButton(
                    onClick = { vm.showApiKeysModal = true },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text("Periksa / Pasang Kunci API", fontSize = 11.sp, color = KumpulanColors.SkyLight)
                }
            } else {
                FormattedMessageText(
                    text = reply.content.ifBlank { "Menunggu respons..." },
                    onCopyCode = { code ->
                        clipboard.setText(AnnotatedString(code))
                        vm.showToast("Kode disalin.")
                    }
                )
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

@Composable
fun FormattedMessageText(
    text: String,
    onCopyCode: (String) -> Unit
) {
    val segments = remember(text) { splitMarkdownSegments(text) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        segments.forEach { seg ->
            if (seg.isCode) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = KumpulanColors.CodeSurface,
                    border = BorderStroke(1.dp, KumpulanColors.BorderDark),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                seg.language.ifBlank { "kode" },
                                fontSize = 10.sp,
                                color = KumpulanColors.SkyLight,
                                fontFamily = FontFamily.Monospace
                            )
                            TextButton(
                                onClick = { onCopyCode(seg.body) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("Salin Kode", fontSize = 10.sp, color = KumpulanColors.SkyLight)
                            }
                        }
                        Text(
                            seg.body,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFFE2E8F0)
                        )
                    }
                }
            } else {
                val lines = seg.body.split("\n")
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    lines.forEach { rawLine ->
                        val trimmed = rawLine.trimEnd()
                        when {
                            trimmed.startsWith("### ") -> {
                                Text(
                                    renderInlineMarkdown(trimmed.removePrefix("### ")),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = KumpulanColors.SkyLight
                                )
                            }
                            trimmed.startsWith("## ") -> {
                                Text(
                                    renderInlineMarkdown(trimmed.removePrefix("## ")),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            trimmed.startsWith("# ") -> {
                                Text(
                                    renderInlineMarkdown(trimmed.removePrefix("# ")),
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("•", fontSize = 14.sp, color = KumpulanColors.SkyLight, fontWeight = FontWeight.Bold)
                                    Text(
                                        renderInlineMarkdown(trimmed.drop(2)),
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                            trimmed.isNotBlank() -> {
                                Text(
                                    renderInlineMarkdown(trimmed),
                                    fontSize = 14.sp,
                                    lineHeight = 21.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class MdSegment(val isCode: Boolean, val language: String, val body: String)

private fun splitMarkdownSegments(raw: String): List<MdSegment> {
    val result = mutableListOf<MdSegment>()
    val regex = Regex("```([a-zA-Z0-9_-]*)\\n?([\\s\\S]*?)```")
    var lastIdx = 0
    for (m in regex.findAll(raw)) {
        if (m.range.first > lastIdx) {
            result.add(MdSegment(false, "", raw.substring(lastIdx, m.range.first)))
        }
        result.add(MdSegment(true, m.groupValues[1], m.groupValues[2].trimEnd()))
        lastIdx = m.range.last + 1
    }
    if (lastIdx < raw.length) {
        result.add(MdSegment(false, "", raw.substring(lastIdx)))
    }
    return result
}

private fun renderInlineMarkdown(text: String): AnnotatedString {
    val tokenRegex = Regex("(\\*\\*[^*]+\\*\\*|`[^`]+`)")
    return buildAnnotatedString {
        var idx = 0
        for (m in tokenRegex.findAll(text)) {
            if (m.range.first > idx) {
                append(text.substring(idx, m.range.first))
            }
            val token = m.value
            if (token.startsWith("**") && token.endsWith("**") && token.length > 4) {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.substring(2, token.length - 2))
                }
            } else if (token.startsWith("`") && token.endsWith("`") && token.length > 2) {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        background = KumpulanColors.Sky.copy(alpha = 0.16f),
                        color = KumpulanColors.SkyLight
                    )
                ) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            } else {
                append(token)
            }
            idx = m.range.last + 1
        }
        if (idx < text.length) {
            append(text.substring(idx))
        }
    }
}
