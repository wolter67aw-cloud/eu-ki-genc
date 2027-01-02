package eu.kigenc.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.i18n.Text

/** Links in KI-Antworten finden (Markdown-Links und nackte Adressen). */
object Links {
    private val MD = Regex("""\[[^\]]*]\((https?://[^\s)]+)\)""")
    /** Nackte Adresse – nicht direkt nach „(“, „[“, „<“ oder Anführungszeichen (dort steckt sie schon in einem Link). */
    val BARE = Regex("""(?<![(\[<"'=/])https?://[^\s<>()\[\]"'`]+""")

    /** Satzzeichen am Ende gehören nicht zur Adresse. */
    fun clean(url: String): String = url.trimEnd('.', ',', ';', ':', '!', '?', '*', '_', '“', '”', '»', '«')

    fun extract(text: String): List<String> {
        val out = LinkedHashSet<String>()
        MD.findAll(text).forEach { out += clean(it.groupValues[1]) }
        BARE.findAll(text).forEach { out += clean(it.value) }
        return out.filter { it.length > 10 }.take(10)
    }

    /** Kurze Beschriftung: Domain und Anfang des Pfads. */
    fun label(url: String): String = runCatching {
        val uri = java.net.URI(url)
        val host = uri.host?.removePrefix("www.") ?: return url
        val path = uri.path?.takeIf { it.length > 1 }?.let { if (it.length > 28) it.take(28) + "…" else it } ?: ""
        host + path
    }.getOrDefault(url)
}

/**
 * Knopf für die Aktionszeile unter einer Antwort: listet alle Links der Antwort –
 * jeden direkt öffnen (Browser bzw. passende App) oder kopieren. Ohne Links unsichtbar.
 */
@Composable
fun LinksButton(text: String, iconSize: Int = 20) {
    val links = remember(text) { Links.extract(text) }
    if (links.isEmpty()) return
    val uri = LocalUriHandler.current
    val copy = rememberCopyToClipboard()
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Outlined.Link, I18n.tr("Links in der Antwort") + " (${links.size})", Modifier.size(iconSize.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            links.forEachIndexed { i, url ->
                if (i > 0) HorizontalDivider()
                androidx.compose.material3.Text(
                    Links.label(url),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).widthIn(max = 280.dp),
                )
                DropdownMenuItem(
                    text = { Text("Link öffnen") },
                    leadingIcon = { Icon(Icons.AutoMirrored.Outlined.OpenInNew, null) },
                    onClick = { open = false; runCatching { uri.openUri(url) } },
                )
                DropdownMenuItem(
                    text = { Text("Link kopieren") },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, null) },
                    onClick = { open = false; copy(url) },
                )
            }
        }
    }
}
