package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder

data class SearchTemplateConfig(
    val endpointTemplate: String = DEFAULT_SEARCH_TEMPLATE,
    val mirrorTemplates: List<String> = DEFAULT_MIRRORS,
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
) {
    companion object {
        const val DEFAULT_SEARCH_TEMPLATE = "https://www.javbus.com/search/{query}"
        val DEFAULT_MIRRORS = listOf(
            "https://javdb.com/search?q={query}&f=all",
            "https://www.javbus.com/search/{query}"
        )
    }
}

data class ActressCandidate(
    val name: String,
    val profileUrl: String,
    val avatarUrl: String = ""
)

data class StatsPayload(
    val updatedAt: String = "",
    val actressTotal: Int = 0,
    val amateurTotal: Int = 0,
    val codeTotal: Int = 0,
    val actresses: List<ActressEntity> = emptyList(),
    val codes: List<VideoCodeEntity> = emptyList()
)

data class RankingsPayload(
    val updatedAt: String = "",
    val boards: Map<String, List<VideoCodeEntity>> = emptyMap()
)

object OnlineStatsClient {
    suspend fun fetchStats(url: String): StatsPayload = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()
        require(code in 200..299) { "同步接口返回 HTTP $code" }

        val root = JSONObject(body)
        val actresses = mutableListOf<ActressEntity>()
        root.optJSONArray("actresses")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                actresses += ActressEntity(
                    name = name,
                    isAmateur = obj.optBoolean("isAmateur", false),
                    tags = obj.optString("tags", ""),
                    sourceSite = obj.optString("sourceSite", url),
                    avatarUrl = obj.optString("avatarUrl", obj.optString("avatar", "")),
                    notes = obj.optString("notes", "")
                )
            }
        }

        val codes = mutableListOf<VideoCodeEntity>()
        root.optJSONArray("codes")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val codeStr = obj.optString("code", "").trim()
                if (codeStr.isEmpty()) continue
                codes += VideoCodeEntity(
                    code = codeStr,
                    actressName = obj.optString("actressName", ""),
                    category = obj.optString("category", ""),
                    title = obj.optString("title", ""),
                    coverUrl = obj.optString("coverUrl", obj.optString("cover", "")),
                    detailUrl = obj.optString("detailUrl", obj.optString("url", "")),
                    sourceSite = obj.optString("sourceSite", url)
                )
            }
        }

        StatsPayload(
            updatedAt = root.optString("updatedAt", ""),
            actressTotal = root.optInt("actressTotal", actresses.size),
            amateurTotal = root.optInt("amateurTotal", actresses.count { it.isAmateur }),
            codeTotal = root.optInt("codeTotal", codes.size),
            actresses = actresses,
            codes = codes
        )
    }

    suspend fun fetchRankings(url: String): RankingsPayload = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 8_000
            setRequestProperty("Accept", "application/json")
        }
        val code = conn.responseCode
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()
        require(code in 200..299) { "榜单接口返回 HTTP $code" }

        val root = JSONObject(body)
        val boardsObj = root.optJSONObject("boards") ?: JSONObject()
        val result = linkedMapOf<String, List<VideoCodeEntity>>()

        val keys = boardsObj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = boardsObj.optJSONArray(key) ?: continue
            val list = mutableListOf<VideoCodeEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val codeStr = obj.optString("code", "").trim()
                if (codeStr.isEmpty()) continue
                list += VideoCodeEntity(
                    code = codeStr,
                    actressName = obj.optString("actressName", ""),
                    category = obj.optString("category", key.substringBefore("|")),
                    title = obj.optString("title", ""),
                    coverUrl = obj.optString("coverUrl", obj.optString("cover", "")),
                    detailUrl = obj.optString("detailUrl", obj.optString("url", "")),
                    sourceSite = obj.optString("sourceSite", url)
                )
            }
            result[key] = list
        }

        RankingsPayload(
            updatedAt = root.optString("updatedAt", ""),
            boards = result
        )
    }
}

class OnlineSearchClient(private val context: Context) {

    private val prefs = context.getSharedPreferences("search_template_prefs", Context.MODE_PRIVATE)
    private val cachePrefs = context.getSharedPreferences("search_cache_prefs", Context.MODE_PRIVATE)

    fun loadTemplate(): SearchTemplateConfig {
        val saved = prefs.getString("endpoint_template", "").orEmpty().trim()
        val mirrorsRaw = prefs.getString("mirror_templates", "").orEmpty().trim()
        val mirrors = if (mirrorsRaw.isBlank()) {
            SearchTemplateConfig.DEFAULT_MIRRORS
        } else {
            mirrorsRaw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        }
        return SearchTemplateConfig(
            endpointTemplate = saved.ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE },
            mirrorTemplates = mirrors,
            headersJson = prefs.getString("headers_json", "").orEmpty(),
            titleKey = prefs.getString("title_key", "title").orEmpty().ifBlank { "title" },
            urlKey = prefs.getString("url_key", "url").orEmpty().ifBlank { "url" },
            avatarKey = prefs.getString("avatar_key", "avatar").orEmpty().ifBlank { "avatar" }
        )
    }

    fun saveTemplate(config: SearchTemplateConfig) {
        val normalized = config.endpointTemplate.trim().ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE }
        prefs.edit()
            .putString("endpoint_template", normalized)
            .putString("mirror_templates", config.mirrorTemplates.joinToString("\n"))
            .putString("headers_json", config.headersJson.trim())
            .putString("title_key", config.titleKey.trim().ifBlank { "title" })
            .putString("url_key", config.urlKey.trim().ifBlank { "url" })
            .putString("avatar_key", config.avatarKey.trim().ifBlank { "avatar" })
            .apply()
    }

    fun getCachedCandidates(query: String): List<ActressCandidate> {
        val raw = cachePrefs.getString("q_${query.trim().lowercase()}", "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    add(
                        ActressCandidate(
                            name = obj.optString("name"),
                            profileUrl = obj.optString("url"),
                            avatarUrl = obj.optString("avatar")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCachedCandidates(query: String, list: List<ActressCandidate>) {
        if (list.isEmpty()) return
        val arr = JSONArray()
        list.take(30).forEach { item ->
            arr.put(
                JSONObject()
                    .put("name", item.name)
                    .put("url", item.profileUrl)
                    .put("avatar", item.avatarUrl)
            )
        }
        cachePrefs.edit().putString("q_${query.trim().lowercase()}", arr.toString()).apply()
    }

    suspend fun searchActress(
        query: String,
        config: SearchTemplateConfig = loadTemplate()
    ): Result<List<ActressCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedQuery = query.trim()
            require(trimmedQuery.isNotEmpty()) { "请输入检索词" }

            val templates = buildList {
                val primary = config.endpointTemplate.trim()
                if (primary.isNotBlank()) add(primary)
                addAll(config.mirrorTemplates)
            }.distinct().filter { it.contains("{query}") }

            require(templates.isNotEmpty()) { "搜索地址必须包含 {query} 占位符" }

            val encoded = URLEncoder.encode(trimmedQuery, "UTF-8")
            val errors = mutableListOf<String>()

            val winner = coroutineScope {
                val jobs = templates.map { tpl ->
                    async {
                        val targetUrl = tpl.replace("{query}", encoded)
                        tpl to runCatching { requestCandidates(targetUrl, trimmedQuery, config) }
                    }
                }
                val results = withTimeoutOrNull(7_000) { jobs.awaitAll() }.orEmpty()
                jobs.forEach { if (it.isActive) it.cancel() }

                var best: List<ActressCandidate>? = null
                for ((tpl, res) in results) {
                    res.onSuccess { list ->
                        if (list.isNotEmpty() && best == null) best = list
                    }.onFailure { err ->
                        errors += "${URL(tplHostSafe(tpl)).host}: ${err.message}"
                    }
                }
                best
            }

            if (winner != null) {
                saveCachedCandidates(trimmedQuery, winner)
                winner
            } else {
                val cached = getCachedCandidates(trimmedQuery)
                if (cached.isNotEmpty()) {
                    cached
                } else {
                    val hint = if (errors.any { it.contains("2001:") || it.contains("connect") }) {
                        "IPv6/直连不通，建议切镜像或开代理"
                    } else {
                        errors.firstOrNull() ?: "检索超时"
                    }
                    error(hint)
                }
            }
        }
    }

    private fun tplHostSafe(tpl: String): String =
        tpl.replace("{query}", "test").let { if (it.startsWith("http")) it else "https://$it" }

    private fun requestCandidates(
        targetUrl: String,
        query: String,
        config: SearchTemplateConfig
    ): List<ActressCandidate> {
        val urlObj = URL(targetUrl)
        val ipv4Url = preferIpv4Url(urlObj)
        val conn = (ipv4Url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4_500
            readTimeout = 6_000
            instanceFollowRedirects = true
            setRequestProperty("Host", urlObj.host)
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "application/json, text/html;q=0.9,*/*;q=0.8")
            applyCustomHeaders(config.headersJson)
        }
        val code = conn.responseCode
        val contentType = conn.contentType.orEmpty().lowercase()
        val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()
        require(code in 200..299) { "HTTP $code" }

        val trimmed = body.trim()
        return if (contentType.contains("json") || trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJsonCandidates(trimmed, config)
        } else {
            parseHtmlCandidates(body, targetUrl, query)
        }
    }

    private fun preferIpv4Url(urlObj: URL): URL {
        val addresses: Array<InetAddress> = runCatching { InetAddress.getAllByName(urlObj.host) }
            .getOrDefault(emptyArray())
        val v4 = addresses.firstOrNull { it is Inet4Address }?.hostAddress ?: return urlObj
        val portPart = if (urlObj.port != -1) ":${urlObj.port}" else ""
        val queryPart = urlObj.query?.let { "?$it" }.orEmpty()
        return URL("${urlObj.protocol}://$v4$portPart${urlObj.path}$queryPart")
    }

    private fun HttpURLConnection.applyCustomHeaders(headersJson: String) {
        if (headersJson.isBlank()) return
        val obj = JSONObject(headersJson)
        obj.keys().forEach { k -> setRequestProperty(k, obj.optString(k)) }
    }

    private fun parseJsonCandidates(raw: String, config: SearchTemplateConfig): List<ActressCandidate> {
        val array = if (raw.startsWith("[")) {
            JSONArray(raw)
        } else {
            val root = JSONObject(raw)
            when {
                root.opt("results") is JSONArray -> root.getJSONArray("results")
                root.opt("items") is JSONArray -> root.getJSONArray("items")
                root.opt("data") is JSONArray -> root.getJSONArray("data")
                else -> JSONArray()
            }
        }
        val seen = linkedSetOf<String>()
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val name = item.firstNonBlank(config.titleKey, "name", "title", "actress", "code")
                val url = item.firstNonBlank(config.urlKey, "url", "profileUrl", "detailUrl", "link", "href")
                val avatar = item.firstNonBlank(config.avatarKey, "avatar", "coverUrl", "cover", "image")
                if (name.isBlank() && url.isBlank()) continue
                if (url.isNotBlank() && !seen.add(url)) continue
                add(ActressCandidate(name = name.ifBlank { url }, profileUrl = url, avatarUrl = avatar))
            }
        }
    }

    private fun parseHtmlCandidates(html: String, sourceUrl: String, query: String): List<ActressCandidate> {
        val doc = Jsoup.parse(html, sourceUrl)
        val seen = linkedSetOf<String>()
        return buildList {
            for (a in doc.select("a[href*=/star/], a[href*=/v/], a[href*=/movie/]")) {
                val fullUrl = a.absUrl("href").trim()
                if (fullUrl.isBlank() || fullUrl == sourceUrl || !seen.add(fullUrl)) continue
                val img = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
                val avatar = img?.absUrl("src").orEmpty().ifBlank { img?.absUrl("data-src").orEmpty() }
                val label = (img?.attr("alt").orEmpty().ifBlank { a.text() })
                    .replace(Regex("\\s+"), " ")
                    .trim()
                    .ifBlank { query }
                add(ActressCandidate(name = label, profileUrl = fullUrl, avatarUrl = avatar))
            }
        }
    }

    private fun JSONObject.firstNonBlank(vararg keys: String): String {
        for (k in keys) {
            val v = optString(k, "").trim()
            if (v.isNotEmpty() && v != "null") return v
        }
        return ""
    }
}
