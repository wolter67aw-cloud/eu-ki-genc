package eu.kigenc.app.ui.settings

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import eu.kigenc.app.i18n.Text
import eu.kigenc.app.plus.Plus
import eu.kigenc.app.plus.PlusProduct
import eu.kigenc.app.ui.AiConsent
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    return c as? Activity
}

/** Kurztext für die Zeile „KI-GenC Plus“ in den Optionen. */
@Composable
fun plusSummary(): String {
    val state by Plus.state.collectAsState()
    return when {
        !state.active() -> "Alle KI-Funktionen ohne eigenen Mistral-Schlüssel"
        state.plan == "tester" -> "Tester-Zugang aktiv"
        else -> "Aktiv – ${state.usedPercent} % des Monats verbraucht"
    }
}

/** Abo „KI-GenC Plus“: Stand, Kauf, Wiederherstellen und Tester-Code. */
@Composable
fun PlusDialog(hasOwnKey: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val state by Plus.state.collectAsState()
    var products by remember { mutableStateOf<List<PlusProduct>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var testerCode by remember { mutableStateOf("") }
    var showTester by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        Plus.loadUsage()
        if (Plus.canPurchase) products = Plus.products()
    }

    fun act(block: suspend () -> String?) {
        scope.launch {
            busy = true
            message = null
            message = runCatching { block() }.getOrElse { "Das hat nicht geklappt. Bitte später erneut versuchen." }
            busy = false
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text("KI-GenC Plus") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (state.active()) {
                    Text(
                        if (state.plan == "tester") "✓ Tester-Zugang aktiv – du brauchst keinen eigenen Mistral-Schlüssel."
                        else "✓ KI-GenC Plus ist aktiv – du brauchst keinen eigenen Mistral-Schlüssel.",
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (state.entitlementExpiresAt > 0L) {
                        val date = DateFormat.getDateInstance(DateFormat.LONG).format(Date(state.entitlementExpiresAt))
                        Text(
                            if (state.plan == "tester") "Gültig bis $date." else "Aktueller Abrechnungszeitraum bis $date.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("Diesen Monat verbraucht: ${state.usedPercent} %")
                    LinearProgressIndicator(
                        progress = { (state.usedPercent / 100f).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (state.exhausted) {
                        Text(
                            "Dein Kontingent für diesen Monat ist aufgebraucht. Am Monatsersten steht es wieder voll zur Verfügung.",
                            color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                        )
                        if (hasOwnKey) {
                            Text("Bis dahin nutzt die App deinen eigenen Mistral-Schlüssel.", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (state.plan == "tester") {
                        TextButton(onClick = { Plus.forgetTester() }, enabled = !busy) { Text("Tester-Zugang entfernen") }
                    } else {
                        OutlinedButton(
                            onClick = { uri.openUri("https://play.google.com/store/account/subscriptions?package=${context.packageName}") },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("Abo im Play Store verwalten") }
                    }
                } else {
                    Text(
                        "Mit KI-GenC Plus nutzt du alle KI-Funktionen ohne eigenen Mistral-Schlüssel. " +
                            "Enthalten ist ein Monatskontingent; ist es aufgebraucht, geht es am Monatsersten weiter."
                    )
                    if (Plus.canPurchase) {
                        val list = products
                        when {
                            list == null -> CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            list.isEmpty() -> Text(
                                "Das Abo ist im Play Store gerade nicht verfügbar. Bitte später erneut versuchen.",
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            else -> list.forEach { p ->
                                Button(
                                    onClick = {
                                        val activity = context.findActivity()
                                        if (activity != null) act { Plus.buy(activity, p.id) }
                                    },
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth(),
                                ) { Text(if (p.yearly) "Jährlich – ${p.price} pro Jahr" else "Monatlich – ${p.price} pro Monat") }
                            }
                        }
                        Text(
                            "Das Abo verlängert sich automatisch, bis du es kündigst. Kündigen kannst du jederzeit im Play Store " +
                                "unter „Zahlungen und Abos“.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        TextButton(onClick = { act { Plus.restore() } }, enabled = !busy) { Text("Käufe wiederherstellen") }
                    } else {
                        Text(
                            "In dieser App-Variante kann kein Abo gekauft werden. Das Abo gibt es in der Version aus dem Google Play Store.",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    HorizontalDivider()
                    if (showTester) {
                        OutlinedTextField(
                            value = testerCode,
                            onValueChange = { testerCode = it; message = null },
                            label = { Text("Tester-Code") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedButton(onClick = { act { Plus.redeemTester(testerCode) } }, enabled = !busy && testerCode.isNotBlank()) {
                            Text("Code einlösen")
                        }
                    } else {
                        TextButton(onClick = { showTester = true }) { Text("Ich habe einen Tester-Code") }
                    }
                }
                if (busy) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                message?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text(
                    "Mit KI-GenC Plus laufen deine KI-Anfragen über den KI-GenC-Server in Frankreich zu Mistral. " +
                        "Der Server speichert keine Inhalte, nur den Verbrauch je Abo.",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { uri.openUri(AiConsent.PRIVACY_URL) }) { Text("Datenschutz") }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss, enabled = !busy) { Text("Schließen") } },
    )
}
