package com.ssbprep.core.model

/** The four psychology tests. Counts and timings follow the real SSB. */
enum class TestType(val code: String, val title: String, val items: Int) {
    TAT("TAT", "Thematic Apperception Test", 12),
    WAT("WAT", "Word Association Test", 60),
    SRT("SRT", "Situation Reaction Test", 60),
    SDT("SDT", "Self Description Test", 5);

    companion object {
        fun from(code: String): TestType = entries.first { it.code.equals(code, ignoreCase = true) }
    }
}

object Timings {
    const val TAT_VIEW_MS = 30_000L
    const val TAT_WRITE_MS = 240_000L
    const val WAT_WORD_MS = 15_000L
    const val SRT_TOTAL_MS = 30 * 60_000L
    const val SDT_TOTAL_MS = 15 * 60_000L
}

enum class PracticeMode { Timed, Normal }

enum class Gender { Male, Female }

object Catalog {
    val FREE_SETS = 1..2
    const val MAX_SET = 6
    fun productIdFor(set: Int) = "practice_set_$set"
    fun setForProductId(id: String): Int? = Regex("""^practice_set_(\d+)$""").find(id)?.groupValues?.get(1)?.toIntOrNull()
}

/** What the user has paid for. Written only by Cloud Functions; read-only in the app. */
data class Entitlements(
    val unlockedSets: Set<Int> = emptySet(),
    val interviewCredits: Int = 0,
    val dossierCredits: Int = 0,
) {
    fun isUnlocked(set: Int) = set in Catalog.FREE_SETS || set in unlockedSets
    val openSetCount: Int get() = (1..Catalog.MAX_SET).count { isUnlocked(it) }
    /** The next set the user can buy (3, then 4, …), or null when everything is unlocked. */
    val nextLockedSet: Int? get() = (Catalog.FREE_SETS.last + 1..Catalog.MAX_SET).firstOrNull { !isUnlocked(it) }
}

data class AppUser(
    val uid: String,
    val name: String,
    val email: String,
    val photoUrl: String?,
    val emailVerified: Boolean,
    val signedInWithGoogle: Boolean,
) {
    val firstName: String get() = name.trim().split(" ").firstOrNull()?.takeIf { it.isNotBlank() } ?: email.substringBefore('@')
    val initial: String get() = firstName.take(1).uppercase().ifBlank { "S" }
}

data class StaffRole(val isAdmin: Boolean, val assessorId: String?) {
    val isStaff: Boolean get() = isAdmin || assessorId != null
    companion object { val None = StaffRole(false, null) }
}

/** Fields the user may edit; mirrors the Firestore rules allow-list. */
data class UserProfile(
    val name: String = "",
    val entryType: String? = null,
    val ssbLabel: String? = null,
    val ssbDateEpochDay: Long? = null,
    val heightCm: Int? = null,
    val weightKg: Int? = null,
    val education: String? = null,
    val educationStatus: String? = null,
    val ssbAttempts: Int? = null,
    val onboarded: Boolean = false,
)

val ENTRY_TYPES = listOf("NDA", "CDS (IMA/OTA/INA/AFA)", "AFCAT", "TES", "TGC", "SSC Tech", "NCC Special Entry", "Navy (10+2 B.Tech)", "Other")
