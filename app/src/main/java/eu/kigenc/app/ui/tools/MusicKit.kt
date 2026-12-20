@file:OptIn(ExperimentalMaterial3Api::class)

package eu.kigenc.app.ui.tools

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import eu.kigenc.app.data.ErrorLog
import eu.kigenc.app.i18n.I18n
import eu.kigenc.app.i18n.Text
import eu.kigenc.app.ui.components.FreeMusic
import eu.kigenc.app.ui.components.FreeTrack
import eu.kigenc.app.ui.components.MusicCredit
import eu.kigenc.app.ui.components.shareFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

/** Fertiges Stück aus dem Musik-Baukasten. [credit] ist nur bei Internet-Loops mit Namensnennung gesetzt. */
data class MusicKitResult(val file: File, val name: String, val credit: String?)

/**
 * Musik-Baukasten: die Seite liegt in assets/baukasten (Quelle: web/baukasten, siehe scripts/baukasten_build.py)
 * und läuft komplett im Gerät. Die Seite selbst darf nichts aus dem Internet laden – die Loop-Suche (Openverse)
 * und das Herunterladen erledigt die App und reicht die Dateien unter derselben Adresse durch.
 */
private const val BASE = "https://appassets.androidplatform.net/baukasten/"

private class MusicKitBridge(
    private val context: Context,
    private val scope: CoroutineScope,
    private val web: () -> WebView?,
    private val onDone: (MusicKitResult, Boolean) -> Unit,
) {
    private var part: File? = null
    private var tracks = mapOf<String, FreeTrack>()

    /** Alle Texte der Seite in der App-Sprache (leer bei Deutsch). */
    @JavascriptInterface
    fun trAll(): String {
        if (I18n.lang == "de") return "{}"
        return runCatching {
            val arr = JSONArray(context.assets.open("baukasten/strings.json").bufferedReader().use { it.readText() })
            val o = JSONObject()
            for (i in 0 until arr.length()) {
                val k = arr.getString(i)
                val v = I18n.tr(k)
                if (v != k) o.put(k, v)
            }
            o.toString()
        }.getOrDefault("{}")
    }

    @JavascriptInterface
    fun call(id: String, cmd: String, args: String) {
        val a = runCatching { JSONObject(args) }.getOrDefault(JSONObject())
        when (cmd) {
            // Datei-Stücke kommen der Reihe nach auf diesem Faden an → direkt anhängen
            "begin" -> reply(id, runCatching {
                val dir = File(context.cacheDir, "share").apply { mkdirs() }
                part = File(dir, "baukasten.part").apply { delete() }
                JSONObject()
            }.getOrElse { err(it) })
            "chunk" -> reply(id, runCatching {
                val f = part ?: error("Kein Export begonnen")
                FileOutputStream(f, true).use { it.write(android.util.Base64.decode(a.getString("d"), android.util.Base64.DEFAULT)) }
                JSONObject()
            }.getOrElse { err(it) })
            "done" -> reply(id, runCatching {
                val f = part ?: error("Kein Export begonnen")
                part = null
                val name = a.optString("name").ifBlank { "KI-GenC Musik" }.replace(Regex("[^\\p{L}\\p{N} ._-]"), "").trim()
                val out = File(f.parentFile, "$name.wav").apply { delete() }
                if (!f.renameTo(out)) { f.copyTo(out, overwrite = true); f.delete() }
                val use = a.optBoolean("use")
                val result = MusicKitResult(out, name, a.optString("credit").ifBlank { null })
                web()?.post { onDone(result, use) }
                JSONObject().put("message", I18n.tr(if (use) "Fertig – die Musik ist im Video." else "Fertig."))
            }.getOrElse { err(it) })
            "search" -> scope.launch {
                val res = try {
                    val list = FreeMusic.searchLoops(a.optString("q"))
                    tracks = tracks + list.associateBy { it.url }
                    val items = JSONArray()
                    list.forEach { t ->
                        items.put(JSONObject().put("id", t.id).put("title", t.title).put("creator", t.creator).put("dur", t.durationMs)
                            .put("license", t.license).put("needsCredit", t.needsCredit).put("credit", t.credit.replaceFirst("Musik:", "Loop:"))
                            .put("url", t.url).put("type", t.filetype).put("source", t.provider))
                    }
                    JSONObject().put("items", items)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ErrorLog.log("Baukasten: Loops suchen", e)
                    JSONObject().put("error", I18n.tr(e.message ?: "Loop-Suche nicht erreichbar."))
                }
                reply(id, res)
            }
            "load" -> scope.launch {
                val res = try {
                    val url = a.getString("url")
                    val t = tracks[url] ?: FreeTrack(
                        id = a.optString("id").ifBlank { url.hashCode().toString() }, title = "", creator = "", url = url, durationMs = 0,
                        license = "", licenseVersion = "", licenseUrl = "", landingUrl = "", provider = "", filetype = a.optString("type").ifBlank { "mp3" },
                    )
                    require(url.startsWith("https://")) { "Ungültige Adresse" }
                    val f = FreeMusic.download(context, t, folder = "baukasten_net", minBytes = 1_000)
                    JSONObject().put("src", BASE + "net/" + f.name)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ErrorLog.log("Baukasten: Loop laden", e)
                    JSONObject().put("error", I18n.tr(e.message ?: "Loop konnte nicht geladen werden."))
                }
                reply(id, res)
            }
            "open" -> {
                val url = a.optString("url")
                if (url.startsWith("https://")) web()?.post {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                }
                reply(id, JSONObject())
            }
            else -> reply(id, JSONObject().put("error", "Unbekannter Befehl"))
        }
    }

    private fun err(e: Throwable): JSONObject {
        ErrorLog.log("Baukasten: Speichern", e)
        return JSONObject().put("error", I18n.tr(e.message ?: "Speichern nicht möglich."))
    }

    private fun reply(id: String, o: JSONObject) {
        val js = "window.__kgReply(" + JSONObject.quote(id) + "," +
            JSONObject.quote(o.toString()).replace("\u2028", "\\u2028").replace("\u2029", "\\u2029") + ")"
        web()?.post { web()?.evaluateJavascript(js, null) }
    }
}

/** Liefert Seite, Symbol und Samples aus den Assets und heruntergeladene Loops aus dem Zwischenspeicher. Alles andere wird blockiert. */
private fun serve(context: Context, url: Uri): WebResourceResponse {
    val path = url.path.orEmpty().removePrefix("/baukasten/")
    val name = path.substringAfterLast('/')
    val mime = when (name.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html"
        "mp3" -> "audio/mpeg"
        "wav" -> "audio/wav"
        "ogg", "oga" -> "audio/ogg"
        "flac" -> "audio/flac"
        "m4a", "aac", "mp4" -> "audio/mp4"
        "png" -> "image/png"
        "json" -> "application/json"
        else -> "application/octet-stream"
    }
    val ok = Regex("[A-Za-z0-9._-]+").matches(name)
    val stream = runCatching {
        when {
            !ok || url.host != "appassets.androidplatform.net" || !url.path.orEmpty().startsWith("/baukasten/") -> null
            path.startsWith("net/") -> File(File(context.cacheDir, "baukasten_net"), name).takeIf { it.isFile }?.inputStream()
            path.startsWith("samples/") -> context.assets.open("baukasten/samples/$name")
            !path.contains('/') -> context.assets.open("baukasten/$name")
            else -> null
        }
    }.getOrNull()
    return if (stream != null) {
        WebResourceResponse(mime, if (mime == "text/html") "utf-8" else null, stream)
    } else {
        WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), "".byteInputStream())
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun MusicKitWeb(pick: Boolean, videoSeconds: Int, onDone: (MusicKitResult, Boolean) -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val done by rememberUpdatedState(onDone)
    val holder = remember { arrayOfNulls<WebView>(1) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        // App im Hintergrund → Musik anhalten
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) holder[0]?.evaluateJavascript("window.__kgStop&&window.__kgStop()", null) }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                holder[0] = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mediaPlaybackRequiresUserGesture = false
                setBackgroundColor(android.graphics.Color.rgb(0, 8, 27))
                addJavascriptInterface(MusicKitBridge(ctx.applicationContext, scope, { holder[0] }) { r, use -> done(r, use) }, "KIGenC")
                webViewClient = object : WebViewClient() {
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse = serve(ctx, request.url)
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                        val u = request.url
                        if (u.host == "appassets.androidplatform.net") return false
                        if (u.scheme == "https") runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, u).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }
                }
                val q = if (pick) "?pick=1&len=${videoSeconds.coerceAtLeast(0)}" else ""
                loadUrl(BASE + "index.html" + q)
            }
        },
        onRelease = { w ->
            w.evaluateJavascript("window.__kgStop&&window.__kgStop()", null)
            holder[0] = null
            w.stopLoading()
            w.destroy()
        },
    )
}

/** Werkzeug „Musik-Baukasten“: fertiges Stück speichern oder teilen. */
@Composable
fun MusicKitScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<MusicKitResult?>(null) }
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
        val r = result ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri)?.use { out -> r.file.inputStream().use { it.copyTo(out) } } != null }
                    .onFailure { ErrorLog.log("Baukasten: Datei sichern", it) }.getOrDefault(false)
            }
            Toast.makeText(context, I18n.tr(if (ok) "Gespeichert." else "Speichern nicht möglich."), Toast.LENGTH_SHORT).show()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text("Musik-Baukasten", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Outlined.ArrowBack, "Zurück") } },
            )
        }
    ) { inner ->
        MusicKitWeb(pick = false, videoSeconds = 0, onDone = { r, _ -> result = r }, modifier = Modifier.padding(inner).fillMaxSize())
    }
    result?.let { r ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("Musik fertig") },
            text = {
                Column {
                    androidx.compose.material3.Text(r.name + ".wav", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "Du kannst sie speichern, teilen oder im Werbevideo bzw. in der Diashow als eigene Musik wählen.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp, bottom = 6.dp)
                    )
                    r.credit?.let { MusicCredit(it) }
                }
            },
            confirmButton = { TextButton(onClick = { saveLauncher.launch(r.name + ".wav") }) { Text("Speichern") } },
            dismissButton = {
                TextButton(onClick = { context.shareFile(r.file, "audio/wav", I18n.tr("Musik teilen")) }) { Text("Teilen") }
            },
        )
    }
}

/** Baukasten aus Werbevideo/Diashow heraus: „Im Video verwenden“ gibt das Stück direkt zurück. */
@Composable
fun MusicKitDialog(videoSeconds: Int, onDismiss: () -> Unit, onUse: (MusicKitResult) -> Unit) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text("Musik-Baukasten", fontWeight = FontWeight.SemiBold) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, "Schließen") } },
                )
            }
        ) { inner ->
            MusicKitWeb(pick = true, videoSeconds = videoSeconds, onDone = { r, use -> if (use) onUse(r) }, modifier = Modifier.padding(inner).fillMaxSize())
        }
    }
}
