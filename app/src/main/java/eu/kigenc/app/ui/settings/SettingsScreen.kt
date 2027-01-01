@file:OptIn(ExperimentalMaterial3Api::class)

package eu.kigenc.app.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Image
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.style.TextOverflow
import eu.kigenc.app.ui.components.Hue
import eu.kigenc.app.ui.components.IconTile
import eu.kigenc.app.ui.components.SectionLabel
import eu.kigenc.app.ui.components.shareText
import eu.kigenc.app.data.ErrorLog
import eu.kigenc.app.data.BackupManager
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Backup
import androidx.compose.material.icons.outlined.Feedback
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Policy
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteForever
import androidx.compose.material.icons.outlined.FormatSize
import androidx.compose.material.icons.outlined.Language
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material.icons.outlined.RecordVoiceOver
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.SystemUpdate
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import eu.kigenc.app.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.kigenc.app.ai.friendlyMessage
import eu.kigenc.app.app
import eu.kigenc.app.data.AppSettings
import eu.kigenc.app.ui.components.EuFlag
import eu.kigenc.app.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import eu.kigenc.app.data.report

private val DEFAULT_CHAT_MODELS = listOf(
    "mistral-medium-latest", "mistral-large-latest", "mistral-small-latest",
    "magistral-medium-latest", "ministral-8b-latest",
)
private val DEFAULT_CODE_MODELS = listOf(
    "codestral-latest", "devstral-medium-latest", "devstral-small-latest", "mistral-medium-latest",
)

@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val app = context.app
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val settings by app.settings.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
    var showMemory by remember { mutableStateOf(false) }
    var showPlus by remember { mutableStateOf(false) }
    val plusState by eu.kigenc.app.plus.Plus.state.collectAsStateWithLifecycle()
    val plusPreview by eu.kigenc.app.plus.Plus.preview.collectAsStateWithLifecycle()
    var versionTaps by remember { mutableStateOf(0) }
    if (showPlus) PlusDialog(hasOwnKey = settings.ownApiKey.isNotBlank(), onDismiss = { showPlus = false })
    if (showMemory) MemoryDialog(onDismiss = { showMemory = false })
    var revokeConsent by remember { mutableStateOf(false) }
    if (revokeConsent) {
        AlertDialog(
            onDismissRequest = { revokeConsent = false },
            title = { Text("Zustimmung widerrufen?") },
            text = {
                Text(
                    "Ohne deine Zustimmung sendet KI-GenC keine Daten mehr an KI-Dienste. Die App wird geschlossen; " +
                        "beim nächsten Start wirst du erneut gefragt. Deine gespeicherten Daten bleiben erhalten."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    revokeConsent = false
                    eu.kigenc.app.ui.AiConsent.set(context, false)
                    var c: android.content.Context? = context
                    while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                    (c as? android.app.Activity)?.finish()
                }) { Text("Widerrufen") }
            },
            dismissButton = { TextButton(onClick = { revokeConsent = false }) { Text("Abbrechen") } },
        )
    }
    val updateState by app.updates.state.collectAsStateWithLifecycle()

    var keyInput by remember { mutableStateOf("") }
    var keyLoaded by remember { mutableStateOf(false) }
    var showKey by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var keyStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var modelPicker by remember { mutableStateOf<String?>(null) } // "chat" | "code"
    var confirmDelete by remember { mutableStateOf(false) }
    var showImageProvider by remember { mutableStateOf(false) }
    var showLog by remember { mutableStateOf(false) }
    var showWhatsNew by remember { mutableStateOf(false) }
    var busyBackup by remember { mutableStateOf<String?>(null) }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busyBackup = "Sicherung wird erstellt …"
            val result = runCatching { BackupManager.export(context, app.settings, uri) }
            busyBackup = null
            Toast.makeText(context, eu.kigenc.app.i18n.I18n.tr(result.fold({ "Sicherung gespeichert ($it Dateien)." }, { "Sicherung fehlgeschlagen: ${it.report("Sicherung")}" })),
                Toast.LENGTH_LONG
            ).show()
        }
    }
    var pendingImport by remember { mutableStateOf<android.net.Uri?>(null) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> pendingImport = uri }

    LaunchedEffect(Unit) {
        keyInput = app.settings.current().ownApiKey
        keyLoaded = true
    }

    fun testKey(key: String) {
        scope.launch {
            testing = true
            keyStatus = null
            try {
                val models = app.mistral.listModels(key.trim())
                app.settings.setCachedModels(models.map { it.id })
                keyStatus = true to "Verbunden ✓ – ${models.size} Modelle verfügbar"
            } catch (e: Exception) {
                keyStatus = false to e.report("Schlüsseltest")
            } finally {
                testing = false
            }
        }
    }

    // Neues Design: Übersicht aus kurzen Zeilen (aktueller Wert rechts), Details auf Unterseiten
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    BackHandler(enabled = page != null) { page = null }
    val overviewState = rememberLazyListState()
    val pageTitle = when (page) {
        "key" -> "Mistral-Schlüssel"
        "design" -> "Design"
        "icon" -> "App-Symbol"
        "language" -> "App-Sprache"
        "textsize" -> "Schriftgröße"
        "music" -> "Musik beim Start"
        "memory" -> "Gedächtnis"
        "beta" -> "Testversion"
        "updates" -> "Updates"
        "data" -> "Daten sichern & löschen"
        "privacy" -> "Datenschutz"
        else -> "Einstellungen"
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(pageTitle, fontWeight = FontWeight.SemiBold) },
                navigationIcon = {
                    if (page != null) {
                        IconButton(onClick = { page = null }) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, eu.kigenc.app.i18n.I18n.tr("Zurück"))
                        }
                    }
                },
            )
        }
    ) { padding ->
        key(page) {
        LazyColumn(
            state = if (page == null) overviewState else rememberLazyListState(),
            contentPadding = padding,
            modifier = Modifier.fillMaxSize()
        ) {
            when (page) {
                null -> {
                    // KI-GenC Plus (Abo): vorerst nur für Tester sichtbar (siehe PlusConfig.PUBLIC)
                    if (eu.kigenc.app.plus.Plus.visible(plusPreview, plusState)) {
                        item { OverviewLabel("KI-GenC Plus") }
                        item { SettingRow(Icons.Outlined.Star, "KI-GenC Plus", plusSummary()) { showPlus = true } }
                    }
                    item { OverviewLabel("Darstellung") }
                    item {
                        val d = eu.kigenc.app.ui.theme.designById(settings.effectiveDesign(androidx.compose.foundation.isSystemInDarkTheme()))
                        NavRow(Icons.Outlined.Palette, Hue.VIOLET, "Design", if (settings.dynamicColor) "Material You" else d.name) { page = "design" }
                    }
                    item {
                        val iconLabel = remember { eu.kigenc.app.data.AppIcons.current(context).label }
                        NavRow(Icons.Outlined.Apps, Hue.PINK, "App-Symbol", iconLabel) { page = "icon" }
                    }
                    item {
                        val c = eu.kigenc.app.i18n.I18n.choice
                        val name = eu.kigenc.app.i18n.I18n.LANGUAGES.firstOrNull { it.first == c }?.second ?: "Gerätesprache"
                        // Sprachnamen nicht übersetzen – außer „Gerätesprache“
                        NavRow(Icons.Outlined.Language, Hue.BLUE, "App-Sprache", name, translateValue = c == "system") { page = "language" }
                    }
                    item {
                        NavRow(
                            Icons.Outlined.FormatSize, Hue.TEAL, "Schriftgröße",
                            eu.kigenc.app.ui.theme.TEXT_SIZES.getOrNull(settings.textSize)?.first ?: "Normal",
                        ) { page = "textsize" }
                    }
                    item {
                        NavRow(
                            Icons.Outlined.MusicNote, Hue.ORANGE, "Musik beim Start",
                            if (settings.startMusic) eu.kigenc.app.data.MUSIC_GENRES.firstOrNull { it.first == settings.musicGenre }?.second ?: "An" else "Aus",
                        ) { page = "music" }
                    }

                    item { OverviewLabel("KI & Assistent") }
                    item {
                        NavRow(
                            Icons.Outlined.Key, Hue.CYAN, "Mistral-Schlüssel",
                            when {
                                settings.plus -> "KI-GenC Plus"
                                settings.ownApiKey.isNotBlank() -> "Eigener Schlüssel"
                                settings.usesTestKey -> "Test-Schlüssel"
                                settings.free || eu.kigenc.app.plus.Plus.freeOpen -> "Gratis-Stufe"
                                else -> "Fehlt"
                            },
                        ) { page = "key" }
                    }
                    item { NavRow(Icons.Outlined.AutoAwesome, Hue.VIOLET, "Chat-Modell", settings.chatModel, translateValue = false) { modelPicker = "chat" } }
                    item { NavRow(Icons.Outlined.Code, Hue.GREEN, "Code-Modell", settings.codeModel, translateValue = false) { modelPicker = "code" } }
                    item { NavRow(Icons.Outlined.Image, Hue.PINK, "Bildgenerator", imageProviderLabel(settings.imageProvider)) { showImageProvider = true } }
                    item {
                        NavRow(Icons.Outlined.Psychology, Hue.AMBER, "Gedächtnis", if (settings.memoryEnabled) "An" else "Aus") { page = "memory" }
                    }
                    item {
                        ToggleRow(Icons.Outlined.RecordVoiceOver, Hue.BLUE, "Antworten vorlesen", settings.autoSpeak) {
                            scope.launch { app.settings.setAutoSpeak(it) }
                        }
                    }

                    item { OverviewLabel("Daten & Hilfe") }
                    if (eu.kigenc.app.ui.Beta.isBeta) {
                        item {
                            NavRow(Icons.Outlined.Science, Hue.ORANGE, "Testversion", "Noch ${eu.kigenc.app.ui.Beta.daysLeft()} Tage") { page = "beta" }
                        }
                    }
                    item {
                        NavRow(
                            Icons.Outlined.SystemUpdate, Hue.GREEN, "Updates",
                            (updateState as? UpdateState.Available)?.let { "Version ${it.info.versionName} verfügbar" } ?: app.updates.currentVersionName,
                            translateValue = updateState is UpdateState.Available,
                        ) { page = "updates" }
                    }
                    item { NavRow(Icons.Outlined.NewReleases, Hue.VIOLET, "Was ist neu?", null) { showWhatsNew = true } }
                    item { NavRow(Icons.Outlined.Backup, Hue.TEAL, "Daten sichern & löschen", null) { page = "data" } }
                    item { NavRow(Icons.Outlined.Shield, Hue.BLUE, "Datenschutz", "EU · ohne Tracking") { page = "privacy" } }
                    item { NavRow(Icons.Outlined.BugReport, Hue.ORANGE, "Fehlerprotokoll", null) { showLog = true } }
                    item { HorizontalDivider(Modifier.padding(vertical = 8.dp)) }
                    item {
                        ListItem(
                            leadingContent = { EuFlag(Modifier.height(20.dp)) },
                            headlineContent = { Text("KI-GenC ${app.updates.currentVersionName}") },
                            supportingContent = {
                                Text(
                                    "Unabhängige App – kein offizielles Angebot der Europäischen Union.\n" +
                                        "Kotlin · Jetpack Compose · Material 3 · Mistral AI\n" +
                                        (if (app.updates.repo.isNotBlank()) "Updates: github.com/${app.updates.repo}" else "")
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                }
                "key" -> {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // Play-Version: Tester schalten mit ihrem Zugangscode den Test-Schlüssel frei
                                if (eu.kigenc.app.ui.Beta.codeUnlock && settings.ownApiKey.isBlank()) {
                                    eu.kigenc.app.ui.TesterCodeField(onUnlocked = { keyStatus = true to "Tester-Zugang aktiv ✓" })
                                }
                                if (settings.usesTestKey && eu.kigenc.app.ui.Beta.isBeta) {
                                    Text(
                                        "✓ Test-Schlüssel aktiv – für die Testversion ist bereits ein Mistral-Schlüssel hinterlegt. " +
                                            "Du musst nichts eintragen. Optional kannst du hier deinen eigenen Schlüssel verwenden.",
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                OutlinedTextField(
                                    value = keyInput,
                                    onValueChange = { keyInput = it; keyStatus = null },
                                    label = { Text("API-Schlüssel") },
                                    leadingIcon = { Icon(Icons.Outlined.Key, null) },
                                    trailingIcon = {
                                        IconButton(onClick = { showKey = !showKey }) {
                                            Icon(
                                                if (showKey) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                if (showKey) "Verbergen" else "Anzeigen"
                                            )
                                        }
                                    },
                                    singleLine = true,
                                    enabled = keyLoaded,
                                    visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Button(
                                        onClick = {
                                            scope.launch { app.settings.setApiKey(keyInput) }
                                            if (keyInput.isNotBlank()) testKey(keyInput)
                                        },
                                        enabled = keyLoaded && !testing
                                    ) { Text("Speichern & testen") }
                                    Spacer(Modifier.size(12.dp))
                                    if (testing) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                                }
                                keyStatus?.let { (ok, msg) ->
                                    Text(
                                        msg,
                                        color = if (ok) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                Text(
                                    "Ein eigener Schlüssel ist freiwillig. Er braucht ein Mistral-Konto mit Guthaben; die Nutzung rechnet Mistral direkt mit dir ab. " +
                                        "Erstellen kannst du ihn auf console.mistral.ai unter „API Keys“.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                TextButton(onClick = { uri.openUri("https://console.mistral.ai/api-keys") }) {
                                    Text("Schlüssel bei Mistral erstellen")
                                }
                            }
                        }
                    }
                }
                "design" -> {
                    item {
                        Text(
                            "Wähle eine Oberfläche – wie die Skins eines Synthesizers. Die Änderung gilt sofort.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                        )
                    }
                    item {
                        val current = eu.kigenc.app.ui.theme.designById(settings.effectiveDesign(androidx.compose.foundation.isSystemInDarkTheme()))
                        AppearanceChooser(
                            mode = when {
                                settings.dynamicColor -> ""
                                settings.appearance == "auto" -> "auto"
                                current.dark -> "dark"
                                else -> "light"
                            },
                        ) { mode ->
                            scope.launch {
                                app.settings.setAppearance(mode, current.id, current.dark)
                                if (settings.dynamicColor) app.settings.setDynamicColor(false)
                            }
                        }
                    }
                    item {
                        DesignPicker(settings.effectiveDesign(androidx.compose.foundation.isSystemInDarkTheme()), enabled = !settings.dynamicColor) { d ->
                            scope.launch {
                                app.settings.chooseDesign(d.id, d.dark)
                                if (settings.dynamicColor) app.settings.setDynamicColor(false)
                            }
                        }
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        item {
                            SwitchRow(Icons.Outlined.Palette, "Material-You-Farben", "Statt eines Designs die Farben deines Hintergrundbilds nutzen", settings.dynamicColor) {
                                scope.launch { app.settings.setDynamicColor(it) }
                            }
                        }
                    }
                }
                "icon" -> {
                    item {
                        var currentIcon by remember { mutableStateOf(eu.kigenc.app.data.AppIcons.current(context).id) }
                        val design = eu.kigenc.app.ui.theme.designById(settings.effectiveDesign(androidx.compose.foundation.isSystemInDarkTheme()))
                        Column {
                            Text(
                                "Symbol auf dem Startbildschirm. Nach dem Wechsel kann es einige Sekunden dauern, bis es erscheint – ggf. das Symbol neu auf den Startbildschirm ziehen.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp)
                            )
                            AppIconPicker(currentIcon) { icon ->
                                eu.kigenc.app.data.AppIcons.apply(context, icon.id)
                                currentIcon = icon.id
                            }
                            if (design.iconId != currentIcon) {
                                TextButton(
                                    onClick = { eu.kigenc.app.data.AppIcons.apply(context, design.iconId); currentIcon = design.iconId },
                                    modifier = Modifier.padding(horizontal = 16.dp)
                                ) { Text("Symbol passend zum Design „${design.name}“ verwenden") }
                            }
                        }
                    }
                }
                "language" -> {
                    item {
                        LanguageChooser()
                    }
                }
                "textsize" -> {
                    item {
                        TextSizeChooser(settings.textSize) { step -> scope.launch { app.settings.setTextSize(step) } }
                    }
                }
                "music" -> {
                    item {
                        SwitchRow(
                            Icons.Outlined.MusicNote, "Nr. 1 der Charts abspielen",
                            "Beim Öffnen der App läuft eine 30-Sekunden-Hörprobe (Deezer) – nicht im Lautlos-Modus und nicht, wenn schon Musik läuft",
                            settings.startMusic
                        ) { scope.launch { app.settings.setStartMusic(it) } }
                    }
                    if (settings.startMusic) {
                        item { MusicGenreChooser(settings.musicGenre) { id -> scope.launch { app.settings.setMusicGenre(id) } } }
                    }
                }
                "memory" -> {
                    item {
                        SwitchRow(
                            Icons.Outlined.Psychology, "Gedächtnis nutzen",
                            "Die KI kennt in jedem Chat, was sie sich über dich gemerkt hat. Sag z. B. „Merk dir, dass …“",
                            settings.memoryEnabled
                        ) { scope.launch { app.settings.setMemoryEnabled(it) } }
                    }
                    if (settings.memoryEnabled) {
                        item {
                            SwitchRow(
                                Icons.Outlined.AutoAwesome, "Automatisch dazulernen",
                                "Erkennt in deinen Nachrichten Dinge wie Name, Beruf oder Vorlieben – keine sensiblen Angaben",
                                settings.memoryAuto
                            ) { scope.launch { app.settings.setMemoryAuto(it) } }
                        }
                    }
                    item {
                        val facts by app.memory.facts.collectAsStateWithLifecycle()
                        SettingRow(
                            Icons.Outlined.Psychology, "Gemerktes ansehen und bearbeiten",
                            if (facts.isEmpty()) "Noch nichts gemerkt" else "${facts.size} Einträge – nur auf diesem Gerät gespeichert",
                        ) { showMemory = true }
                    }
                }
                "beta" -> {
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Science, null) },
                            headlineContent = { Text("Gültig bis ${eu.kigenc.app.ui.Beta.expiryText()}") },
                            supportingContent = { Text("Noch ${eu.kigenc.app.ui.Beta.daysLeft()} Tage · Code ${eu.kigenc.app.ui.Beta.storedCode(context) ?: "–"}") },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Feedback, null) },
                            headlineContent = { Text("Feedback senden") },
                            supportingContent = { Text("Was gefällt dir, was funktioniert nicht?") },
                            modifier = Modifier.clickable {
                                // Per WhatsApp, E-Mail usw. an die Person schicken, von der du die Testversion hast.
                                context.shareText(
                                    "Feedback zu KI-GenC (Testversion ${eu.kigenc.app.BuildConfig.VERSION_NAME}, " +
                                        "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}):\n\n"
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                }
                "updates" -> {
                    item {
                        SwitchRow(Icons.Outlined.SystemUpdate, "Automatisch aktualisieren", "Sucht regelmäßig nach neuen Versionen", settings.autoUpdate) {
                            scope.launch { app.settings.setAutoUpdate(it) }
                        }
                    }
                    if (settings.autoUpdate) {
                        item {
                            SwitchRow(
                                Icons.Outlined.SystemUpdate, "Im Hintergrund installieren",
                                "Neue Versionen werden installiert, während du die App nicht nutzt – ohne Nachfrage, soweit Android es erlaubt",
                                settings.autoInstall
                            ) { scope.launch { app.settings.setAutoInstall(it) } }
                        }
                    }
                    item {
                        Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Installierte Version: ${app.updates.currentVersionName} (Build ${app.updates.currentVersionCode})",
                                style = MaterialTheme.typography.bodyMedium,
                                // Fünfmal tippen schaltet die Plus-Vorschau für Tester frei (solange Plus noch nicht öffentlich ist)
                                modifier = Modifier.clickable(
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                                    indication = null,
                                ) {
                                    versionTaps++
                                    if (versionTaps >= 5) {
                                        versionTaps = 0
                                        if (eu.kigenc.app.plus.Plus.enabled) {
                                            eu.kigenc.app.plus.Plus.unlockPreview()
                                            showPlus = true
                                        }
                                    }
                                }
                            )
                            val statusText = when (val s = updateState) {
                                UpdateState.Checking -> "Suche nach Updates …"
                                UpdateState.UpToDate -> "Du hast die neueste Version ✓"
                                UpdateState.NotConfigured -> if (eu.kigenc.app.BuildConfig.SELF_UPDATE) "Diese Version wurde lokal gebaut – Selbst-Update ist deaktiviert." else "Updates erhältst du über Google Play."
                                is UpdateState.Available -> "Version ${s.info.versionName} ist verfügbar."
                                is UpdateState.Downloading -> "Lade herunter … ${(s.progress * 100).toInt()} %"
                                is UpdateState.Installing -> "Installation läuft …"
                                is UpdateState.NeedsPermission -> "Berechtigung zum Installieren erforderlich."
                                is UpdateState.Failed -> s.message
                                UpdateState.Idle -> null
                            }
                            statusText?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (updateState is UpdateState.Failed) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showWhatsNew = true }, contentPadding = PaddingValues(0.dp)) {
                                Icon(Icons.Outlined.NewReleases, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Was ist neu?")
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { scope.launch { app.updates.check(reportOffline = true) } },
                                    enabled = updateState !is UpdateState.Checking && updateState !is UpdateState.Downloading
                                ) { Text("Nach Updates suchen") }
                                (updateState as? UpdateState.Available)?.let { s ->
                                    Button(onClick = { scope.launch { app.updates.downloadAndInstall(s.info) } }) {
                                        Text("Installieren")
                                    }
                                }
                            }
                        }
                    }
                }
                "data" -> {
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Backup, null) },
                            headlineContent = { Text("Daten sichern") },
                            supportingContent = { Text("Chats, Aufgaben, Bilder und Einstellungen als ZIP-Datei (ohne API-Schlüssel)") },
                            modifier = Modifier.clickable {
                                exportLauncher.launch("KI-GenC-Sicherung-${java.time.LocalDate.now()}.zip")
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Restore, null) },
                            headlineContent = { Text("Daten wiederherstellen") },
                            supportingContent = { Text("Aus einer KI-GenC-Sicherung (ZIP) einlesen") },
                            modifier = Modifier.clickable { importLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.DeleteForever, null, tint = MaterialTheme.colorScheme.error) },
                            headlineContent = { Text("Alle Unterhaltungen & Bilder löschen", color = MaterialTheme.colorScheme.error) },
                            modifier = Modifier.clickable { confirmDelete = true },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                }
                "privacy" -> {
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Shield, null) },
                            headlineContent = { Text("Europäisch & privat") },
                            supportingContent = {
                                Text(
                                    "Anfragen gehen ausschließlich an Mistral AI (Paris, Rechenzentren in der EU, DSGVO). " +
                                        "Dein Schlüssel wird mit dem Android-Keystore verschlüsselt. Unterhaltungen und Bilder " +
                                        "bleiben auf deinem Gerät. Es gibt keine Werbung und kein Tracking."
                                )
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Policy, null) },
                            headlineContent = { Text("Datenschutzerklärung") },
                            modifier = Modifier.clickable {
                                uri.openUri("https://github.com/${app.updates.repo.ifBlank { "wolter67aw-cloud/eu-ki-genc" }}/blob/main/docs/datenschutz.md")
                            },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                    item {
                        ListItem(
                            leadingContent = { Icon(Icons.Outlined.Shield, null) },
                            headlineContent = { Text("Zustimmung zur KI-Nutzung") },
                            supportingContent = { Text("Erteilt – antippen, um sie zu widerrufen") },
                            modifier = Modifier.clickable { revokeConsent = true },
                            colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
                        )
                    }
                }
                else -> {}
            }
        }
        }
    }

    modelPicker?.let { which ->
        val current = if (which == "chat") settings.chatModel else settings.codeModel
        val defaults = if (which == "chat") DEFAULT_CHAT_MODELS else DEFAULT_CODE_MODELS
        val fetched = settings.cachedModels.filter { id ->
            if (which == "code") id.contains("code") || id.contains("devstral") || id.startsWith("mistral-") || id.startsWith("magistral")
            else !id.contains("codestral") && !id.contains("embed")
        }
        val options = (listOf(current) + defaults + fetched).distinct()
        AlertDialog(
            onDismissRequest = { modelPicker = null },
            title = { Text(if (which == "chat") "Chat-Modell wählen" else "Code-Modell wählen") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (settings.cachedModels.isEmpty()) {
                        Text(
                            "Tipp: Nach „Speichern & testen“ erscheinen hier alle für dein Konto verfügbaren Modelle.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 8.dp)
                        )
                    }
                    options.forEach { id ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = id == current, role = Role.RadioButton) {
                                    scope.launch {
                                        if (which == "chat") app.settings.setChatModel(id) else app.settings.setCodeModel(id)
                                    }
                                    modelPicker = null
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            RadioButton(selected = id == current, onClick = null)
                            Spacer(Modifier.size(8.dp))
                            Column {
                                Text(id)
                                if (id.endsWith("-latest")) {
                                    Text(
                                        "aktualisiert sich automatisch auf die neueste Version",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { modelPicker = null }) { Text("Schließen") } }
        )
    }

    if (showImageProvider) {
        // Nur den eigenen Schlüssel zeigen – der Test-Schlüssel der Testversion bleibt verborgen
        var bflInput by remember { mutableStateOf(settings.ownBflKey) }
        AlertDialog(
            onDismissRequest = { showImageProvider = false },
            title = { Text("Bildgenerator wählen") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    IMAGE_PROVIDERS.forEach { (id, title, desc) ->
                        Row(
                            verticalAlignment = Alignment.Top,
                            modifier = Modifier
                                .fillMaxWidth()
                                .selectable(selected = settings.imageProvider == id, role = Role.RadioButton) {
                                    scope.launch { app.settings.setImageProvider(id) }
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            RadioButton(selected = settings.imageProvider == id, onClick = null)
                            Spacer(Modifier.size(8.dp))
                            Column {
                                Text(title)
                                Text(desc, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    Text(
                        "Gesichtstreue Fotobearbeitung: Mit einem Black-Forest-Labs-Schlüssel bearbeitet die App dein echtes " +
                            "Foto (FLUX Kontext), Gesichter bleiben erhalten – egal welcher Generator oben gewählt ist.",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 12.dp)
                    )
                    if (settings.usesTestBflKey) {
                        Text(
                            "✓ Test-Schlüssel aktiv – in der Testversion ist bereits ein Black-Forest-Labs-Schlüssel hinterlegt. " +
                                "Du musst nichts eintragen.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    run {
                        OutlinedTextField(
                            value = bflInput, onValueChange = { bflInput = it },
                            label = { Text("Black-Forest-Labs-Schlüssel (optional)") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                        )
                        TextButton(onClick = { uri.openUri("https://dashboard.bfl.ai/") }) { Text("Schlüssel bei bfl.ai erstellen") }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        app.settings.setBflKey(bflInput)
                    }
                    showImageProvider = false
                }) { Text("Speichern") }
            }
        )
    }

    busyBackup?.let { text ->
        AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                Spacer(Modifier.size(12.dp))
                Text(text)
            }
        })
    }

    pendingImport?.let { uri ->
        AlertDialog(
            onDismissRequest = { pendingImport = null },
            title = { Text("Sicherung wiederherstellen?") },
            text = { Text("Vorhandene Chats und Aufgaben mit gleichem Namen werden überschrieben. Danach startet die App neu. API-Schlüssel musst du ggf. neu eintragen.") },
            confirmButton = {
                TextButton(onClick = {
                    pendingImport = null
                    scope.launch {
                        busyBackup = "Sicherung wird eingelesen …"
                        val result = runCatching { BackupManager.import(context, app.settings, uri) }
                        busyBackup = null
                        result.onSuccess {
                            Toast.makeText(context, eu.kigenc.app.i18n.I18n.tr("$it Dateien wiederhergestellt – die App startet neu."), Toast.LENGTH_LONG).show()
                            delay(1500)
                            android.os.Process.killProcess(android.os.Process.myPid())
                        }.onFailure {
                            Toast.makeText(context, eu.kigenc.app.i18n.I18n.tr("Wiederherstellen fehlgeschlagen: ${it.report("Wiederherstellen")}"), Toast.LENGTH_LONG).show()
                        }
                    }
                }) { Text("Wiederherstellen") }
            },
            dismissButton = { TextButton(onClick = { pendingImport = null }) { Text("Abbrechen") } }
        )
    }

    if (showWhatsNew) {
        WhatsNewDialog(eu.kigenc.app.update.WhatsNew.all(context)) { showWhatsNew = false }
    }
    if (showLog) {
        var logText by remember { mutableStateOf(ErrorLog.read()) }
        AlertDialog(
            onDismissRequest = { showLog = false },
            title = { Text("Fehlerprotokoll") },
            text = {
                Column(
                    Modifier
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        logText.ifBlank { "Keine Fehler protokolliert. 👍" },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace)
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    context.shareText(ErrorLog.header() + logText.takeLast(30_000).ifBlank { "Keine Fehler protokolliert." })
                }) { Text("Teilen") }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { ErrorLog.clear(); logText = "" }) { Text("Leeren") }
                    TextButton(onClick = { showLog = false }) { Text("Schließen") }
                }
            }
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Alles löschen?") },
            text = { Text("Alle Unterhaltungen und erzeugten Bilder werden unwiderruflich von diesem Gerät gelöscht.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch {
                        app.chatStore.deleteAll()
                        Toast.makeText(context, eu.kigenc.app.i18n.I18n.tr("Alle Daten gelöscht – die App startet neu."), Toast.LENGTH_SHORT).show()
                        delay(1200)
                        android.os.Process.killProcess(android.os.Process.myPid())
                    }
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } }
        )
    }
}

private val IMAGE_PROVIDERS = listOf(
    Triple(AppSettings.IMAGE_AUTO, "Automatisch (empfohlen)", "Erst Mistral – klappt das nicht, kostenlos über Pollinations."),
    Triple(AppSettings.IMAGE_MISTRAL, "Mistral AI", "FLUX über Mistral (EU). Nur mit KI-GenC Plus oder eigenem Schlüssel."),
    Triple(AppSettings.IMAGE_POLLINATIONS, "Pollinations (kostenlos)", "Ohne Schlüssel, etwa 1 Bild pro 15 Sekunden. Nur der Bildtext wird übertragen."),
    Triple(AppSettings.IMAGE_BFL, "Black Forest Labs (FLUX)", "Deutscher Anbieter aus Freiburg, eigener Schlüssel, Abrechnung pro Bild."),
)

private fun imageProviderLabel(id: String) = IMAGE_PROVIDERS.firstOrNull { it.first == id }?.second ?: "Automatisch (empfohlen)"

/** App-Sprache wählen (zehn europäische Sprachen oder Gerätesprache) – wirkt sofort, auch auf die KI-Antworten. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun LanguageChooser() {
    val context = LocalContext.current
    val current = eu.kigenc.app.i18n.I18n.choice
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Language, null)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("App-Sprache", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.semantics { heading() })
                androidx.compose.material3.Text(
                    "Sprache · Language · Langue · Lingua · Idioma",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 40.dp, top = 4.dp),
        ) {
            eu.kigenc.app.i18n.I18n.LANGUAGES.forEach { (id, name) ->
                androidx.compose.material3.FilterChip(
                    selected = id == current,
                    onClick = { eu.kigenc.app.i18n.I18n.setLanguage(context, id) },
                    // Sprachnamen nicht übersetzen – außer „Gerätesprache“
                    label = { if (id == "system") Text(name) else androidx.compose.material3.Text(name) },
                )
            }
        }
        Text(
            "Gilt für die ganze App und die Antworten der KI.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 40.dp, top = 4.dp),
        )
    }
}

/** Schriftgröße der App wählen (zusätzlich zur Schriftgröße des Geräts) – mit Beispieltext. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AppearanceChooser(mode: String, onSelect: (String) -> Unit) {
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("light" to "Hell", "dark" to "Dunkel", "auto" to "Automatisch").forEach { (id, name) ->
                val spoken = eu.kigenc.app.i18n.I18n.tr("Erscheinungsbild") + ": " + eu.kigenc.app.i18n.I18n.tr(name)
                androidx.compose.material3.FilterChip(
                    selected = mode == id,
                    onClick = { onSelect(id) },
                    label = { Text(name) },
                    modifier = Modifier.semantics { contentDescription = spoken },
                )
            }
        }
        Text(
            "„Automatisch“ richtet sich nach der Hell/Dunkel-Einstellung deines Geräts.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TextSizeChooser(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.FormatSize, null)
            Spacer(Modifier.width(16.dp))
            Text(
                "Schriftgröße",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(start = 40.dp, top = 4.dp),
        ) {
            eu.kigenc.app.ui.theme.TEXT_SIZES.forEachIndexed { i, (name, _) ->
                androidx.compose.material3.FilterChip(
                    selected = i == selected,
                    onClick = { onSelect(i) },
                    label = { Text(name) },
                    modifier = Modifier.semantics { contentDescription = "Schriftgröße $name" },
                )
            }
        }
        Text(
            "So sieht Text in der App aus. Gilt zusätzlich zur Schriftgröße in den Einstellungen deines Geräts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 40.dp, top = 4.dp),
        )
    }
}

/** Genre der Start-Musik wählen und direkt anhören. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun MusicGenreChooser(selected: Int, onSelect: (Int) -> Unit) {
    val music = LocalContext.current.app.music
    val playing by music.track.collectAsStateWithLifecycle()
    val loading by music.loading.collectAsStateWithLifecycle()
    val error by music.error.collectAsStateWithLifecycle()
    Column(Modifier.padding(horizontal = 24.dp, vertical = 4.dp)) {
        Text("Genre", style = MaterialTheme.typography.labelLarge)
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            eu.kigenc.app.data.MUSIC_GENRES.forEach { (id, name) ->
                androidx.compose.material3.FilterChip(
                    selected = id == selected,
                    onClick = { onSelect(id) },
                    label = { Text(name) },
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (playing != null || loading) {
                OutlinedButton(onClick = { music.stop() }) { Text("Stoppen") }
            } else {
                OutlinedButton(onClick = { music.play(selected) }) {
                    Icon(Icons.Outlined.MusicNote, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Jetzt anhören")
                }
            }
            if (loading) {
                Spacer(Modifier.width(12.dp))
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Text(
            "Eingeschaltet verbindet sich die App beim Start mit Deezer, um die aktuellen Charts und die Hörprobe zu laden. " +
                "Den ganzen Song öffnest du über das Symbol in der Musik-Leiste.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Abschnitts-Überschrift der Übersicht im neuen Design (klein, Großbuchstaben, für TalkBack als Überschrift). */
@Composable
private fun OverviewLabel(text: String) {
    SectionLabel(text, Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 6.dp))
}

/** Kurze Zeile der Übersicht: farbiges Symbol, Titel, aktueller Wert rechts und Pfeil zur Unterseite. */
@Composable
private fun NavRow(
    icon: ImageVector,
    hue: Hue,
    title: String,
    value: String?,
    translateValue: Boolean = true,
    onClick: () -> Unit,
) {
    ListItem(
        leadingContent = { IconTile(icon, hue, size = 36.dp) },
        headlineContent = { Text(title) },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!value.isNullOrBlank()) {
                    val shown = if (translateValue) eu.kigenc.app.i18n.I18n.tr(value) else value
                    androidx.compose.material3.Text(
                        shown,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 160.dp),
                    )
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

/** Kurze Zeile der Übersicht mit Schalter (ohne Unterseite). */
@Composable
private fun ToggleRow(icon: ImageVector, hue: Hue, title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        leadingContent = { IconTile(icon, hue, size = 36.dp) },
        headlineContent = { Text(title) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        modifier = Modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
private fun SettingRow(icon: ImageVector, title: String, value: String, onClick: () -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(value) },
        modifier = Modifier.clickable(onClick = onClick),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(
        leadingContent = { Icon(icon, null) },
        headlineContent = { Text(title) },
        supportingContent = { Text(subtitle) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onChange) },
        modifier = Modifier.clickable { onChange(!checked) },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface)
    )
}
