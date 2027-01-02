@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package eu.kigenc.app.ui.chat

import android.app.Activity
import androidx.compose.material.icons.outlined.Flag
import eu.kigenc.app.data.Conversation
import androidx.compose.material3.AlertDialog
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectTapGestures
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.Brush
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import eu.kigenc.app.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kigenc.app.R
import eu.kigenc.app.app
import eu.kigenc.app.data.ChatMessage
import eu.kigenc.app.data.ChatMode
import eu.kigenc.app.data.Role
import eu.kigenc.app.ui.components.MarkdownText
import eu.kigenc.app.ui.components.ReportDialog
import eu.kigenc.app.ui.components.rememberCopyToClipboard
import eu.kigenc.app.ui.components.shareText
import eu.kigenc.app.ui.components.shareImage
import java.io.File
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import eu.kigenc.app.ui.components.asHeading

/** Inhalte, die per „Teilen“ aus anderen Apps kommen. */
data class SharedContent(val text: String?, val imageUri: Uri?)

@Composable
fun ChatScreen(
    vm: ChatViewModel,
    modifier: Modifier = Modifier,
    shared: SharedContent? = null,
    onSharedConsumed: () -> Unit = {},
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val app = context.app
    val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = null)
    val speakingId by app.tts.speakingId.collectAsStateWithLifecycle()
    val copy = rememberCopyToClipboard()
    val snackbar = remember { SnackbarHostState() }
    var input by rememberSaveable(vm.mode) { mutableStateOf("") }
    var showHistory by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ChatMessage?>(null) }
    var editText by remember { mutableStateOf("") }
    var renaming by remember { mutableStateOf<Conversation?>(null) }
    var renameText by remember { mutableStateOf("") }
    var historyQuery by remember { mutableStateOf("") }
    // Sprung aus der Verlaufssuche: Ziel-Nachricht und kurz hervorgehobene Nachricht
    var jumpTo by remember { mutableStateOf<String?>(null) }
    var flashId by remember { mutableStateOf<String?>(null) }
    var reporting by remember { mutableStateOf<String?>(null) }
    var showProjects by remember { mutableStateOf(false) }
    val projects by app.projects.projects.collectAsStateWithLifecycle()
    val isCode = vm.mode == ChatMode.CODE
    val pinScope = rememberCoroutineScope()

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(eu.kigenc.app.i18n.I18n.tr(it))
            vm.clearError()
        }
    }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(eu.kigenc.app.i18n.I18n.tr(it))
            vm.clearNotice()
        }
    }

    LaunchedEffect(shared) {
        if (shared != null) {
            shared.text?.let { input = it }
            shared.imageUri?.let(vm::attachImage)
            onSharedConsumed()
        }
    }

    // --- Spracheingabe (System-Spracherkennung) ---
    val speechLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) input = listOf(input, spoken).filter { it.isNotBlank() }.joinToString(" ")
        }
    }
    val startSpeech = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PROMPT, "Sprich jetzt …")
        try {
            speechLauncher.launch(intent)
        } catch (_: ActivityNotFoundException) {
            vm.reportError("Auf diesem Gerät ist keine Spracherkennung verfügbar.")
        }
    }

    // --- Bilder: Galerie & Kamera ---
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(ChatViewModel.MAX_IMAGES)) { uris ->
        vm.attachImages(uris)
    }
    // Zielpfad übersteht auch einen Neustart der App, während die Kamera-App offen ist
    val launchCamera = eu.kigenc.app.ui.components.rememberTakePhoto(onError = { vm.reportError(it) }) { vm.attachImage(it) }

    val messages = state.current?.messages.orEmpty()
    val listState = rememberLazyListState()
    val lastLength = messages.lastOrNull()?.text?.length ?: 0
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty() && jumpTo == null) listState.animateScrollToItem(messages.lastIndex, Int.MAX_VALUE / 2)
    }
    LaunchedEffect(jumpTo, state.current?.id) {
        val target = jumpTo ?: return@LaunchedEffect
        val idx = messages.indexOfFirst { it.id == target }
        if (idx >= 0) {
            listState.scrollToItem(idx)
            flashId = target
        }
        jumpTo = null
    }
    LaunchedEffect(flashId) {
        if (flashId != null) {
            delay(2500)
            flashId = null
        }
    }
    LaunchedEffect(lastLength) {
        // Während des Streamings nur mitscrollen, wenn man unten ist (kein Wegspringen beim Hochscrollen).
        val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
        if (state.streaming && messages.isNotEmpty() && lastVisible >= messages.lastIndex - 1) {
            listState.scrollToItem(messages.lastIndex, Int.MAX_VALUE / 2)
        }
    }

    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (isCode) "Code-Assistent" else "KI-GenC",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        val model = settings?.let { if (isCode) it.codeModel else it.chatModel }
                        if (model != null) {
                            Text(
                                state.project?.let { "${it.name} · $model" } ?: model,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = { showHistory = true }) {
                        Icon(Icons.Outlined.History, contentDescription = "Verlauf")
                    }
                },
                actions = {
                    // Geöffnete Unterhaltung direkt hier anheften bzw. lösen (ohne Umweg über den Verlauf)
                    val open = state.current?.takeIf { it.messages.isNotEmpty() }
                    if (open != null) {
                        IconButton(onClick = {
                            vm.togglePin(open)
                            pinScope.launch {
                                snackbar.currentSnackbarData?.dismiss()
                                snackbar.showSnackbar(
                                    eu.kigenc.app.i18n.I18n.tr(if (open.pinned) "Nicht mehr angeheftet" else "Im Verlauf unter „Angeheftet“ abgelegt")
                                )
                            }
                        }) {
                            if (open.pinned) Icon(
                                Icons.Filled.PushPin, contentDescription = "Unterhaltung lösen (nicht mehr angeheftet)",
                                tint = MaterialTheme.colorScheme.primary
                            ) else Icon(Icons.Outlined.PushPin, contentDescription = "Unterhaltung anheften")
                        }
                    }
                    IconButton(onClick = { vm.newChat(); input = "" }) {
                        Icon(Icons.Outlined.EditNote, contentDescription = "Neue Unterhaltung")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            InputBar(
                text = input,
                onTextChange = { input = it },
                attachedImages = state.attachedImages,
                webSearch = if (isCode) null else state.webSearch,
                onToggleWeb = vm::toggleWebSearch,
                codeRun = if (isCode) null else state.codeRun,
                onToggleCode = vm::toggleCodeRun,
                thinking = state.thinking,
                onToggleThinking = vm::toggleThinking,
                imageGen = !isCode && state.imageGen,
                onToggleImage = vm::toggleImageGen,
                answerStyle = settings?.answerStyle ?: "normal",
                onAnswerStyle = vm::setAnswerStyle,
                streaming = state.streaming,
                allowImages = !isCode,
                placeholder = if (isCode) "Beschreibe den Code, den du brauchst …" else "Frag KI-GenC …",
                onRemoveImage = vm::removeImage,
                onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onCamera = launchCamera,
                onMic = startSpeech,
                onSend = {
                    vm.send(input)
                    input = ""
                },
                onStop = vm::stop,
                modifier = Modifier.imePadding()
            )
        },
    ) { padding ->
        if (messages.isEmpty()) {
            EmptyState(
                isCode = isCode,
                hasKey = settings?.hasKey ?: true,
                free = settings?.free ?: false,
                onSuggestion = { input = it },
                pinned = state.conversations.filter { it.pinned && it.messages.isNotEmpty() },
                onOpenPinned = { vm.open(it); input = "" },
                projectChooser = if (isCode) null else {
                    {
                        ProjectChooser(
                            current = state.project,
                            onSelect = vm::selectProject,
                            onManage = { showProjects = true },
                        )
                    }
                },
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
            )
        } else {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = padding.calculateBottomPadding() + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(messages, key = { it.id }) { msg ->
                    val isLastStreaming = state.streaming && msg.id == messages.last().id
                    val flash by animateColorAsState(
                        if (flashId == msg.id) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f) else Color.Transparent,
                        animationSpec = tween(600),
                        label = "fundstelle"
                    )
                    Box(Modifier.fillMaxWidth().drawBehind {
                        if (flash.alpha > 0f) drawRoundRect(flash, cornerRadius = CornerRadius(16.dp.toPx()))
                    }) {
                    MessageItem(
                        message = msg,
                        streaming = isLastStreaming,
                        speaking = speakingId == msg.id,
                        onCopy = copy,
                        onSpeak = {
                            if (speakingId == msg.id) app.tts.stop() else app.tts.speak(msg.id, msg.text)
                        },
                        onShare = { context.shareText(msg.text) },
                        onRegenerate = if (!state.streaming && msg.role == Role.ASSISTANT && msg.id == messages.last().id) {
                            { vm.regenerate() }
                        } else null,
                        onEdit = if (!state.streaming && msg.role == Role.USER) {
                            { editing = msg; editText = msg.text }
                        } else null,
                        onReport = if (msg.role == Role.ASSISTANT) {
                            { reporting = msg.text }
                        } else null,
                    )
                    }
                }
                // Nach jeder Antwort: Eingabefeld direkt darunter, um gleich weiterzuarbeiten
                if (!state.streaming && messages.last().role == Role.ASSISTANT && messages.last().text.isNotBlank()) {
                    item(key = "weiter") {
                        InlineFollowUp(
                            placeholder = if (isCode) "Weiter am Code: z. B. „Füge Fehlerbehandlung hinzu“" else "Weiterfragen …",
                            onSend = { vm.send(it) },
                        )
                    }
                }
            }
        }
    }

    if (showProjects) {
        ProjectsSheet(
            onDismiss = { showProjects = false },
            onChanged = vm::refreshProject,
            onUse = { p -> vm.selectProject(p); input = ""; showProjects = false },
        )
    }

    if (showHistory) {
        ModalBottomSheet(onDismissRequest = { showHistory = false }) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Verlauf", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f).asHeading())
                if (!isCode) {
                    TextButton(onClick = { showHistory = false; showProjects = true }) { Text("Projekte") }
                }
            }
            OutlinedTextField(
                value = historyQuery, onValueChange = { historyQuery = it },
                placeholder = { Text("Verlauf durchsuchen …") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                singleLine = true, shape = RoundedCornerShape(24.dp),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
            )
            val filtered = remember(state.conversations, historyQuery) {
                val q = historyQuery.trim()
                if (q.isEmpty()) state.conversations
                else state.conversations.filter { c ->
                    c.title.contains(q, ignoreCase = true) || c.messages.any { it.text.contains(q, ignoreCase = true) }
                }
            }
            if (filtered.isEmpty()) {
                Text(
                    if (state.conversations.isEmpty()) "Noch keine Unterhaltungen." else "Nichts gefunden.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp)
                )
            }
            val highlight = SpanStyle(
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                background = MaterialTheme.colorScheme.primaryContainer
            )
            if (historyQuery.isNotBlank() && filtered.isNotEmpty()) {
                Text(
                    if (filtered.size == 1) "1 Unterhaltung gefunden" else "${filtered.size} Unterhaltungen gefunden",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                )
            }
            // Angeheftete zuerst, dann nach Zeitraum gruppiert (Liste ist bereits nach letzter Änderung absteigend sortiert)
            val grouped = remember(filtered) {
                val now = System.currentTimeMillis()
                val (pinned, rest) = filtered.partition { it.pinned }
                (if (pinned.isEmpty()) emptyList() else listOf("Angeheftet" to pinned)) +
                    rest.groupBy { historyPeriod(it.updatedAt, now) }.toList()
            }
            LazyColumn(Modifier.heightIn(max = 520.dp)) {
                grouped.forEach { (period, convs) ->
                    item(key = "zeitraum_$period") {
                        Text(
                            period,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 4.dp)
                                .semantics { heading() }
                        )
                    }
                    items(convs, key = { it.id }) { conv ->
                        ListItem(
                            headlineContent = { Text(conv.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            supportingContent = {
                                Column {
                                    val projectName = conv.projectId?.let { id -> projects.firstOrNull { it.id == id }?.name }
                                    Text(
                                        (projectName?.let { "Projekt „$it“ · " } ?: "") +
                                            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(conv.updatedAt)) +
                                            " · " + conv.model
                                    )
                                    val hit = remember(conv, historyQuery) { historySnippet(conv, historyQuery.trim(), highlight) }
                                    if (hit != null) {
                                        Text(
                                            hit,
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.padding(top = 2.dp)
                                        )
                                    }
                                }
                            },
                            trailingContent = {
                                Row {
                                    IconButton(onClick = { vm.togglePin(conv) }) {
                                        if (conv.pinned) Icon(
                                            Icons.Filled.PushPin, contentDescription = "Lösen (nicht mehr angeheftet)",
                                            tint = MaterialTheme.colorScheme.primary
                                        ) else Icon(Icons.Outlined.PushPin, contentDescription = "Anheften")
                                    }
                                    IconButton(onClick = { renaming = conv; renameText = conv.title }) {
                                        Icon(Icons.Outlined.Edit, contentDescription = "Umbenennen")
                                    }
                                    IconButton(onClick = { vm.delete(conv) }) {
                                        Icon(Icons.Outlined.Delete, contentDescription = "Löschen")
                                    }
                                }
                            },
                            modifier = Modifier.clickable {
                                // Bei aktiver Suche direkt zur ersten Fundstelle springen
                                val q = historyQuery.trim()
                                jumpTo = if (q.isEmpty()) null
                                else conv.messages.firstOrNull { it.text.contains(q, ignoreCase = true) }?.id
                                vm.open(conv)
                                showHistory = false
                            }
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }

    editing?.let { msg ->
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text("Nachricht bearbeiten") },
            text = {
                OutlinedTextField(value = editText, onValueChange = { editText = it }, minLines = 3, modifier = Modifier.fillMaxWidth())
            },
            confirmButton = {
                TextButton(onClick = { vm.editAndResend(msg.id, editText); editing = null }, enabled = editText.isNotBlank()) {
                    Text("Neu senden")
                }
            },
            dismissButton = { TextButton(onClick = { editing = null }) { Text("Abbrechen") } }
        )
    }

    reporting?.let { text ->
        ReportDialog(contentExcerpt = text, kind = "Chat-Antwort", onDismiss = { reporting = null })
    }

    renaming?.let { conv ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Unterhaltung umbenennen") },
            text = { OutlinedTextField(value = renameText, onValueChange = { renameText = it }, singleLine = true, modifier = Modifier.fillMaxWidth()) },
            confirmButton = {
                TextButton(onClick = { vm.rename(conv, renameText); renaming = null }, enabled = renameText.isNotBlank()) { Text("Speichern") }
            },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } }
        )
    }
}

/** Höchstzahl angehefteter Unterhaltungen in der Schnellwahl der leeren Chat-Ansicht. */
private const val MAX_PINNED_QUICK = 6

@Composable
private fun EmptyState(
    isCode: Boolean,
    hasKey: Boolean,
    free: Boolean,
    onSuggestion: (String) -> Unit,
    pinned: List<Conversation>,
    onOpenPinned: (Conversation) -> Unit,
    modifier: Modifier,
    projectChooser: (@Composable () -> Unit)? = null,
) {
    val suggestions = if (isCode) listOf(
        "Schreibe eine Kotlin-Funktion, die E-Mail-Adressen validiert",
        "Erkläre mir diesen Code Schritt für Schritt:",
        "Finde den Fehler in meinem Code:",
        "Erstelle eine REST-API in Python mit FastAPI",
        "Schreibe Unit-Tests für folgende Funktion:",
        "Wandle dieses SQL in eine effiziente Abfrage um:",
        "Automatisierung: Python-Skript, das jeden Morgen meine E-Mails nach Rechnungen durchsucht",
        "Erstelle ein Bash-Skript für tägliche Backups meines Ordners",
        "Google-Sheets-Skript, das Zeilen automatisch nach Datum sortiert",
        "Excel-Formel: Summe aller Beträge pro Monat",
    ) else listOf(
        "Erkläre mir den AI Act der EU in einfachen Worten",
        "Plane mir ein Wochenende in Wien",
        "Erstelle ein Bild von einem Leuchtturm bei Sonnenuntergang im Aquarell-Stil",
        "Hilf mir, eine Bewerbung zu formulieren",
        "Was kann ich heute Abend kochen? Ich habe Nudeln und Tomaten.",
        "Fasse mir die Vor- und Nachteile von Wärmepumpen zusammen",
        "Gib mir 5 kreative Ideen für ein Vereinsfest",
    )
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Image(
            painter = painterResource(R.drawable.logo_kigenc),
            contentDescription = "KI-GenC Logo",
            modifier = Modifier.size(112.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text(
            if (isCode) "Was sollen wir programmieren?" else "Wie kann ich helfen?",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.asHeading()
        )
        Spacer(Modifier.height(6.dp))
        val freeOpen = eu.kigenc.app.plus.Plus.freeOpen
        Text(
            if (free) "Kostenlos: ${eu.kigenc.app.plus.PlusConfig.FREE_DAILY} KI-Anfragen am Tag – ohne Anmeldung."
            else if (hasKey) "Europäische KI von Mistral AI – Server in der EU."
            else if (freeOpen) "Kostenlos: ${eu.kigenc.app.plus.PlusConfig.FREE_DAILY} KI-Anfragen am Tag – ohne Anmeldung."
            else "Trage zuerst unter „Einstellungen“ deinen Mistral-API-Schlüssel ein.",
            style = MaterialTheme.typography.bodyMedium,
            color = if (hasKey || freeOpen) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
        )
        projectChooser?.let {
            Spacer(Modifier.height(12.dp))
            it()
        }
        Spacer(Modifier.height(24.dp))
        // Schnellwahl: angeheftete Unterhaltungen direkt fortsetzen (Reihenfolge wie im Verlauf: zuletzt genutzt zuerst)
        if (pinned.isNotEmpty()) {
            Text(
                "Angeheftet",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                pinned.take(MAX_PINNED_QUICK).forEach { c ->
                    AssistChip(
                        onClick = { onOpenPinned(c) },
                        label = { Text(c.title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        leadingIcon = {
                            Icon(Icons.Filled.PushPin, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .semantics { contentDescription = "Angeheftete Unterhaltung öffnen: ${c.title}" }
                    )
                }
            }
            if (pinned.size > MAX_PINNED_QUICK) {
                Text(
                    "Weitere ${pinned.size - MAX_PINNED_QUICK} im Verlauf",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(20.dp))
            Text(
                "Vorschläge",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(Modifier.height(6.dp))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            suggestions.forEach { s ->
                AssistChip(onClick = { onSuggestion(s) }, label = { Text(s, maxLines = 2) })
            }
        }
    }
}

@Composable
private fun MessageItem(
    message: ChatMessage,
    streaming: Boolean,
    speaking: Boolean,
    onCopy: (String) -> Unit,
    onSpeak: () -> Unit,
    onShare: () -> Unit,
    onRegenerate: (() -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onReport: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    if (message.role == Role.USER) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.End) {
            val images = message.allImages
            if (images.size == 1) {
                val path = images.first()
                val bitmap = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
                if (bitmap != null) {
                    Image(
                        bitmap, contentDescription = "Angehängtes Bild",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .padding(bottom = 6.dp)
                            .size(180.dp)
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            } else if (images.size > 1) {
                // Mehrere Bilder als kleine Kacheln
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(bottom = 6.dp).widthIn(max = 280.dp)
                ) {
                    images.forEachIndexed { i, path ->
                        val bitmap = remember(path) {
                            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
                        }
                        if (bitmap != null) {
                            Image(
                                bitmap, contentDescription = "Angehängtes Bild ${i + 1} von ${images.size}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(88.dp).clip(RoundedCornerShape(12.dp))
                            )
                        }
                    }
                }
            }
            Surface(
                shape = RoundedCornerShape(20.dp, 20.dp, 6.dp, 20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .widthIn(max = 320.dp)
                    .pointerInput(onEdit) { detectTapGestures(onLongPress = { onEdit?.invoke() }) }
            ) {
                Text(
                    message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                )
            }
            if (onEdit != null) {
                TextButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, null, Modifier.size(14.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("Bearbeiten", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth()) {
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(30.dp)) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Outlined.AutoAwesome, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(Modifier.size(10.dp))
            Column(Modifier.weight(1f)) {
                if (message.text.isEmpty() && streaming) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.size(8.dp))
                        Text("Denke nach …", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    MarkdownText(
                        message.text,
                        color = if (message.isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        onCopyCode = onCopy,
                    )
                    // Von der KI erzeugte Diagramme (Code ausführen)
                    message.allImages.forEachIndexed { i, path ->
                        val bmp = remember(path) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
                        if (bmp != null) {
                            Image(
                                bmp, contentDescription = "Bild ${i + 1} – antippen zum Teilen oder Speichern",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.padding(top = 8.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                    .clickable { context.shareImage(File(path)) }
                            )
                        }
                    }
                }
                AnimatedVisibility(!streaming && message.text.isNotEmpty()) {
                    // Bei schmalen Bildschirmen seitlich verschiebbar, damit alle Knöpfe erreichbar bleiben
                    Row(horizontalArrangement = Arrangement.spacedBy(0.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                        IconButton(onClick = { onCopy(message.text) }) {
                            Icon(Icons.Outlined.ContentCopy, "Kopieren", Modifier.size(18.dp))
                        }
                        // Links der Antwort öffnen oder kopieren (nur sichtbar, wenn es welche gibt)
                        if (!message.isError) eu.kigenc.app.ui.components.LinksButton(message.text, 18)
                        // Melden weit vorne, damit es ohne Verschieben sichtbar ist (Google-Play-Pflicht)
                        if (onReport != null) {
                            IconButton(onClick = onReport) {
                                Icon(Icons.Outlined.Flag, "Inhalt melden", Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onSpeak) {
                            Icon(
                                if (speaking) Icons.Outlined.StopCircle else Icons.Outlined.RecordVoiceOver,
                                if (speaking) "Vorlesen stoppen" else "Vorlesen",
                                Modifier.size(18.dp)
                            )
                        }
                        IconButton(onClick = onShare) {
                            Icon(Icons.Outlined.Share, "Teilen", Modifier.size(18.dp))
                        }
                        if (!message.isError) eu.kigenc.app.ui.components.LivePreviewButton(message.text, 18)
                        if (!message.isError) eu.kigenc.app.ui.components.ExportButton(message.text, 18)
                        if (onRegenerate != null) {
                            IconButton(onClick = onRegenerate) {
                                Icon(Icons.Outlined.Refresh, "Antwort neu erzeugen", Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InputBar(
    text: String,
    onTextChange: (String) -> Unit,
    attachedImages: List<String>,
    webSearch: Boolean?,
    onToggleWeb: () -> Unit,
    codeRun: Boolean?,
    onToggleCode: () -> Unit,
    thinking: Boolean,
    onToggleThinking: () -> Unit,
    imageGen: Boolean,
    onToggleImage: () -> Unit,
    answerStyle: String,
    onAnswerStyle: (String) -> Unit,
    streaming: Boolean,
    allowImages: Boolean,
    placeholder: String,
    onRemoveImage: (String) -> Unit,
    onPickImage: () -> Unit,
    onCamera: () -> Unit,
    onMic: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, modifier = modifier) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (attachedImages.isNotEmpty()) {
                androidx.compose.foundation.lazy.LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(bottom = 8.dp)
                ) {
                    items(attachedImages.size) { i ->
                        val path = attachedImages[i]
                        val bitmap = remember(path) {
                            BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = 4 })?.asImageBitmap()
                        }
                        Box {
                            if (bitmap != null) {
                                Image(
                                    bitmap, contentDescription = "Ausgewähltes Bild ${i + 1}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(84.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                )
                            }
                            FilledIconButton(
                                onClick = { onRemoveImage(path) },
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(26.dp)
                            ) { Icon(Icons.Filled.Close, "Bild ${i + 1} entfernen", Modifier.size(16.dp)) }
                        }
                    }
                }
                if (attachedImages.size > 1) {
                    Text(
                        "${attachedImages.size} Bilder werden zusammen an die KI geschickt",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                }
            }
            if (webSearch == true || codeRun == true || thinking || imageGen) {
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 4.dp)) {
                    if (webSearch == true) item { ModeChip("Websuche", Icons.Outlined.Language, onToggleWeb) }
                    if (codeRun == true) item { ModeChip("Code ausführen", Icons.Outlined.Calculate, onToggleCode) }
                    if (thinking) item { ModeChip("Gründlich nachdenken", Icons.Outlined.Psychology, onToggleThinking) }
                    if (imageGen) item { ModeChip("Bild erzeugen", Icons.Outlined.Brush, onToggleImage) }
                }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                if (allowImages) {
                    var menu by remember { mutableStateOf(false) }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Outlined.AddPhotoAlternate, contentDescription = "Bild hinzufügen")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text("Aus Galerie (auch mehrere)") },
                                leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                                onClick = { menu = false; onPickImage() }
                            )
                            DropdownMenuItem(
                                text = { Text("Foto aufnehmen") },
                                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null) },
                                onClick = { menu = false; onCamera() }
                            )
                        }
                    }
                }
                if (codeRun != null && webSearch != null) {
                    // Werkzeuge wie bei Claude: Websuche, Code ausführen, Gründlich nachdenken, Antwortstil
                    var tools by remember { mutableStateOf(false) }
                    val active = webSearch || codeRun || thinking || imageGen || answerStyle != "normal"
                    Box {
                        IconButton(onClick = { tools = true }) {
                            Icon(
                                Icons.Outlined.Tune,
                                contentDescription = "Werkzeuge: Websuche, Code ausführen, Nachdenken, Bild erzeugen, Antwortstil",
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(expanded = tools, onDismissRequest = { tools = false }) {
                            ToolToggleItem("Websuche", "Aktuelle Infos mit Quellen", Icons.Outlined.Language, webSearch) { onToggleWeb(); tools = false }
                            ToolToggleItem("Code ausführen", "Rechnen, Daten, Diagramme", Icons.Outlined.Calculate, codeRun) { onToggleCode(); tools = false }
                            ToolToggleItem("Gründlich nachdenken", "Magistral – langsamer, sorgfältiger", Icons.Outlined.Psychology, thinking) { onToggleThinking(); tools = false }
                            ToolToggleItem("Bild erzeugen", "Die KI malt, was du beschreibst", Icons.Outlined.Brush, imageGen) { onToggleImage(); tools = false }
                            androidx.compose.material3.HorizontalDivider()
                            Text("Antwortstil", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                            eu.kigenc.app.data.ANSWER_STYLES.forEach { (id, label, _) ->
                                DropdownMenuItem(
                                    text = { Text(label) },
                                    leadingIcon = { androidx.compose.material3.RadioButton(selected = id == answerStyle, onClick = null) },
                                    onClick = { onAnswerStyle(id); tools = false }
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = onTextChange,
                    placeholder = {
                        Text(
                            when {
                                imageGen -> "Beschreibe dein Bild …"
                                webSearch == true -> "Frag mit Websuche …"
                                codeRun == true -> "Rechnen, auswerten, Diagramm …"
                                else -> placeholder
                            },
                            maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    },
                    maxLines = 6,
                    // Kamera direkt im Eingabefeld (wie bei Messengern), solange noch nichts getippt ist
                    trailingIcon = if (allowImages && text.isBlank() && !streaming) {
                        {
                            IconButton(onClick = onCamera) {
                                Icon(Icons.Outlined.PhotoCamera, contentDescription = "Foto aufnehmen", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    } else null,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                    ),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.size(6.dp))
                when {
                    streaming -> FilledIconButton(onClick = onStop, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Filled.Stop, contentDescription = "Stopp")
                    }
                    text.isBlank() && attachedImages.isEmpty() -> FilledIconButton(onClick = onMic, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Filled.Mic, contentDescription = "Spracheingabe")
                    }
                    else -> FilledIconButton(onClick = onSend, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Senden")
                    }
                }
            }
            if (!streaming) {
                Text(
                    "KI kann Fehler machen. Wichtige Infos bitte prüfen.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(top = 4.dp)
                )
            } else {
                TextButton(onClick = onStop, modifier = Modifier.align(Alignment.CenterHorizontally)) {
                    Text("Antwort wird erzeugt … Stoppen")
                }
            }
        }
    }
}

/**
 * Zeitraum-Überschrift für den Chat-Verlauf: Heute, Gestern, Letzte 7 Tage, Letzte 30 Tage, Älter.
 * Gerechnet in Kalendertagen der Geräte-Zeitzone.
 */
private fun historyPeriod(time: Long, now: Long): String {
    fun startOfDay(t: Long): Long = Calendar.getInstance().apply {
        timeInMillis = t
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    val today = startOfDay(now)
    val day = startOfDay(time)
    // Rundung fängt Zeitumstellungen (23/25-Stunden-Tage) ab
    val days = Math.round((today - day) / 86_400_000.0)
    return when {
        days <= 0 -> "Heute"
        days == 1L -> "Gestern"
        days < 7 -> "Letzte 7 Tage"
        days < 30 -> "Letzte 30 Tage"
        else -> "Älter"
    }
}

/**
 * Fundstelle für die Verlaufssuche: Ausschnitt rund um den ersten Treffer in den Nachrichten,
 * Suchbegriff hervorgehoben. Null, wenn nichts gesucht wird oder nur der Titel passt.
 */
private fun historySnippet(conv: Conversation, query: String, highlight: SpanStyle): AnnotatedString? {
    if (query.isEmpty()) return null
    val msg = conv.messages.firstOrNull { it.text.contains(query, ignoreCase = true) } ?: return null
    val text = msg.text.replace(Regex("\\s+"), " ").trim()
    val idx = text.indexOf(query, ignoreCase = true)
    if (idx < 0) return null
    val start = (idx - 40).coerceAtLeast(0)
    val end = (idx + query.length + 80).coerceAtMost(text.length)
    val hits = conv.messages.sumOf { m ->
        var n = 0
        var i = m.text.indexOf(query, ignoreCase = true)
        while (i >= 0) { n++; i = m.text.indexOf(query, i + query.length, ignoreCase = true) }
        n
    }
    return buildAnnotatedString {
        if (msg.role == Role.USER) append("Du: ") else append("KI: ")
        if (start > 0) append("…")
        append(text.substring(start, idx))
        withStyle(highlight) { append(text.substring(idx, idx + query.length)) }
        append(text.substring(idx + query.length, end))
        if (end < text.length) append("…")
        if (hits > 1) append("  ($hits Treffer)")
    }
}

/** Aktiver Modus über dem Eingabefeld – Antippen schaltet ihn aus. */
@Composable
private fun ModeChip(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onOff: () -> Unit) {
    androidx.compose.material3.InputChip(
        selected = true,
        onClick = onOff,
        label = { Text(label) },
        leadingIcon = { Icon(icon, null, Modifier.size(16.dp)) },
        trailingIcon = { Icon(Icons.Filled.Close, "$label ausschalten", Modifier.size(16.dp)) },
    )
}

@Composable
private fun ToolToggleItem(label: String, sub: String, icon: androidx.compose.ui.graphics.vector.ImageVector, on: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = { Column { Text(label); Text(sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
        leadingIcon = { Icon(icon, null, tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant) },
        trailingIcon = { androidx.compose.material3.Checkbox(checked = on, onCheckedChange = null) },
        onClick = onClick,
    )
}

/** Eingabefeld direkt unter der letzten Antwort (zusätzlich zur Leiste unten), um ohne Umweg weiterzuarbeiten. */
@Composable
private fun InlineFollowUp(placeholder: String, onSend: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun send() {
        val t = text.trim()
        if (t.isNotEmpty()) { onSend(t); text = "" }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            placeholder = { Text(placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            maxLines = 6,
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { send() }),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.weight(1f).semantics { contentDescription = eu.kigenc.app.i18n.I18n.tr(placeholder) },
        )
        Spacer(Modifier.size(6.dp))
        FilledIconButton(onClick = { send() }, enabled = text.isNotBlank(), modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = eu.kigenc.app.i18n.I18n.tr("Senden"))
        }
    }
}
