package com.ssbprep.core.data.services

import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.ssbprep.core.model.Assessor
import com.ssbprep.core.model.RequestStatus
import com.ssbprep.core.model.Service
import com.ssbprep.core.model.ServiceRequest
import com.ssbprep.core.model.Slots
import com.ssbprep.core.network.ApiClient
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Returned by the server's /createOrder: everything needed to open Razorpay Checkout. */
@Serializable
data class OrderInfo(
    val requestId: String,
    val orderId: String,
    val amount: Long,
    val currency: String,
    val keyId: String,
    val description: String,
    val prefillEmail: String = "",
    val timeoutSeconds: Int = 900,
)

/** Snapshot of a slot's availability; no personal data is ever stored on slot docs. */
data class SlotState(val taken: Boolean)

/**
 * Mock interviews and dossier reviews. Requests are created and marked paid only by the server
 * (Cloudflare Worker); the app reads them, and the assigned assessor may close a paid one.
 */
@Singleton
class ServicesRepository @Inject constructor(
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val api: ApiClient,
    private val json: Json,
) {
    private val uid: String? get() = auth.currentUser?.uid

    fun assessors(service: Service): Flow<List<Assessor>> = queryFlow(db.collection("assessors").whereEqualTo("active", true)) { docs ->
        docs.mapNotNull { it.toAssessor() }.filter { it.offers(service) }.sortedWith(compareBy({ it.order }, { it.name }))
    }

    /** Slot doc ids (see [Slots.docId]) that are booked or held, for one assessor from [from] onwards. */
    fun takenSlots(assessorId: String, from: LocalDate): Flow<Set<String>> =
        queryFlow(db.collection("slots").whereEqualTo("assessorId", assessorId).whereGreaterThanOrEqualTo("date", from.toString())) { docs ->
            val now = Instant.now()
            docs.filter { d ->
                val expiredHold = d.getString("state") == "held" && (d.getTimestamp("holdExpiresAt")?.toInstant()?.isBefore(now) ?: false)
                !expiredHold
            }.map { it.id }.toSet()
        }

    /** The signed-in user's interview bookings and dossier requests, newest first. */
    fun myRequests(): Flow<List<ServiceRequest>> {
        val id = uid ?: return flowOf(emptyList())
        val bookings = queryFlow(db.collection("bookings").whereEqualTo("userId", id)) { d -> d.mapNotNull { it.toRequest(Service.MockInterview) } }
        val dossiers = queryFlow(db.collection("dossiers").whereEqualTo("userId", id)) { d -> d.mapNotNull { it.toRequest(Service.DossierAnalysis) } }
        return combine(bookings, dossiers) { a, b -> (a + b).sortedByDescending { it.sortKey } }
    }

    fun request(service: Service, id: String): Flow<ServiceRequest?> = callbackFlow {
        val reg = db.collection(service.collection).document(id).addSnapshotListener { snap, _ ->
            trySend(snap?.toRequest(service))
        }
        awaitClose { reg.remove() }
    }

    /** Requests assigned to this assessor (or every request, for an admin). */
    fun assignedRequests(assessorId: String?, isAdmin: Boolean): Flow<List<ServiceRequest>> {
        fun base(collection: String): Query =
            if (isAdmin && assessorId == null) db.collection(collection) else db.collection(collection).whereEqualTo("assessorId", assessorId)
        val bookings = queryFlow(base("bookings")) { d -> d.mapNotNull { it.toRequest(Service.MockInterview) } }
        val dossiers = queryFlow(base("dossiers")) { d -> d.mapNotNull { it.toRequest(Service.DossierAnalysis) } }
        return combine(bookings, dossiers) { a, b ->
            (a + b).filter { it.status != RequestStatus.AwaitingPayment && it.status != RequestStatus.Expired }
                .sortedWith(compareBy<ServiceRequest> { it.status != RequestStatus.Paid }.thenBy { it.startsAt ?: it.sortKey })
        }
    }

    // ---- Server calls --------------------------------------------------------------------------

    suspend fun createOrder(service: Service, assessorId: String, name: String, date: LocalDate?, slot: String?, entry: String?): OrderInfo {
        val body = buildJsonObject {
            put("service", JsonPrimitive(service.code))
            put("assessorId", JsonPrimitive(assessorId))
            put("name", JsonPrimitive(name.trim()))
            if (date != null) put("date", JsonPrimitive(date.toString()))
            if (slot != null) put("slot", JsonPrimitive(slot))
            if (!entry.isNullOrBlank()) put("entry", JsonPrimitive(entry))
        }
        return json.decodeFromJsonElement(api.post("/createOrder", body))
    }

    /** Razorpay order for a ₹50 practice set (copies not installed from Play). */
    suspend fun createSetOrder(set: Int): OrderInfo =
        json.decodeFromJsonElement(api.post("/createSetOrder", buildJsonObject { put("set", JsonPrimitive(set)) }))

    suspend fun confirmPayment(orderId: String, paymentId: String, signature: String) {
        api.post(
            "/confirmPayment",
            buildJsonObject {
                put("orderId", JsonPrimitive(orderId))
                put("paymentId", JsonPrimitive(paymentId))
                put("signature", JsonPrimitive(signature))
            },
        )
    }

    /** Assessor closes a paid request (the rules allow only status + a short note). */
    suspend fun closeRequest(request: ServiceRequest, status: RequestStatus, note: String) {
        require(status == RequestStatus.Completed || status == RequestStatus.Cancelled)
        val update = buildMap<String, Any> {
            put("status", status.code)
            put("updatedAt", FieldValue.serverTimestamp())
            if (note.isNotBlank()) put("staffNote", note.trim().take(500))
        }
        db.collection(request.service.collection).document(request.id).update(update).await()
    }

    // ---- Mapping -------------------------------------------------------------------------------

    private fun <T> queryFlow(query: Query, map: (List<DocumentSnapshot>) -> T): Flow<T> = callbackFlow {
        val reg = query.addSnapshotListener { snap, error ->
            if (error != null) {
                close(error)
                return@addSnapshotListener
            }
            if (snap != null) trySend(map(snap.documents))
        }
        awaitClose { reg.remove() }
    }

    private fun DocumentSnapshot.toAssessor(): Assessor? {
        if (!exists()) return null
        return Assessor(
            id = id,
            name = getString("name").orEmpty(),
            credential = getString("credential").orEmpty(),
            bio = getString("bio").orEmpty(),
            photoUrl = getString("photoUrl"),
            services = (get("services") as? List<*>)?.filterIsInstance<String>()?.toSet().orEmpty(),
            slots = (get("slots") as? List<*>)?.filterIsInstance<String>()?.takeIf { it.isNotEmpty() } ?: Slots.DEFAULT_SLOTS,
            days = (get("days") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.toSet()?.takeIf { it.isNotEmpty() } ?: Slots.DEFAULT_DAYS,
            order = getLong("order")?.toInt() ?: 99,
        )
    }

    private fun DocumentSnapshot.toRequest(service: Service): ServiceRequest? {
        if (!exists()) return null
        fun ts(field: String): Instant? = (get(field) as? Timestamp)?.toInstant()
        return ServiceRequest(
            id = id,
            service = service,
            userId = getString("userId").orEmpty(),
            assessorId = getString("assessorId").orEmpty(),
            assessorName = getString("assessorName").orEmpty(),
            name = getString("name").orEmpty(),
            status = RequestStatus.from(getString("status")),
            telegram = getString("telegram")?.takeIf { it.isNotBlank() },
            date = getString("date"),
            slot = getString("slot"),
            startsAt = ts("startsAt"),
            entry = getString("entry"),
            slotConflict = getBoolean("slotConflict") == true,
            staffNote = getString("staffNote"),
            createdAt = ts("createdAt"),
            holdExpiresAt = ts("holdExpiresAt"),
        )
    }
}
