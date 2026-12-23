package eu.kigenc.app.plus

import android.app.Activity
import android.content.Context
import eu.kigenc.app.app
import eu.kigenc.app.data.Crypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.YearMonth
import java.time.ZoneOffset

/** Feste Angaben zum Abo „KI-GenC Plus“. */
object PlusConfig {
    /**
     * Adresse des Plus-Servers, ohne Schrägstrich am Ende (z. B. "https://….scw.cloud").
     * Leer = KI-GenC Plus ist in der App noch nicht sichtbar und es wird nichts an den Server gesendet.
     */
    const val SERVER_URL = "https://kigence4d1eff5-plus-server.functions.fnc.fr-par.scw.cloud"

    /**
     * false = der Plus-Bereich ist für Nutzer noch versteckt (Abos sind in den Stores noch nicht kaufbar).
     * Zum Testen: in den Optionen fünfmal auf „Installierte Version“ tippen. Auf true setzen, sobald die Abos kaufbar sind.
     */
    const val PUBLIC = false
    const val PRODUCT_MONTHLY = "kigenc_plus_monthly"
    const val PRODUCT_YEARLY = "kigenc_plus_yearly"

    /** Kennzeichnet in [eu.kigenc.app.data.AppSettings.apiKey] ein Plus-Ticket statt eines Mistral-Schlüssels. */
    const val CREDENTIAL_PREFIX = "kigenc-plus:"
    const val MISTRAL_PATH = "/v1/mistral"

    val enabled: Boolean get() = SERVER_URL.isNotBlank()
}

/** Stand des Abos auf diesem Gerät. Das Ticket gilt höchstens 12 Stunden und wird beim App-Start erneuert. */
data class PlusState(
    val session: String = "",
    val sessionExpiresAt: Long = 0L,
    /** "plus" (Abo) oder "tester" (Tester-Code). */
    val plan: String = "",
    val entitlementExpiresAt: Long = 0L,
    val usedPercent: Int = 0,
    /** Monat (JJJJ-MM, UTC), in dem die Monatsgrenze erreicht wurde. */
    val exhaustedMonth: String = "",
) {
    fun active(now: Long = System.currentTimeMillis()): Boolean = session.isNotBlank() && sessionExpiresAt > now
    val exhausted: Boolean get() = exhaustedMonth.isNotBlank() && exhaustedMonth == Plus.month()
    /** Wert für den Mistral-Client: Ticket mit Kennzeichen, oder null ohne gültiges Abo. */
    fun credential(now: Long = System.currentTimeMillis()): String? =
        if (active(now)) PlusConfig.CREDENTIAL_PREFIX + session else null
}

/**
 * KI-GenC Plus: hält das Ticket des Plus-Servers. Die App schickt dem Server den Kaufbeleg (oder einen Tester-Code),
 * der Server prüft ihn beim Store und gibt ein Ticket zurück. Mit dem Ticket laufen die KI-Anfragen über den Server –
 * ein Mistral-Schlüssel ist dann in der App nicht nötig.
 */
object Plus {
    val state = MutableStateFlow(PlusState())

    private var appContext: Context? = null
    private var store: PlusStore = NoStore
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val enabled: Boolean get() = PlusConfig.enabled

    /** Vorschau für Tester freigeschaltet (fünfmal auf die Versionsnummer getippt)? */
    val preview = MutableStateFlow(false)

    /** Soll der Plus-Bereich in den Optionen erscheinen? */
    fun visible(previewUnlocked: Boolean, state: PlusState): Boolean =
        enabled && (PlusConfig.PUBLIC || previewUnlocked || state.session.isNotBlank())

    fun unlockPreview() {
        if (!enabled) return
        preview.value = true
        prefs()?.edit()?.putBoolean("preview", true)?.apply()
    }
    val canPurchase: Boolean get() = store.canPurchase

    fun month(): String = YearMonth.now(ZoneOffset.UTC).toString()

    private fun prefs() = appContext?.getSharedPreferences("plus", Context.MODE_PRIVATE)

    fun init(context: Context) {
        if (!enabled) return
        val app = context.applicationContext
        appContext = app
        store = StoreFactory.create(app)
        val p = prefs() ?: return
        preview.value = p.getBoolean("preview", false)
        state.value = PlusState(
            session = p.getString("session", null)?.let { Crypto.decrypt(it) }.orEmpty(),
            sessionExpiresAt = p.getLong("session_exp", 0L),
            plan = p.getString("plan", "").orEmpty(),
            entitlementExpiresAt = p.getLong("ent_exp", 0L),
            usedPercent = p.getInt("used", 0),
            exhaustedMonth = p.getString("exhausted", "").orEmpty(),
        )
    }

    private fun save(s: PlusState) {
        val before = state.value
        state.value = s
        prefs()?.edit()?.apply {
            if (s.session.isBlank()) remove("session") else putString("session", Crypto.encrypt(s.session))
            putLong("session_exp", s.sessionExpiresAt)
            putString("plan", s.plan)
            putLong("ent_exp", s.entitlementExpiresAt)
            putInt("used", s.usedPercent)
            putString("exhausted", s.exhaustedMonth)
        }?.apply()
        // Der Bild-Agent gehört zu einem Mistral-Konto – beim Wechsel zwischen Abo und eigenem Schlüssel neu anlegen
        if (before.session.isBlank() != s.session.isBlank()) {
            val ctx = appContext ?: return
            scope.launch { runCatching { ctx.app.settings.setImageAgentId(null) } }
        }
    }

    private fun testerCode(): String? = prefs()?.getString("tester", null)?.let { Crypto.decrypt(it) }?.takeIf { it.isNotBlank() }

    private class Reply(val code: Int, val body: JSONObject)

    private fun call(method: String, path: String, body: JSONObject?, bearer: String?): Reply {
        val c = URL(PlusConfig.SERVER_URL + path).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 20_000
            c.readTimeout = 30_000
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "EU-KI-GenC-Android")
            if (bearer != null) c.setRequestProperty("Authorization", "Bearer $bearer")
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val raw = runCatching { (if (code in 200..299) c.inputStream else c.errorStream)?.bufferedReader()?.use { it.readText() } }
                .getOrNull().orEmpty()
            return Reply(code, runCatching { JSONObject(raw) }.getOrDefault(JSONObject()))
        } finally {
            c.disconnect()
        }
    }

    /** Meldet sich mit Kaufbeleg oder Tester-Code am Server an. Rückgabe: null bei Erfolg, sonst eine Meldung. */
    private suspend fun login(platform: String, token: String, clearOnDenied: Boolean = true): String? = withContext(Dispatchers.IO) {
        try {
            val r = call("POST", "/v1/session", JSONObject().put("platform", platform).put("token", token), null)
            when {
                r.code == 200 -> {
                    val usage = r.body.optJSONObject("usage")
                    val used = usage?.optInt("usedPercent", 0) ?: 0
                    save(
                        PlusState(
                            session = r.body.optString("session"),
                            sessionExpiresAt = r.body.optLong("sessionExpiresAt"),
                            plan = r.body.optString("plan"),
                            entitlementExpiresAt = r.body.optLong("entitlementExpiresAt"),
                            usedPercent = used,
                            exhaustedMonth = if (used >= 100) month() else "",
                        )
                    )
                    null
                }
                r.code == 403 -> {
                    if (clearOnDenied) save(PlusState())
                    r.body.optString("message").ifBlank { "Kein gültiges KI-GenC-Plus-Abo gefunden." }
                }
                else -> r.body.optString("message").ifBlank { "Der Plus-Server antwortet gerade nicht. Bitte später erneut versuchen." }
            }
        } catch (e: IOException) {
            "Keine Verbindung zum Plus-Server. Bitte Internetverbindung prüfen."
        }
    }

    /**
     * Erneuert das Ticket, wenn es fehlt oder bald abläuft (beim App-Start und nach einem Kauf).
     * Rückgabe: null, wenn alles in Ordnung ist oder es nichts zu tun gibt, sonst eine Meldung.
     */
    suspend fun refresh(force: Boolean = false): String? {
        if (!enabled || appContext == null) return null
        return lock.withLock {
            val now = System.currentTimeMillis()
            val s = state.value
            if (!force && s.session.isNotBlank() && s.sessionExpiresAt - now > 30 * 60_000L) return@withLock null
            val purchase = runCatching { store.currentToken() }.getOrNull()
            val tester = testerCode()
            when {
                purchase != null -> login("android", purchase).also { if (it == null) runCatching { store.acknowledge() } }
                tester != null -> login("tester", tester)
                else -> {
                    // Kein Kaufbeleg gefunden: ein abgelaufenes Ticket wegräumen, ein noch gültiges behalten
                    if (s.session.isNotBlank() && !s.active(now)) save(PlusState())
                    null
                }
            }
        }
    }

    fun refreshInBackground() {
        if (!enabled) return
        scope.launch { runCatching { refresh() } }
    }

    suspend fun products(): List<PlusProduct> = if (enabled) runCatching { store.products() }.getOrDefault(emptyList()) else emptyList()

    /** Startet den Kauf. Rückgabe: null bei Erfolg oder Abbruch, sonst eine Meldung. */
    suspend fun buy(activity: Activity, productId: String): String? = when (val r = store.buy(activity, productId)) {
        BuyResult.Purchased -> refresh(force = true)
            ?: if (state.value.active()) null else "Der Kauf wurde noch nicht bestätigt. Bitte gleich „Käufe wiederherstellen“ antippen."
        BuyResult.Cancelled -> null
        BuyResult.Pending -> "Die Zahlung ist noch offen. Sobald sie abgeschlossen ist, schaltet sich KI-GenC Plus von selbst frei."
        is BuyResult.Failed -> r.message
    }

    /** „Käufe wiederherstellen“: sucht ein laufendes Abo im Store. Rückgabe: null bei Erfolg, sonst eine Meldung. */
    suspend fun restore(): String? {
        val error = refresh(force = true)
        return error ?: if (state.value.active()) null else "Kein laufendes Abo gefunden."
    }

    /** Tester-Code einlösen. Rückgabe: null bei Erfolg, sonst eine Meldung. */
    suspend fun redeemTester(code: String): String? {
        val clean = code.trim().uppercase()
        if (clean.isBlank()) return "Bitte einen Code eingeben."
        val error = lock.withLock { login("tester", clean, clearOnDenied = false) }
        if (error == null) prefs()?.edit()?.putString("tester", Crypto.encrypt(clean))?.apply()
        return error
    }

    /** Tester-Zugang entfernen. Ein Abo kündigt man im Store, nicht hier. */
    fun forgetTester() {
        prefs()?.edit()?.remove("tester")?.apply()
        if (state.value.plan == "tester") save(PlusState())
    }

    /** Verbrauch des Monats für die Anzeige laden. */
    suspend fun loadUsage() {
        val s = state.value
        if (!enabled || !s.active()) return
        withContext(Dispatchers.IO) {
            runCatching {
                val r = call("GET", "/v1/usage", null, s.session)
                if (r.code == 200) {
                    val used = r.body.optJSONObject("usage")?.optInt("usedPercent", s.usedPercent) ?: s.usedPercent
                    save(state.value.copy(usedPercent = used, exhaustedMonth = if (used >= 100) month() else ""))
                }
            }
        }
    }

    /** Der Server meldet: Monatsgrenze erreicht. Danach nutzt die App – falls vorhanden – den eigenen Schlüssel. */
    fun onBudgetExhausted() {
        if (state.value.session.isBlank()) return
        save(state.value.copy(usedPercent = 100, exhaustedMonth = month()))
    }

    /** Der Server meldet: Ticket ungültig oder abgelaufen → verwerfen und im Hintergrund ein neues holen. */
    fun onUnauthorized() {
        if (state.value.session.isBlank()) return
        state.update { it.copy(sessionExpiresAt = 0L) }
        scope.launch { runCatching { refresh(force = true) } }
    }
}
