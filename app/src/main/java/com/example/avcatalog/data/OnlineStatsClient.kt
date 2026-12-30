package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.regex.Pattern

data class SearchTemplateConfig(
    val endpointTemplate: String = DEFAULT_SEARCH_TEMPLATE,
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
) {
    companion object {
        const val DEFAULT_SEARCH_TEMPLATE = "https://www.javbus.com/search/{query}"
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

object OnlineStatsClient {
    suspend fun fetchStats(url: String): StatsPayload = withContext(Dispatchers.IO) {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10_000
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
        val actArr = root.optJSONArray("actresses")
        if (actArr != null) {
            for (i in 0 until actArr.length()) {
                val obj = actArr.optJSONObject(i) ?: continue
                val name = obj.optString("name", "").trim()
                if (name.isEmpty()) continue
                actresses += ActressEntity(
                    name = name,
                    isAmateur = obj.optBoolean("isAmateur", false),
                    tags = obj.optString("tags", ""),
                    sourceSite = obj.optString("sourceSite", url),
                    notes = obj.optString("notes", "")
                )
            }
        }

        val codes = mutableListOf<VideoCodeEntity>()
        val codeArr = root.optJSONArray("codes")
        if (codeArr != null) {
            for (i in 0 until codeArr.length()) {
                val obj = codeArr.optJSONObject(i) ?: continue
                val codeStr = obj.optString("code", "").trim()
                if (codeStr.isEmpty()) continue
                codes += VideoCodeEntity(
                    code = codeStr,
                    actressName = obj.optString("actressName", ""),
                    category = obj.optString("category", ""),
                    title = obj.optString("title", ""),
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
}

class OnlineSearchClient(private val context: Context) {

    private val prefs = context.getSharedPreferences("search_template_prefs", Context.MODE_PRIVATE)

    fun loadTemplate(): SearchTemplateConfig {
        val saved = prefs.getString("endpoint_template", "").orEmpty().trim()
        return SearchTemplateConfig(
            endpointTemplate = saved.ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE },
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
            .putString("headers_json", config.headersJson.trim())
            .putString("title_key", config.titleKey.trim().ifBlank { "title" })
            .putString("url_key", config.urlKey.trim().ifBlank { "url" })
            .putString("avatar_key", config.avatarKey.trim().ifBlank { "avatar" })
            .apply()
    }

    suspend fun searchActress(
        query: String,
        config: SearchTemplateConfig = loadTemplate()
    ): Result<List<ActressCandidate>> = withContext(Dispatchers.IO) {
        runCatching {
            val trimmedQuery = query.trim()
            require(trimmedQuery.isNotEmpty()) { "请输入女优名字" }

            val template = config.endpointTemplate.trim().ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE }
            require(template.contains("{query}")) { "搜索地址必须包含 {query} 占位符" }

            val encoded = URLEncoder.encode(trimmedQuery, "UTF-8")
            val targetUrl = template.replace("{query}", encoded)

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 12_000
                readTimeout = 12_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")
                setRequestProperty("Accept", "application/json, text/html;q=0.9, */*;q=0.8")
                applyCustomHeaders(config.headersJson)
            }

            val code = conn.responseCode
            val contentType = conn.contentType.orEmpty().lowercase()
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            conn.disconnect()

            require(code in 200..299) { "联网搜索返回 HTTP $code" }

            val trimmedBody = body.trim()
            if (contentType.contains("json") || trimmedBody.startsWith("{") || trimmedBody.startsWith("[")) {
                parseJsonCandidates(trimmedBody, config)
            } else {
                parseHtmlStarCandidates(body, targetUrl, trimmedQuery)
            }
        }
    }

    private fun HttpURLConnection.applyCustomHeaders(headersJson: String) {
        if (headersJson.isBlank()) return
        val obj = JSONObject(headersJson)
        val keys = obj.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            setRequestProperty(k, obj.optString(k))
        }
    }

    private fun parseJsonCandidates(raw: String, config: SearchTemplateConfig): List<ActressCandidate> {
        val array: JSONArray = if (raw.startsWith("[")) {
            JSONArray(raw)
        } else {
            val root = JSONObject(raw)
            when {
                root.has("results") && root.opt("results") is JSONArray -> root.getJSONArray("results")
                root.has("items") && root.opt("items") is JSONArray -> root.getJSONArray("items")
                root.has("data") && root.opt("data") is JSONArray -> root.getJSONArray("data")
                else -> JSONArray()
            }
        }

        val seenUrls = linkedSetOf<String>()
        val result = mutableListOf<ActressCandidate>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val name = item.firstNonBlank(config.titleKey, "name", "title", "actress")
            val url = item.firstNonBlank(config.urlKey, "url", "profileUrl", "link", "href")
            val avatar = item.firstNonBlank(config.avatarKey, "avatar", "cover", "image")
            if (name.isBlank() && url.isBlank()) continue
            if (url.isNotBlank() && !seenUrls.add(url)) continue
            result += ActressCandidate(name = name.ifBlank { url }, profileUrl = url, avatarUrl = avatar)
        }
        return result
    }

    private fun parseHtmlStarCandidates(
        html: String,
        sourceUrl: String,
        query: String
    ): List<ActressCandidate> {
        val parsed = URL(sourceUrl)
        val origin = "${parsed.protocol}://${parsed.host}"
        val seen = linkedSetOf<String>()
        val list = mutableListOf<ActressCandidate>()

        // 提取常见的女优主页链接（如 /star/xxxx）
        val starPattern = Pattern.compile(
            """href=["'](https?://[^"']*/star/[^"'#?]+|/star/[^"'#?]+)["'][^>]*>([^<]*)""",
            Pattern.CASE_INSENSITIVE
        )
        val matcher = starPattern.matcher(html)
        while (matcher.find()) {
            val rawHref = matcher.group(1)?.trim().orEmpty()
            val fullUrl = if (rawHref.startsWith("http")) rawHref else "$origin$rawHref"
            val label = matcher.group(2)?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            if (seen.add(fullUrl)) {
                list += ActressCandidate(
                    name = label.ifBlank { query },
                    profileUrl = fullUrl
                )
            }
        }

        // 如果没匹配到单独的 /star/ 链接，但页面本身能打开，就把当前搜索结果页作为候选供回填抓取
        if (list.isEmpty()) {
            list += ActressCandidate(
                name = "$query（搜索结果页）",
                profileUrl = sourceUrl
            )
        }
        return list
    }

    private fun JSONObject.firstNonBlank(vararg keys: String): String {
        for (key in keys) {
            val value = optString(key, "").trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return ""
    }
}
