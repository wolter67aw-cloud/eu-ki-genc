package eu.kigenc.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.CoroutineScope
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kigenc.app.ai.ApiMessage
import eu.kigenc.app.app
import eu.kigenc.app.data.report
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.i18n.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Eingabefeld zum Weiterarbeiten (unter Antworten und Ergebnissen). */
@Composable
fun FollowUpField(placeholder: String, onSend: (String) -> Unit) {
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
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { send() }),
            shape = RoundedCornerShape(24.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
            ),
            modifier = Modifier.weight(1f).semantics { contentDescription = I18n.tr(placeholder) },
        )
        Spacer(Modifier.size(6.dp))
        FilledIconButton(onClick = { send() }, enabled = text.isNotBlank(), modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = I18n.tr("Senden"))
        }
    }
}

data class FollowTurn(val question: String, val answer: String = "", val error: String? = null)

private const val FOLLOW_SYSTEM =
    "Du bist KI-GenC, ein hilfsbereiter Assistent. Der Nutzer arbeitet an einem Ergebnis weiter, das du vorher erstellt hast. " +
        "Setze seine Anweisung um (z. B. kürzen, umformulieren, ergänzen, eine Variante schreiben oder eine Frage dazu beantworten). " +
        "Gib bei Änderungen das überarbeitete Ergebnis vollständig aus. Antworte auf Deutsch, klar gegliedert in Markdown."

const val FOLLOW_PLACEHOLDER = "Weiterarbeiten: z. B. „Kürzer“ oder „Noch eine Variante“"

/**
 * Weiterarbeiten an einem Ergebnis: hält das Ergebnis, die Anweisungen und Antworten.
 * Ein Bildschirm (Startseite, Werkzeug, Studio) stellt ihn bereit und zeigt unten fest die Eingabeleiste –
 * wie bei Claude. Ergebnis-Karten melden ihr Ergebnis an und zeigen die Antworten darunter.
 */
class FollowUpController internal constructor(private val app: eu.kigenc.app.KiApp, private val scope: CoroutineScope) {
    var base by mutableStateOf("")
        private set
    var kind by mutableStateOf("Ergebnis")
        private set
    val turns = mutableStateListOf<FollowTurn>()
    var busy by mutableStateOf(false)
        private set
    private var job: Job? = null
    private var owner by mutableStateOf<Any?>(null)

    /** Gehört die Leiste gerade zu dieser Ergebnis-Karte? (Bei mehreren Karten gewinnt die erste.) */
    fun owns(key: Any) = owner === key

    fun attach(owner: Any, text: String, kind: String) {
        if (this.owner != null && this.owner !== owner) return
        this.owner = owner
        if (text != base) { job?.cancel(); turns.clear(); busy = false; base = text }
        this.kind = kind
    }

    fun detach(owner: Any) {
        if (this.owner !== owner) return
        job?.cancel(); turns.clear(); busy = false; base = ""; this.owner = null
    }

    fun stop() { job?.cancel() }

    private fun update(i: Int, f: (FollowTurn) -> FollowTurn) { if (i in turns.indices) turns[i] = f(turns[i]) }

    fun ask(q: String) {
        if (busy || base.isBlank()) return
        val before = turns.filter { it.answer.isNotBlank() }
        val idx = turns.size
        val result = base
        val what = kind
        turns += FollowTurn(q)
        busy = true
        job = scope.launch {
            try {
                val s = app.settings.current()
                if (!s.hasKey) {
                    update(idx) { it.copy(error = I18n.tr(eu.kigenc.app.plus.Plus.noAccessText("Bitte zuerst deinen Mistral-API-Schlüssel unter „Einstellungen“ eintragen."))) }
                    return@launch
                }
                val msgs = buildList {
                    add(ApiMessage("system", FOLLOW_SYSTEM))
                    add(ApiMessage("user", "Bisheriges Ergebnis ($what):\n\n$result"))
                    add(ApiMessage("assistant", "Verstanden. Was soll ich daran ändern oder ergänzen?"))
                    before.takeLast(5).forEach { add(ApiMessage("user", it.question)); add(ApiMessage("assistant", it.answer)) }
                    add(ApiMessage("user", q))
                }
                val sb = StringBuilder()
                var lastUi = 0L
                app.mistral.streamChat(s.apiKey, s.chatModel, msgs, 0.5).collect { chunk ->
                    sb.append(chunk)
                    val now = System.currentTimeMillis()
                    if (now - lastUi >= 50) { lastUi = now; update(idx) { it.copy(answer = sb.toString()) } }
                }
                update(idx) { it.copy(answer = sb.toString()) }
            } catch (e: CancellationException) {
                update(idx) { if (it.answer.isBlank()) it.copy(error = I18n.tr("Abgebrochen.")) else it }
                throw e
            } catch (e: Exception) {
                update(idx) { it.copy(error = e.report("Weiterarbeiten")) }
            } finally {
                busy = false
            }
        }
    }
}

@Composable
fun rememberFollowUpController(): FollowUpController {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    return remember { FollowUpController(app, scope) }
}

/** Vom Bildschirm bereitgestellt: dann zeigt die Ergebnis-Karte kein eigenes Feld, die Leiste sitzt unten. */
val LocalFollowUp = staticCompositionLocalOf<FollowUpController?> { null }

/** Feste Eingabeleiste unten (wie bei Claude), sobald es ein Ergebnis gibt. */
@Composable
fun FollowUpBar(ctl: FollowUpController) {
    if (ctl.base.isBlank()) return
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth().imePadding()) {
        Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            if (ctl.busy) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(56.dp)) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("Arbeite daran …", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                    TextButton(onClick = ctl::stop) { Text("Stoppen") }
                }
            } else {
                FollowUpField(FOLLOW_PLACEHOLDER, onSend = ctl::ask)
            }
        }
    }
}

/** Anweisungen und Antworten unter dem Ergebnis; die neueste wird ins Bild gescrollt. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun FollowUpTurns(ctl: FollowUpController) {
    val copy = rememberCopyToClipboard()
    val context = LocalContext.current
    val lastRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(ctl.turns.size) { if (ctl.turns.isNotEmpty()) runCatching { lastRequester.bringIntoView() } }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        ctl.turns.forEachIndexed { i, t ->
            val working = ctl.busy && i == ctl.turns.lastIndex
            androidx.compose.material3.Text(
                t.question,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.End)
                    .then(if (i == ctl.turns.lastIndex) Modifier.bringIntoViewRequester(lastRequester) else Modifier)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .semantics { contentDescription = I18n.tr("Du: ") + t.question },
            )
            when {
                t.error != null -> androidx.compose.material3.Text(t.error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                t.answer.isEmpty() && working -> Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.size(10.dp))
                    Text("Arbeite daran …", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> {
                    MarkdownText(t.answer, onCopyCode = copy)
                    if (!working) Row {
                        IconButton(onClick = { copy(t.answer) }) { Icon(Icons.Outlined.ContentCopy, I18n.tr("Kopieren"), Modifier.size(20.dp)) }
                        LinksButton(t.answer)
                        IconButton(onClick = { context.shareText(t.answer) }) { Icon(Icons.Outlined.Share, I18n.tr("Teilen"), Modifier.size(20.dp)) }
                    }
                }
            }
        }
    }
}

/**
 * Weiterarbeiten an einem Ergebnis (Startseite, Werkzeuge, Studio). Stellt der Bildschirm einen
 * [LocalFollowUp] bereit, sitzt die Eingabe unten fest; sonst steht das Feld direkt unter dem Ergebnis.
 */
@Composable
fun ResultFollowUp(base: String, kind: String = "Ergebnis") {
    val host = LocalFollowUp.current
    val key = remember { Any() }
    val ctl = host ?: rememberFollowUpController()
    SideEffect { ctl.attach(key, base, kind) }
    DisposableEffect(ctl) { onDispose { ctl.detach(key) } }
    if (!ctl.owns(key)) return
    Column(Modifier.fillMaxWidth()) {
        FollowUpTurns(ctl)
        if (host == null) {
            Spacer(Modifier.height(8.dp))
            if (ctl.busy) TextButton(onClick = ctl::stop, modifier = Modifier.align(Alignment.End)) { Text("Stoppen") }
            else FollowUpField(FOLLOW_PLACEHOLDER, onSend = ctl::ask)
        }
    }
}
