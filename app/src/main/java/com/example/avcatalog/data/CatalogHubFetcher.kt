package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class CatalogHubData(
    val updatedAt: String = "",
    val boards: Map<String, List<VideoCodeEntity>> = emptyMap(),
    val categories: Map<String, List<VideoCodeEntity>> = emptyMap(),
    val actresses: List<ActressEntity> = emptyList(),
    val studios: List<DirectoryEntry> = emptyList(),
    val series: List<DirectoryEntry> = emptyList(),
    val directors: List<DirectoryEntry> = emptyList()
)

object CatalogHubFetcher {
    const val REMOTE_RANKINGS_URL = "https://cancer-c.github.io/CatalogApp/rankings.json"
    private const val PREFS_NAME = "rankings_cache_prefs"
    private const val KEY_RAW_JSON = "rankings_json"
    private const val AV_LEAGUE_TOP_URL = "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_1.html"

    private val curatedWesternActresses = listOf(
        "Melody Marks" to "メロディー・雛・マークス / 梅洛迪",
        "Eva Elfie" to "エヴァ・エルフィー / 伊娃",
        "Lana Rhoades" to "ラナ・ローデス / 拉娜羅茲",
        "Riley Reid" to "ライリー・リード / 萊莉里德",
        "Sweetie Fox" to "スウィーティー・フォックス / 甜心狐狸",
        "Mia Khalifa" to "ミア・ハリファ / 米婭哈利法",
        "Angela White" to "アンジェラ・ホワイト / 安吉拉懷特",
        "Abella Danger" to "アベラ・デンジャー / 阿貝拉丹杰",
        "Sasha Grey" to "サーシャ・グレイ / 薩莎格雷",
        "Brandi Love" to "ブランド・ラブ / 布蘭迪樂芙",
        "Lisa Ann" to "リサ・アン / 麗莎安",
        "Emily Willis" to "エミリー・ウィリス / 艾米麗威利斯"
    )

    private val curatedMaleActors = listOf(
        "しみけん" to "清水健 / Shimiken",
        "トニー大木" to "東尼大木 / Tony Oki",
        "加藤鷹" to "加藤鷹 / Taka Kato",
        "結城結弦" to "結城結弦 / Yuzuru Yuki",
        "黒田悠斗" to "黑田悠斗 / Yuto Kuroda",
        "森林原人" to "森林原人 / Genjin Moribayashi",
        "吉村卓" to "吉村卓 / Taku Yoshimura",
        "沢井亮" to "澤井亮 / Ryo Sawai",
        "小田切ジュン" to "小田切潤 / Jun Odagiri",
        "有馬芳彦" to "有馬芳彥 / Yoshihiko Arima",
        "貞松大輔" to "貞松大輔 / Daisuke Sadamatsu",
        "鮫島" to "鮫島 / Samejima"
    )

    fun loadCachedHub(context: Context): CatalogHubData {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_RAW_JSON, "").orEmpty()
        if (raw.isBlank()) return CatalogHubData()
        return parseHubJson(raw)
    }

    fun saveCachedHub(context: Context, rawJson: String) {
        if (rawJson.isBlank()) return
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RAW_JSON, rawJson)
            .apply()
    }

    fun parseHubJson(raw: String): CatalogHubData {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return CatalogHubData()
        val updatedAt = root.optString("updatedAt").trim()

        val boardsObj = root.optJSONObject("boards") ?: if (
            !root.has("categories") && !root.has("actresses")
        ) root else null
        val boards = parseMovieMap(boardsObj)

        val categories = parseMovieMap(root.optJSONObject("categories"))

        val actArr = root.optJSONArray("actresses") ?: JSONArray()
        val actresses = buildList {
            val seen = HashSet<String>()
            for (i in 0 until actArr.length()) {
                val obj = actArr.optJSONObject(i) ?: continue
                val name = JavBusFetcher.cleanActressName(obj.optString("name"))
                if (name.isEmpty()) continue
                val key = ScriptConverter.foldForMatch(name)
                if (!seen.add(key)) continue
                add(
                    ActressEntity(
                        id = obj.optLong("id", 0L),
                        name = name,
                        isAmateur = obj.optBoolean("isAmateur", false),
                        tags = obj.optString("tags").trim(),
                        sourceSite = obj.optString("sourceSite").trim(),
                        avatarUrl = obj.optString("avatarUrl").trim(),
                        notes = obj.optString("notes").trim()
                    )
                )
            }
        }

        val studios = parseDirectoryArray(root.optJSONArray("studios"), "片商")
        val series = parseDirectoryArray(root.optJSONArray("series"), "系列")
        val directors = parseDirectoryArray(root.optJSONArray("directors"), "導演")

        return CatalogHubData(
            updatedAt = updatedAt,
            boards = boards,
            categories = categories,
            actresses = actresses,
            studios = studios,
            series = series,
            directors = directors
        )
    }

    private fun parseDirectoryArray(arr: JSONArray?, defaultType: String): List<DirectoryEntry> {
        if (arr == null) return emptyList()
        return buildList {
            val seen = HashSet<String>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val name = obj.optString("name").trim()
                val url = obj.optString("url").trim()
                if (name.isEmpty() || !seen.add(ScriptConverter.foldForMatch(name))) continue
                add(
                    DirectoryEntry(
                        id = obj.optString("id").trim(),
                        name = name,
                        url = url.ifBlank { "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode(name)}" },
                        type = obj.optString("type").trim().ifBlank { defaultType },
                        note = obj.optString("note").trim()
                    )
                )
            }
        }
    }

    private fun parseMovieMap(obj: JSONObject?): Map<String, List<VideoCodeEntity>> {
        if (obj == null) return emptyMap()
        val result = linkedMapOf<String, List<VideoCodeEntity>>()
        val keys = obj.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = obj.optJSONArray(key) ?: continue
            val list = buildList {
                val seen = HashSet<String>()
                for (i in 0 until arr.length()) {
                    val item = arr.optJSONObject(i) ?: continue
                    val code = item.optString("code").trim().uppercase()
                    if (code.isEmpty() || !seen.add(code)) continue
                    add(
                        VideoCodeEntity(
                            code = code,
                            title = item.optString("title").trim().ifBlank { code },
                            actressName = item.optString("actressName").trim(),
                            category = item.optString("category").trim(),
                            coverUrl = item.optString("coverUrl").trim(),
                            detailUrl = item.optString("detailUrl").trim(),
                            sourceSite = item.optString("sourceSite").trim()
                        )
                    )
                }
            }
            if (list.isNotEmpty()) result[key] = list
        }
        return result
    }

    suspend fun fetchCloudHub(context: Context): CatalogHubData = withContext(Dispatchers.IO) {
        val raw = runCatching { httpGetText(REMOTE_RANKINGS_URL) }.getOrDefault("")
        if (raw.isNotBlank()) {
            val parsed = parseHubJson(raw)
            if (parsed.boards.isNotEmpty() || parsed.categories.isNotEmpty() || parsed.actresses.isNotEmpty()) {
                saveCachedHub(context, raw)
                return@withContext parsed
            }
        }
        loadCachedHub(context)
    }

    private val jpOnlyPrefixes = setOf(
        "SSIS", "SONE", "MIDV", "MIDA", "MIDE", "IPZZ", "IPX", "STARS", "START", "ABF", "ABW",
        "JUR", "JUQ", "FSDSS", "EBWH", "EBOD", "CAWD", "CAWB", "PRED", "PPPE", "JUFE", "DASS",
        "HMN", "MEYD", "WAAA", "ADN", "RBK", "SSNI", "SNIS", "SDDE", "HEYZO", "FC2", "MIAA",
        "MIAB", "MIRD", "MIMK", "ROE", "VENX", "CJOD", "BF", "SDJS", "NPJS", "GVH"
    )

    private val westernHintTokens = listOf(
        "melody", "marks", "eva", "elfie", "lana", "rhoades", "riley", "reid", "angela", "white",
        "abella", "danger", "sasha", "grey", "brandi", "love", "lisa", "ann", "mia", "khalifa",
        "sweetie", "fox", "emily", "willis", "歐美", "欧美", "金髪", "金发", "白人", "外国", "外國"
    )

    fun isValidPortraitUrl(raw: String): Boolean {
        val u = raw.trim().lowercase()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        return listOf("/pics/thumb/", "/imgs/thumbs/", "/pics/cover/", "nowprinting", "noimage", ".svg")
            .none { it in u }
    }

    suspend fun fetchRankBoardLive(domain: String, period: String): List<VideoCodeEntity> =
        withContext(Dispatchers.IO) {
            val origin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
            val urls = when (domain) {
                "有碼" -> when (period) {
                    "周榜" -> listOf("$origin/page/2", "$origin/page/3")
                    "月榜" -> listOf("$origin/page/4", "$origin/page/5")
                    else -> listOf("$origin/", "$origin/page/1")
                }
                "TOP250" -> when (period) {
                    "周榜" -> listOf("$origin/search/${encode("合集")}", "$origin/search/4K")
                    "月榜" -> listOf("$origin/search/${encode("8時間")}", "$origin/search/BEST")
                    else -> listOf("$origin/search/BEST", "$origin/search/1080p", "$origin/genre/sub")
                }
                "看熱播" -> when (period) {
                    "周榜" -> listOf("$origin/search/${encode("新人")}", "$origin/search/${encode("巨乳")}")
                    "月榜" -> listOf("$origin/search/${encode("人妻")}", "$origin/search/${encode("素人")}")
                    else -> listOf("$origin/search/${encode("字幕")}", "$origin/genre/sub/2")
                }
                "無碼" -> when (period) {
                    "周榜" -> listOf("$origin/uncensored/page/2")
                    "月榜" -> listOf("$origin/uncensored/page/3", "$origin/uncensored/page/4")
                    else -> listOf("$origin/uncensored", "$origin/uncensored/page/1")
                }
                "歐美" -> listOf(
                    "$origin/search/Melody+Marks",
                    "$origin/search/Eva+Elfie",
                    "$origin/search/Angela+White",
                    "$origin/search/Riley+Reid"
                )
                "FC2" -> listOf(
                    "$origin/search/FC2-PPV",
                    "$origin/search/FC2"
                )
                else -> listOf("$origin/")
            }
            val raw = crawlMovieUrls(urls = urls, categoryTag = domain, limit = 36)
            when (domain) {
                "FC2" -> raw.filter { it.code.contains("FC2", true) || it.title.contains("FC2", true) || it.title.contains("PPV", true) }.take(30)
                "歐美" -> raw.filter { isLikelyWestern(it) }.take(30)
                else -> raw.take(30)
            }
        }

    suspend fun fetchCategoryLive(domain: String, genreChip: String = "全部"): List<VideoCodeEntity> =
        withContext(Dispatchers.IO) {
            val origin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
            val urls = if (genreChip != "全部") {
                when (genreChip) {
                    "字幕" -> listOf("$origin/genre/sub", "$origin/search/${encode("字幕")}")
                    "巨乳" -> listOf("$origin/search/${encode("巨乳")}")
                    "人妻" -> listOf("$origin/search/${encode("人妻")}")
                    "素人" -> listOf("$origin/search/${encode("素人")}")
                    "制服" -> listOf("$origin/search/${encode("制服")}")
                    "VR" -> listOf("$origin/search/VR")
                    "中出" -> listOf("$origin/search/${encode("中出")}")
                    "單體" -> listOf("$origin/search/${encode("單體")}")
                    else -> listOf("$origin/search/${encode(genreChip)}")
                }
            } else {
                when (domain) {
                    "無碼" -> listOf("$origin/uncensored", "$origin/uncensored/page/2")
                    "歐美" -> listOf(
                        "$origin/search/Melody+Marks",
                        "$origin/search/Eva+Elfie",
                        "$origin/search/Angela+White",
                        "$origin/search/Riley+Reid"
                    )
                    "FC2" -> listOf("$origin/search/FC2-PPV", "$origin/search/FC2")
                    "動漫" -> listOf("$origin/search/COS", "$origin/search/VR", "$origin/search/${encode("動漫")}")
                    else -> listOf("$origin/", "$origin/page/2")
                }
            }
            val tag = if (genreChip != "全部") "$domain,$genreChip" else domain
            val raw = crawlMovieUrls(urls = urls, categoryTag = tag, limit = 30)
            if (genreChip == "全部") {
                when (domain) {
                    "FC2" -> raw.filter { it.code.contains("FC2", true) || it.title.contains("FC2", true) || it.title.contains("PPV", true) }.take(24)
                    "歐美" -> raw.filter { isLikelyWestern(it) }.take(24)
                    else -> raw.take(24)
                }
            } else {
                raw.take(24)
            }
        }

    private fun isLikelyWestern(item: VideoCodeEntity): Boolean {
        val prefix = item.code.uppercase().substringBefore("-")
        val titleLow = item.title.lowercase()
        return westernHintTokens.any { it in titleLow } || prefix !in jpOnlyPrefixes
    }

    suspend fun fetchActorsLive(domain: String, page: Int = 1): List<ActressEntity> = withContext(Dispatchers.IO) {
        val origin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
        val safePage = page.coerceAtLeast(1)
        when (domain) {
            "有碼(男)" -> curatedMaleActors.map { (name, note) ->
                ActressEntity(
                    name = name,
                    tags = "男優,有碼(男)",
                    sourceSite = "$origin/search/${encode(name)}",
                    avatarUrl = "",
                    notes = note
                )
            }
            "歐美(女)" -> {
                val results = mutableListOf<ActressEntity>()
                for ((idx, pair) in curatedWesternActresses.withIndex()) {
                    val (enName, note) = pair
                    val jpFirst = note.substringBefore("/").trim()
                    var avatar = ""
                    var starUrl = "$origin/search/${encode(enName)}"
                    if (idx < 8) {
                        val hit = runCatching {
                            val url = "$origin/searchstar/${encode(jpFirst.ifBlank { enName })}"
                            val html = JavBusFetcher.fetchHtml(url, connectMs = 6_000, readMs = 8_000)
                            JavBusFetcher.parseStarsFromHtml(html, url).firstOrNull()
                        }.getOrNull()
                        if (hit != null) {
                            avatar = if (isValidPortraitUrl(hit.avatarUrl)) hit.avatarUrl else ""
                            starUrl = hit.starUrl
                        }
                    }
                    results += ActressEntity(
                        name = enName,
                        tags = "歐美,歐美(女)",
                        sourceSite = starUrl,
                        avatarUrl = avatar,
                        notes = note
                    )
                }
                results
            }
            "無碼" -> {
                val urls = if (safePage == 1) {
                    listOf("$origin/uncensored/actresses", "$origin/uncensored/actresses/2")
                } else {
                    listOf("$origin/uncensored/actresses/$safePage", "$origin/uncensored/actresses/${safePage + 1}")
                }
                crawlStarsFromUrls(urls = urls, tags = "無碼", limit = 60)
            }
            else -> {
                val urls = if (safePage == 1) {
                    listOf("$origin/actresses", "$origin/actresses/2", "$origin/actresses/3")
                } else {
                    listOf("$origin/actresses/$safePage", "$origin/actresses/${safePage + 1}")
                }
                val primary = crawlStarsFromUrls(urls = urls, tags = "推薦,有碼(女)", limit = 90)
                if (primary.size >= 20 || safePage > 1) primary else {
                    val avLeague = runCatching {
                        val html = JavBusFetcher.fetchHtml(AV_LEAGUE_TOP_URL, connectMs = 8_000, readMs = 10_000)
                        parseAvLeagueStars(html, AV_LEAGUE_TOP_URL, tags = "推薦,有碼(女)", limit = 36)
                    }.getOrDefault(emptyList())
                    mergeActressLists(primary, avLeague)
                }
            }
        }
    }

    fun mergeActressLists(
        primary: List<ActressEntity>,
        secondary: List<ActressEntity>
    ): List<ActressEntity> {
        val map = linkedMapOf<String, ActressEntity>()
        fun ingest(list: List<ActressEntity>) {
            for (actor in list) {
                val cleanName = JavBusFetcher.cleanActressName(actor.name)
                if (cleanName.isEmpty()) continue
                val key = ScriptConverter.foldForMatch(cleanName)
                val validAvatar = if (isValidPortraitUrl(actor.avatarUrl)) actor.avatarUrl else ""
                val prev = map[key]
                if (prev == null) {
                    map[key] = actor.copy(name = cleanName, avatarUrl = validAvatar)
                } else {
                    val mergedTags = (prev.tags.split(",") + actor.tags.split(","))
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(",")
                    val bestAvatar = when {
                        isValidPortraitUrl(prev.avatarUrl) -> prev.avatarUrl
                        validAvatar.isNotBlank() -> validAvatar
                        else -> ""
                    }
                    map[key] = prev.copy(
                        tags = mergedTags,
                        avatarUrl = bestAvatar,
                        sourceSite = prev.sourceSite.ifBlank { actor.sourceSite },
                        notes = prev.notes.ifBlank { actor.notes }
                    )
                }
            }
        }
        ingest(primary)
        ingest(secondary)
        return map.values.toList()
    }

    private fun crawlMovieUrls(
        urls: List<String>,
        categoryTag: String,
        limit: Int
    ): List<VideoCodeEntity> {
        val merged = linkedMapOf<String, VideoCodeEntity>()
        for (url in urls) {
            val parsed = runCatching {
                val html = JavBusFetcher.fetchHtml(url, connectMs = 8_000, readMs = 12_000)
                JavBusFetcher.parseMoviesFromHtml(html, url, fallbackActress = "")
            }.getOrDefault(emptyList())
            for (item in parsed) {
                val key = item.code.uppercase()
                if (key !in merged) {
                    val cleanActress = if (item.actressName == "未知女优") "" else item.actressName
                    val mergedCat = listOf(item.category, categoryTag)
                        .flatMap { it.split(",") }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(",")
                    merged[key] = item.copy(
                        actressName = cleanActress,
                        category = mergedCat
                    )
                }
            }
            if (merged.size >= limit) break
        }
        return merged.values.take(limit)
    }

    private fun crawlStarsFromUrls(
        urls: List<String>,
        tags: String,
        limit: Int
    ): List<ActressEntity> {
        val map = linkedMapOf<String, ActressEntity>()
        for (url in urls) {
            val stars = runCatching {
                val html = JavBusFetcher.fetchHtml(url, connectMs = 8_000, readMs = 12_000)
                JavBusFetcher.parseStarsFromHtml(html, url)
            }.getOrDefault(emptyList())
            for (star in stars) {
                val name = star.name.trim()
                if (name.isEmpty()) continue
                val key = ScriptConverter.foldForMatch(name)
                if (key !in map) {
                    map[key] = ActressEntity(
                        name = name,
                        isAmateur = false,
                        tags = tags,
                        sourceSite = star.starUrl,
                        avatarUrl = star.avatarUrl,
                        notes = "來源：$tags"
                    )
                }
            }
            if (map.size >= limit) break
        }
        return map.values.take(limit)
    }

    private fun parseAvLeagueStars(
        html: String,
        baseUrl: String,
        tags: String,
        limit: Int
    ): List<ActressEntity> {
        val doc = Jsoup.parse(html, baseUrl)
        val seen = HashSet<String>()
        val list = mutableListOf<ActressEntity>()
        for (a in doc.select("a[href*=/actress/]")) {
            val href = a.absUrl("href").trim()
            val img = a.selectFirst("img")
            val name = listOf(
                a.attr("title"),
                img?.attr("alt").orEmpty(),
                a.text()
            ).map { it.replace(Regex("\\s+"), " ").trim() }
                .firstOrNull { it.length in 2..30 }
                .orEmpty()
            if (name.isEmpty()) continue
            val key = ScriptConverter.foldForMatch(name)
            if (!seen.add(key)) continue
            val avatar = listOf(
                img?.absUrl("data-src").orEmpty(),
                img?.absUrl("data-original").orEmpty(),
                img?.absUrl("src").orEmpty()
            ).firstOrNull { it.startsWith("http") && !it.endsWith(".svg") }.orEmpty()
            list += ActressEntity(
                name = name,
                isAmateur = false,
                tags = tags,
                sourceSite = href,
                avatarUrl = avatar,
                notes = "AV-League 人氣女優榜"
            )
            if (list.size >= limit) break
        }
        return list
    }

    private fun httpGetText(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 10_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) "" else {
                conn.inputStream?.bufferedReader()?.use { it.readText() }.orEmpty()
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
