package eu.kigenc.app.plus

import android.content.Context

/** Diese App-Variante wird nicht über Google Play vertrieben – kein Kauf, keine Kauf-Bibliothek. */
object StoreFactory {
    @Suppress("UNUSED_PARAMETER")
    fun create(context: Context): PlusStore = NoStore
}
