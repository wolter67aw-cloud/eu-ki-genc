package eu.kigenc.app.ui.components

import androidx.compose.foundation.background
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

private data class FollowTurn(val question: String, val answer: String = "", val error: String? = null)

private const val FOLLOW_SYSTEM =
    "Du bist KI-GenC, ein hilfsbereiter Assistent. Der Nutzer arbeitet an einem Ergebnis weiter, das du vorher erstellt hast. " +
        "Setze seine Anweisung um (z. B. kürzen, umformulieren, ergänzen, eine Variante schreiben oder eine Frage dazu beantworten). " +
        "Gib bei Änderungen das überarbeitete Ergebnis vollständig aus. Antworte auf Deutsch, klar gegliedert in Markdown."

/**
 * Weiterarbeiten an einem Ergebnis (Startseite, Werkzeuge, Studio): Eingabefeld unter dem Ergebnis,
 * jede Anweisung mit eigener Antwort darunter. Die KI bekommt das Ergebnis und die letzten Schritte mit.
 */
@Composable
fun ResultFollowUp(base: String, kind: String = "Ergebnis") {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    val copy = rememberCopyToClipboard()
    val context = LocalContext.current
    var turns by remember(base) { mutableStateOf(listOf<FollowTurn>()) }
    var busy by remember(base) { mutableStateOf(false) }
    var job by remember { mutableStateOf<Job?>(null) }

    fun update(i: Int, f: (FollowTurn) -> FollowTurn) {
        turns = turns.toMutableList().also { if (i in it.indices) it[i] = f(it[i]) }
    }

    fun ask(q: String) {
        if (busy) return
        val before = turns.filter { it.answer.isNotBlank() }
        val idx = turns.size
        turns = turns + FollowTurn(q)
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
                    add(ApiMessage("user", "Bisheriges Ergebnis ($kind):\n\n$base"))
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
        turns.forEachIndexed { i, t ->
            val working = busy && i == turns.lastIndex
            androidx.compose.material3.Text(
                t.question,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier
                    .align(Alignment.End)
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
        if (busy) {
            TextButton(onClick = { job?.cancel() }, modifier = Modifier.align(Alignment.End)) { Text("Stoppen") }
        } else {
            FollowUpField("Weiterarbeiten: z. B. „Kürzer“ oder „Noch eine Variante“", onSend = ::ask)
        }
    }
}
