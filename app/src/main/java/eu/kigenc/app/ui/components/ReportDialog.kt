package eu.kigenc.app.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import eu.kigenc.app.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import eu.kigenc.app.BuildConfig
import eu.kigenc.app.data.ErrorLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

private val REASONS = listOf(
    "Beleidigend oder hasserfüllt",
    "Sexuelle oder unangemessene Inhalte",
    "Gewalt oder gefährliche Inhalte",
    "Falsche oder irreführende Informationen",
    "Verletzt Rechte (Urheberrecht, Persönlichkeitsrecht)",
    "Sonstiges",
)

/**
 * Sendet Meldungen direkt aus der App an ein Google-Formular des Anbieters – ohne die App zu verlassen
 * (Google-Play-Richtlinie für KI-generierte Inhalte). Konfiguriert über den vorausgefüllten Formular-Link
 * (gradle.properties: reportForm=…). Mit 5 Feldern gehen Grund, Details, Art, Version, Ausschnitt einzeln
 * in diese Felder (in dieser Reihenfolge); mit weniger Feldern kommt die ganze Meldung als Text ins erste Feld.
 */
internal object ReportSender {
    /** Absende-Adresse und Feld-Namen (entry.…) aus dem vorausgefüllten Link, oder null. */
    fun formTarget(prefilled: String = BuildConfig.REPORT_FORM): Pair<String, List<String>>? {
        if (prefilled.isBlank()) return null
        val base = prefilled.substringBefore('?')
        if (!base.startsWith("https://docs.google.com/forms/") || !base.endsWith("/viewform")) return null
        val entries = prefilled.substringAfter('?', "").split('&')
            .map { it.substringBefore('=') }
            .filter { it.startsWith("entry.") }
            .distinct()
        if (entries.isEmpty()) return null
        return base.removeSuffix("/viewform") + "/formResponse" to entries
    }

    val available: Boolean get() = formTarget() != null

    /** true = angekommen. Läuft im Hintergrund (IO). */
    suspend fun send(values: List<String>, fullText: String): Boolean = withContext(Dispatchers.IO) {
        val (action, entries) = formTarget() ?: return@withContext false
        runCatching {
            val pairs = if (entries.size >= values.size) entries.zip(values) else listOf(entries.first() to fullText)
            val body = pairs.joinToString("&") { (k, v) ->
                URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
            }
            val conn = (URL(action).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
            }
            try {
                conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                conn.responseCode in 200..399
            } finally {
                conn.disconnect()
            }
        }.getOrElse {
            ErrorLog.log("Inhaltsmeldung senden", it)
            false
        }
    }
}

/** Knopf „Melden“ für KI-Ergebnisse ohne eigene Aktionsleiste (z. B. Foto-Editor, Werbevideo). */
@Composable
fun ReportAiButton(contentExcerpt: String, kind: String, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier) {
        Icon(Icons.Outlined.Flag, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp)); Text("Melden")
    }
    if (open) ReportDialog(contentExcerpt = contentExcerpt, kind = kind, onDismiss = { open = false })
}

/**
 * Meldefunktion für KI-erzeugte Inhalte (Pflicht laut Google-Play-Richtlinie für generative KI).
 * Mit hinterlegtem Formular wird die Meldung direkt aus der App gesendet; sonst (oder wenn das Senden
 * scheitert) per E-Mail an den Anbieter bzw. als GitHub-Meldung.
 */
@Composable
fun ReportDialog(contentExcerpt: String, kind: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var reason by remember { mutableStateOf(REASONS.first()) }
    var comment by remember { mutableStateOf("") }
    val direct = ReportSender.available
    val hasEmail = BuildConfig.REPORT_EMAIL.isNotBlank()
    var includeExcerpt by remember { mutableStateOf(direct || hasEmail) }
    // 0 = Formular, 1 = wird gesendet, 2 = gesendet, 3 = Fehler
    var state by remember { mutableStateOf(0) }

    fun body() = buildString {
        append("Grund: ").append(reason).append('\n')
        if (comment.isNotBlank()) append("Details: ").append(comment).append('\n')
        append("Art: ").append(kind).append('\n')
        append("App: KI-GenC ").append(BuildConfig.VERSION_NAME).append('\n')
        if (includeExcerpt && contentExcerpt.isNotBlank()) append("\nAusschnitt:\n").append(contentExcerpt.take(1500))
    }

    fun sendExternally() {
        val subject = "Meldung KI-Inhalt: $reason"
        val intent = if (hasEmail) {
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:"))
                .putExtra(Intent.EXTRA_EMAIL, arrayOf(BuildConfig.REPORT_EMAIL))
                .putExtra(Intent.EXTRA_SUBJECT, subject)
                .putExtra(Intent.EXTRA_TEXT, body())
        } else {
            val repo = BuildConfig.UPDATE_REPO.ifBlank { "wolter67aw-cloud/eu-ki-genc" }
            val url = "https://github.com/$repo/issues/new?labels=meldung&title=" +
                URLEncoder.encode(subject, "UTF-8") + "&body=" + URLEncoder.encode(body(), "UTF-8")
            Intent(Intent.ACTION_VIEW, Uri.parse(url))
        }
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        onDismiss()
    }

    if (state == 2 || state == 3) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(if (state == 2) "Danke für deine Meldung" else "Meldung nicht gesendet") },
            text = {
                Text(
                    if (state == 2) "Die Meldung ist angekommen. Wir sehen uns den Inhalt an."
                    else "Die Meldung konnte gerade nicht gesendet werden (keine Verbindung?). Du kannst es erneut versuchen oder sie per E-Mail schicken.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                if (state == 2) TextButton(onClick = onDismiss) { Text("Schließen") }
                else TextButton(onClick = { state = 0 }) { Text("Erneut versuchen") }
            },
            dismissButton = {
                if (state == 3) TextButton(onClick = { sendExternally() }) { Text(if (hasEmail) "Per E-Mail" else "Abbrechen") }
            }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (state != 1) onDismiss() },
        title = { Text("KI-Inhalt melden") },
        text = {
            Column {
                Text("Warum meldest du diesen Inhalt ($kind)?", style = MaterialTheme.typography.bodyMedium)
                REASONS.forEach { r ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(selected = reason == r, role = Role.RadioButton) { reason = r }
                            .padding(vertical = 2.dp)
                    ) {
                        RadioButton(selected = reason == r, onClick = null)
                        Spacer(Modifier.size(6.dp))
                        Text(r, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                OutlinedTextField(
                    value = comment, onValueChange = { comment = it },
                    placeholder = { Text("Optional: Details") },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                if (contentExcerpt.isNotBlank()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = includeExcerpt, onCheckedChange = { includeExcerpt = it })
                        Text(
                            if (direct || hasEmail) "Ausschnitt des Inhalts mitsenden" else "Ausschnitt mitsenden (öffentlich sichtbar!)",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (state == 1) {
                CircularProgressIndicator(Modifier.size(24.dp).a11yLabel("Meldung wird gesendet …"), strokeWidth = 2.dp)
            } else TextButton(onClick = {
                ErrorLog.log("Inhaltsmeldung", message = "$reason ($kind)")
                if (direct) {
                    state = 1
                    scope.launch {
                        val excerpt = if (includeExcerpt) contentExcerpt.take(1500) else ""
                        val ok = ReportSender.send(listOf(reason, comment, kind, BuildConfig.VERSION_NAME, excerpt), body())
                        state = if (ok) 2 else 3
                    }
                } else sendExternally()
            }) { Text("Melden") }
        },
        dismissButton = { if (state != 1) TextButton(onClick = onDismiss) { Text("Abbrechen") } }
    )
}
