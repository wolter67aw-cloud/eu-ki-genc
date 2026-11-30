package eu.kigenc.app.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

/**
 * Bedienungshilfen (TalkBack): markiert einen Text als Überschrift,
 * damit man mit „Überschriften“-Navigation direkt zwischen Abschnitten springen kann.
 */
fun Modifier.asHeading(): Modifier = this.semantics { heading() }
