package eu.kigenc.app.plus

import android.app.Activity

/** Ein kaufbares Abo, wie es der Store anbietet (Preis kommt fertig formatiert vom Store). */
data class PlusProduct(val id: String, val price: String, val yearly: Boolean)

sealed class BuyResult {
    /** Kauf abgeschlossen – der Server prüft ihn anschließend. */
    data object Purchased : BuyResult()
    data object Cancelled : BuyResult()
    /** Zahlung noch offen (z. B. Barzahlung im Laden) – wird später automatisch erkannt. */
    data object Pending : BuyResult()
    data class Failed(val message: String) : BuyResult()
}

/**
 * Zugang zum Store für das Abo „KI-GenC Plus“. Nur die Play-Store-Variante kann kaufen (Google Play Billing);
 * die anderen Varianten enthalten bewusst keine Kauf-Bibliothek und keine Kauf-Berechtigung.
 */
interface PlusStore {
    val canPurchase: Boolean
    suspend fun products(): List<PlusProduct>
    suspend fun buy(activity: Activity, productId: String): BuyResult
    /** Kaufbeleg (Token) eines laufenden Abos oder null. */
    suspend fun currentToken(): String?
    /** Bestätigt den Kauf gegenüber dem Store (Pflicht, sonst erstattet Google nach drei Tagen). */
    suspend fun acknowledge()
}

object NoStore : PlusStore {
    override val canPurchase = false
    override suspend fun products(): List<PlusProduct> = emptyList()
    override suspend fun buy(activity: Activity, productId: String): BuyResult =
        BuyResult.Failed("In dieser App-Variante ist kein Kauf möglich.")
    override suspend fun currentToken(): String? = null
    override suspend fun acknowledge() {}
}
