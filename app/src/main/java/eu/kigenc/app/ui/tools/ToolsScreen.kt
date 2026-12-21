@file:OptIn(ExperimentalMaterial3Api::class)

package eu.kigenc.app.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.style.TextOverflow
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.ui.components.Hue
import eu.kigenc.app.ui.components.IconTile
import eu.kigenc.app.ui.components.SectionLabel
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Checklist
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import eu.kigenc.app.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.kigenc.app.app
import eu.kigenc.app.ui.components.asHeading

enum class Tool(val title: String, val subtitle: String, val icon: ImageVector, val group: String) {
    CODE("Code-Assistent", "Programme, Skripte und Automationen schreiben und erklären", Icons.Outlined.Code, "Entwicklung"),
    IDEAS("Ideen-Sammlung", "Momentaufnahme, Sprachmemo, Skizze, Zeitkapsel, Ideen kreuzen – mit KI-Schlagwörtern", Icons.Outlined.Lightbulb, "Kreativ"),
    PHOTO("Foto-Editor", "Fotos verbessern, Filter, KI-Neugestaltung", Icons.Outlined.PhotoFilter, "Bild & Medien"),
    VIDEO_ANALYSIS("Video analysieren", "Was passiert im Video? Inkl. Ton", Icons.Outlined.Movie, "Bild & Medien"),
    VIDEO_CREATE("Video erstellen", "Diashow-Video aus deinen Fotos", Icons.Outlined.Slideshow, "Bild & Medien"),
    PROMO_VIDEO("Werbevideo", "Kurze Werbeclips aus Fotos, Videos und Dateien – mit KI-Texten", Icons.Outlined.Campaign, "Bild & Medien"),
    MUSIC_KIT("Musik-Baukasten", "Eigene Hintergrundmusik aus Bausteinen – mit echten Instrumenten und freien Loops", Icons.Outlined.Piano, "Bild & Medien"),
    TRANSCRIBE("Audio-Transkription", "Sprache in Text, Protokoll, Zusammenfassung", Icons.Outlined.GraphicEq, "Bild & Medien"),
    DATA("Daten-Analyse", "Tabellen, Statistiken, Muster, Prognosen", Icons.Outlined.Insights, "Analyse & Daten"),
    TASKS("Aufgaben & Termine", "Planen, erinnern, in den Kalender eintragen", Icons.Outlined.Checklist, "Praktische Assistenz"),
    RESEARCH("Recherche", "Aktuelle Infos aus dem Web mit Quellen", Icons.Outlined.TravelExplore, "Praktische Assistenz"),
    SPORT("Sport", "Trainingspläne, Technik und Regeln für deine Sportart – von Laufen bis Kegeln", Icons.Outlined.FitnessCenter, "Praktische Assistenz"),
    RESULTS("Gespeicherte Ergebnisse", "Recherchen, Transkripte, Analysen und Pläne wiederfinden", Icons.Outlined.Inventory2, "Verlauf"),
}

@Composable
fun ToolsScreen(
    modifier: Modifier = Modifier,
    request: Tool? = null,
    onRequestHandled: () -> Unit = {},
    onOpenCode: () -> Unit = {},
    onOpenStudio: () -> Unit = {},
    ideaRequest: eu.kigenc.app.data.IdeaKind? = null,
    onIdeaRequestHandled: () -> Unit = {},
    focusNewTask: Boolean = false,
    onFocusNewTaskHandled: () -> Unit = {},
) {
    var current by rememberSaveable { mutableStateOf<Tool?>(null) }
    androidx.compose.runtime.LaunchedEffect(request) {
        if (request != null) {
            current = request
            onRequestHandled()
        }
    }
    BackHandler(enabled = current != null) { current = null }
    val app = LocalContext.current.app
    val session = eu.kigenc.app.ui.LocalSessionId.current
    val back = { current = null }

    when (current) {
        null -> ToolsHub(modifier, onOpenStudio) {
            if (it == Tool.CODE) {
                onOpenCode()
            } else {
                current = it
            }
        }
        Tool.CODE -> androidx.compose.runtime.LaunchedEffect(Unit) {
            current = null
            onOpenCode()
        }
        Tool.IDEAS -> {
            val vm: IdeasViewModel = viewModel(key = "tool_ideas_$session") { IdeasViewModel(app) }
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.refresh() }
            // Schnellerfassung (Widget): gleich eine neue Notiz bzw. ein neues Sprachmemo beginnen
            androidx.compose.runtime.LaunchedEffect(ideaRequest) {
                val kind = ideaRequest ?: return@LaunchedEffect
                vm.back()
                vm.open(IdeaScreen.Edit(kind))
                onIdeaRequestHandled()
            }
            IdeasScreen(vm, back, modifier)
        }
        Tool.PHOTO -> PhotoEditorScreen(viewModel(key = "tool_photo_$session") { PhotoEditorViewModel(app) }, back, modifier)
        Tool.VIDEO_ANALYSIS -> VideoAnalysisScreen(viewModel(key = "tool_video_$session") { VideoAnalysisViewModel(app) }, back, modifier)
        Tool.VIDEO_CREATE -> SlideshowScreen(viewModel(key = "tool_slideshow_$session") { SlideshowViewModel(app) }, back, modifier)
        Tool.PROMO_VIDEO -> PromoVideoScreen(viewModel(key = "tool_promo_$session") { PromoVideoViewModel(app) }, back, modifier)
        Tool.MUSIC_KIT -> MusicKitScreen(back, modifier)
        Tool.TRANSCRIBE -> TranscribeScreen(viewModel(key = "tool_transcribe_$session") { TranscribeViewModel(app) }, back, modifier)
        Tool.DATA -> DataScreen(viewModel(key = "tool_data_$session") { DataViewModel(app) }, back, modifier)
        Tool.TASKS -> TasksScreen(
            viewModel(key = "tool_tasks_$session") { TasksViewModel(app) }, back, modifier,
            focusNew = focusNewTask, onFocusHandled = onFocusNewTaskHandled,
        )
        Tool.RESEARCH -> ResearchScreen(viewModel(key = "tool_research_$session") { ResearchViewModel(app) }, back, modifier)
        Tool.SPORT -> SportScreen(viewModel(key = "tool_sport_$session") { SportViewModel(app) }, back, modifier)
        Tool.RESULTS -> {
            val vm: ResultsViewModel = viewModel(key = "tool_results_$session") { ResultsViewModel(app) }
            androidx.compose.runtime.LaunchedEffect(Unit) { vm.refresh() }
            ResultsScreen(vm, back, modifier)
        }
    }
}

/** Eintrag der Werkzeuge-Übersicht. */
private class HubEntry(val title: String, val subtitle: String, val icon: ImageVector, val hue: Hue, val open: () -> Unit)

private fun Tool.hue(): Hue = when (this) {
    Tool.CODE -> Hue.TEAL
    Tool.IDEAS, Tool.MUSIC_KIT -> Hue.AMBER
    Tool.PHOTO -> Hue.PINK
    Tool.VIDEO_ANALYSIS, Tool.DATA -> Hue.BLUE
    Tool.VIDEO_CREATE, Tool.TASKS -> Hue.VIOLET
    Tool.PROMO_VIDEO, Tool.SPORT -> Hue.ORANGE
    Tool.TRANSCRIBE, Tool.RESEARCH -> Hue.GREEN
    Tool.RESULTS -> Hue.CYAN
}

/**
 * Übersicht im neuen Design: Suchfeld, darunter kompakte farbige Kacheln in wenigen Gruppen.
 * „Studio“ und „Code“ stehen hier ganz oben (früher eigene Tabs in der Navigationsleiste).
 */
@Composable
private fun ToolsHub(modifier: Modifier, onOpenStudio: () -> Unit, onOpen: (Tool) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    fun entry(t: Tool) = HubEntry(t.title, t.subtitle, t.icon, t.hue()) { onOpen(t) }
    val studio = HubEntry(
        "Studio: Texte & Bilder", "Texte, E-Mails, Berichte, Übersetzungen und Bilder erzeugen – mit Vorlagen.",
        Icons.Outlined.AutoAwesome, Hue.CYAN, onOpenStudio,
    )
    val groups = listOf(
        "Erstellen" to listOf(studio, entry(Tool.CODE)),
        "Bild, Video & Ton" to listOf(Tool.PHOTO, Tool.PROMO_VIDEO, Tool.VIDEO_CREATE, Tool.VIDEO_ANALYSIS, Tool.MUSIC_KIT, Tool.TRANSCRIBE).map(::entry),
        "Sport, Analyse & Alltag" to listOf(Tool.SPORT, Tool.DATA, Tool.RESEARCH, Tool.TASKS, Tool.IDEAS).map(::entry),
        "Verlauf" to listOf(entry(Tool.RESULTS)),
    )
    val q = query.trim()
    val shown = if (q.isEmpty()) groups else listOf(
        "Treffer" to groups.flatMap { it.second }.filter {
            I18n.tr(it.title).contains(q, ignoreCase = true) || I18n.tr(it.subtitle).contains(q, ignoreCase = true) ||
                it.title.contains(q, ignoreCase = true)
        }
    )
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text("Werkzeuge", fontWeight = FontWeight.SemiBold) }) }
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // Hochkant 2 Spalten, quer/Tablet bis zu 4
            val cols = ((maxWidth - 24.dp) / 180.dp).toInt().coerceIn(2, 4)
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 4.dp, bottom = padding.calculateBottomPadding() + 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        placeholder = { Text("Werkzeug suchen …") },
                        leadingIcon = { Icon(Icons.Outlined.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, I18n.tr("Suche leeren")) }
                        },
                        singleLine = true, shape = CircleShape, modifier = Modifier.fillMaxWidth(),
                    )
                }
                shown.forEach { (group, entries) ->
                    item { SectionLabel(group, Modifier.padding(top = 10.dp)) }
                    if (entries.isEmpty()) {
                        item { Text("Nichts gefunden.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    entries.chunked(cols).forEach { row ->
                        item {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                                row.forEach { e -> HubCard(e, Modifier.weight(1f).fillMaxHeight()) }
                                // Einzelner Eintrag einer Gruppe (z. B. „Gespeicherte Ergebnisse“) nutzt die ganze Breite
                                if (entries.size > 1) repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubCard(e: HubEntry, modifier: Modifier = Modifier) {
    Surface(
        onClick = e.open, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(e.icon, e.hue, 36.dp)
            Spacer(Modifier.width(10.dp))
            Text(
                e.title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
