package com.ssbprep.core.data.user

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import com.ssbprep.core.data.auth.AuthRepository
import com.ssbprep.core.model.Entitlements
import com.ssbprep.core.model.UserProfile
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

@Singleton
class UserRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val auth: FirebaseAuth,
    private val db: FirebaseFirestore,
    private val storage: FirebaseStorage,
    private val authRepository: AuthRepository,
) {
    private val uid: String? get() = auth.currentUser?.uid

    fun profile(): Flow<UserProfile?> {
        val id = uid ?: return flowOf(null)
        return docFlow("users/$id") { it?.toProfile() }
    }

    fun entitlements(): Flow<Entitlements> {
        val id = uid ?: return flowOf(Entitlements())
        return docFlow("users/$id/private/entitlements") { snap ->
            if (snap == null || !snap.exists()) Entitlements()
            else Entitlements(
                unlockedSets = (snap.get("unlockedSets") as? List<*>)?.mapNotNull { (it as? Number)?.toInt() }?.toSet().orEmpty(),
                interviewCredits = snap.getLong("interviewCredits")?.toInt() ?: 0,
                dossierCredits = snap.getLong("dossierCredits")?.toInt() ?: 0,
            )
        }
    }

    /** Writes only allow-listed profile fields (the security rules reject anything else). */
    suspend fun updateProfile(profile: UserProfile) {
        val id = uid ?: return
        val data = buildMap<String, Any?> {
            put("name", profile.name.take(60))
            put("entryType", profile.entryType)
            put("ssbLabel", profile.ssbLabel)
            put("ssbDateEpochDay", profile.ssbDateEpochDay)
            put("heightCm", profile.heightCm)
            put("weightKg", profile.weightKg)
            put("education", profile.education)
            put("educationStatus", profile.educationStatus)
            put("ssbAttempts", profile.ssbAttempts)
            put("onboarded", profile.onboarded)
            put("updatedAt", FieldValue.serverTimestamp())
        }.filterValues { it != null }
        db.document("users/$id").set(data, SetOptions.merge()).await()
    }

    /** Compresses the picked image to a ≤512px JPEG, uploads it and sets it as the profile photo. */
    suspend fun uploadAvatar(uri: Uri) {
        val id = uid ?: return
        val bytes = withContext(Dispatchers.Default) { compress(uri) }
        val ref = storage.reference.child("avatars/$id.jpg")
        ref.putBytes(bytes, StorageMetadata.Builder().setContentType("image/jpeg").build()).await()
        val url = ref.downloadUrl.await().toString()
        authRepository.updatePhotoUrl(url)
    }

    suspend fun registerPushToken(token: String) {
        val id = uid ?: return
        if (token.length >= 400) return
        db.document("users/$id/tokens/$token")
            .set(mapOf("createdAt" to FieldValue.serverTimestamp(), "platform" to "android")).await()
    }

    private fun compress(uri: Uri): ByteArray {
        val src: Bitmap = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
                val longest = max(info.size.width, info.size.height)
                if (longest > 1024) {
                    val scale = 1024f / longest
                    decoder.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
        // Centre-crop to square, scale to 512.
        val side = minOf(src.width, src.height)
        val square = Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 512, 512, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    private fun <T> docFlow(path: String, map: (DocumentSnapshot?) -> T): Flow<T> = callbackFlow {
        val reg = db.document(path).addSnapshotListener { snap, error ->
            if (error != null) {
                trySend(map(null))
                return@addSnapshotListener
            }
            trySend(map(snap))
        }
        awaitClose { reg.remove() }
    }
}

private fun DocumentSnapshot.toProfile(): UserProfile? {
    if (!exists()) return null
    return UserProfile(
        name = getString("name").orEmpty(),
        entryType = getString("entryType"),
        ssbLabel = getString("ssbLabel"),
        ssbDateEpochDay = getLong("ssbDateEpochDay"),
        heightCm = getLong("heightCm")?.toInt(),
        weightKg = getLong("weightKg")?.toInt(),
        education = getString("education"),
        educationStatus = getString("educationStatus"),
        ssbAttempts = getLong("ssbAttempts")?.toInt(),
        onboarded = getBoolean("onboarded") == true,
    )
}
