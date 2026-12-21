package eu.kigenc.app.ui.start

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.PhotoFilter
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.ui.graphics.vector.ImageVector
import eu.kigenc.app.ui.components.Hue

/** Symbol einer Start-Kategorie (neues Design: Liniensymbol im farbigen Feld statt Emoji). */
fun categoryIcon(id: String): ImageVector = when (id) {
    "write" -> Icons.Outlined.Edit
    "translate" -> Icons.Outlined.Translate
    "analyze" -> Icons.Outlined.Analytics
    "research" -> Icons.Outlined.TravelExplore
    "plan" -> Icons.Outlined.CalendarMonth
    "learn" -> Icons.Outlined.School
    "code" -> Icons.Outlined.Code
    "image" -> Icons.Outlined.Image
    "photo" -> Icons.Outlined.PhotoFilter
    "transcribe" -> Icons.Outlined.GraphicEq
    "ideas" -> Icons.Outlined.Lightbulb
    "data" -> Icons.Outlined.Insights
    else -> Icons.Outlined.AutoAwesome
}

/** Kennfarbe einer Start-Kategorie. */
fun categoryHue(id: String): Hue = when (id) {
    "write" -> Hue.CYAN
    "translate" -> Hue.VIOLET
    "research", "transcribe" -> Hue.GREEN
    "image", "photo" -> Hue.PINK
    "plan", "ideas" -> Hue.AMBER
    "learn" -> Hue.ORANGE
    "analyze", "data" -> Hue.BLUE
    "code" -> Hue.TEAL
    else -> Hue.CYAN
}

/** Kurzer Name unter dem Symbol auf der Startseite. */
fun categoryShortTitle(c: StartCategory): String = when (c.id) {
    "research" -> "Recherche"
    "image" -> "Bild"
    "code" -> "Code"
    else -> c.title
}

/** „Schnell starten“ auf der Startseite – die übrigen Kategorien sind Werkzeuge und stehen unter „Werkzeuge“. */
val QUICK_START: List<StartCategory> =
    listOf("write", "translate", "research", "image", "plan", "learn", "analyze", "code").mapNotNull(::categoryById)
