package eu.kigenc.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

data class AppSettings(
    val apiKey: String = "",
    /** Selbst eingetragener Schlüssel (leer, wenn der Test-Schlüssel genutzt wird). */
    val ownApiKey: String = "",
    val chatModel: String = DEFAULT_CHAT_MODEL,
    val codeModel: String = DEFAULT_CODE_MODEL,
    val autoSpeak: Boolean = false,
    val autoUpdate: Boolean = true,
    /** Neue Versionen im Hintergrund selbst installieren (sonst nur Hinweis). */
    val autoInstall: Boolean = true,
    val dynamicColor: Boolean = false,
    /** Gewähltes App-Design (siehe ui/theme/Theme.kt → DESIGNS). */
    val design: String = "original",
    /** „auto“ = Design folgt Hell/Dunkel des Geräts ([designLight]/[designDark]); sonst gilt [design]. */
    val appearance: String = "manual",
    /** Zuletzt gewähltes dunkles bzw. helles Design – für den Umschalter Hell/Dunkel/Automatisch. */
    val designDark: String = "original",
    val designLight: String = "hell",
    val imageAgentId: String? = null,
    val cachedModels: List<String> = emptyList(),
    val imageProvider: String = IMAGE_AUTO,
    /** Wirksamer Black-Forest-Labs-Schlüssel: eigener, sonst der Test-Schlüssel der Testversion. */
    val bflKey: String = "",
    /** Selbst eingetragener Black-Forest-Labs-Schlüssel (leer = keiner). */
    val ownBflKey: String = "",
    /** Beim App-Start die Nr. 1 der Charts (Hörprobe) abspielen. */
    val startMusic: Boolean = false,
    /** Deezer-Genre für die Start-Musik (0 = alle Charts). */
    val musicGenre: Int = 0,
    /** Gedächtnis: gemerkte Fakten in jedem Chat mitgeben. */
    val memoryEnabled: Boolean = true,
    /** Gedächtnis: aus Nachrichten automatisch dazulernen. */
    val memoryAuto: Boolean = true,
    /** Antwortstil im Chat (siehe [ANSWER_STYLES]). */
    val answerStyle: String = "normal",
    /** Schriftgröße in der App (Stufe 0–3, siehe ui/theme/Theme.kt → TEXT_SIZES), zusätzlich zur Geräteeinstellung. */
    val textSize: Int = 0,
    /** true, wenn die KI-Anfragen gerade über KI-GenC Plus laufen ([apiKey] enthält dann das Ticket des Plus-Servers). */
    val plus: Boolean = false,
    /** true, wenn die KI-Anfragen über die Gratis-Stufe laufen (weder Abo noch Schlüssel vorhanden). */
    val free: Boolean = false,
) {
    /** Wirksames Design: bei „Automatisch“ das helle oder dunkle Design, je nach Einstellung des Geräts. */
    fun effectiveDesign(systemDark: Boolean): String =
        if (appearance == "auto") (if (systemDark) designDark else designLight) else design

    val hasKey: Boolean get() = apiKey.isNotBlank()
    /** true, wenn der gemeinsame Schlüssel der Testversion genutzt wird. */
    val usesTestKey: Boolean get() = ownApiKey.isBlank() && apiKey.isNotBlank() && !plus && !free
    val usesTestBflKey: Boolean get() = ownBflKey.isBlank() && bflKey.isNotBlank()

    companion object {
        // "-latest"-Aliase zeigen immer auf die neueste Modellgeneration von Mistral –
        // so profitiert die App automatisch von neuen Modellen, ohne Update.
        const val DEFAULT_CHAT_MODEL = "mistral-medium-latest"
        const val DEFAULT_CODE_MODEL = "codestral-latest"
        const val IMAGE_AGENT_MODEL = "mistral-medium-latest"

        // Bildgeneratoren
        const val IMAGE_AUTO = "auto"            // Mistral, bei Fehler Pollinations
        const val IMAGE_MISTRAL = "mistral"
        const val IMAGE_POLLINATIONS = "pollinations"
        const val IMAGE_BFL = "bfl"
    }
}

class SettingsRepository(private val context: Context) {

    private object Keys {
        val API_KEY = stringPreferencesKey("api_key_enc")
        val CHAT_MODEL = stringPreferencesKey("chat_model")
        val CODE_MODEL = stringPreferencesKey("code_model")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val AUTO_UPDATE = booleanPreferencesKey("auto_update")
        val AUTO_INSTALL = booleanPreferencesKey("auto_install")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val DESIGN = stringPreferencesKey("design")
        val APPEARANCE = stringPreferencesKey("appearance")
        val DESIGN_DARK = stringPreferencesKey("design_dark")
        val DESIGN_LIGHT = stringPreferencesKey("design_light")
        val IMAGE_AGENT = stringPreferencesKey("image_agent_id")
        val MODELS = stringPreferencesKey("cached_models")
        val IMAGE_PROVIDER = stringPreferencesKey("image_provider")
        val BFL_KEY = stringPreferencesKey("bfl_key_enc")
        val START_MUSIC = booleanPreferencesKey("start_music")
        val MUSIC_GENRE = intPreferencesKey("music_genre")
        val MEMORY_ENABLED = booleanPreferencesKey("memory_enabled")
        val MEMORY_AUTO = booleanPreferencesKey("memory_auto")
        val ANSWER_STYLE = stringPreferencesKey("answer_style")
        val TEXT_SIZE = intPreferencesKey("text_size")
        /** Früherer Runway-Schlüssel – Runway wurde entfernt, ein gespeicherter Schlüssel wird beim Start gelöscht. */
        val RUNWAY_KEY = stringPreferencesKey("runway_key_enc")
    }

    val settings: Flow<AppSettings> = combine(
        context.dataStore.data, eu.kigenc.app.ui.Beta.sharedKey, eu.kigenc.app.ui.Beta.sharedBflKey,
        eu.kigenc.app.plus.Plus.state,
    ) { p, shared, sharedBfl, plusState ->
        val own = p[Keys.API_KEY]?.let { Crypto.decrypt(it) }.orEmpty()
        val withoutPlus = own.ifBlank { shared.orEmpty() }
        // KI-GenC Plus hat Vorrang. Ist die Monatsgrenze erreicht, dient ein vorhandener Schlüssel als Reserve.
        val plusCredential = plusState.credential()?.takeUnless { plusState.free }?.takeUnless { plusState.exhausted && withoutPlus.isNotBlank() }
        // Gratis-Stufe nur, wenn es weder Abo noch Schlüssel gibt
        val freeCredential = if (plusCredential == null && withoutPlus.isBlank() && plusState.free) plusState.credential() else null
        val ownBfl = p[Keys.BFL_KEY]?.let { Crypto.decrypt(it) }.orEmpty()
        AppSettings(
            apiKey = plusCredential ?: freeCredential ?: withoutPlus,
            ownApiKey = own,
            plus = plusCredential != null,
            free = freeCredential != null,
            chatModel = p[Keys.CHAT_MODEL] ?: AppSettings.DEFAULT_CHAT_MODEL,
            codeModel = p[Keys.CODE_MODEL] ?: AppSettings.DEFAULT_CODE_MODEL,
            autoSpeak = p[Keys.AUTO_SPEAK] ?: false,
            autoUpdate = p[Keys.AUTO_UPDATE] ?: true,
            autoInstall = p[Keys.AUTO_INSTALL] ?: true,
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            design = p[Keys.DESIGN] ?: "original",
            appearance = p[Keys.APPEARANCE] ?: "manual",
            designDark = p[Keys.DESIGN_DARK] ?: "original",
            designLight = p[Keys.DESIGN_LIGHT] ?: "hell",
            imageAgentId = p[Keys.IMAGE_AGENT],
            cachedModels = p[Keys.MODELS]?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
            imageProvider = p[Keys.IMAGE_PROVIDER] ?: AppSettings.IMAGE_AUTO,
            bflKey = ownBfl.ifBlank { sharedBfl.orEmpty() },
            ownBflKey = ownBfl,
            startMusic = p[Keys.START_MUSIC] ?: false,
            musicGenre = p[Keys.MUSIC_GENRE] ?: 0,
            memoryEnabled = p[Keys.MEMORY_ENABLED] ?: true,
            memoryAuto = p[Keys.MEMORY_AUTO] ?: true,
            answerStyle = p[Keys.ANSWER_STYLE] ?: "normal",
            textSize = p[Keys.TEXT_SIZE] ?: 0,
        )
    }.flowOn(Dispatchers.IO)

    suspend fun current(): AppSettings {
        val s = settings.first()
        if (s.hasKey) return s
        // Ohne Abo und Schlüssel: Gratis-Stufe anmelden (falls sie schon gestartet ist)
        eu.kigenc.app.plus.Plus.ensureFree()
        return settings.first()
    }

    suspend fun setApiKey(key: String) = context.dataStore.edit {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) it.remove(Keys.API_KEY) else it.set(Keys.API_KEY, Crypto.encrypt(trimmed))
        // Ein neuer Schlüssel kann zu einem anderen Konto gehören → Bild-Agent neu anlegen.
        it.remove(Keys.IMAGE_AGENT)
    }

    suspend fun setChatModel(model: String) = context.dataStore.edit { it[Keys.CHAT_MODEL] = model }
    suspend fun setCodeModel(model: String) = context.dataStore.edit { it[Keys.CODE_MODEL] = model }
    suspend fun setAutoSpeak(v: Boolean) = context.dataStore.edit { it[Keys.AUTO_SPEAK] = v }
    suspend fun setAutoUpdate(v: Boolean) = context.dataStore.edit { it[Keys.AUTO_UPDATE] = v }
    suspend fun setAutoInstall(v: Boolean) = context.dataStore.edit { it[Keys.AUTO_INSTALL] = v }
    suspend fun setDynamicColor(v: Boolean) = context.dataStore.edit { it[Keys.DYNAMIC_COLOR] = v }
    suspend fun setDesign(id: String) = context.dataStore.edit { it[Keys.DESIGN] = id }

    /** Design in der Design-Auswahl gewählt: gilt sofort (beendet „Automatisch“) und wird als helles bzw. dunkles Design gemerkt. */
    suspend fun chooseDesign(id: String, dark: Boolean) = context.dataStore.edit {
        it[Keys.DESIGN] = id
        it[if (dark) Keys.DESIGN_DARK else Keys.DESIGN_LIGHT] = id
        it[Keys.APPEARANCE] = "manual"
    }

    /**
     * Umschalter Hell/Dunkel/Automatisch ([mode] = light, dark, auto). Das gerade aktive Design ([currentId], [currentDark])
     * wird gemerkt, damit ein späteres Zurückschalten wieder genau dieses Design zeigt.
     */
    suspend fun setAppearance(mode: String, currentId: String, currentDark: Boolean) = context.dataStore.edit {
        it[if (currentDark) Keys.DESIGN_DARK else Keys.DESIGN_LIGHT] = currentId
        when (mode) {
            "auto" -> it[Keys.APPEARANCE] = "auto"
            "light" -> { it[Keys.APPEARANCE] = "manual"; it[Keys.DESIGN] = if (!currentDark) currentId else it[Keys.DESIGN_LIGHT] ?: "hell" }
            else -> { it[Keys.APPEARANCE] = "manual"; it[Keys.DESIGN] = if (currentDark) currentId else it[Keys.DESIGN_DARK] ?: "original" }
        }
    }

    suspend fun setImageAgentId(id: String?) = context.dataStore.edit {
        if (id == null) it.remove(Keys.IMAGE_AGENT) else it.set(Keys.IMAGE_AGENT, id)
    }

    suspend fun setTextSize(step: Int) = context.dataStore.edit { it[Keys.TEXT_SIZE] = step.coerceIn(0, 3) }
    suspend fun setAnswerStyle(id: String) = context.dataStore.edit { it[Keys.ANSWER_STYLE] = id }
    suspend fun setMemoryEnabled(v: Boolean) = context.dataStore.edit { it[Keys.MEMORY_ENABLED] = v }
    suspend fun setMemoryAuto(v: Boolean) = context.dataStore.edit { it[Keys.MEMORY_AUTO] = v }
    suspend fun setStartMusic(v: Boolean) = context.dataStore.edit { it[Keys.START_MUSIC] = v }
    suspend fun setMusicGenre(id: Int) = context.dataStore.edit { it[Keys.MUSIC_GENRE] = id }

    suspend fun setImageProvider(v: String) = context.dataStore.edit { it[Keys.IMAGE_PROVIDER] = v }

    suspend fun setBflKey(key: String) = context.dataStore.edit {
        val t = key.trim()
        if (t.isEmpty()) it.remove(Keys.BFL_KEY) else it.set(Keys.BFL_KEY, Crypto.encrypt(t))
    }

    /** Runway gibt es nicht mehr in der App: einen früher gespeicherten Runway-Schlüssel vom Gerät löschen. */
    suspend fun removeRunwayKey() = context.dataStore.edit { it.remove(Keys.RUNWAY_KEY) }

    suspend fun setCachedModels(models: List<String>) =
        context.dataStore.edit { it[Keys.MODELS] = models.joinToString("\n") }
}

/** Antwortstile wie bei Claude: Kennung → (Name, Anweisung an die KI). */
val ANSWER_STYLES: List<Triple<String, String, String>> = listOf(
    Triple("normal", "Normal", ""),
    Triple("knapp", "Knapp", "Antworte so kurz wie möglich: wenige Sätze, nur das Wesentliche, keine Einleitung."),
    Triple("ausfuehrlich", "Ausführlich", "Antworte ausführlich und gründlich, mit Erklärungen, Beispielen und klarer Gliederung."),
    Triple("foermlich", "Förmlich", "Antworte sachlich und förmlich in der Sie-Form, professionell und präzise."),
    Triple("locker", "Locker", "Antworte locker und freundlich in der Du-Form, gern mit einem Augenzwinkern."),
    Triple("einfach", "Einfach erklärt", "Erkläre alles in einfacher Sprache: kurze Sätze, keine Fachbegriffe (oder sofort erklärt), wie für Einsteiger."),
)

/** Zusatz für den Systemtext zum gewählten Antwortstil (leer bei „Normal“). */
fun answerStyleText(id: String): String =
    ANSWER_STYLES.firstOrNull { it.first == id }?.third?.takeIf { it.isNotBlank() }?.let { "\n\nAntwortstil: $it" }.orEmpty()
