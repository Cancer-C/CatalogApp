package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.InetAddress
import java.net.URL

data class FetchResult(
    val actressName: String,
    val codes: List<VideoCodeEntity>,
    val searchQueryPipe: String
)

object JavBusFetcher {
    private val codeRegex = Regex("""\b[A-Z]{2,6}-?\d{2,5}\b""", RegexOption.IGNORE_CASE)

    private fun preferIpv4Url(urlObj: URL): URL {
        val addresses: Array<InetAddress> = runCatching { InetAddress.getAllByName(urlObj.host) }
            .getOrDefault(emptyArray())
        val v4 = addresses.firstOrNull { it is Inet4Address }?.hostAddress ?: return urlObj
        val portPart = if (urlObj.port != -1) ":${urlObj.port}" else ""
        val queryPart = urlObj.query?.let { "?$it" }.orEmpty()
        return URL("${urlObj.protocol}://$v4$portPart${urlObj.encodedPath}$queryPart")
    }

    suspend fun fetchStarCodes(
        url: String,
        actressName: String,
        cookie: String
    ): FetchResult = withContext(Dispatchers.IO) {
        val targetUrl = url.trim()
        require(targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
            "请输入有效的 http/https 链接"
        }

        val urlObj = URL(targetUrl)
        val ipv4Url = preferIpv4Url(urlObj)
        val conn = (ipv4Url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6_000
            readTimeout = 8_000
            instanceFollowRedirects = true
            setRequestProperty("Host", urlObj.host)
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            if (cookie.isNotBlank()) {
                setRequestProperty("Cookie", cookie.trim())
            }
        }

        val code = conn.responseCode
        val html = (if (code in 200..299) conn.inputStream else conn.errorStream)
            ?.bufferedReader()
            ?.use { it.readText() }
            .orEmpty()
        conn.disconnect()

        require(code in 200..299) { "抓取返回 HTTP $code" }

        val doc = Jsoup.parse(html, targetUrl)
        val resolvedActress = actressName.trim().ifBlank {
            doc.selectFirst("h3, h1, .star-name, .avatar-box .photo-info span")
                ?.text()
                ?.trim()
                .orEmpty()
                .ifBlank { "未知女优" }
        }

        val items = linkedMapOf<String, VideoCodeEntity>()
        val boxes = doc.select("a.movie-box, .item, .movie-item, a[href*=/v/], a[href*=/movie/]")

        for (el in boxes) {
            val linkEl = if (el.tagName().equals("a", ignoreCase = true)) el else el.selectFirst("a[href]")
            val detailUrl = linkEl?.absUrl("href").orEmpty().trim()
            val img = el.selectFirst("img")
            val coverUrl = (img?.absUrl("src").orEmpty().ifBlank { img?.absUrl("data-src").orEmpty() }).trim()
            val rawText = listOfNotNull(
                el.selectFirst("date")?.text(),
                img?.attr("alt"),
                el.text()
            ).joinToString(" ")

            val matchedCode = codeRegex.find(rawText)?.value?.uppercase() ?: continue
            val normalizedCode = if (!matchedCode.contains("-") && matchedCode.length >= 4) {
                val letters = matchedCode.takeWhile { it.isLetter() }
                val digits = matchedCode.dropWhile { it.isLetter() }
                "$letters-$digits"
            } else {
                matchedCode
            }

            val title = img?.attr("alt")?.trim().orEmpty().ifBlank {
                el.selectFirst(".photo-info span, .title")?.text()?.trim().orEmpty()
            }

            if (!items.containsKey(normalizedCode)) {
                items[normalizedCode] = VideoCodeEntity(
                    code = normalizedCode,
                    actressName = resolvedActress,
                    category = "",
                    title = title,
                    coverUrl = coverUrl,
                    detailUrl = detailUrl,
                    sourceSite = targetUrl
                )
            }
        }

        require(items.isNotEmpty()) { "未从页面解析出番号（可能触发反爬或需填写 Cookie）" }

        val codeList = items.values.toList()
        val pipeQuery = codeList
            .flatMap { listOf(it.code, it.code.replace("-", "")) }
            .distinct()
            .joinToString("|")

        FetchResult(
            actressName = resolvedActress,
            codes = codeList,
            searchQueryPipe = pipeQuery
        )
    }
}
