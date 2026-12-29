package com.kumpulanai.app.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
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
    var lastBackPressMs by remember { mutableLongStateOf(0L) }

    val anyDialogOpen = vm.showApiKeysModal || vm.showModelPicker || vm.showTemplatesModal || vm.showProfileModal
    BackHandler(enabled = !anyDialogOpen) {
        when {
            drawerState.isOpen -> {
                scope.launch { drawerState.close() }
            }
            vm.activeScreen != AppScreen.CHAT -> {
                vm.activeScreen = AppScreen.CHAT
            }
            else -> {
                val now = System.currentTimeMillis()
                if (now - lastBackPressMs < 2000L) {
                    (context as? Activity)?.finish()
                } else {
                    lastBackPressMs = now
                    vm.showToast("Tekan kembali sekali lagi untuk keluar.")
                }
            }
        }
    }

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

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Studio & Fitur", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        AppScreen.entries.forEach { screen ->
                            val active = vm.activeScreen == screen
                            val icon = when (screen) {
                                AppScreen.CHAT -> Icons.Rounded.ChatBubbleOutline
                                AppScreen.IMAGE -> Icons.Rounded.Image
                                AppScreen.VOICE -> Icons.Rounded.GraphicEq
                                AppScreen.ANIMATION -> Icons.Rounded.SlowMotionVideo
                            }
                            Surface(
                                onClick = {
                                    vm.activeScreen = screen
                                    scope.launch { drawerState.close() }
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) KumpulanColors.Sky.copy(alpha = 0.16f) else Color.Transparent,
                                border = if (active) BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.35f)) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp),
                                        tint = if (active) KumpulanColors.SkyLight else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        screen.label,
                                        fontSize = 13.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (active) KumpulanColors.SkyLight else MaterialTheme.colorScheme.onSurface
                                    )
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
                var showTopMenu by remember { mutableStateOf(false) }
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
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                                            modifier = Modifier.widthIn(max = 190.dp)
                                        )
                                        Icon(
                                            Icons.Rounded.KeyboardArrowDown,
                                            null,
                                            modifier = Modifier.size(16.dp),
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                Text("Studio ${vm.activeScreen.label}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        actions = {
                            val showUrgentKeyPrompt = (vm.activeScreen == AppScreen.CHAT && !activeReady) ||
                                (vm.activeScreen != AppScreen.CHAT && vm.readyProviderCount() == 0 && vm.apiKeys["huggingface"].isNullOrBlank())

                            if (showUrgentKeyPrompt) {
                                Surface(
                                    onClick = { vm.showApiKeysModal = true },
                                    shape = RoundedCornerShape(10.dp),
                                    color = KumpulanColors.Amber.copy(alpha = 0.14f),
                                    border = BorderStroke(1.dp, KumpulanColors.Amber.copy(alpha = 0.45f)),
                                    modifier = Modifier.padding(end = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Icon(Icons.Rounded.Key, "Pasang Kunci API", tint = KumpulanColors.Amber, modifier = Modifier.size(15.dp))
                                        Text("Pasang Key", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KumpulanColors.Amber)
                                    }
                                }
                            }

                            Box {
                                IconButton(onClick = { showTopMenu = true }) {
                                    Icon(Icons.Rounded.MoreVert, "Opsi lainnya")
                                }
                                DropdownMenu(
                                    expanded = showTopMenu,
                                    onDismissRequest = { showTopMenu = false }
                                ) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "Pusat Kunci API (${vm.readyProviderCount()})",
                                                fontSize = 13.sp
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Rounded.Key, null, modifier = Modifier.size(18.dp)) },
                                        onClick = {
                                            showTopMenu = false
                                            vm.showApiKeysModal = true
                                        }
                                    )
                                    if (vm.activeScreen == AppScreen.CHAT) {
                                        DropdownMenuItem(
                                            text = { Text("Template Prompt", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.MenuBook, null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.showTemplatesModal = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Instruksi & Profil AI", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopMenu = false
                                                vm.showProfileModal = true
                                            }
                                        )
                                        DropdownMenuItem(
                                            text = { Text("Bagikan Obrolan", fontSize = 13.sp) },
                                            leadingIcon = { Icon(Icons.Rounded.Share, null, modifier = Modifier.size(18.dp)) },
                                            onClick = {
                                                showTopMenu = false
                                                val md = vm.exportCurrentSessionMarkdown()
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, session.title)
                                                    putExtra(Intent.EXTRA_TEXT, md)
                                                }
                                                context.startActivity(Intent.createChooser(share, "Bagikan Obrolan"))
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DropdownMenuItem(
                                        text = { Text(if (vm.darkMode) "Mode Terang" else "Mode Gelap", fontSize = 13.sp) },
                                        leadingIcon = {
                                            Icon(
                                                if (vm.darkMode) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                                                null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        onClick = {
                                            showTopMenu = false
                                            vm.toggleDarkMode()
                                        }
                                    )
                                }
                            }
                        }
                    )
                    HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f))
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
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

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

        // Minimalist Unified Composer Dock
        val activeProv = AiCatalog.findProvider(session.providerId)
        val canSend = vm.inputMessage.isNotBlank() || vm.pendingAttachments.isNotEmpty()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!activeReady) {
                Surface(
                    onClick = { vm.showApiKeysModal = true },
                    shape = RoundedCornerShape(12.dp),
                    color = KumpulanColors.Amber.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, KumpulanColors.Amber.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.Key, null, tint = KumpulanColors.Amber, modifier = Modifier.size(15.dp))
                        Text(
                            "${activeProv.shortName} butuh kunci API gratis",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Pasang →",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = KumpulanColors.Amber
                        )
                    }
                }
            }

            if (vm.pendingAttachments.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(vm.pendingAttachments, key = { it.id }) { att ->
                        InputChip(
                            selected = false,
                            onClick = { vm.pendingAttachments.remove(att) },
                            label = { Text(att.name.take(18), fontSize = 11.sp, maxLines = 1) },
                            trailingIcon = { Icon(Icons.Rounded.Close, null, modifier = Modifier.size(14.dp)) }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.9f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 4.dp)) {
                    TextField(
                        value = vm.inputMessage,
                        onValueChange = { vm.inputMessage = it },
                        placeholder = {
                            Text(
                                "Tanya ${activeProv.shortName} apa saja...",
                                fontSize = 14.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth(),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(onClick = onAttach, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.AddCircleOutline, "Lampirkan file", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                            IconButton(onClick = onVoiceDictate, modifier = Modifier.size(36.dp)) {
                                Icon(Icons.Rounded.MicNone, "Bicara", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                            }
                            ComposerMiniToggle(
                                icon = Icons.Rounded.Public,
                                label = "Web",
                                active = vm.useWebSearch,
                                onClick = { vm.toggleWebSearch() }
                            )
                            ComposerMiniToggle(
                                icon = Icons.Rounded.Shield,
                                label = "Auto",
                                active = vm.autoFallback,
                                onClick = { vm.toggleAutoFallback() }
                            )
                        }

                        if (vm.isGenerating) {
                            Surface(
                                onClick = { vm.stopGeneration() },
                                shape = CircleShape,
                                color = KumpulanColors.Rose,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Stop, "Hentikan", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        } else {
                            Surface(
                                onClick = {
                                    if (canSend) {
                                        focusManager.clearFocus()
                                        keyboardController?.hide()
                                        vm.sendMessage()
                                    }
                                },
                                enabled = canSend,
                                shape = CircleShape,
                                color = if (canSend) KumpulanColors.Sky else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Rounded.ArrowUpward,
                                        "Kirim",
                                        tint = if (canSend) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(19.dp)
                                    )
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
private fun ComposerMiniToggle(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (active) KumpulanColors.Sky.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(
            1.dp,
            if (active) KumpulanColors.Sky.copy(alpha = 0.45f) else Color.Transparent
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                icon,
                null,
                modifier = Modifier.size(13.dp),
                tint = if (active) KumpulanColors.SkyLight else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                label,
                fontSize = 11.sp,
                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                color = if (active) KumpulanColors.SkyLight else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun EmptyChatOnboarding(vm: AppViewModel, activeReady: Boolean) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 10.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Minimalist Centered Identity Header
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(KumpulanColors.Sky, KumpulanColors.Indigo))),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(26.dp))
            }
            Text("Kumpulan AI", fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text(
                "Chat multi-AI, Studio Gambar, Suara & Animasi dalam satu tempat.",
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                lineHeight = 18.sp
            )
        }

        if (!activeReady) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, KumpulanColors.Sky.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mulai dalam 1 menit", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = KumpulanColors.SkyLight)
                    Text(
                        "Pasang 1 kunci API gratis (Google Gemini, Groq, atau OpenRouter) agar aplikasi langsung terhubung dari HP Anda.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp
                    )
                    Button(
                        onClick = { vm.showApiKeysModal = true },
                        modifier = Modifier.fillMaxWidth().height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Sky)
                    ) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Pasang Kunci API Gratis", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.showModelPicker = true },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Pilih AI (${AiCatalog.providers.size})", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { vm.showTemplatesModal = true },
                            modifier = Modifier.weight(1f).height(40.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Template Prompt", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        } else {
            val readyProv = AiCatalog.findProvider(vm.currentSession().providerId)
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = KumpulanColors.Emerald.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, KumpulanColors.Emerald.copy(alpha = 0.30f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = KumpulanColors.Emerald, modifier = Modifier.size(17.dp))
                        Text(
                            "${readyProv.shortName} aktif & siap menjawab",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = KumpulanColors.Emerald
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { vm.showTemplatesModal = true },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Template", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { vm.activeScreen = AppScreen.IMAGE },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Buat Gambar", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { vm.activeScreen = AppScreen.VOICE },
                            modifier = Modifier.weight(1f).height(38.dp),
                            shape = RoundedCornerShape(11.dp),
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) {
                            Text("Buat Suara", fontSize = 12.sp, maxLines = 1)
                        }
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "Coba tanyakan",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val starters = listOf(
                "Jelaskan cara belajar coding Kotlin dari nol dalam 7 hari",
                "Ringkas ide bisnis digital yang cocok untuk pemula",
                "Buat naskah video pendek 30 detik yang menarik"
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
                        Text(promptText, fontSize = 13.sp, modifier = Modifier.weight(1f), lineHeight = 18.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorRecoveryBubble(msg: ChatMessage, vm: AppViewModel, session: ChatSession) {
    val cleanMsg = msg.content
        .removePrefix("**Gagal memproses permintaan:**")
        .trim()
        .ifBlank { "Gagal menghubungi penyedia AI." }
    val provId = msg.providerId ?: session.providerId
    val modelName = AiCatalog.modelLabel(provId, msg.modelId ?: session.modelId, vm.customModel)
    val provReadyNow = vm.isProviderReady(provId)
    val needsKey = !provReadyNow ||
        cleanMsg.contains("kunci api", ignoreCase = true) ||
        cleanMsg.contains("belum diisi", ignoreCase = true) ||
        cleanMsg.contains("401") ||
        cleanMsg.contains("403")

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = KumpulanColors.Rose.copy(alpha = 0.08f),
        border = BorderStroke(1.dp, KumpulanColors.Rose.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Rounded.ErrorOutline, null, tint = KumpulanColors.Rose, modifier = Modifier.size(18.dp))
                Text(
                    "Koneksi $modelName Terkendala",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = KumpulanColors.Rose,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                IconButton(
                    onClick = { vm.dismissMessage(msg.id) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(Icons.Rounded.Close, "Tutup pesan error", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(cleanMsg, fontSize = 13.sp, lineHeight = 19.sp, color = MaterialTheme.colorScheme.onSurface)
            if (needsKey && !provReadyNow) {
                Button(
                    onClick = { vm.showApiKeysModal = true },
                    colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Sky),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(Icons.Rounded.Key, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Pasang Kunci API", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { vm.showModelPicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Ganti AI", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { vm.regenerateReply(msg) },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Coba Lagi", fontSize = 12.sp, maxLines = 1)
                    }
                }
            } else {
                Button(
                    onClick = { vm.regenerateReply(msg) },
                    colors = ButtonDefaults.buttonColors(containerColor = KumpulanColors.Sky),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(42.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Coba Lagi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = { vm.showModelPicker = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.SwapHoriz, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Ganti AI", fontSize = 12.sp, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = { vm.showApiKeysModal = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Icon(Icons.Rounded.Key, null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Kunci API", fontSize = 12.sp, maxLines = 1)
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
