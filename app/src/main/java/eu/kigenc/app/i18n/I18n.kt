package eu.kigenc.app.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import java.util.Locale

/**
 * App-Sprache: Deutsch ist die Grundsprache im Code; für die anderen Sprachen liegen Übersetzungen in
 * assets/i18n/<sprache>.json (Schlüssel = deutscher Text, Platzhalter {0}, {1} … für eingesetzte Werte).
 * Übersetzt wird beim Anzeigen ([tr], eigenes [Text]), deshalb bleibt der Code deutsch und neue Texte
 * erscheinen ohne Übersetzung einfach auf Deutsch.
 */
object I18n {
    /** Auswahl unter Optionen: Kennung → Name in der eigenen Sprache. */
    val LANGUAGES: List<Pair<String, String>> = listOf(
        "system" to "Gerätesprache",
        "de" to "Deutsch",
        "en" to "English",
        "fr" to "Français",
        "it" to "Italiano",
        "es" to "Español",
        "nl" to "Nederlands",
        "pl" to "Polski",
        "pt" to "Português",
        "cs" to "Čeština",
        "sv" to "Svenska",
        "tr" to "Türkçe",
        "uk" to "Українська",
        "el" to "Ελληνικά",
        "da" to "Dansk",
        "nb" to "Norsk",
        "fi" to "Suomi",
        "hu" to "Magyar",
        "ro" to "Română",
        "hr" to "Hrvatski",
        "bg" to "Български",
        "sk" to "Slovenčina",
        "sl" to "Slovenščina",
        "et" to "Eesti",
        "lv" to "Latviešu",
        "lt" to "Lietuvių",
        "ru" to "Русский",
        "ar" to "العربية",
        "zh" to "中文",
        "ja" to "日本語",
        "ko" to "한국어",
        "hi" to "हिन्दी",
    )
    private val SUPPORTED = LANGUAGES.map { it.first }.filter { it != "system" }.toSet()

    /** Sprachname auf Deutsch – für die Anweisung an die KI. */
    private val NAME_DE = mapOf(
        "en" to "Englisch", "fr" to "Französisch", "it" to "Italienisch", "es" to "Spanisch", "nl" to "Niederländisch",
        "pl" to "Polnisch", "pt" to "Portugiesisch", "cs" to "Tschechisch", "sv" to "Schwedisch",
        "tr" to "Türkisch", "uk" to "Ukrainisch", "el" to "Griechisch", "da" to "Dänisch", "nb" to "Norwegisch", "fi" to "Finnisch",
        "hu" to "Ungarisch", "ro" to "Rumänisch", "hr" to "Kroatisch", "bg" to "Bulgarisch", "sk" to "Slowakisch", "sl" to "Slowenisch",
        "et" to "Estnisch", "lv" to "Lettisch", "lt" to "Litauisch", "ru" to "Russisch", "ar" to "Arabisch", "zh" to "Chinesisch",
        "ja" to "Japanisch", "ko" to "Koreanisch", "hi" to "Hindi",
    )

    /** Spracherkennung/Vorlesen: BCP-47-Tag je App-Sprache. */
    private val SPEECH_TAG = mapOf(
        "de" to "de-DE", "en" to "en-GB", "fr" to "fr-FR", "it" to "it-IT", "es" to "es-ES", "nl" to "nl-NL",
        "pl" to "pl-PL", "pt" to "pt-PT", "cs" to "cs-CZ", "sv" to "sv-SE",
        "tr" to "tr-TR", "uk" to "uk-UA", "el" to "el-GR", "da" to "da-DK", "nb" to "nb-NO", "fi" to "fi-FI",
        "hu" to "hu-HU", "ro" to "ro-RO", "hr" to "hr-HR", "bg" to "bg-BG", "sk" to "sk-SK", "sl" to "sl-SI",
        "et" to "et-EE", "lv" to "lv-LV", "lt" to "lt-LT", "ru" to "ru-RU", "ar" to "ar-SA", "zh" to "zh-CN",
        "ja" to "ja-JP", "ko" to "ko-KR", "hi" to "hi-IN",
    )

    private const val PREFS = "app_state"
    private const val KEY = "app_lang"

    /** Wirksame Sprache (de, en, …) – als Compose-Zustand, damit sich die Oberfläche beim Wechsel neu zeichnet. */
    var lang by mutableStateOf("de")
        private set

    /** Gewählte Einstellung (system, de, en, …). */
    var choice by mutableStateOf("system")
        private set

    private class Pattern(val prefix: String, val suffix: String, val regex: Regex, val translation: String)

    @Volatile private var exact: Map<String, String> = emptyMap()
    @Volatile private var patterns: List<Pattern> = emptyList()
    private val cache = object : LinkedHashMap<String, String>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 1500
    }

    fun init(context: Context) {
        val stored = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "system") ?: "system"
        apply(context, stored)
    }

    fun setLanguage(context: Context, newChoice: String) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, newChoice).apply()
        apply(context, newChoice)
    }

    private fun resolve(c: String): String = when {
        c in SUPPORTED -> c
        // Norwegisch: Geräte melden „nb“, ältere auch „no“ oder „nn“
        else -> Locale.getDefault().language.let { if (it == "no" || it == "nn") "nb" else it }.takeIf { it in SUPPORTED } ?: "de"
    }

    private fun apply(context: Context, c: String) {
        val l = resolve(c)
        val map = if (l == "de") emptyMap() else runCatching {
            val o = JSONObject(context.assets.open("i18n/$l.json").bufferedReader().use { it.readText() })
            buildMap { o.keys().forEach { k -> o.optString(k).takeIf { it.isNotBlank() }?.let { put(k, it) } } }
        }.getOrDefault(emptyMap())
        exact = map
        patterns = map.filterKeys { PH.containsMatchIn(it) }.map { (k, v) -> toPattern(k, v) }
            .sortedByDescending { it.prefix.length + it.suffix.length }
        synchronized(cache) { cache.clear() }
        choice = c
        lang = l
    }

    private val PH = Regex("""\{(\d+)\}""")

    private fun toPattern(key: String, translation: String): Pattern {
        val parts = PH.split(key)
        val sb = StringBuilder("^")
        parts.forEachIndexed { i, p ->
            sb.append(Regex.escape(p))
            if (i < parts.lastIndex) sb.append("(.*?)")
        }
        sb.append("$")
        return Pattern(parts.first(), parts.last(), Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL), translation)
    }

    /** Übersetzt einen deutschen Oberflächen-Text in die App-Sprache (unbekannte Texte bleiben unverändert). */
    fun tr(s: String): String {
        val l = lang
        if (l == "de" || s.isBlank()) return s
        exact[s]?.let { return it }
        if (s.length > 600) return s
        synchronized(cache) { cache[s] }?.let { return it }
        var result = s
        for (p in patterns) {
            if (!s.startsWith(p.prefix) || !s.endsWith(p.suffix)) continue
            val m = p.regex.matchEntire(s) ?: continue
            result = PH.replace(p.translation) { r ->
                val v = m.groupValues.getOrNull(r.groupValues[1].toInt() + 1) ?: return@replace r.value
                exact[v] ?: v
            }
            break
        }
        synchronized(cache) { cache[s] = result }
        return result
    }

    /** Zusatz für die KI: in der App-Sprache antworten (leer bei Deutsch). */
    fun aiInstruction(): String {
        val name = NAME_DE[lang] ?: return ""
        return "\n\nWICHTIG – Sprache: Die App ist auf $name eingestellt. Antworte und schreibe alle Texte für den " +
            "Nutzer auf $name – das gilt auch dort, wo oben „auf Deutsch“ oder „deutsch“ steht. Ausnahmen: Der Nutzer " +
            "verlangt selbst ausdrücklich eine andere Sprache (z. B. eine Übersetzung), oder ein englischer Bild-Prompt ist gefordert."
    }

    /** Sprache für Spracherkennung und Vorlesen. */
    fun speechTag(): String = SPEECH_TAG[lang] ?: "de-DE"
    fun locale(): Locale = Locale.forLanguageTag(speechTag())

    /** Sprachen, die von rechts nach links geschrieben werden (Oberfläche wird gespiegelt). */
    val isRtl: Boolean get() = lang == "ar"
}
