@file:OptIn(ExperimentalMaterial3Api::class)

package eu.kigenc.app.ui.studio

import eu.kigenc.app.ui.components.SpeechInputButton
import eu.kigenc.app.ui.components.AnnounceWhenFinished
import eu.kigenc.app.ui.components.a11yLabel
import eu.kigenc.app.ui.components.asHeading
import eu.kigenc.app.ui.components.SpeechLanguageChip
import eu.kigenc.app.ui.components.appendSpoken
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.AttachFile
import androidx.compose.material.icons.outlined.Collections
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.AssistChip
import androidx.compose.material3.InputChip
import androidx.compose.ui.text.style.TextOverflow
import eu.kigenc.app.data.Attachment
import eu.kigenc.app.data.AttachmentKind
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.StopCircle
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import eu.kigenc.app.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kigenc.app.app
import eu.kigenc.app.ui.components.MarkdownText
import eu.kigenc.app.ui.components.ReportDialog
import eu.kigenc.app.ui.components.rememberCopyToClipboard
import eu.kigenc.app.ui.components.shareImage
import eu.kigenc.app.ui.components.shareText

/** Zielsprachen der Übersetzung – dieselben 31 wie auf der Startseite. */
private val LANGUAGES = listOf(
    "Englisch", "Französisch", "Spanisch", "Italienisch", "Niederländisch", "Polnisch", "Portugiesisch", "Türkisch", "Ukrainisch", "Griechisch", "Tschechisch", "Deutsch",
    "Dänisch", "Schwedisch", "Norwegisch", "Finnisch", "Ungarisch", "Rumänisch", "Kroatisch", "Bulgarisch", "Slowakisch", "Slowenisch", "Estnisch", "Lettisch",
    "Litauisch", "Russisch", "Arabisch", "Chinesisch", "Japanisch", "Koreanisch", "Hindi",
)

private val STYLES = listOf(
    "Fotorealistisch", "Comic", "Illustration", "Aquarell", "Ölgemälde", "Pop-Art", "Impressionismus",
    "3D-Render", "Anime", "Pixel-Art", "Minimalistisch", "Skizze", "Vintage-Foto", "Fantasy"
)

@Composable
fun StudioScreen(vm: StudioViewModel, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var imagePrompt by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(state.error) {
        state.error?.let {
            snackbar.showSnackbar(eu.kigenc.app.i18n.I18n.tr(it))
            vm.clearError()
        }
    }

    // Weiterarbeiten: Eingabeleiste unten fest, sobald ein Text-Ergebnis da ist (wie bei Claude)
    val followUp = eu.kigenc.app.ui.components.rememberFollowUpController()
    androidx.compose.runtime.CompositionLocalProvider(eu.kigenc.app.ui.components.LocalFollowUp provides followUp) {
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (tab == 0) eu.kigenc.app.ui.components.FollowUpBar(followUp) },
        topBar = {
            Column {
                TopAppBar(
                    title = { Text("Studio", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = {
                        if (onBack != null) IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Zurück")
                        }
                    },
                )
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(
                        selected = tab == 0, onClick = { tab = 0 },
                        text = { Text("Texte") }, icon = { Icon(Icons.Outlined.TextFields, null) }
                    )
                    Tab(
                        selected = tab == 1, onClick = { tab = 1 },
                        text = { Text("Bilder") }, icon = { Icon(Icons.Outlined.Palette, null) }
                    )
                }
            }
        }
    ) { padding ->
        when (tab) {
            0 -> TextStudio(
                state = state,
                vm = vm,
                contentPadding = padding,
                onUseAsImagePrompt = {
                    imagePrompt = it
                    tab = 1
                }
            )
            else -> ImageStudio(
                state = state,
                vm = vm,
                prompt = imagePrompt,
                onPromptChange = { imagePrompt = it },
                contentPadding = padding,
            )
        }
    }
    }
}

@Composable
private fun TextStudio(
    state: StudioUiState,
    vm: StudioViewModel,
    contentPadding: PaddingValues,
    onUseAsImagePrompt: (String) -> Unit,
) {
    val context = LocalContext.current
    val tts = context.app.tts
    val speakingId by tts.speakingId.collectAsStateWithLifecycle()
    val copy = rememberCopyToClipboard()
    var input by rememberSaveable { mutableStateOf("") }
    var reportText by remember { mutableStateOf<String?>(null) }
    reportText?.let { ReportDialog(contentExcerpt = it, kind = "Text", onDismiss = { reportText = null }) }
    var targetLanguage by rememberSaveable { mutableStateOf("Englisch") }
    var speechLang by rememberSaveable { mutableStateOf(eu.kigenc.app.i18n.I18n.speechTag()) }
    AnnounceWhenFinished(state.textBusy, state.error == null && state.textOutput.isNotEmpty(), "Text fertig – Ergebnis unten")

    LazyColumn(
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(TEXT_TEMPLATES, key = { it.id }) { t ->
                    FilterChip(
                        selected = state.template.id == t.id,
                        onClick = { vm.selectTemplate(t) },
                        label = { Text(t.title) },
                        leadingIcon = { Icon(t.icon, null, Modifier.size(18.dp)) }
                    )
                }
            }
        }
        item {
          Column {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                placeholder = { Text(state.template.hint) },
                minLines = 4,
                maxLines = 12,
                shape = RoundedCornerShape(16.dp),
                trailingIcon = {
                    val translating = state.template.id == "translate"
                    SpeechInputButton(
                        prompt = if (translating) "Sprich den Text, der übersetzt werden soll …" else "Sprich jetzt …",
                        languageTag = if (translating) speechLang else null,
                        onText = { input = appendSpoken(input, it) },
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            )
            // Beim Übersetzen: Sprache wählen, in der ins Mikrofon gesprochen wird
            if (state.template.id == "translate") {
                SpeechLanguageChip(speechLang, { speechLang = it }, Modifier.padding(horizontal = 16.dp))
            }
          }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp)) {
                AttachmentPickers(busy = state.attachBusy, onPicked = { kind, uris -> vm.addAttachments(kind, uris) })
                AttachmentChips(state.attachments, onRemove = vm::removeAttachment)
                if (state.attachments.isNotEmpty()) {
                    val imageCount = state.attachments.sumOf { it.images.size }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${state.attachments.size} Anhang/Anhänge" +
                                if (imageCount > StudioViewModel.MAX_IMAGES) " · ${StudioViewModel.MAX_IMAGES} von $imageCount Bildern werden gleichmäßig verteilt gesendet" else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = vm::clearAttachments) { Text("Alle entfernen") }
                    }
                }
            }
        }
        if (state.template.id == "translate") {
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(LANGUAGES) { lang ->
                        FilterChip(selected = targetLanguage == lang, onClick = { targetLanguage = lang }, label = { Text(lang) })
                    }
                }
            }
        }
        item {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                if (state.textBusy) {
                    OutlinedButton(onClick = vm::stopText) { Text("Stoppen") }
                    Spacer(Modifier.size(12.dp))
                    CircularProgressIndicator(Modifier.size(22.dp).a11yLabel("Wird erstellt …"), strokeWidth = 2.dp)
                } else {
                    Button(
                        onClick = { vm.generateText(input, targetLanguage) },
                        enabled = input.isNotBlank() || state.attachments.isNotEmpty()
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text("Generieren")
                    }
                }
            }
        }
        if (state.textOutput.isNotEmpty()) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "Ergebnis",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.asHeading().padding(bottom = 4.dp)
                        )
                        MarkdownText(state.textOutput, onCopyCode = copy)
                        if (!state.textBusy) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { copy(state.textOutput) }) {
                                    Icon(Icons.Outlined.ContentCopy, "Kopieren", Modifier.size(20.dp))
                                }
                                IconButton(onClick = {
                                    if (speakingId == "studio") tts.stop() else tts.speak("studio", state.textOutput)
                                }) {
                                    Icon(
                                        if (speakingId == "studio") Icons.Outlined.StopCircle else Icons.Outlined.RecordVoiceOver,
                                        if (speakingId == "studio") "Vorlesen stoppen" else "Vorlesen", Modifier.size(20.dp)
                                    )
                                }
                                IconButton(onClick = { context.shareText(state.textOutput) }) {
                                    Icon(Icons.Outlined.Share, "Teilen", Modifier.size(20.dp))
                                }
                                eu.kigenc.app.ui.components.LivePreviewButton(state.textOutput)
                                eu.kigenc.app.ui.components.ExportButton(state.textOutput)
                                IconButton(onClick = { reportText = state.textOutput }) {
                                    Icon(Icons.Outlined.Flag, "Inhalt melden", Modifier.size(20.dp))
                                }
                                if (state.template.id == "imgprompt") {
                                    Spacer(Modifier.weight(1f))
                                    FilledTonalButton(onClick = { onUseAsImagePrompt(state.textOutput.trim()) }) {
                                        Icon(Icons.Outlined.PhotoLibrary, null, Modifier.size(18.dp))
                                        Spacer(Modifier.size(6.dp))
                                        Text("Bild erzeugen")
                                    }
                                }
                            }
                            // Weiterarbeiten: weitere Anweisungen zum Text
                            eu.kigenc.app.ui.components.ResultFollowUp(state.textOutput, state.template.title)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ImageStudio(
    state: StudioUiState,
    vm: StudioViewModel,
    prompt: String,
    onPromptChange: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    val context = LocalContext.current
    var style by rememberSaveable { mutableStateOf<String?>(null) }
    var fullscreen by remember { mutableStateOf<GeneratedImageItem?>(null) }
    var reportImage by remember { mutableStateOf<String?>(null) }
    reportImage?.let { ReportDialog(contentExcerpt = "Bild zum Prompt: $it", kind = "Bild", onDismiss = { reportImage = null }) }
    AnnounceWhenFinished(state.imageBusy, state.error == null && state.images.isNotEmpty(), "Bild fertig")

    LazyColumn(
        contentPadding = PaddingValues(
            start = 16.dp, end = 16.dp,
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OutlinedTextField(
                value = prompt,
                onValueChange = onPromptChange,
                placeholder = { Text("Beschreibe dein Bild, z. B. „Ein Leuchtturm an der Ostsee bei Sonnenuntergang“") },
                minLines = 3,
                maxLines = 8,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            AttachmentPickers(
                busy = state.attachBusy,
                kinds = listOf(AttachmentKind.PHOTO, AttachmentKind.VIDEO),
                labelPrefix = "Vorlage: ",
                multiple = true,
                onPicked = { kind, uris -> vm.addAttachments(kind, uris, forImage = true) }
            )
            if (state.imageReferences.isNotEmpty()) {
                AttachmentChips(state.imageReferences, onRemove = vm::removeImageReference)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${state.imageReferences.size} Vorlage(n). Die KI nutzt sie gemeinsam für das neue Bild.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = vm::clearImageReferences) { Text("Alle entfernen") }
                }
            }
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(STYLES) { s ->
                    FilterChip(
                        selected = style == s,
                        onClick = { style = if (style == s) null else s },
                        label = { Text(s) }
                    )
                }
            }
        }
        item {
            Column {
                Button(
                    onClick = {
                        val full = if (style != null) "$prompt\nStil: $style" else prompt
                        vm.generateImage(full.ifBlank { "Neue Variante dieser Vorlage" })
                    },
                    enabled = (prompt.isNotBlank() || state.imageReferences.isNotEmpty()) && !state.imageBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Palette, null, Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(if (state.imageBusy) "Bild wird gemalt …" else "Bild erzeugen")
                }
                if (state.imageBusy) {
                    Spacer(Modifier.height(8.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth().a11yLabel("Bild wird gemalt …"))
                    Text(
                        "Das dauert meist 10–30 Sekunden.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }
        }
        state.imageStatus?.let { st ->
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(12.dp)) {
                        Text(st, color = MaterialTheme.colorScheme.onSecondaryContainer)
                        state.referenceDescription?.let { d ->
                            Text(
                                "So hat die KI deine Vorlagen erkannt:",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(top = 8.dp).asHeading()
                            )
                            Text(d, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                            if (!state.hasFaithfulEditing) {
                                Text(
                                    "Hinweis: Ohne Black-Forest-Labs-Schlüssel malt die KI nach dieser Beschreibung ein neues Bild – " +
                                        "deine Fotos selbst werden nicht eingefügt.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(top = 6.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        if (state.images.isEmpty() && !state.imageBusy) {
            item {
                Text(
                    "Bilder werden von Mistral AI mit dem Modell FLUX von Black Forest Labs (Freiburg) erzeugt " +
                        "und nur auf deinem Gerät gespeichert.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        items(state.images, key = { it.file.absolutePath }) { item ->
            val bitmap = remember(item.file) {
                val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                BitmapFactory.decodeFile(item.file.absolutePath, opts)?.asImageBitmap()
            }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                if (bitmap != null) {
                    Image(
                        bitmap,
                        contentDescription = item.prompt.ifBlank { "Erzeugtes Bild" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(bitmap.width.toFloat() / bitmap.height.coerceAtLeast(1))
                            .clip(RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp))
                            .clickable(onClickLabel = eu.kigenc.app.i18n.I18n.tr("Groß anzeigen")) { fullscreen = item }
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    Text(
                        item.prompt.ifBlank { item.file.name },
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        modifier = Modifier
                            .weight(1f)
                            .padding(start = 8.dp)
                    )
                    IconButton(onClick = { vm.saveToGallery(item) }) { Icon(Icons.Outlined.Download, "In Galerie speichern") }
                    IconButton(onClick = { context.shareImage(item.file) }) { Icon(Icons.Outlined.Share, "Teilen") }
                    IconButton(onClick = { reportImage = item.prompt.ifBlank { item.file.name } }) { Icon(Icons.Outlined.Flag, "Bild melden") }
                    IconButton(onClick = { vm.deleteImage(item) }) { Icon(Icons.Outlined.Delete, "Löschen") }
                }
            }
        }
    }

    fullscreen?.let { item ->
        Dialog(onDismissRequest = { fullscreen = null }) {
            val bitmap = remember(item.file) { BitmapFactory.decodeFile(item.file.absolutePath)?.asImageBitmap() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 200.dp)
                    .clickable(onClickLabel = eu.kigenc.app.i18n.I18n.tr("Schließen")) { fullscreen = null },
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap, contentDescription = item.prompt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                    )
                }
            }
        }
    }
}


/** Buttons zum Hinzufügen von Fotos, Videos oder Dateien – auf Wunsch mehrere auf einmal. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentPickers(
    busy: Boolean,
    onPicked: (AttachmentKind?, List<Uri>) -> Unit,
    kinds: List<AttachmentKind> = AttachmentKind.entries,
    labelPrefix: String = "",
    multiple: Boolean = true,
) {
    // Mehrfachauswahl (bis zu 10) bzw. Einzelauswahl
    val photosMulti = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { onPicked(AttachmentKind.PHOTO, it) }
    val videosMulti = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(5)) { onPicked(AttachmentKind.VIDEO, it) }
    val mixedMulti = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { onPicked(null, it) }
    val filesMulti = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { onPicked(AttachmentKind.FILE, it) }
    val photoSingle = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> onPicked(AttachmentKind.PHOTO, listOf(u)) } }
    val takePhoto = eu.kigenc.app.ui.components.rememberTakePhoto { u -> onPicked(AttachmentKind.PHOTO, listOf(u)) }
    val videoSingle = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let { u -> onPicked(AttachmentKind.VIDEO, listOf(u)) } }
    val fileTypes = arrayOf(
        "application/pdf", "text/*", "application/json",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "image/*", "video/*", "*/*"
    )
    val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
    val videos = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)

    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        kinds.forEach { kind ->
            AssistChip(
                onClick = {
                    when (kind) {
                        AttachmentKind.PHOTO -> if (multiple) photosMulti.launch(images) else photoSingle.launch(images)
                        AttachmentKind.VIDEO -> if (multiple) videosMulti.launch(videos) else videoSingle.launch(videos)
                        AttachmentKind.FILE -> filesMulti.launch(fileTypes)
                    }
                },
                enabled = !busy,
                label = { Text(labelPrefix + if (multiple && kind != AttachmentKind.FILE) kind.label + "s" else kind.label + if (multiple) "en" else "") },
                leadingIcon = {
                    Icon(
                        when (kind) {
                            AttachmentKind.PHOTO -> Icons.Outlined.AddPhotoAlternate
                            AttachmentKind.VIDEO -> Icons.Outlined.VideoLibrary
                            AttachmentKind.FILE -> Icons.Outlined.AttachFile
                        },
                        null, Modifier.size(18.dp)
                    )
                }
            )
        }
        if (AttachmentKind.PHOTO in kinds) {
            AssistChip(
                onClick = takePhoto,
                enabled = !busy,
                label = { Text(labelPrefix + "Kamera") },
                leadingIcon = { Icon(Icons.Outlined.PhotoCamera, null, Modifier.size(18.dp)) }
            )
        }
        if (multiple) {
            AssistChip(
                onClick = { mixedMulti.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) },
                enabled = !busy,
                label = { Text("Mehr Bilder & Videos") },
                leadingIcon = { Icon(Icons.Outlined.Collections, null, Modifier.size(18.dp)) }
            )
        }
        if (busy) CircularProgressIndicator(Modifier.size(20.dp).a11yLabel("Anhänge werden geladen …"), strokeWidth = 2.dp)
    }
}

/** Zeigt hinzugefügte Anhänge als Chips mit Vorschaubild und Entfernen-Symbol. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AttachmentChips(list: List<Attachment>, onRemove: (String) -> Unit) {
    if (list.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        list.forEach { a ->
            InputChip(
                selected = false,
                onClick = { onRemove(a.id) },
                label = {
                    Column {
                        Text(a.name, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 180.dp))
                        if (a.note.isNotBlank()) {
                            Text(a.note, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 180.dp))
                        }
                    }
                },
                avatar = {
                    val thumb = a.thumbnail
                    if (thumb != null) {
                        Image(
                            thumb.asImageBitmap(), null, contentScale = ContentScale.Crop,
                            modifier = Modifier.size(28.dp).clip(RoundedCornerShape(6.dp))
                        )
                    } else {
                        Icon(Icons.Outlined.Description, null, Modifier.size(20.dp))
                    }
                },
                trailingIcon = { Icon(Icons.Filled.Close, "Entfernen", Modifier.size(18.dp)) },
            )
        }
    }
}
