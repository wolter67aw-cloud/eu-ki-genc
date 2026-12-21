@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package eu.kigenc.app.ui.tools

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.DirectionsBike
import androidx.compose.material.icons.automirrored.outlined.DirectionsRun
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Hiking
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Pool
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Quiz
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SelfImprovement
import androidx.compose.material.icons.outlined.SportsBasketball
import androidx.compose.material.icons.outlined.SportsHandball
import androidx.compose.material.icons.outlined.SportsMartialArts
import androidx.compose.material.icons.outlined.SportsSoccer
import androidx.compose.material.icons.outlined.SportsTennis
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kigenc.app.KiApp
import eu.kigenc.app.ai.ApiMessage
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.i18n.Text
import eu.kigenc.app.ui.components.AnnounceWhenFinished
import eu.kigenc.app.ui.components.Hue
import eu.kigenc.app.ui.components.IconTile
import eu.kigenc.app.ui.components.SectionLabel
import eu.kigenc.app.ui.components.asHeading
import kotlinx.coroutines.flow.MutableStateFlow

// ---------------------------------------------------------------------------------------------
// Werkzeug „Sport“: Sportart wählen, dann Trainingsplan, Technik, Regeln & Taktik oder Wettkampf-Vorbereitung.
// Jede Sportart ist EIN Eintrag in [SPORTS] (gleiche Liste wie in der iPhone-App, SportView.swift) –
// eine weitere Sportart braucht nur einen neuen Eintrag, keinen neuen Bildschirm.
// ---------------------------------------------------------------------------------------------

/** Auswahlgruppe, die nur eine Sportart hat (z. B. „Position“ beim Fußball, „Bahnart“ beim Kegeln). */
class SportGroup(val label: String, val options: List<String>)

class Sport(
    val id: String,
    val title: String,
    val icon: ImageVector,
    val hue: Hue,
    /** Typische Ziele für den Trainingsplan. */
    val goals: List<String>,
    /** Beispiele im Feld „Welche Übung oder Technik?“. */
    val hint: String,
    val extra: SportGroup? = null,
)

/** Liniensymbol aus einem SVG-Pfad (24 × 24) – für Sportarten ohne passendes Material-Symbol. */
private fun strokeIcon(name: String, path: String): ImageVector =
    ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).addPath(
        pathData = addPathNodes(path), fill = null, stroke = SolidColor(Color.Black),
        strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round,
    ).build()

/** Kegel mit Kugel. */
private val KegelIcon: ImageVector by lazy {
    strokeIcon(
        "Kegeln",
        "M10 3.5a2 2 0 0 1 4 0c0 1.5-1 2-1 3.5 0 2 2.5 4 2.5 8 0 2-.7 4-1.5 5.5h-4C9.2 19 8.5 17 8.5 15c0-4 2.5-6 2.5-8 0-1.5-1-2-1-3.5z" +
            "M10.7 8.5h2.6M17.5 18a2 2 0 1 0 4 0a2 2 0 1 0-4 0",
    )
}

val SPORTS: List<Sport> = listOf(
    Sport("laufen", "Laufen", Icons.AutoMirrored.Outlined.DirectionsRun, Hue.CYAN,
        listOf("Fit bleiben", "5 km schaffen", "10 km schaffen", "Halbmarathon", "Marathon"),
        "z. B. Lauf-ABC, Atmung, Schrittfrequenz"),
    Sport("kraft", "Krafttraining", Icons.Outlined.FitnessCenter, Hue.ORANGE,
        listOf("Muskelaufbau", "Kraft steigern", "Abnehmen", "Fit bleiben"),
        "z. B. Kniebeuge, Kreuzheben, Klimmzug", SportGroup("Ausrüstung", listOf("Fitnessstudio", "Hanteln zu Hause", "Nur Körpergewicht"))),
    Sport("rad", "Radfahren", Icons.AutoMirrored.Outlined.DirectionsBike, Hue.GREEN,
        listOf("Fit bleiben", "Längere Touren", "Schneller werden", "Radmarathon"),
        "z. B. Trittfrequenz, Bergauffahren, Kurventechnik"),
    Sport("schwimmen", "Schwimmen", Icons.Outlined.Pool, Hue.BLUE,
        listOf("Fit bleiben", "Technik verbessern", "Längere Strecken", "Wettkampfvorbereitung"),
        "z. B. Kraul-Atmung, Wende, Beinschlag", SportGroup("Schwimmlage", listOf("Kraul", "Brust", "Rücken", "Gemischt"))),
    Sport("fussball", "Fußball", Icons.Outlined.SportsSoccer, Hue.TEAL,
        listOf("Kondition", "Technik am Ball", "Schnelligkeit", "Saisonvorbereitung"),
        "z. B. Passspiel, Torschuss, Abseitsregel", SportGroup("Position", listOf("Tor", "Abwehr", "Mittelfeld", "Sturm"))),
    Sport("yoga", "Yoga", Icons.Outlined.SelfImprovement, Hue.VIOLET,
        listOf("Beweglichkeit", "Entspannung", "Kraft & Haltung", "Tägliche Routine"),
        "z. B. Sonnengruß, herabschauender Hund, Atemübung"),
    Sport("wandern", "Wandern", Icons.Outlined.Hiking, Hue.AMBER,
        listOf("Ausdauer aufbauen", "Lange Tagestour", "Mehrtagestour", "Höhenmeter schaffen"),
        "z. B. Stockeinsatz, Bergabgehen, Pausen einteilen"),
    Sport("tennis", "Tennis", Icons.Outlined.SportsTennis, Hue.GREEN,
        listOf("Technik verbessern", "Aufschlag verbessern", "Kondition", "Turniervorbereitung"),
        "z. B. Vorhand, Aufschlag, Zählweise"),
    Sport("handball", "Handball", Icons.Outlined.SportsHandball, Hue.PINK,
        listOf("Kondition", "Wurfkraft", "Schnelligkeit", "Saisonvorbereitung"),
        "z. B. Sprungwurf, Schrittregel, Abwehrarbeit", SportGroup("Position", listOf("Tor", "Rückraum", "Außen", "Kreis"))),
    Sport("basketball", "Basketball", Icons.Outlined.SportsBasketball, Hue.ORANGE,
        listOf("Wurf verbessern", "Ballhandling", "Sprungkraft", "Kondition"),
        "z. B. Korbleger, Dribbling, Schrittfehler"),
    Sport("kampfsport", "Kampfsport", Icons.Outlined.SportsMartialArts, Hue.BLUE,
        listOf("Technik verbessern", "Kondition", "Beweglichkeit", "Prüfung oder Wettkampf"),
        "z. B. Fauststoß, Fallschule, Kombinationen"),
    Sport("tanzen", "Tanzen", Icons.Outlined.MusicNote, Hue.PINK,
        listOf("Grundschritte lernen", "Haltung & Führung", "Kondition", "Auftritt oder Turnier"),
        "z. B. Walzer-Grundschritt, Drehung, Taktgefühl"),
    Sport("kegeln", "Kegeln", KegelIcon, Hue.VIOLET,
        listOf("Mehr Holz im Schnitt", "Abräumen verbessern", "Konstanz", "Wettkampfvorbereitung"),
        "z. B. Anlauf, Abwurf, Gassenspiel", SportGroup("Bahnart", listOf("Classic", "Bohle", "Schere"))),
)

private val SPORT_LEVELS = listOf("Einsteiger", "Fortgeschritten", "Erfahren")
private val SPORT_DAYS = listOf("2", "3", "4", "5")
private val SPORT_WEEKS = listOf(4, 8, 12).map { "$it Wochen" }

/** Frei eingetippte Sportart („Andere Sportart“) – ohne eigene Auswahlfelder. */
fun customSport(name: String) = Sport(
    "custom", name.trim().take(40), Icons.Outlined.EmojiEvents, Hue.TEAL,
    listOf("Fit bleiben", "Technik verbessern", "Kondition", "Wettkampfvorbereitung"),
    "z. B. eine Übung, eine Technik oder ein Bewegungsablauf",
)

enum class SportAction(val title: String, val subtitle: String, val icon: ImageVector, val hue: Hue, val button: String) {
    PLAN("Trainingsplan erstellen", "Wochenplan passend zu Ziel und Zeit", Icons.Outlined.CalendarMonth, Hue.CYAN, "Plan erstellen"),
    TECHNIQUE("Übung oder Technik erklären", "Schritt für Schritt, mit typischen Fehlern", Icons.Outlined.School, Hue.VIOLET, "Erklären"),
    RULES("Regeln & Taktik fragen", "Regeln, Zählweise und Taktik", Icons.Outlined.Quiz, Hue.AMBER, "Frage stellen"),
    EVENT("Wettkampf vorbereiten", "Die letzten Tage vor dem Start", Icons.Outlined.Flag, Hue.GREEN, "Vorbereitung erstellen"),
}

class SportViewModel(app: KiApp) : AiToolViewModel(app) {
    private val prefs = app.getSharedPreferences("sport", Context.MODE_PRIVATE)

    val sport = MutableStateFlow<Sport?>(null)
    val action = MutableStateFlow<SportAction?>(null)
    /** Gewählte Optionen (goal, extra, level, days, weeks). */
    val options = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Übung/Technik, Frage oder Wettkampf – je nach Aktion. */
    val text = MutableStateFlow("")
    val date = MutableStateFlow("")
    val limits = MutableStateFlow("")
    /** Angeheftete Sportarten („Meine Sportarten“) – eigener kleiner Speicher, nur auf dem Gerät. */
    val pinned = MutableStateFlow(prefs.getStringSet("pinned", emptySet())?.toSet() ?: emptySet())

    fun open(s: Sport?) {
        stop()
        sport.value = s
        action.value = null
        options.value = emptyMap()
        text.value = ""; date.value = ""; limits.value = ""
        output.value = ""
    }

    fun choose(a: SportAction?) {
        stop()
        action.value = a
        text.value = ""
        output.value = ""
    }

    fun setOption(key: String, value: String) { options.value = options.value + (key to value) }

    fun togglePin(id: String) {
        val next = if (id in pinned.value) pinned.value - id else pinned.value + id
        pinned.value = next
        prefs.edit().putStringSet("pinned", next).apply()
    }

    fun option(key: String, default: String): String = options.value[key] ?: default

    fun run() {
        val s = sport.value ?: return
        val a = action.value ?: return
        val level = option("level", SPORT_LEVELS[0])
        val extra = s.extra?.let { "\n${it.label}: ${option("extra", it.options[0])}" }.orEmpty()
        val whenText = date.value.trim().let { if (it.isEmpty()) "" else "\nWettkampf am: $it" }
        val limitText = limits.value.trim().let { if (it.isEmpty()) "" else "\nEinschränkungen: $it" }
        val topic = text.value.trim()
        val system = "Du bist ein erfahrener, verantwortungsvoller Trainer für die Sportart ${s.title}. Antworte auf Deutsch, klar und praxisnah, in Markdown. " +
            "Stelle keine medizinischen Diagnosen. Bei Schmerzen, Vorerkrankungen oder genannten Einschränkungen: vorsichtig planen und kurz empfehlen, " +
            "das mit einer Ärztin oder einem Arzt abzuklären. Keine Empfehlungen zu Medikamenten, leistungssteigernden Mitteln oder extremen Diäten."
        val prompt = when (a) {
            SportAction.PLAN ->
                "Erstelle einen Trainingsplan für ${s.title}.\nZiel: ${option("goal", s.goals[0])}\nNiveau: $level" +
                    "\nTrainingstage pro Woche: ${option("days", "3")}\nDauer: ${option("weeks", SPORT_WEEKS[1])}$extra$whenText$limitText" +
                    "\n\nAufbau der Antwort: 1) kurze Übersicht in 2–3 Sätzen, 2) Woche 1 als Tabelle mit jedem Trainingstag (Einheit, Umfang, " +
                    "Intensität in einfachen Worten) und den Ruhetagen, 3) in Stichpunkten, wie sich die folgenden Wochen behutsam steigern, " +
                    "4) drei Tipps zu Aufwärmen, Erholung und typischen Fehlern. Realistisch für das Niveau, keine erfundenen Bestzeiten."
            SportAction.TECHNIQUE ->
                "Erkläre mir für ${s.title}: $topic\nNiveau: $level$extra\n\nErkläre Schritt für Schritt, nenne die drei häufigsten Fehler " +
                    "und zwei einfache Übungen zum Verbessern."
            SportAction.RULES ->
                "Frage zu Regeln oder Taktik (${s.title}): $topic$extra\n\nKurz und konkret beantworten. Weise darauf hin, falls Regeln je nach " +
                    "Verband, Liga oder Altersklasse abweichen können."
            SportAction.EVENT ->
                "Ich bereite mich auf einen Wettkampf vor (${s.title}): $topic\nNiveau: $level$extra$whenText$limitText\n\nErstelle einen Plan für die " +
                    "letzten sieben Tage davor: Training und Erholung je Tag, allgemeine Hinweise zu Essen und Trinken, eine Checkliste für " +
                    "Ausrüstung und Unterlagen sowie den Ablauf am Wettkampftag."
        }
        stream(system, ApiMessage("user", prompt), temperature = 0.4, saveAs = "Sport: ${s.title}")
    }
}

@Composable
fun SportScreen(vm: SportViewModel, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val sport by vm.sport.collectAsStateWithLifecycle()
    val action by vm.action.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val s = sport
    val a = action
    // Zurück: erst das Formular, dann die Sportart schließen, dann zur Werkzeuge-Übersicht
    BackHandler(enabled = s != null) { if (a != null) vm.choose(null) else vm.open(null) }
    val back: () -> Unit = {
        when {
            a != null -> vm.choose(null)
            s != null -> vm.open(null)
            else -> onBack()
        }
    }
    ToolScaffold(if (s == null) "Sport" else if (a == null) s.title else a.title, back, modifier, message, vm::clearMessage) { inner ->
        when {
            s == null -> SportHub(vm, inner)
            a == null -> SportDetail(vm, s, inner)
            else -> SportForm(vm, s, a, inner)
        }
    }
}

@Composable
private fun SportHub(vm: SportViewModel, inner: PaddingValues) {
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var askOther by rememberSaveable { mutableStateOf(false) }
    var otherName by rememberSaveable { mutableStateOf("") }
    val q = query.trim()
    val shown = if (q.isEmpty()) SPORTS else SPORTS.filter { I18n.tr(it.title).contains(q, ignoreCase = true) || it.title.contains(q, ignoreCase = true) }
    val mine = SPORTS.filter { it.id in pinned }

    LazyColumn(contentPadding = toolPadding(inner), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Sportart suchen …") },
                leadingIcon = { Icon(Icons.Outlined.Search, null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, I18n.tr("Suche leeren")) }
                },
                singleLine = true, shape = CircleShape, modifier = Modifier.fillMaxWidth(),
            )
        }
        if (q.isEmpty() && mine.isNotEmpty()) {
            item { SectionLabel("Meine Sportarten", Modifier.padding(top = 6.dp)) }
            mine.chunked(2).forEach { row ->
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { sp -> SportRowCard(sp.icon, sp.hue, sp.title, null, Modifier.weight(1f)) { vm.open(sp) } }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        item { SectionLabel(if (q.isEmpty()) "Alle Sportarten" else "Treffer", Modifier.padding(top = 6.dp)) }
        if (shown.isEmpty()) {
            item { Text("Nichts gefunden.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        item {
            // Hochkant 4 Spalten, quer/Tablet 7
            BoxWithConstraints {
                val cols = if (maxWidth >= 640.dp) 7 else 4
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    shown.chunked(cols).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            row.forEach { sp ->
                                Column(
                                    Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable { vm.open(sp) }.padding(vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    IconTile(sp.icon, sp.hue)
                                    Text(
                                        sp.title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium,
                                        maxLines = 2, textAlign = TextAlign.Center,
                                    )
                                }
                            }
                            repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        item {
            SportRowCard(
                Icons.Outlined.Add, Hue.TEAL, "Andere Sportart", "Einfach eintippen, z. B. Klettern oder Rudern",
                Modifier.fillMaxWidth().padding(top = 4.dp),
            ) { otherName = q.take(40); askOther = true }
        }
    }
    if (askOther) {
        AlertDialog(
            onDismissRequest = { askOther = false },
            title = { Text("Andere Sportart") },
            text = {
                OutlinedTextField(
                    value = otherName, onValueChange = { otherName = it.take(40) },
                    label = { Text("Sportart") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
            },
            confirmButton = {
                TextButton(onClick = { askOther = false; vm.open(customSport(otherName)) }, enabled = otherName.isNotBlank()) { Text("Weiter") }
            },
            dismissButton = { TextButton(onClick = { askOther = false }) { Text("Abbrechen") } },
        )
    }
}

/** Karte mit farbigem Symbol, Titel und optionaler zweiter Zeile – für „Meine Sportarten“, Aktionen und „Andere Sportart“. */
@Composable
private fun SportRowCard(icon: ImageVector, hue: Hue, title: String, subtitle: String?, modifier: Modifier = Modifier, chevron: Boolean = false, onClick: () -> Unit) {
    Surface(
        onClick = onClick, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant), modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(icon, hue, 36.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (chevron) Icon(Icons.Outlined.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SportDetail(vm: SportViewModel, s: Sport, inner: PaddingValues) {
    val pinned by vm.pinned.collectAsStateWithLifecycle()
    LazyColumn(contentPadding = toolPadding(inner), verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxSize()) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(s.icon, s.hue)
                Spacer(Modifier.width(14.dp))
                Text(s.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).asHeading())
                // Anheften: erscheint dann oben unter „Meine Sportarten“ (frei eingetippte Sportarten nicht)
                if (s.id != "custom") {
                    val on = s.id in pinned
                    IconButton(onClick = { vm.togglePin(s.id) }) {
                        if (on) Icon(Icons.Filled.PushPin, I18n.tr("Lösen (nicht mehr angeheftet)"), tint = MaterialTheme.colorScheme.primary)
                        else Icon(Icons.Outlined.PushPin, I18n.tr("Unter „Meine Sportarten“ anheften"))
                    }
                }
            }
        }
        item { SectionLabel("Was möchtest du tun?", Modifier.padding(top = 6.dp)) }
        SportAction.entries.forEach { a ->
            item { SportRowCard(a.icon, a.hue, a.title, a.subtitle, Modifier.fillMaxWidth(), chevron = true) { vm.choose(a) } }
        }
    }
}

@Composable
private fun SportForm(vm: SportViewModel, s: Sport, a: SportAction, inner: PaddingValues) {
    val options by vm.options.collectAsStateWithLifecycle()
    val text by vm.text.collectAsStateWithLifecycle()
    val date by vm.date.collectAsStateWithLifecycle()
    val limits by vm.limits.collectAsStateWithLifecycle()
    val output by vm.output.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    AnnounceWhenFinished(busy, message == null && output.isNotEmpty(), "Antwort fertig – Ergebnis unten")

    LazyColumn(contentPadding = toolPadding(inner), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxSize()) {
        if (a == SportAction.PLAN) {
            item { SportChips("Dein Ziel", s.goals, options["goal"] ?: s.goals[0], !busy) { vm.setOption("goal", it) } }
        } else {
            item {
                OutlinedTextField(
                    value = text, onValueChange = { vm.text.value = it.take(400) },
                    label = {
                        Text(
                            when (a) {
                                SportAction.TECHNIQUE -> "Welche Übung oder Technik?"
                                SportAction.RULES -> "Deine Frage zu Regeln oder Taktik"
                                else -> "Welcher Wettkampf?"
                            }
                        )
                    },
                    placeholder = { Text(if (a == SportAction.TECHNIQUE) s.hint else if (a == SportAction.EVENT) "z. B. Vereinsmeisterschaft, Volkslauf, Turnier" else "") },
                    minLines = 2, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        s.extra?.let { g ->
            item { SportChips(g.label, g.options, options["extra"] ?: g.options[0], !busy) { vm.setOption("extra", it) } }
        }
        if (a != SportAction.RULES) {
            item { SportChips("Dein Niveau", SPORT_LEVELS, options["level"] ?: SPORT_LEVELS[0], !busy) { vm.setOption("level", it) } }
        }
        if (a == SportAction.PLAN) {
            item { SportChips("Trainingstage pro Woche", SPORT_DAYS, options["days"] ?: "3", !busy) { vm.setOption("days", it) } }
            item { SportChips("Dauer des Plans", SPORT_WEEKS, options["weeks"] ?: SPORT_WEEKS[1], !busy) { vm.setOption("weeks", it) } }
        }
        if (a == SportAction.PLAN || a == SportAction.EVENT) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(
                        value = date, onValueChange = { vm.date.value = it.take(40) },
                        label = { Text("Wettkampf am") }, placeholder = { Text("z. B. 14.03.") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = limits, onValueChange = { vm.limits.value = it.take(200) },
                        label = { Text("Einschränkungen") }, placeholder = { Text("z. B. Knie schonen") },
                        singleLine = true, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "Beide Angaben sind freiwillig und werden mit deiner Anfrage an die KI gesendet.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            Column {
                Button(
                    onClick = vm::run, enabled = !busy && (a == SportAction.PLAN || text.isNotBlank()), modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Outlined.AutoAwesome, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text(a.button)
                }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 6.dp).semantics { contentDescription = I18n.tr("Arbeite daran …") })
                    TextButton(onClick = vm::stop, modifier = Modifier.fillMaxWidth()) { Text("Abbrechen") }
                }
                Text(
                    "Die KI macht einen Vorschlag. Er ersetzt keinen ärztlichen Rat.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                )
            }
        }
        if (output.isNotEmpty() || busy) item { ResultCard(output, busy, "sport") }
    }
}

/** Auswahl-Chips mit Überschrift; TalkBack liest „Dein Ziel: 10 km schaffen“ statt nur den Wert. */
@Composable
private fun SportChips(label: String, options: List<String>, selected: String, enabled: Boolean, onSelect: (String) -> Unit) {
    val group = I18n.tr(label)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.asHeading())
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            options.forEach { o ->
                val spoken = group + ": " + I18n.tr(o)
                FilterChip(
                    selected = o == selected, onClick = { onSelect(o) }, label = { Text(o) }, enabled = enabled,
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            }
        }
    }
}
