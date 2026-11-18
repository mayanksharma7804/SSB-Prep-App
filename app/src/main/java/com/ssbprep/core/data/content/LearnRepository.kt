package com.ssbprep.core.data.content

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Serializable data class LearnContent(val version: Int = 1, val sections: List<LearnSection> = emptyList())
@Serializable data class LearnSection(val id: String, val title: String, val subtitle: String? = null, val topics: List<LearnTopic> = emptyList())
@Serializable data class LearnTopic(
    val id: String,
    val title: String,
    val summary: String? = null,
    val chapters: List<LearnChapter> = emptyList(),
    /** Test code (TAT/WAT/SRT/SDT) if this topic links to a practice test. */
    val practice: String? = null,
)
@Serializable data class LearnChapter(val title: String? = null, val summary: String? = null, val blocks: List<LearnBlock> = emptyList())

/** One content block. [type] is text | bullets | tips | items | ranks. */
@Serializable data class LearnBlock(
    val type: String,
    val title: String? = null,
    val text: String? = null,
    val bullets: List<String> = emptyList(),
    val items: List<LearnItem> = emptyList(),
    val groups: List<RankGroup> = emptyList(),
)
@Serializable data class LearnItem(val title: String, val body: String, val mapUrl: String? = null)
@Serializable data class RankGroup(val name: String, val ranks: List<String>)

data class SearchHit(val section: LearnSection, val topic: LearnTopic, val snippet: String)

/** All Learn content ships in the app (assets/content/learn.json) so it works offline. */
@Singleton
class LearnRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val lock = Mutex()
    private var cache: LearnContent? = null

    suspend fun content(): LearnContent = lock.withLock {
        cache ?: withContext(Dispatchers.IO) {
            json.decodeFromString<LearnContent>(context.assets.open("content/learn.json").bufferedReader().use { it.readText() })
        }.also { cache = it }
    }

    suspend fun section(id: String) = content().sections.firstOrNull { it.id == id }
    suspend fun topic(sectionId: String, topicId: String) = section(sectionId)?.topics?.firstOrNull { it.id == topicId }

    suspend fun search(query: String, limit: Int = 40): List<SearchHit> = withContext(Dispatchers.Default) {
        val q = query.trim().lowercase()
        if (q.length < 2) return@withContext emptyList()
        val hits = mutableListOf<Pair<Int, SearchHit>>()
        for (s in content().sections) for (t in s.topics) {
            val texts = buildList {
                add(t.title); t.summary?.let(::add)
                t.chapters.forEach { c ->
                    c.title?.let(::add); c.summary?.let(::add)
                    c.blocks.forEach { b ->
                        b.title?.let(::add); b.text?.let(::add); addAll(b.bullets)
                        b.items.forEach { add(it.title); add(it.body) }
                        b.groups.forEach { g -> add(g.name); addAll(g.ranks) }
                    }
                }
            }
            val match = texts.firstOrNull { it.lowercase().contains(q) } ?: continue
            val score = when {
                t.title.lowercase().contains(q) -> 0
                texts.take(2).any { it.lowercase().contains(q) } -> 1
                else -> 2
            }
            hits += score to SearchHit(s, t, snippet(match, q))
        }
        hits.sortedBy { it.first }.take(limit).map { it.second }
    }

    private fun snippet(text: String, q: String): String {
        val i = text.lowercase().indexOf(q).coerceAtLeast(0)
        val start = (i - 40).coerceAtLeast(0)
        val end = (i + q.length + 80).coerceAtMost(text.length)
        return (if (start > 0) "…" else "") + text.substring(start, end).replace('\n', ' ') + (if (end < text.length) "…" else "")
    }
}
