package com.aura.assistant.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import org.jsoup.nodes.Document as JsoupDocument
import org.jsoup.parser.Parser
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class WebSearchService {

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(18, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val userAgent =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Mobile Safari/537.36"

    suspend fun research(
        query: String,
        settings: AppSettings,
        onStatus: suspend (String) -> Unit,
    ): WebResearch = withContext(Dispatchers.IO) {
        if (query.isBlank()) return@withContext WebResearch(error = "Пустой запрос")
        try {
            onStatus("Ищу в интернете…")
            val searchResults = search(query, settings)
            if (searchResults.isEmpty()) {
                return@withContext WebResearch(
                    error = "Поиск не дал результатов. Проверьте соединение или попробуйте другой запрос."
                )
            }
            onStatus("Нашёл ${searchResults.size} источников")

            val sources = if (settings.deepWeb) {
                onStatus("Читаю страницы…")
                coroutineScope {
                    searchResults.mapIndexed { index, source ->
                        async {
                            if (index < 3 && source.content.isNullOrBlank()) {
                                source.copy(content = fetchPage(source.url))
                            } else source
                        }
                    }.awaitAll()
                }
            } else searchResults

            onStatus("Собираю контекст…")
            WebResearch(
                sources = sources,
                context = buildContext(query, sources),
            )
        } catch (e: Exception) {
            WebResearch(error = e.message ?: "Ошибка веб-поиска")
        }
    }

    suspend fun search(query: String, settings: AppSettings): List<WebSource> = withContext(Dispatchers.IO) {
        val limit = settings.webResults.coerceIn(1, 10)
        val primary = runCatching {
            if (settings.webProvider == "searx" && settings.searxUrl.isNotBlank()) {
                searxSearch(query, settings.searxUrl, limit)
            } else {
                bingSearch(query, limit)
            }
        }.getOrDefault(emptyList())

        val merged = LinkedHashMap<String, WebSource>()
        primary.forEach { merged.putIfAbsent(it.url, it) }

        if (merged.size < limit) {
            runCatching { duckDuckGoInstant(query, limit) }.getOrDefault(emptyList())
                .forEach { merged.putIfAbsent(it.url, it) }
        }
        if (merged.size < limit) {
            runCatching { wikipediaSearch(query, limit) }.getOrDefault(emptyList())
                .forEach { merged.putIfAbsent(it.url, it) }
        }
        merged.values.take(limit).toList()
    }

    // -----------------------------------------------------------------------
    // Providers
    // -----------------------------------------------------------------------

    private fun bingSearch(query: String, limit: Int): List<WebSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://www.bing.com/search?q=$encoded&format=rss&setlang=ru&mkt=ru-RU")
            .header("User-Agent", userAgent)
            .header("Accept", "application/rss+xml, application/xml, text/xml, */*")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val xml = response.body?.string().orEmpty()
            val doc = Jsoup.parse(xml, "", Parser.xmlParser())
            return doc.select("item").mapNotNull { item ->
                val title = item.selectFirst("title")?.text()?.trim().orEmpty()
                val link = item.selectFirst("link")?.text()?.trim().orEmpty()
                if (title.isBlank() || link.isBlank()) return@mapNotNull null
                val description = item.selectFirst("description")?.text().orEmpty()
                WebSource(
                    title = title,
                    url = link,
                    snippet = Jsoup.parse(description).text().oneLinePreview(320),
                    provider = "Bing",
                )
            }.take(limit)
        }
    }

    private fun searxSearch(query: String, searxUrl: String, limit: Int): List<WebSource> {
        val base = searxUrl.trimEnd('/')
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("$base/search?q=$encoded&format=json&language=ru&safesearch=0")
            .header("User-Agent", userAgent)
            .header("Accept", "application/json")
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val root = org.json.JSONObject(response.body?.string().orEmpty())
            val results = root.optJSONArray("results") ?: return emptyList()
            return (0 until results.length()).mapNotNull { i ->
                val obj = results.optJSONObject(i) ?: return@mapNotNull null
                val url = obj.optString("url")
                val title = obj.optString("title")
                if (url.isBlank() || title.isBlank()) return@mapNotNull null
                WebSource(
                    title = title,
                    url = url,
                    snippet = obj.optString("content").oneLinePreview(320),
                    provider = "SearXNG",
                )
            }.take(limit)
        }
    }

    private fun duckDuckGoInstant(query: String, limit: Int): List<WebSource> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://api.duckduckgo.com/?q=$encoded&format=json&no_html=1&skip_disambig=1")
            .header("User-Agent", userAgent)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val root = org.json.JSONObject(response.body?.string().orEmpty())
            val result = ArrayList<WebSource>()
            val abstract = root.optString("AbstractText")
            val abstractUrl = root.optString("AbstractURL")
            if (abstract.isNotBlank() && abstractUrl.isNotBlank()) {
                result.add(
                    WebSource(
                        title = root.optString("Heading").ifBlank { "DuckDuckGo" },
                        url = abstractUrl,
                        snippet = abstract.oneLinePreview(320),
                        provider = "DuckDuckGo",
                    )
                )
            }
            val topics = root.optJSONArray("RelatedTopics")
            if (topics != null) {
                for (i in 0 until topics.length()) {
                    if (result.size >= limit) break
                    val topic = topics.optJSONObject(i) ?: continue
                    val url = topic.optString("FirstURL")
                    val text = topic.optString("Text")
                    if (url.isNotBlank() && text.isNotBlank()) {
                        result.add(
                            WebSource(
                                title = text.substringBefore(" - ").take(120),
                                url = url,
                                snippet = text.oneLinePreview(320),
                                provider = "DuckDuckGo",
                            )
                        )
                    }
                }
            }
            result
        }
    }

    private fun wikipediaSearch(query: String, limit: Int): List<WebSource> {
        val lang = if (query.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }) "ru" else "en"
        val encoded = URLEncoder.encode(query, "UTF-8")
        val request = Request.Builder()
            .url("https://$lang.wikipedia.org/w/api.php?action=query&list=search&srsearch=$encoded&format=json&utf8=1&srlimit=$limit")
            .header("User-Agent", userAgent)
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return emptyList()
            val root = org.json.JSONObject(response.body?.string().orEmpty())
            val search = root.optJSONObject("query")?.optJSONArray("search") ?: return emptyList()
            return (0 until search.length()).mapNotNull { i ->
                val obj = search.optJSONObject(i) ?: return@mapNotNull null
                val title = obj.optString("title")
                if (title.isBlank()) return@mapNotNull null
                val snippet = Jsoup.parse(obj.optString("snippet")).text()
                WebSource(
                    title = title,
                    url = "https://$lang.wikipedia.org/wiki/${URLEncoder.encode(title.replace(' ', '_'), "UTF-8")}",
                    snippet = snippet.oneLinePreview(320),
                    provider = "Wikipedia",
                )
            }
        }
    }

    // -----------------------------------------------------------------------
    // Page reader
    // -----------------------------------------------------------------------

    fun fetchPage(url: String): String? {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return null
        return runCatching {
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", userAgent)
                .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.7")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val contentType = response.header("Content-Type").orEmpty()
                if (contentType.isNotBlank() && !contentType.contains("text/html") &&
                    !contentType.contains("text/plain") && !contentType.contains("application/xhtml")
                ) {
                    return@use null
                }
                val html = response.body?.string()?.take(1_500_000) ?: return@use null
                extractReadableText(html, url)
            }
        }.getOrNull()
    }

    private fun extractReadableText(html: String, baseUrl: String): String? {
        val doc: JsoupDocument = Jsoup.parse(html, baseUrl)
        doc.select(
            "script, style, noscript, iframe, svg, canvas, form, nav, header, footer, aside, " +
                ".cookie, .cookies, .ads, .advert, .banner, .menu, .sidebar, .comments, #comments"
        ).remove()
        val main = doc.selectFirst("article")
            ?: doc.selectFirst("main")
            ?: doc.selectFirst("[role=main]")
            ?: doc.body()
        val text = main.text()
            .replace(Regex("\\s+"), " ")
            .trim()
        val description = doc.selectFirst("meta[name=description]")?.attr("content").orEmpty()
        val result = when {
            text.length >= 350 -> text
            description.length >= 80 -> description
            else -> text
        }
        return result.take(3600).ifBlank { null }
    }

    private fun buildContext(query: String, sources: List<WebSource>): String {
        val date = SimpleDateFormat("d MMMM yyyy, HH:mm", Locale("ru")).format(Date())
        return buildString {
            appendLine("[Веб-контекст Aura]")
            appendLine("Дата поиска: $date")
            appendLine("Запрос: $query")
            appendLine("Используй эти источники, если они релевантны. Ссылайся на них в формате [1], [2].")
            appendLine("Если источник противоречит вопросу — отметь это.")
            appendLine()
            sources.forEachIndexed { index, source ->
                appendLine("--- [${index + 1}] ${source.title} ---")
                appendLine("URL: ${source.url}")
                if (source.snippet.isNotBlank()) appendLine("Кратко: ${source.snippet}")
                if (!source.content.isNullOrBlank()) {
                    appendLine("Содержание: ${source.content.take(2800)}")
                }
                appendLine()
            }
        }.take(14_000)
    }
}
