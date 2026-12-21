package eu.kigenc.app.ui.components

import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import eu.kigenc.app.i18n.I18n

/**
 * Bedienungshilfen (TalkBack): markiert einen Text als Überschrift,
 * damit man mit „Überschriften“-Navigation direkt zwischen Abschnitten springen kann.
 */
fun Modifier.asHeading(): Modifier = this.semantics { heading() }

/** Bedienungshilfen: gibt einem Element ohne eigenen Text (z. B. Ladeanzeige) eine vorlesbare Beschreibung. */
fun Modifier.a11yLabel(text: String): Modifier = this.semantics { contentDescription = I18n.tr(text) }

/** Bedienungshilfen: kurze Ansage mit TalkBack (z. B. nach dem Umsortieren). Ohne Screenreader passiert nichts. */
@Suppress("DEPRECATION")
fun View.a11yAnnounce(text: String) = announceForAccessibility(I18n.tr(text))

/**
 * Bedienungshilfen: sagt mit TalkBack einmal [message] an, sobald eine laufende Aufgabe ([busy])
 * endet und [finished] gilt – so erfahren blinde Nutzer, dass das Ergebnis da ist.
 * Ohne eingeschalteten Screenreader passiert nichts.
 */
@Composable
fun AnnounceWhenFinished(busy: Boolean, finished: Boolean, message: String) {
    val view = LocalView.current
    val wasBusy = remember { booleanArrayOf(busy) }
    LaunchedEffect(busy) {
        if (wasBusy[0] && !busy && finished) {
            view.a11yAnnounce(message)
        }
        wasBusy[0] = busy
    }
}
