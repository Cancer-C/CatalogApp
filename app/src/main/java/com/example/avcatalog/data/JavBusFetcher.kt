package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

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

data class MoviePreviewImage(
    val fullUrl: String,
    val thumbUrl: String = fullUrl,
    val isCover: Boolean = false
)

data class MoviePreviewGallery(
    val hdCoverUrl: String = "",
    val screenshots: List<MoviePreviewImage> = emptyList(),
    val detailUrl: String = "",
    val releaseDate: String = "",
    val duration: String = ""
)

object JavBusFetcher {
    private val codeRegex = Regex("""\b[A-Z]{2,6}-?\d{2,5}\b""", RegexOption.IGNORE_CASE)
    private val releaseDateRegex = Regex("""\b((?:19|20)\d{2})[-/.](0?[1-9]|1[0-2])[-/.](0?[1-9]|[12]\d|3[01])\b""")
    private val durationRegex = Regex("""(\d{2,4})\s*(?:分鐘|分钟|分|min(?:s|utes?)?)""", RegexOption.IGNORE_CASE)

    fun extractReleaseDate(text: String): String {
        val m = releaseDateRegex.find(text) ?: return ""
        val year = m.groupValues[1]
        val month = m.groupValues[2].padStart(2, '0')
        val day = m.groupValues[3].padStart(2, '0')
        return "$year-$month-$day"
    }

    fun stripTrailingMeta(title: String, code: String): String {
        var cleaned = title.trim()
        if (cleaned.isEmpty()) return ""
        // Strip trailing "CODE / YYYY-MM-DD" or "/ YYYY-MM-DD" so date isn't duplicated when shown in its own badge
        cleaned = cleaned.replace(
            Regex("""(?:\s*${Regex.escape(code.trim())})?\s*/\s*(?:19|20)\d{2}[-/.]\d{1,2}[-/.]\d{1,2}\s*$""", RegexOption.IGNORE_CASE),
            ""
        ).trim()
        return cleaned.ifBlank { title.trim() }
    }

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

    private val actressBadgeSuffixRegex = Regex(
        """(?:\s+(?:有碼|無碼|有码|无码|歐美|欧美|高清|字幕|單體|单体|HD|SUB))+$""",
        RegexOption.IGNORE_CASE
    )

    fun cleanActressName(raw: String): String {
        val collapsed = raw.replace(Regex("\\s+"), " ").trim()
        if (collapsed.isEmpty()) return ""
        return collapsed.replace(actressBadgeSuffixRegex, "").trim()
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
            return cleanActressName(raw.substringBefore(" - ").substringBefore("（"))
        }
        val pageTitle = doc.title().trim()
        if (pageTitle.isNotBlank()) {
            val cleaned = cleanActressName(
                pageTitle
                    .substringBefore(" - JavBus")
                    .substringBefore(" - 影片")
                    .substringBefore(" - 女優")
                    .substringBefore(" - Actress")
                    .substringBefore(" | ")
            )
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
                img?.attr("title").orEmpty(),
                img?.attr("alt").orEmpty(),
                a.selectFirst(".photo-info span")?.text().orEmpty(),
                a.attr("title"),
                a.text()
            ).map { cleanActressName(it) }.firstOrNull { it.isNotBlank() }.orEmpty()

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

            val rawTitle = listOf(
                el.selectFirst(".video-title")?.text().orEmpty(),
                el.selectFirst(".photo-info span, .title")?.text().orEmpty(),
                img?.attr("alt").orEmpty()
            ).firstOrNull { it.isNotBlank() }.orEmpty().replace(Regex("\\s+"), " ").trim()

            val cardDate = listOf(
                el.select("date").joinToString(" ") { it.text() },
                el.selectFirst(".meta")?.text().orEmpty(),
                el.text()
            ).map { extractReleaseDate(it) }.firstOrNull { it.isNotBlank() }.orEmpty()

            val title = when {
                cardDate.isBlank() || extractReleaseDate(rawTitle).isNotBlank() -> rawTitle
                rawTitle.isBlank() -> "$normalizedCode / $cardDate"
                rawTitle.contains(normalizedCode, ignoreCase = true) -> "$rawTitle / $cardDate"
                else -> "$rawTitle $normalizedCode / $cardDate"
            }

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

    private val previewGalleryCache = ConcurrentHashMap<String, MoviePreviewGallery>()
    private val imageExtRegex = Regex("""\.(?:jpe?g|png|webp|bmp|gif)(?:\?.*)?$""", RegexOption.IGNORE_CASE)

    private fun unwrapImageUrl(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val marker = "/img?u="
        val lastIdx = trimmed.lastIndexOf(marker)
        if (lastIdx != -1) {
            val inner = trimmed.substring(lastIdx + marker.length).substringBefore("&")
            val decoded = runCatching { URLDecoder.decode(inner, "UTF-8") }.getOrDefault(inner)
            if (decoded.startsWith("http://") || decoded.startsWith("https://")) {
                return decoded.trim()
            }
        }
        return trimmed
    }

    private fun isValidPreviewImageUrl(raw: String): Boolean {
        val u = raw.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        val low = u.lowercase()
        if (low.endsWith(".svg") || low.contains("favicon") || low.contains("/logo") ||
            low.contains("/actress/") || low.contains("/avatar/") || low.contains("loading.")
        ) {
            return false
        }
        return imageExtRegex.containsMatchIn(low) ||
            low.contains("/pics/") ||
            low.contains("/imgs/") ||
            low.contains("dmm.co.jp") ||
            low.contains("jdbstatic") ||
            low.contains("sample")
    }

    fun buildMovieDetailUrls(code: String, pageUrl: String): List<String> {
        val urls = LinkedHashSet<String>()
        val trimmedPage = pageUrl.trim()
        val isListOrSearchPage = trimmedPage.contains("/search/", ignoreCase = true) ||
            trimmedPage.contains("/searchstar/", ignoreCase = true) ||
            trimmedPage.contains("/star/", ignoreCase = true) ||
            trimmedPage.contains("/actors/", ignoreCase = true)

        if (trimmedPage.startsWith("http") && !isListOrSearchPage) {
            urls += trimmedPage
        }

        val cleanCode = code.trim().uppercase()
        if (cleanCode.isNotEmpty()) {
            val origin = if (trimmedPage.startsWith("http")) originOf(trimmedPage) else SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
            urls += "$origin/$cleanCode"
            val compact = cleanCode.replace("-", "")
            if (compact != cleanCode) {
                urls += "$origin/$compact"
            }
            if (origin != SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN) {
                urls += "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/$cleanCode"
            }
        }
        return urls.toList()
    }

    fun parseMoviePreviewGallery(html: String, baseUrl: String): MoviePreviewGallery {
        checkRateLimitBody(html)
        val doc = Jsoup.parse(html, baseUrl)

        // 1. Extract HD full cover from detail page
        val bigLink = doc.selectFirst("a.bigImage, .screencap a[href]")
        val coverImg = doc.selectFirst("a.bigImage img, .screencap img, .video-cover img, .column-video-cover img, img.video-cover")
        val hdCover = listOf(
            bigLink?.absUrl("href").orEmpty(),
            coverImg?.absUrl("data-src").orEmpty(),
            coverImg?.absUrl("data-original").orEmpty(),
            coverImg?.absUrl("src").orEmpty()
        )
            .map { unwrapImageUrl(it) }
            .firstOrNull { isValidPreviewImageUrl(it) }
            .orEmpty()

        // 2. Extract scene preview screenshots (JavBus #sample-waterfall a.sample-box & JavDB .preview-images a.tile-item)
        val seen = LinkedHashSet<String>()
        if (hdCover.isNotEmpty()) seen += hdCover
        val screenshots = mutableListOf<MoviePreviewImage>()

        val sampleAnchors = doc.select(
            "#sample-waterfall a.sample-box, a.sample-box, .preview-images a.tile-item, .tile-images a.tile-item, [id*=sample] a[href], [class*=sample] a[href]"
        )
        for (a in sampleAnchors) {
            val hrefUrl = unwrapImageUrl(a.absUrl("href"))
            val img = a.selectFirst("img")
            val imgUrl = listOf(
                img?.absUrl("data-src").orEmpty(),
                img?.absUrl("data-original").orEmpty(),
                img?.absUrl("src").orEmpty()
            ).map { unwrapImageUrl(it) }.firstOrNull { isValidPreviewImageUrl(it) }.orEmpty()

            val fullUrl = when {
                isValidPreviewImageUrl(hrefUrl) -> hrefUrl
                imgUrl.isNotEmpty() -> imgUrl
                else -> continue
            }
            if (!seen.add(fullUrl)) continue
            screenshots += MoviePreviewImage(
                fullUrl = fullUrl,
                thumbUrl = imgUrl.ifBlank { fullUrl },
                isCover = false
            )
        }

        // Fallback: standalone <img> elements inside sample/preview containers
        if (screenshots.isEmpty()) {
            val sampleImgs = doc.select("#sample-waterfall img, .sample-box img, .preview-images img")
            for (img in sampleImgs) {
                val imgUrl = listOf(
                    img.absUrl("data-src"),
                    img.absUrl("data-original"),
                    img.absUrl("src")
                ).map { unwrapImageUrl(it) }.firstOrNull { isValidPreviewImageUrl(it) }.orEmpty()
                if (imgUrl.isEmpty() || !seen.add(imgUrl)) continue
                screenshots += MoviePreviewImage(
                    fullUrl = imgUrl,
                    thumbUrl = imgUrl,
                    isCover = false
                )
            }
        }

        // 3. Extract release date & duration from detail page metadata (.info p / .panel-block)
        val metaBlocks = doc.select(".info p, .movie-panel-info .panel-block, .panel-block, .video-meta-panel .panel-block")
        val dateLabels = listOf("發行日期", "发行日期", "發佈日期", "发布日期", "発売日", "release date", "date", "日期")
        val durationLabels = listOf("長度", "长度", "時長", "时长", "収録時間", "length", "duration")

        var releaseDate = ""
        var duration = ""
        for (block in metaBlocks) {
            val txt = block.text().replace(Regex("\\s+"), " ").trim()
            val low = txt.lowercase()
            if (releaseDate.isEmpty() && dateLabels.any { low.contains(it) }) {
                releaseDate = extractReleaseDate(txt)
            }
            if (duration.isEmpty() && durationLabels.any { low.contains(it) }) {
                val m = durationRegex.find(txt)
                if (m != null) {
                    duration = "${m.groupValues[1]}分鐘"
                }
            }
        }
        if (releaseDate.isEmpty()) {
            val infoText = doc.selectFirst(".info, .movie-panel-info, .video-meta-panel")?.text().orEmpty()
            releaseDate = extractReleaseDate(infoText)
        }

        return MoviePreviewGallery(
            hdCoverUrl = hdCover,
            screenshots = screenshots,
            detailUrl = baseUrl,
            releaseDate = releaseDate,
            duration = duration
        )
    }

    fun getCachedPreviewGallery(code: String): MoviePreviewGallery? =
        previewGalleryCache[code.trim().uppercase()]

    suspend fun fetchMoviePreviewGallery(
        code: String,
        pageUrl: String,
        cookie: String = ""
    ): MoviePreviewGallery = withContext(Dispatchers.IO) {
        val cacheKey = code.trim().uppercase().ifBlank { pageUrl.trim() }
        previewGalleryCache[cacheKey]?.let { return@withContext it }

        val candidateUrls = buildMovieDetailUrls(code, pageUrl)
        var best = MoviePreviewGallery(detailUrl = pageUrl)

        for (url in candidateUrls) {
            val parsed = runCatching {
                val html = fetchHtml(url, cookie = cookie, connectMs = 7_000, readMs = 10_000)
                parseMoviePreviewGallery(html, url)
            }.getOrNull() ?: continue

            if (parsed.screenshots.isNotEmpty()) {
                best = parsed
                break
            }
            if ((best.hdCoverUrl.isBlank() && parsed.hdCoverUrl.isNotBlank()) ||
                (best.releaseDate.isBlank() && parsed.releaseDate.isNotBlank())
            ) {
                best = parsed
            }
        }

        if (best.hdCoverUrl.isNotBlank() || best.screenshots.isNotEmpty() || best.releaseDate.isNotBlank()) {
            previewGalleryCache[cacheKey] = best
        }
        best
    }
}
