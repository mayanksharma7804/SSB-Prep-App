package com.ssbprep.core.billing

import android.app.Activity
import android.content.Context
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
import com.google.firebase.auth.FirebaseAuth
import com.ssbprep.core.di.AppScope
import com.ssbprep.core.network.ApiClient
import com.ssbprep.core.model.Catalog
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObject
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

sealed interface PurchaseEvent {
    data class Unlocked(val set: Int) : PurchaseEvent
    data object Pending : PurchaseEvent
    data object Cancelled : PurchaseEvent
    data class Failed(val message: String) : PurchaseEvent
}

/**
 * Google Play Billing for practice-set unlocks. The app never unlocks anything itself:
 * every purchase token is sent to the server (/verifyPlayPurchase), which checks it with Google,
 * binds it to this account, acknowledges it and writes the entitlement.
 */
@Singleton
class BillingRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val api: ApiClient,
    private val auth: FirebaseAuth,
    @param:AppScope private val scope: CoroutineScope,
) : PurchasesUpdatedListener {

    private val _events = MutableSharedFlow<PurchaseEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PurchaseEvent> = _events

    private val _prices = MutableStateFlow<Map<Int, String>>(emptyMap())
    /** Localised price per set number, e.g. 3 → "₹50.00". */
    val prices: StateFlow<Map<Int, String>> = _prices

    private val details = mutableMapOf<Int, ProductDetails>()

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
        .enableAutoServiceReconnection()
        .build()

    private suspend fun ensureConnected(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                }
                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    /** Loads product details/prices for all paid sets. Safe to call repeatedly. */
    suspend fun loadProducts() {
        if (!ensureConnected()) return
        val products = (Catalog.FREE_SETS.last + 1..Catalog.MAX_SET).map {
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(Catalog.productIdFor(it))
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(products).build()
        val list = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(params) { result, response ->
                if (cont.isActive) cont.resume(if (result.responseCode == BillingClient.BillingResponseCode.OK) response.productDetailsList else emptyList())
            }
        }
        val priceMap = mutableMapOf<Int, String>()
        list.forEach { pd ->
            val set = Catalog.setForProductId(pd.productId) ?: return@forEach
            details[set] = pd
            pd.oneTimePurchaseOfferDetailsList?.firstOrNull()?.formattedPrice?.let { priceMap[set] = it }
        }
        _prices.value = priceMap
    }

    /** Opens the Play purchase sheet for a set. Result arrives on [events]. */
    suspend fun buy(activity: Activity, set: Int) {
        val uid = auth.currentUser?.uid ?: return _events.emit(PurchaseEvent.Failed("Please sign in again."))
        if (!ensureConnected()) return _events.emit(PurchaseEvent.Failed("Google Play isn't available right now."))
        if (details[set] == null) loadProducts()
        val pd = details[set] ?: return _events.emit(PurchaseEvent.Failed("This set isn't on sale yet. Please try again later."))
        val offer = pd.oneTimePurchaseOfferDetailsList?.firstOrNull()
        val productParams = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(pd)
            .apply { offer?.offerToken?.let { setOfferToken(it) } }
            .build()
        val flow = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(productParams))
            .setObfuscatedAccountId(accountIdFor(uid)) // binds the purchase to this user (checked server-side)
            .build()
        val result = client.launchBillingFlow(activity, flow)
        if (result.responseCode != BillingClient.BillingResponseCode.OK) {
            _events.emit(PurchaseEvent.Failed("Couldn't start the purchase."))
        }
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        scope.launch {
            when (result.responseCode) {
                BillingClient.BillingResponseCode.OK -> purchases.orEmpty().forEach { handle(it) }
                BillingClient.BillingResponseCode.USER_CANCELED -> _events.emit(PurchaseEvent.Cancelled)
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> restore()
                else -> _events.emit(PurchaseEvent.Failed("Purchase failed. You have not been charged."))
            }
        }
    }

    /** Re-verifies owned purchases (e.g. after reinstall). The server call is idempotent. */
    suspend fun restore() {
        if (!ensureConnected()) return
        val params = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        val owned = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(params) { _, list -> if (cont.isActive) cont.resume(list) }
        }
        owned.forEach { handle(it, quiet = true) }
    }

    private suspend fun handle(purchase: Purchase, quiet: Boolean = false) {
        when (purchase.purchaseState) {
            Purchase.PurchaseState.PENDING -> if (!quiet) _events.emit(PurchaseEvent.Pending)
            Purchase.PurchaseState.PURCHASED -> purchase.products.forEach { productId ->
                val set = Catalog.setForProductId(productId) ?: return@forEach
                try {
                    api.post(
                        "/verifyPlayPurchase",
                        JsonObject(mapOf("productId" to JsonPrimitive(productId), "purchaseToken" to JsonPrimitive(purchase.purchaseToken))),
                    )
                    if (!quiet) _events.emit(PurchaseEvent.Unlocked(set))
                } catch (e: Exception) {
                    if (!quiet) _events.emit(PurchaseEvent.Failed("Payment received, but we couldn't confirm it yet. It will unlock automatically — or tap Restore purchases."))
                }
            }
            else -> Unit
        }
    }

    companion object {
        /** Must match server/worker/src/billing.ts accountIdFor(). */
        fun accountIdFor(uid: String): String =
            MessageDigest.getInstance("SHA-256").digest(uid.toByteArray()).joinToString("") { "%02x".format(it) }.take(64)
    }
}
