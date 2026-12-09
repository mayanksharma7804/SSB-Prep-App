package com.ssbprep.core.data.news

import android.content.Context
import android.util.Xml
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
data class NewsItem(val title: String, val link: String, val source: String, val publishedAt: Long)

/**
 * Defence news brief, read directly from public Google News RSS feeds (no server needed).
 * The last good result is kept in the cache folder so the Home card works offline, and feeds
 * are fetched at most once per [REFRESH_MS].
 */
@Singleton
class NewsRepository @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val json: Json,
) {
    private val cacheFile get() = File(context.cacheDir, "news.json")

    suspend fun latest(force: Boolean = false): List<NewsItem> = withContext(Dispatchers.IO) {
        val cached = readCache()
        val fresh = cacheFile.exists() && System.currentTimeMillis() - cacheFile.lastModified() < REFRESH_MS
        if (cached.isNotEmpty() && fresh && !force) return@withContext cached

        val fetched = FEEDS.flatMap { url -> runCatching { fetch(url) }.getOrDefault(emptyList()) }
        val items = merge(fetched)
        if (items.isEmpty()) return@withContext cached
        runCatching { cacheFile.writeText(json.encodeToString<List<NewsItem>>(items)) }
        items
    }

    private fun readCache(): List<NewsItem> =
        runCatching { json.decodeFromString<List<NewsItem>>(cacheFile.readText()) }.getOrDefault(emptyList())

    private fun fetch(url: String): List<NewsItem> {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 10_000
            readTimeout = 15_000
            setRequestProperty("User-Agent", "SSBPrep/2.0 (Android)")
        }
        try {
            if (conn.responseCode != 200) return emptyList()
            return conn.inputStream.use { parseRss(it) }
        } finally {
            conn.disconnect()
        }
    }

    companion object {
        private const val REFRESH_MS = 3 * 60 * 60 * 1000L
        private const val MAX_ITEMS = 40

        private val FEEDS = listOf(
            "https://news.google.com/rss/search?q=%22Indian+Army%22+OR+%22Indian+Navy%22+OR+%22Indian+Air+Force%22+when:3d&hl=en-IN&gl=IN&ceid=IN:en",
            "https://news.google.com/rss/search?q=%22SSB+interview%22+OR+%22NDA+exam%22+OR+%22CDS+exam%22+OR+AFCAT+when:7d&hl=en-IN&gl=IN&ceid=IN:en",
        )

        /** Newest first, duplicate headlines removed. */
        fun merge(items: List<NewsItem>): List<NewsItem> {
            val seen = HashSet<String>()
            return items.sortedByDescending { it.publishedAt }
                .filter { seen.add(it.title.lowercase()) }
                .take(MAX_ITEMS)
        }

        /** Parses an RSS 2.0 document. Only https links are kept. */
        fun parseRss(input: InputStream): List<NewsItem> {
            val parser = Xml.newPullParser().apply {
                setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
                setInput(input, null)
            }
            val out = mutableListOf<NewsItem>()
            var inItem = false
            var title = ""; var link = ""; var source = ""; var pubDate = ""
            while (parser.next() != XmlPullParser.END_DOCUMENT) {
                when (parser.eventType) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "item" -> { inItem = true; title = ""; link = ""; source = ""; pubDate = "" }
                        "title" -> if (inItem) title = parser.nextText().trim()
                        "link" -> if (inItem) link = parser.nextText().trim()
                        "source" -> if (inItem) source = parser.nextText().trim()
                        "pubDate" -> if (inItem) pubDate = parser.nextText().trim()
                    }
                    XmlPullParser.END_TAG -> if (parser.name == "item") {
                        inItem = false
                        toItem(title, link, source, pubDate)?.let(out::add)
                    }
                }
            }
            return out
        }

        internal fun toItem(rawTitle: String, link: String, rawSource: String, pubDate: String): NewsItem? {
            if (!link.startsWith("https://") || rawTitle.isBlank()) return null
            var title = rawTitle
            var source = rawSource
            // Google News appends " - Source" to titles.
            val dash = title.lastIndexOf(" - ")
            if (dash > 0 && (source.isEmpty() || title.endsWith(source))) {
                if (source.isEmpty()) source = title.substring(dash + 3)
                title = title.substring(0, dash)
            }
            val time = runCatching { ZonedDateTime.parse(pubDate, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
                .getOrDefault(System.currentTimeMillis())
            return NewsItem(title.take(220), link.take(1000), source.take(80), time)
        }
    }
}
