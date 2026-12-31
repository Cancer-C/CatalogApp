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
        const val CUSTOM_DOMAIN_ORIGIN = "https://av.xuchen520.vip"
        const val WORKER_FALLBACK_ORIGIN = "https://plain-shadow-1cd0.bican1314.workers.dev"

        const val DEFAULT_SEARCH_TEMPLATE = "$CUSTOM_DOMAIN_ORIGIN/search/{query}"
        val DEFAULT_MIRRORS = listOf(
            "$CUSTOM_DOMAIN_ORIGIN/search/{query}",
            "$CUSTOM_DOMAIN_ORIGIN/searchstar/{query}",
            "$CUSTOM_DOMAIN_ORIGIN/uncensored/search/{query}",
            "$WORKER_FALLBACK_ORIGIN/search/{query}"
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
            connectTimeout = 8_000
            readTimeout = 10_000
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
            connectTimeout = 8_000
            readTimeout = 10_000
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

    private val simpToTradMap = mapOf(
        '桥' to '橋', '泽' to '澤', '亚' to '亞', '纱' to '紗', '樱' to '櫻',
        '爱' to '愛', '梦' to '夢', '铃' to '鈴', '枫' to '楓', '优' to '優',
        '绫' to '綾', '丽' to '麗', '华' to '華', '结' to '結', '绘' to '繪',
        '凛' to '凜', '叶' to '葉', '实' to '實', '遥' to '遙', '苍' to '蒼',
        '兰' to '蘭', '莲' to '蓮', '阳' to '陽', '圣' to '聖', '东' to '東',
        '条' to '條', '长' to '長', '濑' to '瀨', '咏' to '詠', '绮' to '綺',
        '罗' to '羅', '凉' to '涼', '岛' to '島', '斋' to '齋', '宫' to '宮',
        '绪' to '緒', '穗' to '穗', '玲' to '玲', '雏' to '雛', '凪' to '凪',
        '滨' to '濱', '边' to '邊', '园' to '園', '咲' to '咲', '广' to '廣',
        '冈' to '岡', '川' to '川', '筱' to '篠', '篠' to '篠', '冢' to '塚',
        '户' to '戶', '桃' to '桃', '诗' to '詩', '织' to '織', '弥' to '彌',
        '鹤' to '鶴', '鸟' to '鳥', '马' to '馬', '龙' to '龍', '凤' to '鳳',
        '飞' to '飛', '云' to '雲', '风' to '風', '雪' to '雪', '晴' to '晴',
        '蓝' to '藍', '红' to '紅', '绿' to '綠', '黑' to '黑', '白' to '白',
        '浅' to '淺', '深' to '深', '高' to '高', '远' to '遠', '近' to '近',
        '新' to '新'
    )

    private fun toTraditionalVariants(query: String): List<String> {
        val converted = buildString {
            for (ch in query) append(simpToTradMap[ch] ?: ch)
        }
        return listOf(converted, query).distinct()
    }

    private fun sanitizeTemplate(tpl: String): String {
        return tpl.trim()
            .replace("&type=&parent=ce", "")
            .replace("&type=&parent=uc", "")
            .replace("https://www.javbus.com", SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
            .replace("http://www.javbus.com", SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
            .replace("https://javbus.com", SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
    }

    fun loadTemplate(): SearchTemplateConfig {
        val saved = sanitizeTemplate(prefs.getString("endpoint_template", "").orEmpty())
        val mirrorsRaw = prefs.getString("mirror_templates", "").orEmpty().trim()
        val mirrors = if (mirrorsRaw.isBlank()) {
            SearchTemplateConfig.DEFAULT_MIRRORS
        } else {
            mirrorsRaw.lines().map { sanitizeTemplate(it) }.filter { it.isNotEmpty() }.distinct()
        }
        return SearchTemplateConfig(
            endpointTemplate = saved.ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE },
            mirrorTemplates = mirrors.ifEmpty { SearchTemplateConfig.DEFAULT_MIRRORS },
            headersJson = prefs.getString("headers_json", "").orEmpty(),
            titleKey = prefs.getString("title_key", "title").orEmpty().ifBlank { "title" },
            urlKey = prefs.getString("url_key", "url").orEmpty().ifBlank { "url" },
            avatarKey = prefs.getString("avatar_key", "avatar").orEmpty().ifBlank { "avatar" }
        )
    }

    fun saveTemplate(config: SearchTemplateConfig) {
        val normalized = sanitizeTemplate(config.endpointTemplate).ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE }
        val cleanMirrors = config.mirrorTemplates.map { sanitizeTemplate(it) }.filter { it.isNotEmpty() }.distinct()
        prefs.edit()
            .putString("endpoint_template", normalized)
            .putString("mirror_templates", cleanMirrors.joinToString("\n"))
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

    suspend fun quickSearchAndFetch(
        query: String,
        config: SearchTemplateConfig = loadTemplate()
    ): Result<FetchResult> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmed = query.trim()
            require(trimmed.isNotEmpty()) { "请输入女优或番号" }

            val templates = buildList {
                val primary = sanitizeTemplate(config.endpointTemplate)
                if (primary.isNotBlank()) add(primary)
                addAll(config.mirrorTemplates.map { sanitizeTemplate(it) })
                addAll(SearchTemplateConfig.DEFAULT_MIRRORS)
            }.distinct().filter { it.contains("{query}") }

            val variants = toTraditionalVariants(trimmed)
            val cookie = extractCookieFromHeaders(config.headersJson)
            val errors = mutableListOf<String>()
            val merged = linkedMapOf<String, VideoCodeEntity>()

            for (variant in variants) {
                if (merged.isNotEmpty()) break
                val encoded = URLEncoder.encode(variant, "UTF-8")
                coroutineScope {
                    val jobs = templates.map { tpl ->
                        async {
                            val targetUrl = tpl.replace("{query}", encoded)
                            tpl to runCatching {
                                val html = JavBusFetcher.fetchHtml(targetUrl, cookie, connectMs = 8_000, readMs = 12_000)
                                checkRateLimited(html)
                                val directMovies = JavBusFetcher.parseMoviesFromHtml(html, targetUrl, trimmed)
                                if (directMovies.isNotEmpty()) {
                                    directMovies
                                } else {
                                    val starUrl = JavBusFetcher.extractFirstStarUrl(html, targetUrl)
                                    if (starUrl.isNotBlank()) {
                                        val starHtml = JavBusFetcher.fetchHtml(starUrl, cookie, connectMs = 8_000, readMs = 12_000)
                                        checkRateLimited(starHtml)
                                        JavBusFetcher.parseMoviesFromHtml(starHtml, starUrl, trimmed)
                                    } else {
                                        emptyList()
                                    }
                                }
                            }
                        }
                    }
                    val results = withTimeoutOrNull(18_000) { jobs.awaitAll() }.orEmpty()
                    jobs.forEach { if (it.isActive) it.cancel() }

                    for ((tpl, res) in results) {
                        res.onSuccess { list ->
                            list.forEach { item ->
                                if (!merged.containsKey(item.code)) {
                                    merged[item.code] = item
                                }
                            }
                        }.onFailure { err ->
                            errors += "${URL(tplHostSafe(tpl)).host}: ${err.message}"
                        }
                    }
                }
            }

            if (merged.isEmpty()) {
                val reason = errors.distinct().take(2).joinToString(" | ").ifBlank { "未匹配到记录，可尝试输入繁体/日文名或番号" }
                error("未抓到「$trimmed」的相关番号（$reason）")
            }

            val codeList = merged.values.toList()
            val pipeQuery = codeList
                .flatMap { listOf(it.code, it.code.replace("-", "")) }
                .distinct()
                .joinToString("|")

            FetchResult(
                actressName = trimmed,
                codes = codeList,
                searchQueryPipe = pipeQuery
            )
        }
    }

    suspend fun searchActress(
        query: String,
        config: SearchTemplateConfig = loadTemplate()
    ): Result<List<ActressCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedQuery = query.trim()
            require(trimmedQuery.isNotEmpty()) { "请输入检索词" }

            val templates = buildList {
                val primary = sanitizeTemplate(config.endpointTemplate)
                if (primary.isNotBlank()) add(primary)
                addAll(config.mirrorTemplates.map { sanitizeTemplate(it) })
            }.distinct().filter { it.contains("{query}") }

            require(templates.isNotEmpty()) { "搜索地址必须包含 {query} 占位符" }

            val searchWord = toTraditionalVariants(trimmedQuery).first()
            val encoded = URLEncoder.encode(searchWord, "UTF-8")
            val errors = mutableListOf<String>()

            val winner = coroutineScope {
                val jobs = templates.map { tpl ->
                    async {
                        val targetUrl = tpl.replace("{query}", encoded)
                        tpl to runCatching { requestCandidates(targetUrl, searchWord, config) }
                    }
                }
                val results = withTimeoutOrNull(14_000) { jobs.awaitAll() }.orEmpty()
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
                    error(errors.distinct().take(2).joinToString(" | ").ifBlank { "检索超时，请检查节点或镜像源" })
                }
            }
        }
    }

    private fun checkRateLimited(body: String) {
        if (body.contains("error code: 1015", ignoreCase = true) ||
            body.contains("Rate limited (1015)", ignoreCase = true)
        ) {
            error("上游限流 (1015)，请稍后再试或确认 VPN 节点")
        }
    }

    private fun extractCookieFromHeaders(headersJson: String): String {
        if (headersJson.isBlank()) return ""
        return runCatching {
            val obj = JSONObject(headersJson)
            obj.optString("Cookie", obj.optString("cookie", ""))
        }.getOrDefault("")
    }

    private fun tplHostSafe(tpl: String): String =
        tpl.replace("{query}", "test").let { if (it.startsWith("http")) it else "https://$it" }

    private fun requestCandidates(
        targetUrl: String,
        query: String,
        config: SearchTemplateConfig
    ): List<ActressCandidate> {
        val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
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
        if (code == 429) error("上游限流 (429)，请稍后再试或确认 VPN 节点")
        require(code in 200..299) { "HTTP $code" }
        checkRateLimited(body)

        val trimmed = body.trim()
        return if (contentType.contains("json") || trimmed.startsWith("{") || trimmed.startsWith("[")) {
            parseJsonCandidates(trimmed, config)
        } else {
            parseHtmlCandidates(body, targetUrl, query)
        }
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
                val avatarRaw = item.firstNonBlank(config.avatarKey, "avatar", "coverUrl", "cover", "image")
                val avatar = if (avatarRaw.isNotBlank() && !avatarRaw.endsWith(".svg")) {
                    JavBusFetcher.proxifyCoverUrl(avatarRaw, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
                } else {
                    ""
                }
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
            for (a in doc.select("a[href*=/star/], a[href*=/actors/], a[href*=/v/], a[href*=/movie/]")) {
                val fullUrl = a.absUrl("href").trim()
                if (fullUrl.isBlank() || fullUrl == sourceUrl || !seen.add(fullUrl)) continue
                val img = a.selectFirst("img") ?: a.parent()?.selectFirst("img")
                val rawAvatar = img?.absUrl("data-src").orEmpty().ifBlank { img?.absUrl("src").orEmpty() }
                val avatar = if (rawAvatar.isNotBlank() && !rawAvatar.endsWith(".svg")) {
                    JavBusFetcher.proxifyCoverUrl(rawAvatar, sourceUrl)
                } else {
                    ""
                }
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
