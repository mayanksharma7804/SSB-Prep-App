package com.ssbprep.core.data.content

import android.annotation.SuppressLint
import android.content.Context
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Source
import com.ssbprep.core.model.Catalog
import com.ssbprep.core.model.TestType
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TatPicture {
    data class Resource(val resId: Int) : TatPicture
    data class LocalFile(val path: String) : TatPicture
    data object Blank : TatPicture
}

class ContentLockedException : Exception("This set isn't unlocked yet.")
class ContentUnavailableException(msg: String) : Exception(msg)

/**
 * Practice content. Sets 1–2 ship inside the app. Paid sets live in Firestore — `practice/{set}`
 * holds the WAT words and SRT situations, `practice/{set}/tat/{nn}` one picture each — and the
 * security rules only allow reading a set the user has unlocked. Downloads are cached in private
 * app storage.
 */
@Singleton
class PracticeContentRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: FirebaseFirestore,
    private val json: Json,
) {
    private val memo = mutableMapOf<String, Any>()

    suspend fun words(set: Int): List<String> = list(TestType.WAT, set)
    suspend fun situations(set: Int): List<String> = list(TestType.SRT, set)

    /** 11 pictures (shuffled per attempt by the caller if desired) + the blank slide. */
    suspend fun tatPictures(set: Int): List<TatPicture> = withContext(Dispatchers.IO) {
        val pics = if (set in Catalog.FREE_SETS) {
            (1..11).mapNotNull { n -> resId("tat_s${set}_%02d".format(n))?.let { TatPicture.Resource(it) } }
        } else {
            val dir = File(context.filesDir, "practice/$set/tat").apply { mkdirs() }
            val cached = dir.listFiles()?.filter { it.length() > 0 }?.sortedBy { it.name }.orEmpty()
            val files = if (cached.size >= 11) cached else downloadTat(set, dir)
            files.map { TatPicture.LocalFile(it.absolutePath) }
        }
        if (pics.size < 11) throw ContentUnavailableException("Pictures for this set are missing.")
        pics + TatPicture.Blank
    }

    val sdtHeadings = listOf(
        "What do your parents think of you?",
        "What do your teachers or employers think of you?",
        "What do your friends and colleagues think of you?",
        "What do you think of yourself?",
        "What kind of person would you like to become, and which qualities do you want to develop?",
    )

    private suspend fun list(test: TestType, set: Int): List<String> = withContext(Dispatchers.IO) {
        val key = "${test.code}$set"
        @Suppress("UNCHECKED_CAST")
        (memo[key] as? List<String>)?.let { return@withContext it }
        val text = if (set in Catalog.FREE_SETS) {
            context.assets.open("content/${test.code.lowercase()}/set$set.json").bufferedReader().use { it.readText() }
        } else {
            val file = File(context.filesDir, "practice/$set/${test.code.lowercase()}.json")
            if (!file.exists() || file.length() == 0L) downloadLists(set)
            file.readText()
        }
        val items = json.decodeFromString<List<String>>(text)
        if (items.size != test.items) throw ContentUnavailableException("This set looks incomplete.")
        memo[key] = items
        items
    }

    /** Fetches `practice/{set}` and caches its WAT and SRT lists as JSON files. */
    private suspend fun downloadLists(set: Int) {
        val snap = fetch { db.document("practice/$set").get(Source.SERVER).await() }
        if (!snap.exists()) throw ContentUnavailableException("This set isn't available yet. Please try later.")
        for (test in listOf(TestType.WAT, TestType.SRT)) {
            val items = (snap.get(test.code.lowercase()) as? List<*>)?.filterIsInstance<String>().orEmpty()
            if (items.size != test.items) continue // checked again when the list is read
            writeAtomically(File(context.filesDir, "practice/$set/${test.code.lowercase()}.json"), json.encodeToString<List<String>>(items).toByteArray())
        }
    }

    /** Fetches the set's TAT pictures (`practice/{set}/tat/01…11`) into [dir]. */
    private suspend fun downloadTat(set: Int, dir: File): List<File> {
        val snap = fetch { db.collection("practice/$set/tat").get(Source.SERVER).await() }
        if (snap.isEmpty) throw ContentUnavailableException("This set isn't available yet. Please try later.")
        return snap.documents.sortedBy { it.id }.mapNotNull { doc -> savePicture(doc, dir) }
    }

    private fun savePicture(doc: DocumentSnapshot, dir: File): File? {
        val bytes = doc.getBlob("data")?.toBytes() ?: return null
        val ext = when (doc.getString("mime")) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            else -> "jpg"
        }
        val out = File(dir, "${doc.id}.$ext")
        if (!out.exists() || out.length() == 0L) writeAtomically(out, bytes)
        return out
    }

    private fun writeAtomically(out: File, bytes: ByteArray) {
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".part")
        tmp.writeBytes(bytes)
        if (!tmp.renameTo(out)) {
            tmp.delete()
            throw ContentUnavailableException("Couldn't save the download.")
        }
    }

    private suspend fun <T> fetch(block: suspend () -> T): T = try {
        block()
    } catch (e: FirebaseFirestoreException) {
        throw when (e.code) {
            FirebaseFirestoreException.Code.PERMISSION_DENIED -> ContentLockedException()
            FirebaseFirestoreException.Code.NOT_FOUND -> ContentUnavailableException("This set isn't available yet. Please try later.")
            else -> ContentUnavailableException("Download failed. Check your internet connection.")
        }
    }

    @SuppressLint("DiscouragedApi")
    private fun resId(name: String): Int? =
        context.resources.getIdentifier(name, "drawable", context.packageName).takeIf { it != 0 }

    /** Stable id for a picture so history can show it again later. */
    fun pictureId(p: TatPicture): String = when (p) {
        is TatPicture.Resource -> "res:" + context.resources.getResourceEntryName(p.resId)
        is TatPicture.LocalFile -> "file:" + p.path
        TatPicture.Blank -> "blank"
    }

    fun pictureFromId(id: String): TatPicture = when {
        id.startsWith("res:") -> resId(id.removePrefix("res:"))?.let { TatPicture.Resource(it) } ?: TatPicture.Blank
        id.startsWith("file:") -> TatPicture.LocalFile(id.removePrefix("file:"))
        else -> TatPicture.Blank
    }

    /** Removes cached paid content (on sign-out or account deletion). */
    fun clearCache() {
        File(context.filesDir, "practice").deleteRecursively()
        memo.clear()
    }
}
