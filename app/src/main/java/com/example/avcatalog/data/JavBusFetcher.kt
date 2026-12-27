package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.util.concurrent.TimeUnit

data class FetchResult(
    val actressName: String,
    val codes: List<VideoCodeEntity>,
    val searchQueryPipe: String
)

object JavBusFetcher {
    private val codeRegex = Regex("""\b[A-Z]{2,6}-?\d{2,5}\b""")

    fun buildPipeQuery(codes: List<String>): String {
        val expanded = LinkedHashSet<String>()
        for (raw in codes) {
            val upper = raw.trim().uppercase()
            if (upper.isNotEmpty()) {
                expanded.add(upper)
                expanded.add(upper.replace("-", ""))
            }
        }
        return expanded.joinToString("|")
    }

    private fun guessCategory(code: String, title: String): String {
        val tags = mutableListOf<String>()
        tags.add(if (code.contains("-")) "有码" else "无码")
        val merged = "$code $title"
        for (kw in listOf("素人", "素颜", "巨乳", "美颜")) {
            if (merged.contains(kw)) tags.add(kw)
        }
        return tags.joinToString(",")
    }

    suspend fun fetchStarCodes(
        starUrl: String,
        actressName: String,
        cookie: String = "",
        maxPages: Int = 10
    ): FetchResult = withContext(Dispatchers.IO) {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()

        var nextUrl: String? = starUrl.trim()
        val collected = LinkedHashMap<String, VideoCodeEntity>()
        var pages = 0

        while (!nextUrl.isNullOrBlank() && pages < maxPages) {
            val cookieHeader = if (cookie.isBlank()) "existmag=all" else "existmag=all; $cookie"
            val request = Request.Builder()
                .url(nextUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                .header("Cookie", cookieHeader)
                .build()

            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("HTTP ${resp.code} 请求失败")
                }
                val html = resp.body?.string().orEmpty()
                val doc = Jsoup.parse(html, nextUrl)

                for (box in doc.select(".movie-box")) {
                    val dateTexts = box.select("date").map { it.text().trim().uppercase() }
                    val code = dateTexts.firstOrNull { codeRegex.containsMatchIn(it) } ?: continue
                    val title = box.selectFirst("img")?.attr("title")?.trim().orEmpty()
                    if (!collected.containsKey(code)) {
                        collected[code] = VideoCodeEntity(
                            code = code,
                            actressName = actressName.ifBlank { "未命名女优" },
                            category = guessCategory(code, title),
                            title = title,
                            sourceSite = starUrl
                        )
                    }
                }

                val href = doc.selectFirst("a#next")?.attr("abs:href").orEmpty()
                nextUrl = href.ifBlank { null }
            }
            pages++
        }

        val list = collected.values.toList()
        FetchResult(
            actressName = actressName.ifBlank { "未命名女优" },
            codes = list,
            searchQueryPipe = buildPipeQuery(list.map { it.code })
        )
    }
}