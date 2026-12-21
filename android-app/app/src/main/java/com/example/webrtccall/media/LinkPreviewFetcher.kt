package com.example.webrtccall.media

import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

data class LinkPreviewData(
    val url: String,
    val domain: String,
    val title: String,
    val description: String = ""
)

/**
 * Lightweight zero-dependency OpenGraph / HTML title fetcher with in-memory LRU cache.
 * Respects user privacy toggle (only invoked when link previews are enabled).
 */
object LinkPreviewFetcher {

    private val urlRegex = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val titleRegex = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
    private val ogTitleRegex = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val ogTitleAltRegex = Regex("""<meta[^>]+content=["']([^"']+)["'][^>]+property=["']og:title["']""", RegexOption.IGNORE_CASE)
    private val ogDescRegex = Regex("""<meta[^>]+property=["']og:description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val metaDescRegex = Regex("""<meta[^>]+name=["']description["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    private val cache = LruCache<String, LinkPreviewData>(80)
    private val failedUrls = mutableSetOf<String>()

    fun extractFirstUrl(text: String): String? {
        return urlRegex.find(text)?.value?.trimEnd('.', ',', ')', ']', ';')
    }

    fun extractAllUrls(text: String): List<String> {
        return urlRegex.findAll(text).map { it.value.trimEnd('.', ',', ')', ']', ';') }.toList()
    }

    /**
     * Blocks SSRF / private LAN / loopback / link-local URLs before any network request is made.
     */
    fun isSafePublicUrl(rawUrl: String): Boolean {
        return runCatching {
            val uri = URI(rawUrl)
            val scheme = uri.scheme?.lowercase() ?: return false
            if (scheme != "https" && scheme != "http") return false
            val host = (uri.host ?: "").lowercase().trim()
            if (host.isBlank()) return false
            if (host == "localhost" || host == "::1" || host.endsWith(".local") || host.endsWith(".internal")) {
                return false
            }
            if (host.startsWith("127.") ||
                host.startsWith("10.") ||
                host.startsWith("192.168.") ||
                host.startsWith("169.254.") ||
                host.startsWith("0.")
            ) {
                return false
            }
            if (host.startsWith("172.")) {
                val secondOctet = host.split(".").getOrNull(1)?.toIntOrNull()
                if (secondOctet != null && secondOctet in 16..31) return false
            }
            true
        }.getOrDefault(false)
    }

    suspend fun fetchPreview(rawUrl: String): LinkPreviewData? {
        if (!isSafePublicUrl(rawUrl)) return null
        cache.get(rawUrl)?.let { return it }
        if (failedUrls.contains(rawUrl)) return null

        return withContext(Dispatchers.IO) {
            runCatching {
                val uri = URI(rawUrl)
                val host = (uri.host ?: "").removePrefix("www.")
                if (host.isBlank()) return@runCatching null

                val conn = (URL(rawUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 3500
                    readTimeout = 3500
                    instanceFollowRedirects = true
                    setRequestProperty("User-Agent", "WaslLinkPreview/1.0")
                    setRequestProperty("Accept", "text/html")
                }

                try {
                    if (conn.responseCode !in 200..299) {
                        failedUrls.add(rawUrl)
                        return@runCatching null
                    }
                    val contentType = conn.contentType ?: ""
                    if (!contentType.contains("text/html", ignoreCase = true) &&
                        !contentType.contains("application/xhtml", ignoreCase = true)
                    ) {
                        val basic = LinkPreviewData(url = rawUrl, domain = host, title = host)
                        cache.put(rawUrl, basic)
                        return@runCatching basic
                    }

                    // Read only the first 28 KB (enough for <head>)
                    val buffer = ByteArray(28 * 1024)
                    val input = conn.inputStream
                    var total = 0
                    while (total < buffer.size) {
                        val read = input.read(buffer, total, buffer.size - total)
                        if (read <= 0) break
                        total += read
                    }
                    val html = String(buffer, 0, total, Charsets.UTF_8)

                    val title = (ogTitleRegex.find(html)?.groupValues?.getOrNull(1)
                        ?: ogTitleAltRegex.find(html)?.groupValues?.getOrNull(1)
                        ?: titleRegex.find(html)?.groupValues?.getOrNull(1)
                        ?: host)
                        .let(::decodeHtmlEntities)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(110)

                    val desc = (ogDescRegex.find(html)?.groupValues?.getOrNull(1)
                        ?: metaDescRegex.find(html)?.groupValues?.getOrNull(1)
                        ?: "")
                        .let(::decodeHtmlEntities)
                        .replace(Regex("\\s+"), " ")
                        .trim()
                        .take(160)

                    LinkPreviewData(
                        url = rawUrl,
                        domain = host,
                        title = title.ifBlank { host },
                        description = desc
                    ).also { cache.put(rawUrl, it) }
                } finally {
                    conn.disconnect()
                }
            }.onFailure {
                failedUrls.add(rawUrl)
            }.getOrNull()
        }
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
    }
}
