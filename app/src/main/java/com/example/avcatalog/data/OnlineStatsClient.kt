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
    val endpointTemplate: String = "",
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
)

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

    fun loadTemplate(): SearchTemplateConfig = SearchTemplateConfig(
        endpointTemplate = prefs.getString("endpoint_template", "").orEmpty(),
        headersJson = prefs.getString("headers_json", "").orEmpty(),
        titleKey = prefs.getString("title_key", "title").orEmpty().ifBlank { "title" },
        urlKey = prefs.getString("url_key", "url").orEmpty().ifBlank { "url" },
        avatarKey = prefs.getString("avatar_key", "avatar").orEmpty().ifBlank { "avatar" }
    )

    fun saveTemplate(config: SearchTemplateConfig) {
        prefs.edit()
            .putString("endpoint_template", config.endpointTemplate.trim())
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
            require(config.endpointTemplate.contains("{query}")) { "搜索模板必须包含 {query} 占位符" }

            val encoded = URLEncoder.encode(trimmedQuery, "UTF-8")
            val targetUrl = config.endpointTemplate.replace("{query}", encoded)

            val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/json")
                applyCustomHeaders(config.headersJson)
            }

            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            conn.disconnect()

            require(code in 200..299) { "搜索接口返回 HTTP $code" }
            parseCandidates(body, config)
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

    private fun parseCandidates(raw: String, config: SearchTemplateConfig): List<ActressCandidate> {
        val trimmed = raw.trim()
        val array: JSONArray = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            val root = JSONObject(trimmed)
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

    private fun JSONObject.firstNonBlank(vararg keys: String): String {
        for (key in keys) {
            val value = optString(key, "").trim()
            if (value.isNotEmpty() && value != "null") return value
        }
        return ""
    }
}
