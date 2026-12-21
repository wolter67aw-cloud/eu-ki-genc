package eu.kigenc.app.ui.components

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Piano
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import eu.kigenc.app.data.ErrorLog
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.i18n.Text
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Ein frei nutzbares Musikstück aus Openverse (nur CC0, gemeinfrei oder CC BY). */
data class FreeTrack(
    val id: String,
    val title: String,
    val creator: String,
    val url: String,
    val durationMs: Long,
    val license: String,
    val licenseVersion: String,
    val licenseUrl: String,
    val landingUrl: String,
    val provider: String,
    val filetype: String,
) {
    /** CC0 und gemeinfreie Stücke brauchen keine Namensnennung. */
    val needsCredit: Boolean get() = license !in setOf("cc0", "pdm")

    val licenseLabel: String get() = when (license) {
        "cc0" -> "CC0 – frei nutzbar"
        "pdm" -> "Gemeinfrei"
        else -> "CC ${license.uppercase()} $licenseVersion – Nennung nötig".replace("  ", " ")
    }

    /** Musik-Nachweis zum Kopieren in die Beitragsbeschreibung. */
    val credit: String get() {
        val lic = when (license) {
            "cc0" -> "CC0"
            "pdm" -> "gemeinfrei"
            else -> "CC ${license.uppercase()} $licenseVersion".trim()
        }
        return "Musik: „$title“ von $creator ($lic)" + (if (landingUrl.isNotBlank()) " – $landingUrl" else "")
    }
}

/**
 * Freie Musik aus dem Internet über die offene Openverse-Suche (api.openverse.org, ohne Schlüssel).
 * Es werden nur Lizenzen angefragt, die Bearbeitung und Veröffentlichung – auch geschäftlich – erlauben.
 */
object FreeMusic {
    private const val API = "https://api.openverse.org/v1/audio/"

    /** Stimmungen → englische Suchbegriffe (Openverse ist überwiegend englisch verschlagwortet). */
    val MOODS = listOf(
        "Fröhlich" to "happy upbeat", "Ruhig" to "calm ambient", "Elektronisch" to "electronic",
        "Techno" to "techno", "Business" to "corporate", "Filmisch" to "cinematic", "Akustisch" to "acoustic guitar",
        "Lounge" to "lounge chill", "Rock" to "rock", "Klavier" to "piano",
    )

    suspend fun search(query: String): List<FreeTrack> = withContext(Dispatchers.IO) {
        val q = query.trim().ifBlank { "background" }
        // Ohne Anmeldung erlaubt Openverse höchstens 20 Treffer je Anfrage (mehr → Fehler 401)
        val base = API + "?q=" + URLEncoder.encode(q, "UTF-8") + "&license=cc0,by,pdm&page_size=20"
        try {
            request(base + "&category=music")
        } catch (e: OpenverseAuth) {
            request(base) // Ausweich ohne Filter, der eine Anmeldung verlangen könnte
        }
    }

    /**
     * Kurze Loops für den Musik-Baukasten (Openverse: u. a. Freesound, ccMixter), 1–60 Sekunden.
     * Ohne Musik-Kategorie, weil Loops dort oft als Geräusch verschlagwortet sind.
     */
    suspend fun searchLoops(query: String): List<FreeTrack> = withContext(Dispatchers.IO) {
        val q = query.trim().ifBlank { "drum loop" }
        request(API + "?q=" + URLEncoder.encode(q, "UTF-8") + "&license=cc0,by,pdm&page_size=20", minMs = 1_000, maxMs = 60_000)
    }

    private class OpenverseAuth : IOException("Musik-Suche nicht erreichbar (401).")

    private fun request(url: String, minMs: Long = 15_000, maxMs: Long = Long.MAX_VALUE): List<FreeTrack> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 20_000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "KI-GenC/1.0 (Android; Musik fuer Werbevideos)")
        }
        return try {
            val code = conn.responseCode
            if (code == 401) throw OpenverseAuth()
            if (code == 429) throw IOException("Die Musik-Suche ist gerade ausgelastet. Bitte in einer Minute erneut versuchen.")
            if (code !in 200..299) throw IOException("Musik-Suche nicht erreichbar ($code).")
            val o = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val arr = o.optJSONArray("results") ?: return emptyList()
            val skipped = mutableMapOf<String, Int>()
            fun skip(why: String): FreeTrack? { skipped[why] = (skipped[why] ?: 0) + 1; return null }
            val list = (0 until arr.length()).mapNotNull { i ->
                val r = arr.optJSONObject(i) ?: return@mapNotNull null
                var fileUrl = r.optString("url")
                if (fileUrl.startsWith("http://")) fileUrl = "https://" + fileUrl.removePrefix("http://")
                if (!fileUrl.startsWith("https://")) return@mapNotNull skip("url")
                val type = normType(r.optString("filetype").ifBlank { fileUrl.substringBefore('?').substringAfterLast('.', "") })
                val lic = r.optString("license").lowercase()
                if (lic !in setOf("cc0", "pdm", "by")) return@mapNotNull skip("lizenz $lic")
                if (type in setOf("mid", "midi")) return@mapNotNull skip("typ $type")
                val dur = r.optLong("duration", 0L)
                if (dur in 1 until minMs) return@mapNotNull skip("kurz") // zu kurz für Hintergrundmusik
                if (dur > maxMs) return@mapNotNull skip("lang")
                FreeTrack(
                    id = r.optString("id"), title = r.optString("title").ifBlank { "Ohne Titel" },
                    creator = r.optString("creator").ifBlank { "unbekannt" }, url = fileUrl, durationMs = dur,
                    license = lic, licenseVersion = r.optString("license_version"), licenseUrl = r.optString("license_url"),
                    landingUrl = r.optString("foreign_landing_url"), provider = r.optString("source").ifBlank { r.optString("provider") },
                    filetype = type,
                )
            }
            // Für die Fehlersuche: was kam an, was wurde aussortiert (Optionen → Fehlerprotokoll)
            if (list.isEmpty()) ErrorLog.log("Freie Musik", message = "${arr.length()} Treffer, 0 passend; aussortiert: $skipped")
            list
        } finally {
            conn.disconnect()
        }
    }

    /** Dateityp vereinheitlichen (Jamendo meldet z. B. „mp32“). */
    private fun normType(raw: String): String {
        val t = raw.lowercase().trim()
        return when {
            t.startsWith("mp3") || t == "mpeg" || t == "mpga" -> "mp3"
            t == "oga" || t == "opus" -> "ogg"
            t.isBlank() || t.length > 5 || t.contains('/') -> "mp3"
            else -> t
        }
    }

    /** Lädt das Stück in den Cache (für das Video). */
    suspend fun download(context: Context, t: FreeTrack, folder: String = "freie_musik", minBytes: Long = 10_000): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, folder).apply { mkdirs() }
        val ext = t.filetype.ifBlank { "mp3" }
        val out = File(dir, "musik_${t.id.take(12).ifBlank { "stueck" }}.$ext")
        if (out.exists() && out.length() > minBytes) return@withContext out
        var url = URL(t.url)
        repeat(5) {
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 60_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "KI-GenC/1.0 (Android)")
            }
            try {
                val code = conn.responseCode
                if (code in 300..399) {
                    url = URL(url, conn.getHeaderField("Location") ?: throw IOException("Weiterleitung ohne Ziel"))
                    return@repeat
                }
                if (code !in 200..299) throw IOException("Musik konnte nicht geladen werden ($code).")
                val tmp = File(dir, out.name + ".part")
                conn.inputStream.use { input -> tmp.outputStream().use { input.copyTo(it) } }
                if (tmp.length() < minBytes) { tmp.delete(); throw IOException("Die Musikdatei ist leer.") }
                tmp.renameTo(out)
                return@withContext out
            } finally {
                conn.disconnect()
            }
        }
        throw IOException("Zu viele Weiterleitungen beim Laden der Musik.")
    }
}

private fun mmss(ms: Long): String = if (ms <= 0) "" else "%d:%02d".format(ms / 60_000, ms / 1000 % 60)

/**
 * Auswahl freier Musik: Stimmung oder Suchbegriff, Hörprobe, „Verwenden“ lädt das Stück herunter.
 * [onChosen] bekommt die heruntergeladene Datei und das Stück (für den Musik-Nachweis).
 */
@Composable
fun FreeMusicDialog(onDismiss: () -> Unit, onChosen: (File, FreeTrack) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var mood by remember { mutableStateOf(0) }
    var results by remember { mutableStateOf<List<FreeTrack>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf<String?>(null) }
    var preparing by remember { mutableStateOf<String?>(null) }
    var downloading by remember { mutableStateOf<String?>(null) }
    val player = remember { arrayOfNulls<MediaPlayer>(1) }

    // Hörprobe beenden. Wichtig: der Player wird ausdrücklich angesprochen (p.stop()) – ein bloßes stop()
    // innerhalb von player.run {…} rief früher diese Funktion selbst endlos auf und ließ die App abstürzen.
    fun stopPreview() {
        val p = player[0]
        player[0] = null
        playing = null
        preparing = null
        if (p != null) {
            runCatching { p.setOnPreparedListener(null); p.setOnCompletionListener(null); p.setOnErrorListener(null) }
            runCatching { p.stop() }
            runCatching { p.release() }
        }
    }

    fun run(q: String) {
        stopPreview()
        loading = true; error = null
        scope.launch {
            try {
                results = FreeMusic.search(q)
                if (results.isEmpty()) error = "Nichts gefunden – probier eine andere Stimmung oder einen englischen Begriff (z. B. „summer“)."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ErrorLog.log("Freie Musik suchen", e)
                results = emptyList()
                error = e.message ?: "Musik-Suche nicht erreichbar."
            } finally {
                loading = false
            }
        }
    }

    fun toggle(t: FreeTrack) {
        if (playing == t.id || preparing == t.id) { stopPreview(); return }
        stopPreview()
        preparing = t.id
        val mp = MediaPlayer()
        player[0] = mp
        runCatching {
            mp.setAudioAttributes(AudioAttributes.Builder().setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).setUsage(AudioAttributes.USAGE_MEDIA).build())
            mp.setDataSource(t.url)
            mp.setOnPreparedListener { if (player[0] === mp) { it.start(); preparing = null; playing = t.id } }
            mp.setOnCompletionListener { if (player[0] === mp) stopPreview() }
            mp.setOnErrorListener { _, _, _ -> if (player[0] === mp) { stopPreview(); error = "Hörprobe nicht abspielbar." }; true }
            mp.prepareAsync()
        }.onFailure { stopPreview(); error = "Hörprobe nicht abspielbar." }
    }

    LaunchedEffect(Unit) { run(FreeMusic.MOODS[0].second) }
    DisposableEffect(Unit) { onDispose { stopPreview() } }

    Dialog(onDismissRequest = { stopPreview(); onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Freie Musik", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f).asHeading())
                    IconButton(onClick = { stopPreview(); onDismiss() }) { Icon(Icons.Filled.Close, "Schließen") }
                }
                Text(
                    "Musik aus dem Internet (Openverse: Jamendo, Wikimedia, Freesound) – nur Stücke, die du in Videos verwenden " +
                        "und veröffentlichen darfst. Bei „Nennung nötig“ bekommst du den Musik-Nachweis zum Kopieren.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(FreeMusic.MOODS.size) { i ->
                        FilterChip(selected = mood == i && query.isBlank(), onClick = { mood = i; query = ""; run(FreeMusic.MOODS[i].second) },
                            label = { Text(FreeMusic.MOODS[i].first) })
                    }
                }
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    placeholder = { Text("Eigener Suchbegriff (englisch, z. B. „summer“)") },
                    trailingIcon = { IconButton(onClick = { if (query.isNotBlank()) run(query) }) { Icon(Icons.Outlined.Search, "Suchen") } },
                    modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)
                )
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (loading) {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(Modifier.a11yLabel("Musik wird gesucht …"))
                    }
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                        items(results, key = { it.id }) { t ->
                            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                                Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { toggle(t) }) {
                                        if (preparing == t.id) CircularProgressIndicator(Modifier.size(24.dp).a11yLabel("Hörprobe lädt …"), strokeWidth = 2.dp)
                                        else Icon(
                                            if (playing == t.id) Icons.Outlined.PauseCircle else Icons.Outlined.PlayCircle,
                                            if (playing == t.id) "Hörprobe stoppen" else "Hörprobe abspielen", Modifier.size(32.dp)
                                        )
                                    }
                                    Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                                        Text(t.title, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                                        Text(
                                            listOf(t.creator, mmss(t.durationMs), t.provider).filter { it.isNotBlank() }.joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1
                                        )
                                        Text(
                                            I18n.tr(t.licenseLabel), style = MaterialTheme.typography.labelSmall,
                                            color = if (t.needsCredit) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    if (downloading == t.id) {
                                        CircularProgressIndicator(Modifier.size(28.dp).a11yLabel("Musik wird geladen …"), strokeWidth = 2.dp)
                                    } else {
                                        Button(onClick = {
                                            stopPreview()
                                            downloading = t.id; error = null
                                            scope.launch {
                                                try {
                                                    val f = FreeMusic.download(context, t)
                                                    onChosen(f, t)
                                                } catch (e: CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    ErrorLog.log("Freie Musik laden", e)
                                                    error = e.message ?: "Musik konnte nicht geladen werden."
                                                } finally {
                                                    downloading = null
                                                }
                                            }
                                        }, enabled = downloading == null) { Text("Verwenden") }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.size(2.dp))
                Text("Quelle: openverse.org", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/**
 * Musik-Zeile für Werbevideo und Diashow: eigene Datei wählen oder freie Musik aus dem Internet,
 * dazu (bei CC BY) der Musik-Nachweis mit Kopieren-Knopf.
 */
@Composable
fun MusicPicker(
    musicName: String?,
    credit: String?,
    enabled: Boolean,
    onPickFile: () -> Unit,
    onFreeMusic: (File, FreeTrack) -> Unit,
    onRemove: () -> Unit,
    kitSeconds: Int = 0,
    onKitMusic: ((eu.kigenc.app.ui.tools.MusicKitResult) -> Unit)? = null,
) {
    var showFree by remember { mutableStateOf(false) }
    var showKit by remember { mutableStateOf(false) }
    val copy = rememberCopyToClipboard()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = onPickFile, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(androidx.compose.material.icons.Icons.Outlined.MusicNote, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                Text(if (musicName == null) "Eigene Musik" else "Andere Datei", maxLines = 1)
            }
            androidx.compose.material3.FilledTonalButton(onClick = { showFree = true }, enabled = enabled, modifier = Modifier.weight(1f)) {
                Icon(androidx.compose.material.icons.Icons.Outlined.LibraryMusic, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                Text("Freie Musik", maxLines = 1)
            }
        }
        if (onKitMusic != null) {
            androidx.compose.material3.OutlinedButton(onClick = { showKit = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Icon(androidx.compose.material.icons.Icons.Outlined.Piano, null, Modifier.size(18.dp)); Spacer(Modifier.size(6.dp))
                Text("Musik selbst bauen (Baukasten)", maxLines = 1)
            }
        }
        if (musicName != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Musik: $musicName", style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.weight(1f))
                IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, I18n.tr("Musik entfernen")) }
            }
        }
        credit?.let { MusicCredit(it, copy) }
    }
    if (showFree) FreeMusicDialog(onDismiss = { showFree = false }, onChosen = { f, t -> showFree = false; onFreeMusic(f, t) })
    if (showKit && onKitMusic != null) eu.kigenc.app.ui.tools.MusicKitDialog(
        videoSeconds = kitSeconds, onDismiss = { showKit = false }, onUse = { showKit = false; onKitMusic(it) },
    )
}

/** Musik-Nachweis (CC BY): bitte in die Beitragsbeschreibung übernehmen. */
@Composable
fun MusicCredit(credit: String, copy: (String) -> Unit = rememberCopyToClipboard()) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Musik-Nachweis – bitte in die Beschreibung deines Beitrags kopieren:",
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
                androidx.compose.material3.Text(credit, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSecondaryContainer)
            }
            IconButton(onClick = { copy(credit) }) {
                Icon(androidx.compose.material.icons.Icons.Outlined.ContentCopy, I18n.tr("Musik-Nachweis kopieren"))
            }
        }
    }
}
