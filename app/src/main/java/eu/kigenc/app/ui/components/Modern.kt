package eu.kigenc.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eu.kigenc.app.i18n.I18n

/**
 * Kennfarben für Kategorien und Werkzeuge (neues Design, Dez. 2026): jede Farbe gibt es hell (für dunkle
 * Designs) und kräftig-dunkel (für helle Designs), damit Symbole in allen App-Designs gut erkennbar bleiben.
 */
enum class Hue(val bright: Color, val deep: Color) {
    CYAN(Color(0xFF22C3F5), Color(0xFF0E7490)),
    VIOLET(Color(0xFFA78BFA), Color(0xFF6D28D9)),
    AMBER(Color(0xFFFBBF24), Color(0xFFB45309)),
    GREEN(Color(0xFF5EE6A8), Color(0xFF047857)),
    PINK(Color(0xFFF472B6), Color(0xFFBE185D)),
    ORANGE(Color(0xFFFB923C), Color(0xFFC2410C)),
    BLUE(Color(0xFF7CB0FF), Color(0xFF1D4ED8)),
    TEAL(Color(0xFF2DD4BF), Color(0xFF0F766E)),
}

/** Farbiges Symbol-Feld: Symbol in der Kennfarbe auf zart getönter Fläche. Rein dekorativ (kein Vorlesetext). */
@Composable
fun IconTile(icon: ImageVector, hue: Hue, size: Dp = 56.dp, modifier: Modifier = Modifier) {
    // Helle Schrift = dunkles Design (die Flächenfarbe selbst ist in den App-Designs durchsichtig)
    val dark = MaterialTheme.colorScheme.onSurface.luminance() > 0.5f
    val color = if (dark) hue.bright else hue.deep
    Box(
        modifier.size(size).clip(MaterialTheme.shapes.medium).background(color.copy(alpha = if (dark) 0.2f else 0.12f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(size * 0.43f))
    }
}

/** Abschnitts-Überschrift im neuen Design: klein, in Großbuchstaben, gedämpft – für TalkBack als Überschrift markiert. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    androidx.compose.material3.Text(
        I18n.tr(text).uppercase(I18n.locale()),
        style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier.asHeading(),
    )
}
