package com.ssbprep.core.data.content

import android.annotation.SuppressLint
import android.content.Context
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageException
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
 * Practice content. Sets 1–2 ship inside the app. Paid sets are downloaded from Cloud Storage —
 * the storage rules only allow it after the set is unlocked — and cached in private app storage.
 */
@Singleton
class PracticeContentRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val storage: FirebaseStorage,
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
            if (!file.exists() || file.length() == 0L) download("practice/$set/${test.code.lowercase()}.json", file)
            file.readText()
        }
        val items = json.decodeFromString<List<String>>(text)
        if (items.size != test.items) throw ContentUnavailableException("This set looks incomplete.")
        memo[key] = items
        items
    }

    private suspend fun downloadTat(set: Int, dir: File): List<File> {
        val listing = try {
            storage.reference.child("practice/$set/tat").listAll().await()
        } catch (e: StorageException) {
            throw mapStorage(e)
        }
        return listing.items.sortedBy { it.name }.map { ref ->
            val out = File(dir, ref.name)
            if (!out.exists() || out.length() == 0L) download(ref.path.trimStart('/'), out)
            out
        }
    }

    private suspend fun download(path: String, out: File) {
        out.parentFile?.mkdirs()
        val tmp = File(out.parentFile, out.name + ".part")
        try {
            storage.reference.child(path).getFile(tmp).await()
            if (!tmp.renameTo(out)) throw ContentUnavailableException("Couldn't save the download.")
        } catch (e: StorageException) {
            tmp.delete()
            throw mapStorage(e)
        }
    }

    private fun mapStorage(e: StorageException): Exception = when (e.errorCode) {
        StorageException.ERROR_NOT_AUTHORIZED -> ContentLockedException()
        StorageException.ERROR_OBJECT_NOT_FOUND -> ContentUnavailableException("This set isn't available yet. Please try later.")
        else -> ContentUnavailableException("Download failed. Check your internet connection.")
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
