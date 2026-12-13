package com.ssbprep.core.model

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Human services paid via Razorpay. Prices are shown here but always charged from the server's config. */
enum class Service(val code: String, val title: String, val shortTitle: String, val priceLabel: String, val collection: String) {
    MockInterview("MOCK_INTERVIEW", "1-on-1 Mock Interview", "Mock interview", "₹599", "bookings"),
    DossierAnalysis("DOSSIER_ANALYSIS", "Psych Dossier Analysis", "Dossier analysis", "₹199", "dossiers");

    companion object {
        fun from(code: String): Service = entries.first { it.code == code }
    }
}

/** Public assessor profile (`assessors/{id}`). Contact details are server-only. */
data class Assessor(
    val id: String,
    val name: String,
    val credential: String,
    val bio: String,
    val photoUrl: String?,
    val services: Set<String>,
    /** "HH:mm" IST, e.g. 21:00 and 22:15. */
    val slots: List<String>,
    /** ISO weekdays, Mon = 1 … Sun = 7. */
    val days: Set<Int>,
    val order: Int,
) {
    fun offers(service: Service) = service.code in services
}

enum class RequestStatus(val code: String, val label: String) {
    AwaitingPayment("awaiting_payment", "Awaiting payment"),
    Paid("paid", "Paid"),
    Expired("expired", "Expired"),
    Completed("completed", "Completed"),
    Cancelled("cancelled", "Cancelled");

    companion object {
        fun from(code: String?): RequestStatus = entries.firstOrNull { it.code == code } ?: AwaitingPayment
    }
}

/** A booking (`bookings/{id}`) or dossier review request (`dossiers/{id}`). Written only by the server. */
data class ServiceRequest(
    val id: String,
    val service: Service,
    val userId: String,
    val assessorId: String,
    val assessorName: String,
    val name: String,
    val status: RequestStatus,
    /** The assessor's Telegram handle ("@…"); present only once paid. */
    val telegram: String?,
    val date: String?,
    val slot: String?,
    val startsAt: Instant?,
    val entry: String?,
    val slotConflict: Boolean,
    val staffNote: String?,
    val createdAt: Instant?,
    val holdExpiresAt: Instant?,
) {
    /** Short, readable reference to quote on Telegram. */
    val reference: String get() = id.take(8).uppercase()
    val sortKey: Instant get() = createdAt ?: startsAt ?: Instant.EPOCH
}

/** File name shown to candidates for the dossier PDF (they put their own name in place of Your_Name). */
const val DOSSIER_FILE_NAME = "Your_Name_Psych_Dossier.pdf"

/** Mirrors the server's fileSafeName(): "Rahul K. Sharma" → "Rahul_K_Sharma". */
fun fileSafeName(name: String): String {
    val cleaned = java.text.Normalizer.normalize(name, java.text.Normalizer.Form.NFKD)
        .replace(Regex("""[^\p{L}\p{N}\s-]"""), "")
        .trim()
        .replace(Regex("""\s+"""), "_")
        .take(60)
    return cleaned.ifEmpty { "Candidate" }
}

object Slots {
    val IST: ZoneId = ZoneId.of("Asia/Kolkata")
    const val BOOKING_WINDOW_DAYS = 30L
    const val MIN_LEAD_HOURS = 3L
    val DEFAULT_SLOTS = listOf("21:00", "22:15")
    val DEFAULT_DAYS = setOf(1, 2, 3, 4, 5)

    fun startOf(date: LocalDate, slot: String): Instant =
        date.atTime(java.time.LocalTime.parse(slot)).atZone(IST).toInstant()

    /** Doc id used by the server for a slot: {assessorId}_{yyyy-MM-dd}_{HHmm}. */
    fun docId(assessorId: String, date: LocalDate, slot: String) = "${assessorId}_${date}_${slot.replace(":", "")}"

    /** "21:00" → "9:00 PM". */
    fun label(slot: String): String =
        java.time.LocalTime.parse(slot).format(java.time.format.DateTimeFormatter.ofPattern("h:mm a", java.util.Locale.ENGLISH))
}
