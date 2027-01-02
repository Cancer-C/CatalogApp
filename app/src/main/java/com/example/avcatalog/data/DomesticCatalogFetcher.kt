package com.example.avcatalog.data

import kotlinx.coroutines.Dispatchers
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

    private val ACTRESS_EN_MAP = mapOf(
        "吳夢夢" to "wu mengmeng",
        "吴梦梦" to "wu mengmeng",
        "沈娜娜" to "shen nana",
        "夏晴子" to "xia qingzi",
        "蘇清歌" to "su qingge",
        "苏清歌" to "su qingge",
        "蘇語棠" to "su yutang",
        "苏语棠" to "su yutang",
        "林思妤" to "lin siyu",
        "艾秋" to "ai qiu",
        "秦可欣" to "qin kexin",
        "雪千夏" to "xue qianxia",
        "潘甜甜" to "pan tiantian",
        "玩偶姐姐" to "hongkongdoll",
        "柚子貓" to "yuzukitty",
        "柚子猫" to "yuzukitty",
        "蘇暢" to "su chang",
        "苏畅" to "su chang",
        "孟若羽" to "meng ruoyu",
        "麻豆" to "madou",
        "糖心" to "tangxin",
        "國產" to "chinese",
        "国产" to "chinese",
        "台灣" to "taiwan",
        "台湾" to "taiwan"
    )

    private fun domainToQuery(domain: String): String = when (domain) {
        "麻豆" -> "madou"
        "國產自拍" -> "chinese amateur"
        "台灣" -> "taiwan"
        "網紅" -> "chinese webcam"
        "巨乳" -> "chinese big tits"
        else -> "chinese"
    }

    private fun periodToOrder(period: String): String = when (period) {
        "日榜" -> "latest"
        "周榜" -> "top-weekly"
        "月榜" -> "top-monthly"
        else -> "top-weekly"
    }

    suspend fun fetchBoard(domain: String, period: String): List<VideoCodeEntity> = withContext(Dispatchers.IO) {
        val query = domainToQuery(domain)
        val order = periodToOrder(period)
        val out = linkedMapOf<String, VideoCodeEntity>()

        // 1. Eporner official v2 JSON API (real JPG covers + reliable domestic queries)
        fetchEporner(query = query, order = order, perPage = 40, categoryLabel = "國產·$domain")
            .forEach { out.putIfAbsent(it.code.uppercase(), it) }

        // 2. Supplement with xGroovy Chinese direct-play MP4 cards (real JPG covers)
        if (domain in listOf("精選", "國產自拍", "網紅", "巨乳")) {
            val page = when (period) {
                "周榜" -> 2
                "月榜" -> 3
                else -> 1
            }
            fetchXGroovyChinese(page, "國產·$domain")
                .forEach { out.putIfAbsent(it.code.uppercase(), it) }
        }

        out.values.toList()
    }

    suspend fun searchDomestic(rawQuery: String): List<VideoCodeEntity> = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.isBlank()) return@withContext emptyList()
        val mapped = ACTRESS_EN_MAP[q] ?: q
        val effectiveQuery = if (mapped.lowercase(Locale.ROOT).let {
                "chinese" in it || "madou" in it || "taiwan" in it || "hongkong" in it
            }
        ) {
            mapped
        } else {
            "chinese $mapped"
        }

        val out = linkedMapOf<String, VideoCodeEntity>()
        fetchEporner(query = effectiveQuery, order = "top-monthly", perPage = 40, categoryLabel = "國產搜索")
            .forEach { out.putIfAbsent(it.code.uppercase(), it) }

        if (out.size < 10 && mapped != q) {
            fetchEporner(query = mapped, order = "top-monthly", perPage = 30, categoryLabel = "國產搜索")
                .forEach { out.putIfAbsent(it.code.uppercase(), it) }
        }
        out.values.toList()
    }

    private fun fetchEporner(
        query: String,
        order: String,
        perPage: Int,
        categoryLabel: String
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.eporner.com/api/v2/video/search/?query=$encoded&per_page=$perPage&page=1&thumbsize=big&order=$order&gay=0&lq=1&format=json"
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
                    val displayTitle = buildString {
                        append(title)
                        if (added.isNotBlank()) append(" $added")
                    }
                    add(
                        VideoCodeEntity(
                            code = "CN-$id",
                            actressName = if (lenMin.isNotBlank()) "國產 · $lenMin" else "國產",
                            title = displayTitle,
                            category = categoryLabel,
                            coverUrl = thumb,
                            detailUrl = pageUrl,
                            sourceSite = "domestic"
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchXGroovyChinese(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val path = if (page <= 1) "/gifs/categories/chinese/" else "/gifs/categories/chinese/$page/"
        val html = httpGet("https://xgroovy.com$path").getOrDefault("")
        if (html.isBlank()) return emptyList()

        val blockRegex = Regex(
            """<div\s+class="gif-wrap"([^>]*)>(.*?)</div>\s*</div>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val attr = { src: String, name: String ->
            Regex("$name=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(src)?.groupValues?.get(1).orEmpty().trim()
        }
        return buildList {
            for (m in blockRegex.findAll(html)) {
                val attrs = m.groupValues[1]
                val inner = m.groupValues[2]
                val gid = attr(attrs, "data-gif-id")
                val full = attr(attrs, "data-full")
                val preview = attr(attrs, "data-preview")
                val stream = if (full.startsWith("http")) full else preview
                if (gid.isBlank() || stream.isBlank()) continue
                val cover = attr(attrs, "data-poster")
                val altTitle = Regex("alt=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                    .find(inner)?.groupValues?.get(1)
                    .orEmpty()
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#039;", "'")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                add(
                    VideoCodeEntity(
                        code = "XG-$gid",
                        actressName = "國產短片",
                        title = altTitle.ifBlank { "國產精選 #$gid" },
                        category = categoryLabel,
                        coverUrl = cover,
                        detailUrl = stream,
                        sourceSite = "domestic_direct"
                    )
                )
            }
        }
    }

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
