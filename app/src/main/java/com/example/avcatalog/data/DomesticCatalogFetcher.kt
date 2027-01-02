package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

object DomesticCatalogFetcher {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    val DOMAINS = listOf("精選", "麻豆", "國產自拍", "台灣", "網紅", "巨乳")
    val PERIODS = listOf("日榜", "周榜", "月榜", "演員月榜")

    val CURATED_DOMESTIC_ACTRESSES: List<ActressEntity> = listOf(
        ActressEntity(name = "吳夢夢", tags = "國產,台灣,麻豆,推薦", notes = "國產人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "沈娜娜", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "夏晴子", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "蘇清歌", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "蘇語棠", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "林思妤", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "艾秋", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "秦可欣", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "雪千夏", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "潘甜甜", tags = "國產,網紅,推薦", notes = "國產人氣網紅", sourceSite = "domestic"),
        ActressEntity(name = "玩偶姐姐", tags = "國產,網紅,推薦", notes = "HongKongDoll", sourceSite = "domestic"),
        ActressEntity(name = "柚子貓", tags = "國產,網紅,推薦", notes = "Cosplay 人氣網紅", sourceSite = "domestic"),
        ActressEntity(name = "蘇暢", tags = "國產,麻豆,推薦", notes = "麻豆人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "孟若羽", tags = "國產,台灣,麻豆", notes = "台灣人氣女優", sourceSite = "domestic"),
        ActressEntity(name = "梁芸菲", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "凌薇", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "徐蕾", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "白熙雨", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "李蓉蓉", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "季妍希", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "張芸熙", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "楚夢舒", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "白沛瑤", tags = "國產,麻豆", notes = "麻豆女優", sourceSite = "domestic"),
        ActressEntity(name = "唐心", tags = "國產,網紅", notes = "糖心人氣女優", sourceSite = "domestic")
    )

    private fun countChineseChars(text: String): Int =
        text.count { it.code in 0x4E00..0x9FFF }

    private fun hasJapaneseKana(text: String): Boolean =
        Regex("[\u3040-\u309F\u30A0-\u30FF]").containsMatchIn(text)

    private fun hasKoreanHangul(text: String): Boolean =
        Regex("[\uAC00-\uD7AF]").containsMatchIn(text)

    private fun looksLikeJapaneseAvCode(text: String): Boolean {
        val upper = text.uppercase(Locale.ROOT)
        // Exclude Japanese AV prefixes (keep Chinese Madou/Guodong prefixes like MD-, MSD-, GDCM-, CUS-, TM-, XK-, 91CM-)
        val cnPrefixes = listOf("MD-", "MSD-", "MDX-", "GDCM-", "CUS-", "TM-", "XK-", "91CM-", "PMC-", "RAS-", "JDSY-", "LY-", "SZL-")
        if (cnPrefixes.any { upper.contains(it) }) return false
        return Regex("\\b(?:SSIS|SSNI|SONE|SNIS|ABP|ABW|IPX|IPZZ|MIDV|MIDE|PRED|JUQ|JUL|ROE|STARS|SDDE|HMN|CAWD|PPPE|FSDSS|DLDSS|FC2)[-_]?\\d{3,6}\\b")
            .containsMatchIn(upper)
    }

    private fun isPureDomesticChinese(title: String): Boolean {
        if (title.isBlank()) return false
        if (hasJapaneseKana(title) || hasKoreanHangul(title)) return false
        if (looksLikeJapaneseAvCode(title)) return false
        val low = title.lowercase(Locale.ROOT)
        if (listOf("japanese", "korean", "jav ", "fc2", "kbj", "欧美", "歐美", "日本av", "韩国", "韓國").any { it in low }) {
            return false
        }
        return countChineseChars(title) >= 3
    }

    private fun prioritizeChineseTitles(items: List<VideoCodeEntity>): List<VideoCodeEntity> =
        items.sortedByDescending { item ->
            val cjk = countChineseChars(item.title)
            val domesticBoost = if (item.title.contains("国产") || item.title.contains("國產") ||
                item.title.contains("麻豆") || item.title.contains("果冻") ||
                item.title.contains("台灣") || item.title.contains("台湾") ||
                item.title.contains("糖心") || item.title.contains("天美") || item.title.contains("星空")
            ) 50 else 0
            (if (cjk >= 4) 100 else cjk * 10) + domesticBoost
        }

    // ==================== 1. 國產區（純國產 + 優先中文標題） ====================

    suspend fun fetchBoard(domain: String, period: String): List<VideoCodeEntity> = coroutineScope {
        val pageNum = when (period) {
            "周榜" -> 2
            "月榜" -> 3
            else -> 1
        }
        val avtopPath = when (domain) {
            "麻豆" -> "/madou"
            "網紅" -> "/cnlive"
            "台灣" -> "/clive"
            else -> "/cmedia"
        }
        val xvQuery = when (domain) {
            "麻豆" -> "麻豆"
            "國產自拍" -> "国产自拍"
            "台灣" -> "台湾"
            "網紅" -> "国产网红"
            "巨乳" -> "国产巨乳"
            else -> "国产"
        }

        val avtopJob = async(Dispatchers.IO) {
            fetchAvTop10(path = avtopPath, page = pageNum, categoryLabel = "國產·$domain")
        }
        val xvJob = async(Dispatchers.IO) {
            fetchXVideos(query = xvQuery, page = pageNum - 1, categoryLabel = "國產·$domain", domesticOnly = true)
        }
        val porn87Job = async(Dispatchers.IO) {
            if (domain in listOf("精選", "台灣", "國產自拍")) {
                fetchPorn87Domestic(page = pageNum, categoryLabel = "國產·$domain")
            } else {
                emptyList()
            }
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        avtopJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        porn87Job.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }

        prioritizeChineseTitles(merged.values.toList())
    }

    suspend fun searchDomestic(rawQuery: String): List<VideoCodeEntity> = coroutineScope {
        val q = rawQuery.trim()
        if (q.isBlank()) return@coroutineScope emptyList()

        val xvExactJob = async(Dispatchers.IO) {
            val queryWithHint = if (listOf("国产", "國產", "麻豆", "台湾", "台灣", "中文").any { it in q }) q else "国产 $q"
            fetchXVideos(query = queryWithHint, page = 0, categoryLabel = "國產搜索", domesticOnly = true)
        }
        val xvDirectJob = async(Dispatchers.IO) {
            fetchXVideos(query = q, page = 0, categoryLabel = "國產搜索", domesticOnly = true)
        }
        val avtopSearchJob = async(Dispatchers.IO) {
            fetchAvTop10Search(query = q, categoryLabel = "國產搜索")
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        avtopSearchJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvExactJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvDirectJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }

        prioritizeChineseTitles(merged.values.toList())
    }

    // ==================== 2. 日韓區：韓國 + 歐美實測源 ====================

    suspend fun fetchKoreaBoard(period: String): List<VideoCodeEntity> = coroutineScope {
        val pageNum = when (period) {
            "周榜" -> 2
            "月榜" -> 3
            else -> 1
        }
        val kbjJob = async(Dispatchers.IO) { fetchSexKbj(page = pageNum) }
        val kpmJob = async(Dispatchers.IO) { fetchKoreanPornMovie(page = pageNum) }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        kbjJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        kpmJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        merged.values.toList()
    }

    suspend fun fetchWesternBoard(period: String): List<VideoCodeEntity> = coroutineScope {
        val pageNum = when (period) {
            "周榜" -> 2
            "月榜" -> 3
            else -> 1
        }
        val order = when (period) {
            "日榜" -> "latest"
            "周榜" -> "top-weekly"
            "月榜" -> "top-monthly"
            else -> "top-weekly"
        }
        val xvJob = async(Dispatchers.IO) {
            fetchXVideos(query = "american", page = pageNum - 1, categoryLabel = "歐美", domesticOnly = false)
        }
        val epornerJob = async(Dispatchers.IO) {
            fetchEpornerWestern(order = order, perPage = 32)
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        epornerJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        merged.values.toList()
    }

    suspend fun searchKoreaWestern(rawQuery: String): List<VideoCodeEntity> = coroutineScope {
        val q = rawQuery.trim()
        if (q.isBlank()) return@coroutineScope emptyList()
        val kbjJob = async(Dispatchers.IO) { fetchSexKbjSearch(q) }
        val xvJob = async(Dispatchers.IO) {
            fetchXVideos(query = q, page = 0, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val merged = linkedMapOf<String, VideoCodeEntity>()
        kbjJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        merged.values.toList()
    }

    // ==================== Site Parsers ====================

    private fun fetchAvTop10(path: String, page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://avtop10.com$path" else "https://avtop10.com$path?page=$page"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()
        return parseAvTop10Html(html, categoryLabel)
    }

    private fun fetchAvTop10Search(query: String, categoryLabel: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://avtop10.com/search/$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        return parseAvTop10Html(html, categoryLabel)
    }

    private fun parseAvTop10Html(html: String, categoryLabel: String): List<VideoCodeEntity> {
        val cardRegex = Regex(
            """<a\s+href="(/[^"]{3,40})"\s+alt="([^"]{3,40})"[^>]*>.*?<img[^>]+(?:data-src|src)="([^"]+)"[^>]+alt="([^"]+)"[^>]*>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val rawCode = m.groupValues[2].trim().uppercase(Locale.ROOT)
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || href.startsWith("/actresses") || href.startsWith("/genres")) continue
            if (!isPureDomesticChinese(title)) continue
            val code = if (rawCode.length in 3..24) rawCode else "CN-${href.trim('/').take(16)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "國產原創",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://avtop10.com$href",
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchXVideos(
        query: String,
        page: Int,
        categoryLabel: String,
        domesticOnly: Boolean
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = if (page <= 0) {
            "https://www.xvideos.com/?k=$encoded"
        } else {
            "https://www.xvideos.com/?k=$encoded&p=$page"
        }
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()

        val blockRegex = Regex(
            """<div[^>]+class="thumb-block[^"]*"[^>]*>(.*?)</div>\s*</div>\s*</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in blockRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val href = Regex("""<a\s+href="(/video\.[^"]+)"[^>]*>""", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val cover = Regex("data-src=\"(https?://[^\"]+\\.(?:jpg|jpeg|webp)[^\"]*)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val titleMatch = Regex("<p\\s+class=\"title\"><a[^>]+title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1).orEmpty()
            val title = decodeHtml(titleMatch).trim()
            val vidId = Regex("data-videoid=\"(\\d+)\"").find(chunk)?.groupValues?.get(1).orEmpty()
            val duration = Regex("""<span\s+class="duration">([^<]+)</span>""", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()

            if (href.isBlank() || title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title)) continue

            val code = if (domesticOnly) "CN-${vidId.ifBlank { href.hashCode().toString() }}" else "XV-${vidId.ifBlank { href.hashCode().toString() }}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = if (domesticOnly) (if (duration.isNotBlank()) "國產 · $duration" else "國產") else (if (duration.isNotBlank()) "歐美 · $duration" else "歐美"),
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://www.xvideos.com$href",
                    sourceSite = if (domesticOnly) "domestic" else "western"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchPorn87Domestic(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://porn87.com/" else "https://porn87.com/main/tag?lineup=create_time&page=$page"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()

        val cardRegex = Regex(
            """<a\s+href="(/main/html\?id=(\d+))"[^>]*>.*?<img[^>]+alt="([^"]+)"[^>]+src="([^"]+)"[^>]*>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val id = m.groupValues[2].trim()
            val title = decodeHtml(m.groupValues[3]).trim()
            val cover = m.groupValues[4].trim()
            if (!isPureDomesticChinese(title)) continue
            val code = "P87-$id"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "本土自拍",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://porn87.com$href",
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchSexKbj(page: Int): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://sexkbj.com/" else "https://sexkbj.com/page/$page/"
        return parseSexKbjHtml(httpGet(url).getOrDefault(""))
    }

    private fun fetchSexKbjSearch(query: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parseSexKbjHtml(httpGet("https://sexkbj.com/?s=$encoded").getOrDefault(""))
    }

    private fun parseSexKbjHtml(html: String): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val artRegex = Regex(
            """<article[^>]*>(.*?)</article>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in artRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val linkMatch = Regex("<a\\s+href=\"(https?://sexkbj\\.com/[^\"]+)\"\\s+title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk) ?: continue
            val href = linkMatch.groupValues[1].trim()
            val title = decodeHtml(linkMatch.groupValues[2]).trim()
            val cover = Regex("(?:data-src|src)=\"(https?://sexkbj\\.com/wp-content/uploads/[^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val dur = Regex("""<span\s+class="duration">.*?</i>\s*([^<]+)</span>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            if (title.isBlank() || cover.isBlank()) continue
            val code = "KBJ-${(href.hashCode() and 0x7FFFFFFF).toString().take(6)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = if (dur.isNotBlank()) "韓國BJ · $dur" else "韓國BJ",
                    title = title,
                    category = "韓國",
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = "korea"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchKoreanPornMovie(page: Int): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://koreanpornmovie.com/" else "https://koreanpornmovie.com/page/$page/"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()
        val artRegex = Regex(
            """<article[^>]*>(.*?)</article>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in artRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val linkMatch = Regex("<a\\s+href=\"(https?://koreanpornmovie\\.com/[^\"]+)\"[^>]*title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk) ?: continue
            val href = linkMatch.groupValues[1].trim()
            val title = decodeHtml(linkMatch.groupValues[2]).trim()
            val cover = Regex("(?:data-src|src)=\"(https?://[^\"]+\\.(?:jpg|jpeg|webp)[^\"]*)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            if (title.isBlank() || cover.isBlank()) continue
            val code = "KR-${(href.hashCode() and 0x7FFFFFFF).toString().take(6)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "韓國影片",
                    title = title,
                    category = "韓國",
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = "korea"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchEpornerWestern(order: String, perPage: Int): List<VideoCodeEntity> {
        val url = "https://www.eporner.com/api/v2/video/search/?query=american&per_page=$perPage&page=1&thumbsize=big&order=$order&gay=0&lq=1&format=json"
        val raw = httpGet(url).getOrDefault("")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("videos") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optJSONObject(i) ?: continue
                    val id = v.optString("id").trim()
                    val title = v.optString("title").trim()
                    if (id.isBlank() || title.isBlank()) continue
                    val thumb = v.optJSONObject("default_thumb")?.optString("src").orEmpty().trim()
                    val added = v.optString("added").trim().take(10)
                    val lenMin = v.optString("length_min").trim()
                    val embed = v.optString("embed").trim()
                    val pageUrl = embed.ifBlank { v.optString("url").trim() }
                    add(
                        VideoCodeEntity(
                            code = "EU-$id",
                            actressName = if (lenMin.isNotBlank()) "歐美 · $lenMin" else "歐美",
                            title = if (added.isNotBlank()) "$title $added" else title,
                            category = "歐美",
                            coverUrl = thumb,
                            detailUrl = pageUrl,
                            sourceSite = "western"
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun decodeHtml(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace(Regex("\\s+"), " ")

    private fun httpGet(urlStr: String): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }
}
