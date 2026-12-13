package com.ssbprep.core.payments

import android.app.Activity
import com.razorpay.Checkout
import com.razorpay.PaymentData
import com.ssbprep.core.data.services.OrderInfo
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

sealed interface CheckoutResult {
    data class Success(val orderId: String, val paymentId: String, val signature: String) : CheckoutResult
    data object Cancelled : CheckoutResult
    data class Failed(val message: String) : CheckoutResult
}

/**
 * Razorpay Checkout for the ₹599 / ₹199 human services. Razorpay reports the result to the
 * Activity (MainActivity implements PaymentResultWithDataListener and forwards it to [onSuccess] /
 * [onError]). The app never decides that a payment succeeded: the server re-verifies it.
 */
@Singleton
class RazorpayCheckout @Inject constructor() {
    private var pending: CompletableDeferred<CheckoutResult>? = null

    suspend fun pay(activity: Activity, order: OrderInfo, prefillName: String): CheckoutResult {
        pending?.cancel()
        val result = CompletableDeferred<CheckoutResult>()
        pending = result
        val options = JSONObject().apply {
            put("name", "SSB Prep")
            put("description", order.description)
            put("order_id", order.orderId)
            put("currency", order.currency)
            put("amount", order.amount)
            put("timeout", order.timeoutSeconds)
            put("theme", JSONObject().put("color", "#2563EB"))
            put("prefill", JSONObject().apply {
                if (order.prefillEmail.isNotBlank()) put("email", order.prefillEmail)
                put("name", prefillName)
            })
            put("retry", JSONObject().put("enabled", true).put("max_count", 3))
        }
        try {
            Checkout().apply { setKeyID(order.keyId) }.open(activity, options)
        } catch (e: Exception) {
            pending = null
            return CheckoutResult.Failed("Couldn't open the payment page. Please try again.")
        }
        return result.await()
    }

    fun onSuccess(paymentId: String?, data: PaymentData?) {
        val orderId = data?.orderId
        val signature = data?.signature
        val r = if (paymentId != null && orderId != null && signature != null) {
            CheckoutResult.Success(orderId, paymentId, signature)
        } else {
            CheckoutResult.Failed("Payment finished, but we couldn't read the confirmation. If money was deducted, it will reflect here within a few minutes.")
        }
        pending?.complete(r)
        pending = null
    }

    fun onError(code: Int, @Suppress("UNUSED_PARAMETER") response: String?) {
        val r = when (code) {
            Checkout.PAYMENT_CANCELED -> CheckoutResult.Cancelled
            Checkout.NETWORK_ERROR -> CheckoutResult.Failed("Network problem during payment. If money was deducted, it will reflect here within a few minutes.")
            else -> CheckoutResult.Failed("Payment didn't go through. If any amount was deducted, it will show here in a few minutes or be refunded automatically.")
        }
        pending?.complete(r)
        pending = null
    }

    companion object {
        /** Warms up Checkout so it opens faster. Call once from Application.onCreate. */
        fun preload(context: android.content.Context) = runCatching { Checkout.preload(context) }
    }
}
