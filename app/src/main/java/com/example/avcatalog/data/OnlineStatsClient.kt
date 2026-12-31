package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SearchTemplateConfig(
    val endpointTemplate: String = "$CUSTOM_DOMAIN_ORIGIN/search/{query}",
    val mirrorTemplates: List<String> = DEFAULT_MIRRORS,
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
) {
    companion object {
        const val CUSTOM_DOMAIN_ORIGIN = "https://av.xuchen520.vip"
        val DEFAULT_MIRRORS = listOf(
            "https://av.xuchen520.vip/search/{query}",
            "https://plain-shadow-1cd0.bican1314.workers.dev/search?q={query}",
            "https://cancer-c.github.io/CatalogApp/stats.json"
        )
    }
}

data class ActressCandidate(
    val name: String,
    val profileUrl: String = "",
    val avatarUrl: String = ""
)

data class SearchBundle(
    val actresses: List<ActressEntity> = emptyList(),
    val codes: List<VideoCodeEntity> = emptyList(),
    val errors: List<String> = emptyList()
)

class OnlineSearchClient(private val context: Context) {

    private val prefs = context.getSharedPreferences("online_search_prefs", Context.MODE_PRIVATE)
    private val cacheStore = mutableMapOf<String, List<ActressCandidate>>()

    private val primaryOrigin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
    private val backupEndpoints = listOf(
        "https://plain-shadow-1cd0.bican1314.workers.dev/search?q=",
        "https://cancer-c.github.io/CatalogApp/stats.json"
    )

    private val categoryAliases = mapOf(
        "中字" to listOf("字幕", "中字", "chinese"),
        "字幕" to listOf("字幕", "中字", "chinese"),
        "中文字幕" to listOf("字幕", "中字", "chinese"),
        "无码" to listOf("无码", "uncensored", "heyzo", "smbd", "smd", "cwp", "skyhd"),
        "步兵" to listOf("无码", "uncensored", "heyzo", "smbd", "smd"),
        "有码" to listOf("有码", "字幕", "vr"),
        "骑兵" to listOf("有码", "字幕", "vr"),
        "巨乳" to listOf("巨乳", "爆乳", "超乳"),
        "大奶" to listOf("巨乳", "爆乳", "超乳"),
        "爆乳" to listOf("巨乳", "爆乳", "超乳")
    )

    fun loadTemplate(): SearchTemplateConfig {
        val ep = prefs.getString("endpoint", null) ?: "$primaryOrigin/search/{query}"
        val mirrorsRaw = prefs.getString("mirrors", null)
        val mirrors = mirrorsRaw?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?.ifEmpty { SearchTemplateConfig.DEFAULT_MIRRORS }
            ?: SearchTemplateConfig.DEFAULT_MIRRORS
        val headers = prefs.getString("headers", "") ?: ""
        return SearchTemplateConfig(
            endpointTemplate = ep,
            mirrorTemplates = mirrors,
            headersJson = headers
        )
    }

    fun saveTemplate(cfg: SearchTemplateConfig) {
        prefs.edit()
            .putString("endpoint", cfg.endpointTemplate)
            .putString("mirrors", cfg.mirrorTemplates.joinToString("\n"))
            .putString("headers", cfg.headersJson)
            .apply()
    }

    fun getCachedCandidates(query: String): List<ActressCandidate> =
        cacheStore[query.trim().lowercase()].orEmpty()

    suspend fun searchActress(
        query: String,
        cfg: SearchTemplateConfig = loadTemplate()
    ): Result<List<ActressCandidate>> = runCatching {
        val bundle = searchAll(query)
        val list = buildList {
            bundle.actresses.forEach { a ->
                add(ActressCandidate(name = a.name, profileUrl = a.sourceSite, avatarUrl = a.avatarUrl))
            }
            bundle.codes.forEach { c ->
                add(
                    ActressCandidate(
                        name = "${c.code} ${c.title}".trim(),
                        profileUrl = c.detailUrl.ifBlank { c.sourceSite },
                        avatarUrl = c.coverUrl
                    )
                )
            }
        }
        if (list.isNotEmpty()) {
            cacheStore[query.trim().lowercase()] = list
        }
        list
    }

    suspend fun searchAll(query: String): SearchBundle = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext SearchBundle()

        val qLower = q.lowercase()
        val expandedTerms = buildSet {
            add(qLower)
            categoryAliases[q]?.forEach { add(it.lowercase()) }
            categoryAliases[qLower]?.forEach { add(it.lowercase()) }
        }
        val encoded = URLEncoder.encode(q, "UTF-8")
        val isCode = Regex("^[A-Za-z]{2,6}-?\\d{2,5}$").matches(q)
        val compactCode = q.uppercase().replace("-", "")

        val collectedCodes = linkedMapOf<String, VideoCodeEntity>()
        val collectedActresses = linkedMapOf<String, ActressEntity>()
        val errors = mutableListOf<String>()

        val primaryUrls = if (isCode) {
            listOf(
                "$primaryOrigin/$q",
                "$primaryOrigin/$compactCode",
                "$primaryOrigin/search/$encoded"
            )
        } else {
            listOf(
                "$primaryOrigin/search/$encoded",
                "$primaryOrigin/star/$encoded",
                "$primaryOrigin/uncensored/search/$encoded"
            )
        }

        for (url in primaryUrls) {
            val res = fetchText(url)
            res.fold(
                onSuccess = { body ->
                    parseHtmlFallback(body, q, url, collectedCodes, collectedActresses)
                },
                onFailure = { err ->
                    errors += "主源(${url.removePrefix("https://").take(32)}): ${err.message}"
                }
            )
            if (collectedCodes.isNotEmpty()) break
        }

        if (collectedCodes.isEmpty()) {
            for (base in backupEndpoints) {
                val target = if (base.endsWith("stats.json")) base else "$base$encoded"
                val res = fetchText(target)
                res.fold(
                    onSuccess = { body ->
                        val trimmed = body.trimStart()
                        if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                            parseJsonFallback(
                                raw = body,
                                terms = expandedTerms,
                                compactCode = compactCode,
                                outCodes = collectedCodes,
                                outActresses = collectedActresses
                            )
                        } else {
                            parseHtmlFallback(body, q, target, collectedCodes, collectedActresses)
                        }
                    },
                    onFailure = { err ->
                        errors += "备用(${base.removePrefix("https://").take(26)}): ${err.message}"
                    }
                )
                if (collectedCodes.isNotEmpty() || collectedActresses.isNotEmpty()) break
            }
        }

        SearchBundle(
            actresses = collectedActresses.values.toList(),
            codes = collectedCodes.values.toList(),
            errors = errors
        )
    }

    private fun parseJsonFallback(
        raw: String,
        terms: Set<String>,
        compactCode: String,
        outCodes: LinkedHashMap<String, VideoCodeEntity>,
        outActresses: LinkedHashMap<String, ActressEntity>
    ) {
        val root = runCatching { JSONObject(raw) }.getOrNull()
        val codeArr: JSONArray? = root?.optJSONArray("codes")
            ?: root?.optJSONArray("items")
            ?: runCatching { JSONArray(raw) }.getOrNull()

        if (codeArr != null) {
            for (i in 0 until codeArr.length()) {
                val obj = codeArr.optJSONObject(i) ?: continue
                val code = obj.optString("code").trim().uppercase()
                val title = obj.optString("title").trim()
                val actress = obj.optString("actressName").trim()
                val category = obj.optString("category").trim()
                val hay = "$code $title $actress $category".lowercase()
                val matched = terms.any { hay.contains(it) } ||
                    (compactCode.isNotEmpty() && code.replace("-", "").contains(compactCode))
                if (matched && code.isNotBlank()) {
                    outCodes[code] = VideoCodeEntity(
                        code = code,
                        title = title.ifBlank { code },
                        actressName = actress,
                        category = category,
                        coverUrl = obj.optString("coverUrl"),
                        detailUrl = obj.optString("detailUrl"),
                        sourceSite = obj.optString("sourceSite", "stats-fallback")
                    )
                }
            }
        }

        val actArr = root?.optJSONArray("actresses") ?: return
        for (i in 0 until actArr.length()) {
            val obj = actArr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            val tags = obj.optString("tags").trim()
            val notes = obj.optString("notes").trim()
            val hay = "$name $tags $notes".lowercase()
            if (name.isNotBlank() && terms.any { hay.contains(it) }) {
                outActresses[name] = ActressEntity(
                    id = obj.optLong("id", 0L),
                    name = name,
                    tags = tags,
                    notes = notes,
                    avatarUrl = obj.optString("avatarUrl"),
                    sourceSite = obj.optString("sourceSite", "stats-fallback"),
                    isAmateur = obj.optBoolean("isAmateur", false)
                )
            }
        }
    }

    private fun parseHtmlFallback(
        html: String,
        q: String,
        sourceUrl: String,
        outCodes: LinkedHashMap<String, VideoCodeEntity>,
        outActresses: LinkedHashMap<String, ActressEntity>
    ) {
        if (html.contains("404 Not Found", ignoreCase = true) && !html.contains("<title>", ignoreCase = true)) {
            return
        }
        val regex = Regex("\\b([A-Z]{2,6}-\\d{2,5})\\b")
        val matches = regex.findAll(html.uppercase())
            .map { it.groupValues[1] }
            .distinct()
            .take(30)
            .toList()

        for (code in matches) {
            outCodes.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    title = "$q · $code",
                    actressName = q,
                    category = "",
                    coverUrl = "",
                    detailUrl = sourceUrl,
                    sourceSite = sourceUrl
                )
            )
        }

        if (matches.isNotEmpty() && q.isNotBlank()) {
            outActresses.putIfAbsent(
                q,
                ActressEntity(
                    name = q,
                    tags = "",
                    notes = "检索自动收录",
                    avatarUrl = "",
                    sourceSite = sourceUrl,
                    isAmateur = false
                )
            )
        }
    }

    private fun fetchText(urlStr: String): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
            setRequestProperty("Accept", "application/json,text/html,*/*")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            text
        } finally {
            conn.disconnect()
        }
    }
}
