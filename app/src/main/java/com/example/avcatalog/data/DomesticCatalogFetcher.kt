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

    val DOMAINS = listOf("精選", "探花", "麻豆", "國產自拍", "水宜方", "台灣", "網紅", "巨乳")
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
        val cnPrefixes = listOf("MD-", "MSD-", "MDX-", "GDCM-", "CUS-", "TM-", "XK-", "91CM-", "PMC-", "RAS-", "JDSY-", "LY-", "SZL-")
        if (cnPrefixes.any { upper.contains(it) }) return false
        return Regex("\\b(?:SSIS|SSNI|SONE|SNIS|ABP|ABW|IPX|IPZZ|MIDV|MIDE|PRED|JUQ|JUL|ROE|STARS|SDDE|HMN|CAWD|PPPE|FSDSS|DLDSS|FC2)[-_]?\\d{3,6}\\b")
            .containsMatchIn(upper)
    }

    private fun isPureDomesticChinese(title: String, matchedQuery: String = ""): Boolean {
        if (title.isBlank()) return false
        if (hasJapaneseKana(title) || hasKoreanHangul(title)) return false
        if (looksLikeJapaneseAvCode(title)) return false
        val low = title.lowercase(Locale.ROOT)
        if (listOf("japanese", "korean", "jav ", "fc2", "kbj", "欧美", "歐美", "日本av", "韩国", "韓國").any { it in low }) {
            return false
        }
        val minCjk = if (matchedQuery.isNotBlank() && title.contains(matchedQuery, ignoreCase = true)) 2 else 3
        return countChineseChars(title) >= minCjk
    }

    private fun prioritizeChineseTitles(items: List<VideoCodeEntity>, boostQuery: String = ""): List<VideoCodeEntity> {
        val q = boostQuery.trim()
        return items.sortedByDescending { item ->
            val exactHit = if (q.isNotBlank() && item.title.contains(q, ignoreCase = true)) 500 else 0
            val cjk = countChineseChars(item.title)
            val domesticBoost = if (item.title.contains("国产") || item.title.contains("國產") ||
                item.title.contains("麻豆") || item.title.contains("探花") ||
                item.title.contains("水宜方") || item.title.contains("果冻") ||
                item.title.contains("台灣") || item.title.contains("台湾") ||
                item.title.contains("糖心") || item.title.contains("天美") || item.title.contains("星空")
            ) 50 else 0
            exactHit + (if (cjk >= 4) 100 else cjk * 10) + domesticBoost
        }
    }

    // ==================== 1. 國產區（純國產 + 多站聚合 + 優先中文標題） ====================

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
        val rouTag = when (domain) {
            "探花" -> "/t/${URLEncoder.encode("探花", "UTF-8")}"
            "國產自拍" -> "/t/${URLEncoder.encode("自拍", "UTF-8")}"
            "麻豆" -> "/t/${URLEncoder.encode("國產AV", "UTF-8")}"
            "水宜方" -> "/search?q=${URLEncoder.encode("水宜方", "UTF-8")}"
            else -> "/v"
        }
        val searchKw = when (domain) {
            "探花" -> "探花"
            "水宜方" -> "水宜方"
            "麻豆" -> "麻豆"
            "國產自拍" -> "国产自拍"
            "台灣" -> "台湾"
            "網紅" -> "国产网红"
            "巨乳" -> "国产巨乳"
            else -> "国产"
        }

        val rouJob = async(Dispatchers.IO) {
            fetchRouVideo(path = rouTag, page = pageNum, categoryLabel = "國產·$domain", matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val avbebeJob = async(Dispatchers.IO) {
            if (domain in listOf("探花", "水宜方", "麻豆")) {
                fetchAvBebeSearch(query = domain, categoryLabel = "國產·$domain")
            } else {
                fetchAvBebe(page = pageNum, categoryLabel = "國產·$domain")
            }
        }
        val madouJob = async(Dispatchers.IO) {
            if (domain in listOf("探花", "水宜方")) {
                fetchMadouClubSearch(query = domain, categoryLabel = "國產·$domain")
            } else {
                fetchMadouClub(page = pageNum, categoryLabel = "國產·$domain")
            }
        }
        val p91Job = async(Dispatchers.IO) {
            if (domain in listOf("探花", "水宜方")) {
                fetch91PornySearch(query = domain, categoryLabel = "國產·$domain")
            } else {
                fetch91Porny(page = pageNum, categoryLabel = "國產·$domain")
            }
        }
        val avtopJob = async(Dispatchers.IO) {
            if (domain in listOf("探花", "水宜方")) {
                fetchAvTop10Search(query = domain, categoryLabel = "國產·$domain", matchedQuery = domain)
            } else {
                fetchAvTop10(path = avtopPath, page = pageNum, categoryLabel = "國產·$domain")
            }
        }
        val xvJob = async(Dispatchers.IO) {
            val q = if (domain == "水宜方") "\"水宜方\"" else searchKw
            fetchXVideos(query = q, page = pageNum - 1, categoryLabel = "國產·$domain", domesticOnly = true, matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val xnxxJob = async(Dispatchers.IO) {
            fetchXnxx(query = searchKw, page = pageNum - 1, categoryLabel = "國產·$domain", domesticOnly = true, matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val xhJob = async(Dispatchers.IO) {
            fetchXHamster(query = searchKw, categoryLabel = "國產·$domain", domesticOnly = true, matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val tnaJob = async(Dispatchers.IO) {
            fetchTnaFlix(query = searchKw, categoryLabel = "國產·$domain", domesticOnly = true, matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val drJob = async(Dispatchers.IO) {
            fetchDrTuber(query = searchKw, categoryLabel = "國產·$domain", domesticOnly = true, matchedQuery = if (domain in listOf("探花", "水宜方")) domain else "")
        }
        val porn87Job = async(Dispatchers.IO) {
            if (domain in listOf("精選", "台灣", "國產自拍")) {
                fetchPorn87Domestic(page = pageNum, categoryLabel = "國產·$domain")
            } else if (domain in listOf("探花", "水宜方")) {
                fetchPorn87Search(query = domain, categoryLabel = "國產·$domain")
            } else {
                emptyList()
            }
        }
        val phJob = async(Dispatchers.IO) {
            if (domain in listOf("水宜方", "探花")) {
                fetchPornhubChinese(query = domain, categoryLabel = "國產·$domain", matchedQuery = domain)
            } else {
                emptyList()
            }
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        rouJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        avbebeJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        madouJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        p91Job.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        avtopJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xnxxJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xhJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        tnaJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        drJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        porn87Job.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        phJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }

        prioritizeChineseTitles(merged.values.toList(), boostQuery = if (domain in listOf("探花", "水宜方", "麻豆")) domain else "")
    }

    suspend fun searchDomestic(rawQuery: String): List<VideoCodeEntity> = coroutineScope {
        val q = rawQuery.trim()
        if (q.isBlank()) return@coroutineScope emptyList()

        val rouJob = async(Dispatchers.IO) {
            fetchRouVideo(path = "/search?q=${URLEncoder.encode(q, "UTF-8")}", page = 1, categoryLabel = "國產搜索", matchedQuery = q)
        }
        val avbebeJob = async(Dispatchers.IO) {
            fetchAvBebeSearch(query = q, categoryLabel = "國產搜索")
        }
        val madouJob = async(Dispatchers.IO) {
            fetchMadouClubSearch(query = q, categoryLabel = "國產搜索")
        }
        val p91Job = async(Dispatchers.IO) {
            fetch91PornySearch(query = q, categoryLabel = "國產搜索")
        }
        val avtopJob = async(Dispatchers.IO) {
            fetchAvTop10Search(query = q, categoryLabel = "國產搜索", matchedQuery = q)
        }
        val xvQuotedJob = async(Dispatchers.IO) {
            val quoted = if (countChineseChars(q) >= 2) "\"$q\"" else q
            fetchXVideos(query = quoted, page = 0, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val xvDirectJob = async(Dispatchers.IO) {
            fetchXVideos(query = q, page = 0, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val xnxxJob = async(Dispatchers.IO) {
            fetchXnxx(query = q, page = 0, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val xhJob = async(Dispatchers.IO) {
            fetchXHamster(query = q, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val tnaJob = async(Dispatchers.IO) {
            fetchTnaFlix(query = q, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val drJob = async(Dispatchers.IO) {
            fetchDrTuber(query = q, categoryLabel = "國產搜索", domesticOnly = true, matchedQuery = q)
        }
        val porn87Job = async(Dispatchers.IO) {
            fetchPorn87Search(query = q, categoryLabel = "國產搜索")
        }
        val phJob = async(Dispatchers.IO) {
            fetchPornhubChinese(query = q, categoryLabel = "國產搜索", matchedQuery = q)
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        rouJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        avbebeJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        madouJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        p91Job.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        avtopJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvQuotedJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xnxxJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xhJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        tnaJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        drJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        porn87Job.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        phJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvDirectJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }

        prioritizeChineseTitles(merged.values.toList(), boostQuery = q)
    }

    // ==================== 2. 日韓區：韓國（11 站聚合）+ 歐美（8 站聚合） ====================

    suspend fun fetchKoreaBoard(period: String): List<VideoCodeEntity> = coroutineScope {
        val pageNum = when (period) {
            "周榜" -> 2
            "月榜" -> 3
            else -> 1
        }
        val kbjP1 = async(Dispatchers.IO) { fetchSexKbj(page = pageNum) }
        val kbjP2 = async(Dispatchers.IO) { fetchSexKbj(page = pageNum + 1) }
        val kpmJob = async(Dispatchers.IO) { fetchKoreanPornMovie(page = pageNum) }
        val xvJob = async(Dispatchers.IO) {
            fetchXVideos(query = "korean bj", page = pageNum - 1, categoryLabel = "韓國", domesticOnly = false, targetSite = "korea", actressPrefix = "韓國BJ")
        }
        val xnxxJob = async(Dispatchers.IO) {
            fetchXnxx(query = "korean bj", page = pageNum - 1, categoryLabel = "韓國", domesticOnly = false, targetSite = "korea", actressPrefix = "韓國BJ")
        }
        val xhJob = async(Dispatchers.IO) {
            fetchXHamster(query = "korean bj", categoryLabel = "韓國", domesticOnly = false, targetSite = "korea", actressPrefix = "韓國BJ")
        }
        val drJob = async(Dispatchers.IO) {
            fetchDrTuber(query = "korean", categoryLabel = "韓國", domesticOnly = false, targetSite = "korea", actressPrefix = "韓國BJ")
        }
        val tnaJob = async(Dispatchers.IO) {
            fetchTnaFlix(query = "korean", categoryLabel = "韓國", domesticOnly = false, targetSite = "korea", actressPrefix = "韓國")
        }
        val ypJob = async(Dispatchers.IO) {
            fetchYouPorn(query = "korean", categoryLabel = "韓國", targetSite = "korea", actressPrefix = "韓國")
        }
        val poJob = async(Dispatchers.IO) {
            fetchPornOne(query = "korean", categoryLabel = "韓國", targetSite = "korea", actressPrefix = "韓國")
        }
        val epJob = async(Dispatchers.IO) {
            fetchEporner(query = "korean", order = if (period == "日榜") "latest" else "top-weekly", perPage = 24, categoryLabel = "韓國", targetSite = "korea", actressPrefix = "韓國")
        }
        val rtJob = async(Dispatchers.IO) {
            fetchRedTube(query = "korean", categoryLabel = "韓國", targetSite = "korea", actressPrefix = "韓國")
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        kbjP1.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        kpmJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        drJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        tnaJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        ypJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        poJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xnxxJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xhJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        epJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        rtJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        kbjP2.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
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
        val xnxxJob = async(Dispatchers.IO) {
            fetchXnxx(query = "american", page = pageNum - 1, categoryLabel = "歐美", domesticOnly = false)
        }
        val drJob = async(Dispatchers.IO) {
            fetchDrTuber(query = "american", categoryLabel = "歐美", domesticOnly = false)
        }
        val tnaJob = async(Dispatchers.IO) {
            fetchTnaFlix(query = "american", categoryLabel = "歐美", domesticOnly = false)
        }
        val ypJob = async(Dispatchers.IO) {
            fetchYouPorn(query = "american", categoryLabel = "歐美", targetSite = "western", actressPrefix = "歐美")
        }
        val poJob = async(Dispatchers.IO) {
            fetchPornOne(query = "american", categoryLabel = "歐美", targetSite = "western", actressPrefix = "歐美")
        }
        val epornerJob = async(Dispatchers.IO) {
            fetchEporner(query = "american", order = order, perPage = 30, categoryLabel = "歐美", targetSite = "western", actressPrefix = "歐美")
        }
        val rtJob = async(Dispatchers.IO) {
            fetchRedTube(query = "american", categoryLabel = "歐美", targetSite = "western", actressPrefix = "歐美")
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        epornerJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        drJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        tnaJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        ypJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        poJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xnxxJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        rtJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        merged.values.toList()
    }

    suspend fun searchKoreaWestern(rawQuery: String): List<VideoCodeEntity> = coroutineScope {
        val q = rawQuery.trim()
        if (q.isBlank()) return@coroutineScope emptyList()

        val kbjJob = async(Dispatchers.IO) { fetchSexKbjSearch(q) }
        val kpmJob = async(Dispatchers.IO) { fetchKoreanPornMovieSearch(q) }
        val xvJob = async(Dispatchers.IO) {
            fetchXVideos(query = q, page = 0, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val xnxxJob = async(Dispatchers.IO) {
            fetchXnxx(query = q, page = 0, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val xhJob = async(Dispatchers.IO) {
            fetchXHamster(query = q, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val drJob = async(Dispatchers.IO) {
            fetchDrTuber(query = q, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val tnaJob = async(Dispatchers.IO) {
            fetchTnaFlix(query = q, categoryLabel = "日韓歐美", domesticOnly = false)
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val ypJob = async(Dispatchers.IO) {
            fetchYouPorn(query = q, categoryLabel = "日韓歐美", targetSite = "western", actressPrefix = "日韓歐美")
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val poJob = async(Dispatchers.IO) {
            fetchPornOne(query = q, categoryLabel = "日韓歐美", targetSite = "western", actressPrefix = "日韓歐美")
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val epJob = async(Dispatchers.IO) {
            fetchEporner(query = q, order = "top-weekly", perPage = 20, categoryLabel = "日韓歐美", targetSite = "western", actressPrefix = "日韓歐美")
                .filterNot { isPureDomesticChinese(it.title) }
        }
        val rtJob = async(Dispatchers.IO) {
            fetchRedTube(query = q, categoryLabel = "日韓歐美", targetSite = "western", actressPrefix = "日韓歐美")
                .filterNot { isPureDomesticChinese(it.title) }
        }

        val merged = linkedMapOf<String, VideoCodeEntity>()
        kbjJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        kpmJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        drJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        tnaJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        ypJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        poJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xvJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xnxxJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        xhJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        epJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        rtJob.await().forEach { merged.putIfAbsent(it.code.uppercase(), it) }
        merged.values.toList()
    }

    // ==================== Site Parsers ====================

    private fun fetchRouVideo(
        path: String,
        page: Int,
        categoryLabel: String,
        matchedQuery: String = ""
    ): List<VideoCodeEntity> {
        val url = when {
            page <= 1 -> "https://rou.video$path"
            path.contains("?") -> "https://rou.video$path&page=$page"
            else -> "https://rou.video$path?page=$page"
        }
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "<a[^>]+href=\"(/v/([a-zA-Z0-9_-]+))\"[^>]*>.*?<img[^>]+src=\"(https?://[^\"]+)\"[^>]*alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
            val code = "ROU-${vid.take(10).uppercase(Locale.ROOT)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "國產精選",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://rou.video$href",
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchAvTop10(path: String, page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://avtop10.com$path" else "https://avtop10.com$path?page=$page"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()
        return parseAvTop10Html(html, categoryLabel)
    }

    private fun fetchAvTop10Search(query: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://avtop10.com/search/$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        return parseAvTop10Html(html, categoryLabel, matchedQuery)
    }

    private fun parseAvTop10Html(html: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        val cardRegex = Regex(
            "<a\\s+href=\"(/[^\"]{3,40})\"\\s+alt=\"([^\"]{3,40})\"[^>]*>.*?<img[^>]+(?:data-src|src)=\"([^\"]+)\"[^>]+alt=\"([^\"]+)\"[^>]*>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val rawCode = m.groupValues[2].trim().uppercase(Locale.ROOT)
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || href.startsWith("/actresses") || href.startsWith("/genres")) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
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
        domesticOnly: Boolean,
        matchedQuery: String = "",
        targetSite: String = if (domesticOnly) "domestic" else "western",
        actressPrefix: String = if (domesticOnly) "國產" else "歐美"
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
            "<div[^>]+class=\"thumb-block[^\"]*\"[^>]*>(.*?)</div>\\s*</div>\\s*</div>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in blockRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val href = Regex("<a\\s+href=\"(/video[^\"\\s]+)\"[^>]*>", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val cover = Regex("data-src=\"(https?://[^\"]+\\.(?:jpg|jpeg|webp)[^\"]*)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val titleMatch = Regex("<p\\s+class=\"title\"><a[^>]+title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1).orEmpty()
            val title = decodeHtml(titleMatch).trim()
            val vidId = Regex("data-(?:video)?id=\"(\\d+)\"").find(chunk)?.groupValues?.get(1).orEmpty()
            val duration = Regex("<span\\s+class=\"duration\">([^<]+)</span>", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()

            if (href.isBlank() || title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title, matchedQuery)) continue

            val prefix = if (domesticOnly) "CN" else "XV"
            val code = "$prefix-${vidId.ifBlank { (href.hashCode() and 0x7FFFFFFF).toString().take(7) }}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = if (duration.isNotBlank()) "$actressPrefix · $duration" else actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://www.xvideos.com$href",
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchXnxx(
        query: String,
        page: Int,
        categoryLabel: String,
        domesticOnly: Boolean,
        matchedQuery: String = "",
        targetSite: String = if (domesticOnly) "domestic" else "western",
        actressPrefix: String = if (domesticOnly) "國產" else "歐美"
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = if (page <= 0) {
            "https://www.xnxx.com/search/$encoded"
        } else {
            "https://www.xnxx.com/search/$encoded/$page"
        }
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()

        val cardRegex = Regex(
            "id=\"video_([a-z0-9]+)\".*?data-src=\"(https?://[^\"]+)\".*?<p><a href=\"(/video-[^\"]+)\" title=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val vid = m.groupValues[1].trim()
            val cover = m.groupValues[2].trim()
            val href = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title, matchedQuery)) continue
            val code = "XN-${vid.uppercase(Locale.ROOT)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://www.xnxx.com$href",
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchXHamster(
        query: String,
        categoryLabel: String,
        domesticOnly: Boolean,
        matchedQuery: String = "",
        targetSite: String = if (domesticOnly) "domestic" else "western",
        actressPrefix: String = if (domesticOnly) "國產" else "歐美"
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://xhamster.com/search/$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()

        val cardRegex = Regex(
            "\"title\":\"([^\"]{2,160})\"[^\\}]{0,420}\"pageURL\":\"(https://xhamster\\.com/videos/[^\"]+)\"[^\\}]{0,420}\"thumbURL\":\"(https?://[^\"]+)\""
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val title = unescapeJsonString(m.groupValues[1]).trim()
            val href = m.groupValues[2].replace("\\/", "/").trim()
            val cover = m.groupValues[3].replace("\\/", "/").trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title, matchedQuery)) continue
            val code = "XH-${(href.hashCode() and 0x7FFFFFFF).toString().take(7)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchPornhubChinese(
        query: String,
        categoryLabel: String,
        matchedQuery: String = ""
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://cn.pornhub.com/video/search?search=$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()

        val cardRegex = Regex(
            "href=\"(/view_video\\.php\\?viewkey=([a-zA-Z0-9]+))\"[^>]*data-poster=\"(https?://[^\"]+)\".*?alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val key = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
            val code = "PH-${key.take(8).uppercase(Locale.ROOT)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "國產精選",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://cn.pornhub.com$href",
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchPorn87Domestic(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://porn87.com/" else "https://porn87.com/main/tag?lineup=create_time&page=$page"
        return parsePorn87Html(httpGet(url).getOrDefault(""), categoryLabel)
    }

    private fun fetchPorn87Search(query: String, categoryLabel: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parsePorn87Html(httpGet("https://porn87.com/main/search?q=$encoded").getOrDefault(""), categoryLabel, query)
    }

    private fun parsePorn87Html(html: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "<a\\s+href=\"(/main/html\\?id=(\\d+))\"[^>]*>.*?<img[^>]+alt=\"([^\"]+)\"[^>]+src=\"([^\"]+)\"[^>]*>",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val id = m.groupValues[2].trim()
            val title = decodeHtml(m.groupValues[3]).trim()
            val cover = m.groupValues[4].trim()
            if (!isPureDomesticChinese(title, matchedQuery)) continue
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
            "<article[^>]*>(.*?)</article>",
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
            val dur = Regex("<span\\s+class=\"duration\">.*?</i>\\s*([^<]+)</span>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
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
        return parseKoreanPornMovieHtml(httpGet(url).getOrDefault(""))
    }

    private fun fetchKoreanPornMovieSearch(query: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parseKoreanPornMovieHtml(httpGet("https://koreanpornmovie.com/?s=$encoded").getOrDefault(""))
    }

    private fun parseKoreanPornMovieHtml(html: String): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val artRegex = Regex(
            "<article[^>]*>(.*?)</article>",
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
            val code = "KPM-${(href.hashCode() and 0x7FFFFFFF).toString().take(6)}"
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

    private fun fetchEporner(
        query: String,
        order: String,
        perPage: Int,
        categoryLabel: String,
        targetSite: String,
        actressPrefix: String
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
                    val lenMin = v.optString("length_min").trim()
                    val embed = v.optString("embed").trim()
                    val pageUrl = embed.ifBlank { v.optString("url").trim() }
                    add(
                        VideoCodeEntity(
                            code = "EP-$id",
                            actressName = if (lenMin.isNotBlank()) "$actressPrefix · $lenMin" else actressPrefix,
                            title = title,
                            category = categoryLabel,
                            coverUrl = thumb,
                            detailUrl = pageUrl,
                            sourceSite = targetSite
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchRedTube(
        query: String,
        categoryLabel: String,
        targetSite: String,
        actressPrefix: String
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.redtube.com/?data=redtube.Videos.searchVideos&output=json&search=$encoded"
        val raw = httpGet(url).getOrDefault("")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONObject(raw).optJSONArray("videos") ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until minOf(arr.length(), 20)) {
                    val v = arr.optJSONObject(i)?.optJSONObject("video") ?: continue
                    val id = v.optString("video_id").trim()
                    val title = v.optString("title").trim()
                    val pageUrl = v.optString("url").trim()
                    val thumb = v.optString("default_thumb").trim().ifBlank { v.optString("thumb").trim() }
                    val dur = v.optString("duration").trim()
                    if (id.isBlank() || title.isBlank() || pageUrl.isBlank()) continue
                    add(
                        VideoCodeEntity(
                            code = "RT-$id",
                            actressName = if (dur.isNotBlank()) "$actressPrefix · $dur" else actressPrefix,
                            title = title,
                            category = categoryLabel,
                            coverUrl = thumb,
                            detailUrl = pageUrl,
                            sourceSite = targetSite
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun fetchMadouClub(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://madou.club/" else "https://madou.club/page/$page"
        return parseMadouClubHtml(httpGet(url).getOrDefault(""), categoryLabel)
    }

    private fun fetchMadouClubSearch(query: String, categoryLabel: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parseMadouClubHtml(httpGet("https://madou.club/?s=$encoded").getOrDefault(""), categoryLabel, query)
    }

    private fun parseMadouClubHtml(html: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val artRegex = Regex("<article[^>]*>(.*?)</article>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in artRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val href = Regex("href=\"(https://madou\\.club/[^\"]+\\.html)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val cover = Regex("data-src=\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val titleRaw = Regex("<h2[^>]*><a[^>]*>([^<]+)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(chunk)?.groupValues?.get(1).orEmpty()
            val title = decodeHtml(titleRaw).trim()
            if (href.isBlank() || title.isBlank() || cover.isBlank()) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
            val code = "MD-${(href.hashCode() and 0x7FFFFFFF).toString().take(6)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "麻豆原創",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetch91Porny(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://91porny.com/" else "https://91porny.com/video/category/latest/$page"
        return parse91PornyHtml(httpGet(url).getOrDefault(""), categoryLabel)
    }

    private fun fetch91PornySearch(query: String, categoryLabel: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parse91PornyHtml(httpGet("https://91porny.com/search?keywords=$encoded").getOrDefault(""), categoryLabel, query)
    }

    private fun parse91PornyHtml(html: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "href=\"(/video/view/([a-z0-9]+))\".*?url\\(['\"]((?:https?:)?//[^'\"]+)['\"]\\).*?<a[^>]+class=\"title[^\"]*\"[^>]*>([^<]+)<",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val rawCover = m.groupValues[3].trim()
            val cover = if (rawCover.startsWith("//")) "https:$rawCover" else rawCover
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
            val code = "91P-${vid.take(8).uppercase(Locale.ROOT)}"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "91自拍",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://91porny.com$href",
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchTnaFlix(
        query: String,
        categoryLabel: String,
        domesticOnly: Boolean,
        matchedQuery: String = "",
        targetSite: String = if (domesticOnly) "domestic" else "western",
        actressPrefix: String = if (domesticOnly) "國產" else "歐美"
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://www.tnaflix.com/search?what=$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "href=\"(https://www\\.tnaflix\\.com/[^\"]+/video(\\d+)[^\"]*)\"[^>]*>\\s*<img[^>]+src=\"(https?://[^\"]+)\"[^>]*alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title, matchedQuery)) continue
            val code = "TNA-$vid"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchDrTuber(
        query: String,
        categoryLabel: String,
        domesticOnly: Boolean,
        matchedQuery: String = "",
        targetSite: String = if (domesticOnly) "domestic" else "western",
        actressPrefix: String = if (domesticOnly) "國產" else "歐美"
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://www.drtuber.com/search/videos/$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "href=\"(/video/(\\d+)/[^\"]+)\"[^>]*>.*?<img[^>]+src=\"(https?://[^\"]+)\"[^>]*alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (domesticOnly && !isPureDomesticChinese(title, matchedQuery)) continue
            val code = "DRT-$vid"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://www.drtuber.com$href",
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchAvBebe(page: Int, categoryLabel: String): List<VideoCodeEntity> {
        val url = if (page <= 1) "https://avbebe.com/" else "https://avbebe.com/page/$page"
        return parseAvBebeHtml(httpGet(url).getOrDefault(""), categoryLabel)
    }

    private fun fetchAvBebeSearch(query: String, categoryLabel: String): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        return parseAvBebeHtml(httpGet("https://avbebe.com/?s=$encoded").getOrDefault(""), categoryLabel, query)
    }

    private fun parseAvBebeHtml(html: String, categoryLabel: String, matchedQuery: String = ""): List<VideoCodeEntity> {
        if (html.isBlank()) return emptyList()
        val artRegex = Regex("<article[^>]*>(.*?)</article>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in artRegex.findAll(html)) {
            val chunk = m.groupValues[1]
            val href = Regex("href=\"(https://avbebe\\.com/archives/(\\d+))\"", RegexOption.IGNORE_CASE)
                .find(chunk) ?: continue
            val url = href.groupValues[1].trim()
            val id = href.groupValues[2].trim()
            val cover = Regex("data-src=\"(https?://[^\"]+)\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1)?.trim().orEmpty()
            val titleRaw = Regex("alt=\"([^\"]{3,160})\"", RegexOption.IGNORE_CASE)
                .find(chunk)?.groupValues?.get(1).orEmpty()
            val title = decodeHtml(titleRaw).trim()
            if (title.isBlank() || cover.isBlank()) continue
            if (!isPureDomesticChinese(title, matchedQuery)) continue
            val code = "AVB-$id"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = "華語精選",
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = url,
                    sourceSite = "domestic"
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchYouPorn(
        query: String,
        categoryLabel: String,
        targetSite: String,
        actressPrefix: String
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://www.youporn.com/search/?query=$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "href=\"(/watch/(\\d+)/[^\"]+)\"[^>]*>.*?data-src=\"(https?://[^\"]+)\"[^>]*alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            val code = "YP-$vid"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = "https://www.youporn.com$href",
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun fetchPornOne(
        query: String,
        categoryLabel: String,
        targetSite: String,
        actressPrefix: String
    ): List<VideoCodeEntity> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val html = httpGet("https://pornone.com/search?q=$encoded").getOrDefault("")
        if (html.isBlank()) return emptyList()
        val cardRegex = Regex(
            "href=\"(https://pornone\\.com/[^\"/]+/[^\"/]+/(\\d+)/)\".*?data-src=\"(https?://[^\"]+)\"[^>]*alt=\"([^\"]+)\"",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        )
        val out = linkedMapOf<String, VideoCodeEntity>()
        for (m in cardRegex.findAll(html)) {
            val href = m.groupValues[1].trim()
            val vid = m.groupValues[2].trim()
            val cover = m.groupValues[3].trim()
            val title = decodeHtml(m.groupValues[4]).trim()
            if (title.isBlank() || cover.isBlank()) continue
            val code = "PO-$vid"
            out.putIfAbsent(
                code,
                VideoCodeEntity(
                    code = code,
                    actressName = actressPrefix,
                    title = title,
                    category = categoryLabel,
                    coverUrl = cover,
                    detailUrl = href,
                    sourceSite = targetSite
                )
            )
        }
        return out.values.toList()
    }

    private fun unescapeJsonString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            if (raw[i] == '\\' && i + 5 < raw.length && raw[i + 1] == 'u') {
                val hex = raw.substring(i + 2, i + 6)
                val cp = hex.toIntOrNull(16)
                if (cp != null) {
                    sb.append(cp.toChar())
                    i += 6
                    continue
                }
            }
            if (raw[i] == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    '/', '"', '\\' -> {
                        sb.append(raw[i + 1])
                        i += 2
                        continue
                    }
                }
            }
            sb.append(raw[i])
            i++
        }
        return decodeHtml(sb.toString())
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
