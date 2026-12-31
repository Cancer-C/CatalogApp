package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class FetchResult(
    val actressName: String,
    val codes: List<VideoCodeEntity>,
    val searchQueryPipe: String
)

data class ParsedStar(
    val name: String,
    val starUrl: String,
    val avatarUrl: String
)

object JavBusFetcher {
    private val codeRegex = Regex("""\b[A-Z]{2,6}-?\d{2,5}\b""", RegexOption.IGNORE_CASE)

    // Common HTML/CSS/protocol tokens that accidentally match [A-Z]{2,6}-\d{2,5}
    private val noiseCodePrefixes = setOf(
        "XS", "SM", "MD", "LG", "XL", "XXL", "COL", "ROW", "BTN", "NAV", "TAB", "BOX",
        "IMG", "SVG", "PNG", "JPG", "GIF", "CSS", "UTF", "ISO", "SHA", "MD5", "RGB",
        "HSL", "URL", "URI", "API", "APP", "WEB", "NET", "COM", "ORG", "HTTP", "HTML",
        "FONT", "LINE", "TEXT", "FLEX", "GRID", "AUTO", "NONE", "LEFT", "SIZE", "BASE",
        "ICON", "MENU", "ITEM", "LIST", "PAGE", "CARD", "FORM", "ARIA", "DATA", "META",
        "HEAD", "BODY", "MAIN", "FOOT", "WRAP", "INNER", "OUTER", "MODAL", "ALERT",
        "BADGE", "LABEL", "INPUT", "GROUP", "PANEL", "TABLE", "TITLE", "THUMB", "PHOTO",
        "COVER", "VIDEO", "MOVIE", "STAR", "ACTOR", "BLOCK", "WIDTH", "HEIGHT", "MARGIN",
        "PADDING", "BORDER", "RADIUS", "SHADOW", "COLOR", "WHITE", "BLACK", "ROUND",
        "SMALL", "LARGE", "FIRST", "LAST", "NEXT", "PREV", "PULL", "PUSH", "OFFSET"
    )

    fun isLikelyJavCode(code: String): Boolean {
        val up = code.trim().uppercase()
        val dashIdx = up.indexOf('-')
        val prefix = if (dashIdx > 0) up.substring(0, dashIdx) else up.takeWhile { it.isLetter() }
        val digits = if (dashIdx > 0) up.substring(dashIdx + 1) else up.dropWhile { it.isLetter() }
        if (prefix.length !in 2..6 || digits.length !in 2..5) return false
        if (!digits.all { it.isDigit() }) return false
        if (prefix in noiseCodePrefixes) return false
        return true
    }

    private val proxyHosts = setOf(
        "av.xuchen520.vip",
        "plain-shadow-1cd0.bican1314.workers.dev"
    )

    private fun originOf(rawUrl: String): String {
        return runCatching {
            val u = URL(rawUrl.trim())
            val portPart = if (u.port in 1..65535) ":${u.port}" else ""
            "${u.protocol}://${u.host}$portPart"
        }.getOrDefault(SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
    }

    private fun checkRateLimitBody(body: String) {
        if (body.contains("error code: 1015", ignoreCase = true) ||
            body.contains("Rate limited (1015)", ignoreCase = true)
        ) {
            error("上游限流 (1015)，请稍后再试或切换 VPN 节点")
        }
    }

    fun proxifyCoverUrl(coverUrl: String, baseUrl: String): String {
        if (coverUrl.isBlank()) return ""
        val parsed = runCatching { URL(coverUrl) }.getOrNull() ?: return coverUrl
        if (parsed.path == "/img" && proxyHosts.contains(parsed.host.lowercase())) {
            return coverUrl
        }
        val baseParsed = runCatching { URL(baseUrl) }.getOrNull()
        val proxyOrigin = if (baseParsed != null && proxyHosts.contains(baseParsed.host.lowercase())) {
            originOf(baseUrl)
        } else {
            SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
        }
        return "$proxyOrigin/img?u=${URLEncoder.encode(coverUrl, "UTF-8")}"
    }

    /**
     * Normalizes localized JavBus star URLs (e.g. `/en/star/xyz` or `/ja/star/xyz`) to canonical `/star/xyz`
     * while preserving `/uncensored/star/xyz`.
     */
    fun toCanonicalStarUrl(starUrl: String): String {
        val trimmed = starUrl.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed
            .replace(Regex("""/(?:en|ja|ko)/uncensored/star/""", RegexOption.IGNORE_CASE), "/uncensored/star/")
            .replace(Regex("""/(?:en|ja|ko)/star/""", RegexOption.IGNORE_CASE), "/star/")
    }

    fun fetchHtml(url: String, cookie: String = "", connectMs: Int = 8_000, readMs: Int = 12_000): String {
        val targetUrl = url.trim()
        require(targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
            "请输入有效的 http/https 链接"
        }
        val referer = originOf(targetUrl) + "/"
        val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectMs
            readTimeout = readMs
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,ja;q=0.8,en;q=0.7")
            setRequestProperty("Referer", referer)
            setRequestProperty("Sec-Fetch-Dest", "document")
            setRequestProperty("Sec-Fetch-Mode", "navigate")
            setRequestProperty("Sec-Fetch-Site", "same-origin")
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
        if (code == 429) error("上游限流 (429)，请稍后再试或切换 VPN 节点")
        require(code in 200..299) { "HTTP $code" }
        checkRateLimitBody(html)
        return html
    }

    fun extractCanonicalActressName(html: String, baseUrl: String): String {
        val doc = Jsoup.parse(html, baseUrl)
        val raw = listOf(
            doc.selectFirst(".avatar-box .photo-info span.pb10")?.text().orEmpty(),
            doc.selectFirst(".avatar-box .photo-info span")?.text().orEmpty(),
            doc.selectFirst(".star-name")?.text().orEmpty(),
            doc.selectFirst("h3")?.text().orEmpty()
        ).firstOrNull { it.isNotBlank() }.orEmpty().trim()
        if (raw.isNotBlank()) {
            return raw.substringBefore(" - ").substringBefore("（").trim()
        }
        val pageTitle = doc.title().trim()
        if (pageTitle.isNotBlank()) {
            val cleaned = pageTitle
                .substringBefore(" - JavBus")
                .substringBefore(" - 影片")
                .substringBefore(" - 女優")
                .substringBefore(" - Actress")
                .substringBefore(" | ")
                .trim()
            if (cleaned.isNotBlank() && !cleaned.contains("JavBus", ignoreCase = true) && cleaned.length <= 30) {
                return cleaned
            }
        }
        return ""
    }

    fun parseStarsFromHtml(html: String, baseUrl: String): List<ParsedStar> {
        checkRateLimitBody(html)
        val doc = Jsoup.parse(html, baseUrl)
        val seen = LinkedHashSet<String>()
        val results = mutableListOf<ParsedStar>()

        val anchors = doc.select("a.avatar-box[href*=/star/], a[href*=/star/], a[href*=/actors/]")
        for (a in anchors) {
            val rawUrl = a.absUrl("href").trim()
            if (rawUrl.isBlank() || !rawUrl.startsWith("http")) continue
            val canonicalUrl = toCanonicalStarUrl(rawUrl)
            if (!seen.add(canonicalUrl)) continue

            val img = a.selectFirst("img")
            val rawAvatar = listOf(
                img?.absUrl("data-src").orEmpty(),
                img?.absUrl("data-original").orEmpty(),
                img?.absUrl("src").orEmpty()
            ).firstOrNull { it.startsWith("http") && !it.endsWith(".svg") }.orEmpty().trim()
            val avatarUrl = proxifyCoverUrl(rawAvatar, baseUrl)

            val name = listOf(
                a.selectFirst(".photo-info span")?.text().orEmpty(),
                img?.attr("title").orEmpty(),
                img?.attr("alt").orEmpty(),
                a.attr("title"),
                a.text()
            ).firstOrNull { it.isNotBlank() }.orEmpty().replace(Regex("\\s+"), " ").trim()

            results += ParsedStar(
                name = name,
                starUrl = canonicalUrl,
                avatarUrl = avatarUrl
            )
        }
        return results
    }

    fun parseMoviesFromHtml(html: String, baseUrl: String, fallbackActress: String): List<VideoCodeEntity> {
        checkRateLimitBody(html)
        val doc = Jsoup.parse(html, baseUrl)
        val resolvedActress = fallbackActress.trim().ifBlank {
            extractCanonicalActressName(html, baseUrl).ifBlank { "未知女优" }
        }

        val items = linkedMapOf<String, VideoCodeEntity>()
        val boxes = doc.select("a.movie-box, .movie-list .item, .grid-item, .movie-item, a[href*=/v/], a[href*=/movie/]")

        for (el in boxes) {
            val linkEl = if (el.tagName().equals("a", ignoreCase = true)) el else el.selectFirst("a[href]")
            val detailUrl = linkEl?.absUrl("href").orEmpty().trim()
            val img = el.selectFirst("img")
            val rawCoverUrl = listOf(
                img?.absUrl("data-src").orEmpty(),
                img?.absUrl("data-original").orEmpty(),
                img?.absUrl("src").orEmpty()
            ).firstOrNull { it.startsWith("http") && !it.endsWith(".svg") }.orEmpty().trim()
            val coverUrl = proxifyCoverUrl(rawCoverUrl, baseUrl)

            val rawText = listOfNotNull(
                el.selectFirst("date")?.text(),
                el.selectFirst(".video-title strong, .uid")?.text(),
                img?.attr("alt"),
                el.text()
            ).joinToString(" ")

            val matchedCode = codeRegex.findAll(rawText)
                .map { it.value.uppercase() }
                .firstOrNull { isLikelyJavCode(it) }
                ?: continue
            val normalizedCode = if (!matchedCode.contains("-") && matchedCode.length >= 4) {
                val letters = matchedCode.takeWhile { it.isLetter() }
                val digits = matchedCode.dropWhile { it.isLetter() }
                "$letters-$digits"
            } else {
                matchedCode
            }

            val title = listOf(
                el.selectFirst(".video-title")?.text().orEmpty(),
                img?.attr("alt").orEmpty(),
                el.selectFirst(".photo-info span, .title")?.text().orEmpty()
            ).firstOrNull { it.isNotBlank() }.orEmpty().replace(Regex("\\s+"), " ").trim()

            if (!items.containsKey(normalizedCode)) {
                items[normalizedCode] = VideoCodeEntity(
                    code = normalizedCode,
                    actressName = resolvedActress,
                    category = "",
                    title = title,
                    coverUrl = coverUrl,
                    detailUrl = detailUrl,
                    sourceSite = baseUrl
                )
            }
        }
        return items.values.toList()
    }

    fun extractFirstStarUrl(html: String, baseUrl: String): String {
        return parseStarsFromHtml(html, baseUrl).firstOrNull()?.starUrl.orEmpty()
    }

    suspend fun fetchStarCodes(
        url: String,
        actressName: String,
        cookie: String
    ): FetchResult = withContext(Dispatchers.IO) {
        val html = fetchHtml(url, cookie)
        val codeList = parseMoviesFromHtml(html, url.trim(), actressName)
        require(codeList.isNotEmpty()) { "未从页面解析出番号（可能触发反爬或需填写 Cookie）" }

        val resolvedName = codeList.firstOrNull()?.actressName.orEmpty().ifBlank { actressName.ifBlank { "未知女优" } }
        val pipeQuery = codeList
            .flatMap { listOf(it.code, it.code.replace("-", "")) }
            .distinct()
            .joinToString("|")

        FetchResult(
            actressName = resolvedName,
            codes = codeList,
            searchQueryPipe = pipeQuery
        )
    }
}
