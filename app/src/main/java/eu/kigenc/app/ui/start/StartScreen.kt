@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package eu.kigenc.app.ui.start

import android.content.Intent
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import eu.kigenc.app.i18n.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kigenc.app.R
import eu.kigenc.app.ui.components.IconTile
import eu.kigenc.app.ui.components.MarkdownText
import eu.kigenc.app.ui.components.SectionLabel
import eu.kigenc.app.ui.components.SpeechInputButton
import eu.kigenc.app.ui.components.SpeechLanguageChip
import eu.kigenc.app.ui.components.appendSpoken
import eu.kigenc.app.ui.components.shareImage
import eu.kigenc.app.ui.tools.FileImage
import eu.kigenc.app.ui.tools.ResultCard
import eu.kigenc.app.ui.tools.Tool
import eu.kigenc.app.ui.tools.toolPadding
import java.util.Locale
import eu.kigenc.app.ui.components.asHeading

/**
 * Startseite: Hier beschreibt man in eigenen Worten (oder Schritt für Schritt), was man machen möchte.
 * Die KI ordnet den Wunsch zu, man verfeinert die Auswahl und startet den fertigen Auftrag.
 */
@Composable
fun StartScreen(
    vm: StartViewModel,
    onOpenTool: (Tool) -> Unit,
    modifier: Modifier = Modifier,
    onShowAll: () -> Unit = {},
) {
    val category by vm.category.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(eu.kigenc.app.i18n.I18n.tr(it)); vm.clearMessage() }
    }
    BackHandler(enabled = category != null) { vm.choose(null) }

    // Weiterarbeiten: Eingabeleiste unten fest, sobald ein Ergebnis da ist (wie bei Claude)
    val followUp = eu.kigenc.app.ui.components.rememberFollowUpController()
    androidx.compose.runtime.CompositionLocalProvider(eu.kigenc.app.ui.components.LocalFollowUp provides followUp) {
    Scaffold(
        modifier = modifier,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { if (category != null) eu.kigenc.app.ui.components.FollowUpBar(followUp) },
        topBar = {
            TopAppBar(
                navigationIcon = {
                    if (category != null) IconButton(onClick = { vm.choose(null) }) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") }
                },
                title = { Text(category?.let { "${it.emoji} ${it.title}" } ?: "KI-GenC", fontWeight = FontWeight.SemiBold) },
                actions = {
                    if (category != null) TextButton(onClick = vm::reset) { Text("Neu") }
                }
            )
        }
    ) { inner ->
        val cat = category
        if (cat == null) StartHome(vm, inner, onShowAll) else StartDefine(vm, cat, inner, onOpenTool)
    }
    }
}

@Composable
private fun StartHome(vm: StartViewModel, inner: PaddingValues, onShowAll: () -> Unit) {
    val wish by vm.wish.collectAsStateWithLifecycle()
    val defining by vm.defining.collectAsStateWithLifecycle()
    val recent by vm.recent.collectAsStateWithLifecycle()
    var renaming by remember { mutableStateOf<eu.kigenc.app.data.RecentStart?>(null) }
    var renameText by remember { mutableStateOf("") }
    val speech = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let {
            vm.wish.value = listOf(vm.wish.value, it).filter { s -> s.isNotBlank() }.joinToString(" ")
        }
    }

    LazyColumn(contentPadding = toolPadding(inner), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Was möchtest du machen?", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.asHeading())
                Text("Schreib es in eigenen Worten – die KI wählt den passenden Weg.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Eingabekarte: Wunsch, Mikrofon und „Los“ in einem Feld
        item {
            Surface(
                shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Column(Modifier.padding(start = 2.dp, end = 12.dp, top = 2.dp, bottom = 12.dp)) {
                    TextField(
                        value = wish, onValueChange = { vm.wish.value = it },
                        placeholder = { Text("z. B. „Eine freundliche E-Mail an meinen Vermieter, dass die Heizung seit Montag ausgefallen ist“") },
                        minLines = 2, maxLines = 8,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 10.dp)) {
                        FilledTonalIconButton(onClick = {
                            runCatching {
                                speech.launch(
                                    Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                        .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                                        .putExtra(RecognizerIntent.EXTRA_PROMPT, "Was möchtest du machen?")
                                )
                            }
                        }) { Icon(Icons.Outlined.Mic, "Spracheingabe") }
                        Spacer(Modifier.weight(1f))
                        Button(onClick = vm::define, enabled = wish.isNotBlank() && !defining) {
                            Text("Los", fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.width(6.dp))
                            Icon(Icons.Outlined.ArrowUpward, null, Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
        if (defining) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Die KI ordnet deinen Wunsch ein …",
                        modifier = Modifier.semantics { liveRegion = androidx.compose.ui.semantics.LiveRegionMode.Polite },
                    )
                }
            }
        }
        // Schnell starten: acht Kategorien als farbige Symbole; alles Weitere steht unter „Werkzeuge“
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                SectionLabel("Schnell starten", Modifier.weight(1f))
                TextButton(onClick = onShowAll) { Text("Alle anzeigen") }
            }
        }
        item {
            // Spaltenzahl passt sich der Breite an (hochkant 4, quer alle 8 in einer Reihe)
            androidx.compose.foundation.layout.BoxWithConstraints {
                val cols = if (maxWidth >= 640.dp) 8 else 4
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QUICK_START.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { c ->
                                Column(
                                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { vm.choose(c) }.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    IconTile(categoryIcon(c.id), categoryHue(c.id))
                                    Text(
                                        categoryShortTitle(c), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                                        maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                                    )
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        if (recent.isNotEmpty()) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    SectionLabel("Zuletzt genutzt", Modifier.weight(1f))
                    if (recent.any { !it.pinned }) TextButton(onClick = vm::clearRecent) { Text("Leeren") }
                }
            }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    recent.forEach { r ->
                        val c = categoryById(r.categoryId) ?: return@forEach
                        val summary = r.content.lineSequence().firstOrNull { it.isNotBlank() }?.trim()
                            ?: r.customPrompt?.lineSequence()?.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
                        val detail = c.groups.mapNotNull { g -> r.options[g.key] }.take(2).joinToString(" · ")
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Auftrag übernehmen") { vm.useRecent(r) }
                        ) {
                            Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconTile(categoryIcon(c.id), categoryHue(c.id), 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    if (r.name != null) Text(
                                        r.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    if (r.name == null) Text(
                                        c.title + if (detail.isNotBlank()) " · $detail" else "",
                                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                    if (r.name != null) Text(
                                        c.title + if (detail.isNotBlank()) " · $detail" else "",
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    ) else if (summary.isNotBlank()) Text(
                                        summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                    )
                                }
                                if (r.pinned) IconButton(onClick = { renaming = r; renameText = r.name ?: summary.take(eu.kigenc.app.data.RecentStarts.MAX_NAME) }) {
                                    Icon(Icons.Outlined.Edit, "Favorit umbenennen", Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.togglePinRecent(r) }) {
                                    if (r.pinned) Icon(
                                        Icons.Filled.PushPin, "Lösen (nicht mehr angeheftet)",
                                        Modifier.size(18.dp), tint = MaterialTheme.colorScheme.primary
                                    ) else Icon(Icons.Outlined.PushPin, "Als Favorit anheften", Modifier.size(18.dp))
                                }
                                IconButton(onClick = { vm.removeRecent(r) }) {
                                    Icon(Icons.Outlined.Close, "Aus „Zuletzt genutzt“ entfernen", Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    renaming?.let { r ->
        AlertDialog(
            onDismissRequest = { renaming = null },
            title = { Text("Favorit umbenennen") },
            text = {
                Column {
                    OutlinedTextField(
                        value = renameText,
                        onValueChange = { renameText = it.take(eu.kigenc.app.data.RecentStarts.MAX_NAME) },
                        singleLine = true, label = { Text("Name") }, modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        "Leer lassen, um wieder die erste Zeile des Auftrags anzuzeigen.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            },
            confirmButton = { TextButton(onClick = { vm.renameRecent(r, renameText); renaming = null }) { Text("Speichern") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("Abbrechen") } }
        )
    }
}

@Composable
private fun StartDefine(vm: StartViewModel, cat: StartCategory, inner: PaddingValues, onOpenTool: (Tool) -> Unit) {
    val context = LocalContext.current
    val options by vm.options.collectAsStateWithLifecycle()
    val content by vm.content.collectAsStateWithLifecycle()
    val extras by vm.extras.collectAsStateWithLifecycle()
    val custom by vm.customPrompt.collectAsStateWithLifecycle()
    val note by vm.note.collectAsStateWithLifecycle()
    val output by vm.output.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val status by vm.status.collectAsStateWithLifecycle()
    val image by vm.image.collectAsStateWithLifecycle()
    val sources by vm.sources.collectAsStateWithLifecycle()
    var showPrompt by rememberSaveable { mutableStateOf(false) }
    var speechLang by rememberSaveable { mutableStateOf(eu.kigenc.app.i18n.I18n.speechTag()) }

    LazyColumn(contentPadding = toolPadding(inner), verticalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.fillMaxSize()) {
        if (note.isNotBlank()) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                    Row(Modifier.padding(12.dp)) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                        Spacer(Modifier.width(8.dp))
                        Text(note, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        item {
            Column {
                Text("Kategorie", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    START_CATEGORIES.filter { it.mode != StartMode.TOOL }.forEach { c ->
                        FilterChip(selected = c.id == cat.id, onClick = { if (c.id != cat.id) vm.choose(c) }, label = { Text("${c.emoji} ${c.title}") })
                    }
                }
            }
        }
        item {
            val translating = cat.id == "translate"
            Column {
                OutlinedTextField(
                    content, vm::setContent, label = { Text(cat.contentLabel) }, placeholder = { Text(cat.contentHint) },
                    minLines = 3, maxLines = 12, modifier = Modifier.fillMaxWidth(),
                    trailingIcon = {
                        SpeechInputButton(
                            prompt = if (translating) "Sprich den Text, der übersetzt werden soll …" else "Sprich jetzt …",
                            languageTag = if (translating) speechLang else null,
                            onText = { vm.setContent(appendSpoken(content, it)) },
                        )
                    }
                )
                // Beim Übersetzen: Sprache wählen, in der ins Mikrofon gesprochen wird
                if (translating) SpeechLanguageChip(speechLang, { speechLang = it })
            }
        }
        cat.groups.forEach { g ->
            item(key = "g_${cat.id}_${g.key}") {
                Column {
                    Text(g.label, style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        g.options.forEach { opt ->
                            FilterChip(selected = options[g.key] == opt, onClick = { vm.setOption(g.key, opt) }, label = { Text(opt) })
                        }
                    }
                }
            }
        }
        cat.extras.forEach { f ->
            item(key = "e_${cat.id}_${f.key}") {
                OutlinedTextField(
                    extras[f.key].orEmpty(), { vm.setExtra(f.key, it) }, label = { Text(f.label) }, placeholder = { Text(f.hint) },
                    singleLine = false, maxLines = 3, modifier = Modifier.fillMaxWidth()
                )
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Column(Modifier.padding(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable(onClickLabel = if (showPrompt) "Auftrag ausblenden" else "Auftrag anzeigen") { showPrompt = !showPrompt }) {
                        Icon(Icons.Outlined.Description, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Dein Auftrag an die KI" + if (custom != null) " (bearbeitet)" else "", style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        Icon(if (showPrompt) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null)
                    }
                    if (showPrompt) {
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            custom ?: vm.builtPrompt(), { vm.customPrompt.value = it },
                            textStyle = MaterialTheme.typography.bodySmall, minLines = 4, modifier = Modifier.fillMaxWidth()
                        )
                        if (custom != null) TextButton(onClick = { vm.customPrompt.value = null }) { Text("Aus der Auswahl neu erstellen") }
                    } else {
                        Text(
                            vm.builtPrompt().lines().filter { it.isNotBlank() }.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 3
                        )
                    }
                }
            }
        }
        item {
          Column {
            Button(onClick = vm::run, enabled = !busy, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (busy) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)); Text(status.ifBlank { "Wird erstellt …" })
                } else {
                    Icon(Icons.Outlined.PlayArrow, null); Spacer(Modifier.width(8.dp)); Text("Ausführen", fontWeight = FontWeight.SemiBold)
                }
            }
            if (busy) TextButton(onClick = vm::stop, modifier = Modifier.fillMaxWidth()) { Text("Abbrechen") }
          }
        }
        image?.let { f ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FileImage(f, Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = vm::saveImage) { Icon(Icons.Outlined.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Speichern") }
                        OutlinedButton(onClick = { context.shareImage(f) }) { Icon(Icons.Outlined.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Teilen") }
                        OutlinedButton(onClick = { onOpenTool(Tool.PHOTO) }) { Text("Bearbeiten") }
                    }
                    if (output.isNotBlank()) MarkdownText(output)
                }
            }
        }
        if (image == null && (output.isNotEmpty() || (busy && cat.mode != StartMode.IMAGE))) {
            item { ResultCard(output, busy, "start_${cat.id}") }
        }
        if (sources.isNotEmpty()) {
            item {
                Column {
                    Text("Quellen", style = MaterialTheme.typography.labelLarge)
                    sources.forEach { (t, u) ->
                        Text(
                            "• $t", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 3.dp).clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(u))) }
                            }
                        )
                    }
                }
            }
        }
        if (output.isNotBlank() && !busy && image == null) {
            item {
                Text(
                    "Gespeichert unter Werkzeuge → Gespeicherte Ergebnisse. Ändere die Auswahl oben und tippe erneut auf „Ausführen“, um das Ergebnis anzupassen.",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
