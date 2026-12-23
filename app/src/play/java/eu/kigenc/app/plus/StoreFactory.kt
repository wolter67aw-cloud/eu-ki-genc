package eu.kigenc.app.plus

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

object StoreFactory {
    fun create(context: Context): PlusStore = PlayStore(context.applicationContext)
}

/** Abo-Kauf über Google Play (Play Billing Library). */
private class PlayStore(context: Context) : PlusStore, PurchasesUpdatedListener {

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()
    private val connecting = Mutex()
    private val details = HashMap<String, ProductDetails>()
    @Volatile private var waiter: CompletableDeferred<BuyResult>? = null
    @Volatile private var lastPurchase: Purchase? = null

    override val canPurchase = true

    private fun ok(result: BillingResult) = result.responseCode == BillingClient.BillingResponseCode.OK

    private suspend fun connect(): Boolean = connecting.withLock {
        if (client.isReady) return@withLock true
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Boolean> { cont ->
                client.startConnection(object : BillingClientStateListener {
                    override fun onBillingSetupFinished(result: BillingResult) {
                        if (cont.isActive) cont.resume(ok(result))
                    }

                    override fun onBillingServiceDisconnected() {
                        // Die Bibliothek verbindet sich selbst neu (enableAutoServiceReconnection)
                    }
                })
            }
        } ?: false
    }

    override suspend fun products(): List<PlusProduct> {
        if (!connect()) return emptyList()
        val params = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(PlusConfig.PRODUCT_MONTHLY, PlusConfig.PRODUCT_YEARLY).map {
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(it)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                }
            )
            .build()
        val found: List<ProductDetails> = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<List<ProductDetails>> { cont ->
                client.queryProductDetailsAsync(params) { result, response ->
                    if (cont.isActive) cont.resume(if (ok(result)) response.productDetailsList.toList() else emptyList())
                }
            }
        } ?: emptyList()
        return found.mapNotNull { d ->
            val offer = d.subscriptionOfferDetails?.firstOrNull() ?: return@mapNotNull null
            // Die letzte Preisstufe ist der reguläre, sich wiederholende Preis (davor ggf. ein Einführungspreis)
            val price = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice ?: return@mapNotNull null
            details[d.productId] = d
            PlusProduct(d.productId, price, d.productId == PlusConfig.PRODUCT_YEARLY)
        }.sortedBy { it.yearly }
    }

    override suspend fun buy(activity: Activity, productId: String): BuyResult {
        if (!connect()) return BuyResult.Failed("Google Play ist gerade nicht erreichbar.")
        if (details[productId] == null) products()
        val d = details[productId] ?: return BuyResult.Failed("Dieses Abo ist im Play Store gerade nicht verfügbar.")
        val offerToken = d.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return BuyResult.Failed("Dieses Abo ist im Play Store gerade nicht verfügbar.")
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(d)
                        .setOfferToken(offerToken)
                        .build()
                )
            )
            .build()
        val result = CompletableDeferred<BuyResult>()
        waiter = result
        val launched = client.launchBillingFlow(activity, flow)
        if (!ok(launched)) {
            waiter = null
            return if (launched.responseCode == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) BuyResult.Purchased
            else BuyResult.Failed("Der Kauf konnte nicht gestartet werden.")
        }
        return result.await()
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        val w = waiter ?: return
        waiter = null
        val bought = purchases.orEmpty()
        w.complete(
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> when {
                    bought.any { it.purchaseState == Purchase.PurchaseState.PURCHASED } -> BuyResult.Purchased
                    bought.any { it.purchaseState == Purchase.PurchaseState.PENDING } -> BuyResult.Pending
                    else -> BuyResult.Failed("Der Kauf wurde nicht abgeschlossen.")
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> BuyResult.Cancelled
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> BuyResult.Purchased
                else -> BuyResult.Failed("Der Kauf wurde nicht abgeschlossen.")
            }
        )
    }

    override suspend fun currentToken(): String? {
        if (!connect()) return null
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.SUBS).build()
        val purchases: List<Purchase> = withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<List<Purchase>> { cont ->
                client.queryPurchasesAsync(params) { result, list ->
                    if (cont.isActive) cont.resume(if (ok(result)) list.toList() else emptyList())
                }
            }
        } ?: emptyList()
        val p = purchases.firstOrNull { it.purchaseState == Purchase.PurchaseState.PURCHASED } ?: return null
        lastPurchase = p
        return p.purchaseToken
    }

    override suspend fun acknowledge() {
        val p = lastPurchase ?: return
        if (p.isAcknowledged || !connect()) return
        val params = AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()
        withTimeoutOrNull(15_000) {
            suspendCancellableCoroutine<Unit> { cont ->
                client.acknowledgePurchase(params) { _ -> if (cont.isActive) cont.resume(Unit) }
            }
        }
    }
}
