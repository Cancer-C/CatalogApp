package com.example.avcatalog.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.jsoup.Jsoup
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

data class MagnetItem(
    val title: String,
    val magnetUrl: String,
    val size: String = "",
    val date: String = "",
    val isHd: Boolean = false,
    val hasSubtitle: Boolean = false,
    val seeders: Int = 0,
    val source: String = ""
)

data class RecognizedActorHit(
    val name: String,
    val confidence: String = "",
    val avatarUrl: String = "",
    val profileUrl: String = ""
)

data class ReverseSearchEngineLink(
    val name: String,
    val badge: String,
    val url: String
)

enum class WatchSourceStatus {
    UNKNOWN,
    AVAILABLE,
    NEEDS_VERIFICATION,
    NOT_FOUND
}

data class OnlineWatchSource(
    val name: String,
    val badge: String,
    val url: String,
    val status: WatchSourceStatus = WatchSourceStatus.UNKNOWN
)

data class RecognizedWebResult(
    val title: String,
    val url: String,
    val snippet: String = "",
    val engine: String = "",
    val detectedCode: String = ""
)

data class ImageRecognitionResult(
    val mode: String,
    val uploadedImageUrl: String = "",
    val detectedCodes: List<String> = emptyList(),
    val detectedActors: List<RecognizedActorHit> = emptyList(),
    val webResults: List<RecognizedWebResult> = emptyList(),
    val engineLinks: List<ReverseSearchEngineLink> = emptyList(),
    val statusMessage: String = "",
    val errors: List<String> = emptyList()
)

data class DirectoryEntry(
    val id: String = "",
    val name: String,
    val url: String,
    val type: String, // "片商" | "系列" | "導演"
    val note: String = ""
)

object FeatureToolsFetcher {
    private val btihRegex = Regex("""btih:([A-Fa-f0-9]{32,40})""")
    private val javCodeRegex = Regex("""\b([A-Z]{2,6}-?\d{2,5}|FC2-?PPV-?\d{5,8})\b""", RegexOption.IGNORE_CASE)
    private val gidRegex = Regex("""var\s+gid\s*=\s*(\d+)""")
    private val ucRegex = Regex("""var\s+uc\s*=\s*(\d+)""")
    private val imgVarRegex = Regex("""var\s+img\s*=\s*['"]([^'"]+)['"]""")

    val CURATED_STUDIOS: List<DirectoryEntry> = listOf(
        DirectoryEntry("s1", "S1 NO.1 STYLE", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/SSIS", "片商", "人氣頭牌大廠 (SONE/SSIS)"),
        DirectoryEntry("moodyz", "MOODYZ", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/MIDV", "片商", "綜合王牌片商 (MIDA/MIDV)"),
        DirectoryEntry("ideapocket", "IDEA POCKET", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/IPZZ", "片商", "單體美女專精 (IPZZ/IPX)"),
        DirectoryEntry("sod", "SOD Create", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/STARS", "片商", "企劃與專屬 (STARS/START)"),
        DirectoryEntry("prestige", "Prestige (蚊香社)", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/ABF", "片商", "素顏質感大廠 (ABF/ABW)"),
        DirectoryEntry("madonna", "Madonna", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/JUR", "片商", "人妻熟女第一廠 (JUR/JUQ)"),
        DirectoryEntry("attackers", "Attackers", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/ADN", "片商", "劇情張力名廠 (ADN/RBK)"),
        DirectoryEntry("faleno", "FALENO", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/FSDSS", "片商", "高清網路配信廠 (FSDSS)"),
        DirectoryEntry("ebody", "E-BODY", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/EBWH", "片商", "極品身材專精 (EBWH/EBOD)"),
        DirectoryEntry("kawaii", "kawaii*", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/CAWD", "片商", "美少女偶像系 (CAWD/CAWB)"),
        DirectoryEntry("premium", "PREMIUM", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/PRED", "片商", "熟練氣質大姐姐 (PRED)"),
        DirectoryEntry("oppai", "OPPAI", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/PPPE", "片商", "巨乳專屬名廠 (PPPE)"),
        DirectoryEntry("fitch", "Fitch", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/JUFE", "片商", "豐滿曲線專攻 (JUFE)"),
        DirectoryEntry("das", "DAS!", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/DASS", "片商", "重口劇情大廠 (DASS/DASD)"),
        DirectoryEntry("honnaka", "本中", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/HMN", "片商", "中出專門片商 (HMN/HND)"),
        DirectoryEntry("tameike", "溜池ゴロー", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/MEYD", "片商", "熟女人妻經典 (MEYD)"),
        DirectoryEntry("wanz", "WANZ FACTORY", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/WAAA", "片商", "人氣實戰系 (WAAA)"),
        DirectoryEntry("rookie", "ROOKIE", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/RKI", "片商", "豪華合集大廠 (RKI)"),
        DirectoryEntry("heyzo", "HEYZO (無碼)", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/uncensored/search/HEYZO", "片商", "高清無碼老廠"),
        DirectoryEntry("carib", "一本道 / 加勒比 (無碼)", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/uncensored", "片商", "無碼精選最新")
    )

    val CURATED_SERIES: List<DirectoryEntry> = listOf(
        DirectoryEntry("shinjin", "新人 NO.1 STYLE", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("新人")}", "系列", "各大廠王牌新人出道作"),
        DirectoryEntry("majiwaru", "交わる体液、濃密セックス", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("濃密セックス")}", "系列", "S1 招牌濃密系列"),
        DirectoryEntry("aibeya", "相部屋 NTR", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("相部屋")}", "系列", "出差同房經典題材"),
        DirectoryEntry("jikan", "時間停止", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("時間停止")}", "系列", "高人氣奇幻企劃系列"),
        DirectoryEntry("asedaku", "汗だく性交", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("汗だく")}", "系列", "熱汗激戰實感系列"),
        DirectoryEntry("shukan", "完全主觀 / ASMR", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("主観")}", "系列", "沉浸式第一人稱視角"),
        DirectoryEntry("ntr", "NTR / 寝取られ", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/NTR", "系列", "人氣劇情向系列"),
        DirectoryEntry("best", "BEST 精選合集", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/BEST", "系列", "8小時 / 12小時豪華合集"),
        DirectoryEntry("vr", "8K / VR 專區", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/VR", "系列", "超高畫質 VR 互動影片"),
        DirectoryEntry("sub", "中文字幕精選", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/genre/sub", "系列", "帶中文字幕熱門作品"),
        DirectoryEntry("kyonyu", "巨乳 / 爆乳", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("巨乳")}", "系列", "人氣身材題材"),
        DirectoryEntry("hitozuma", "人妻 / 熟女", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("人妻")}", "系列", "熟女劇情精選"),
        DirectoryEntry("seifuku", "制服 / 校園", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("制服")}", "系列", "制服美少女系列"),
        DirectoryEntry("ol", "OL / 職場", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/OL", "系列", "職場麗人系列"),
        DirectoryEntry("cosplay", "COSPLAY / 二次元", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/COS", "系列", "漫改與角色扮演"),
        DirectoryEntry("shirouto", "素人 / 初撮り", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("素人")}", "系列", "素人發掘企劃")
    )

    val CURATED_DIRECTORS: List<DirectoryEntry> = listOf(
        DirectoryEntry("mon", "紋℃", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("紋℃")}", "導演", "S1 / MOODYZ 頂級寫真風格名導"),
        DirectoryEntry("kyousei", "キョウセイ", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("キョウセイ")}", "導演", "高張力劇情名導"),
        DirectoryEntry("arashiyama", "嵐山みちる", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("嵐山みちる")}", "導演", "唯美光影與單體新作名導"),
        DirectoryEntry("tameike_d", "溜池ゴロー", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("溜池ゴロー")}", "導演", "熟女人妻界傳奇導演"),
        DirectoryEntry("zampa", "ZAMPA", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/ZAMPA", "導演", "高質感商業大片導演"),
        DirectoryEntry("tiger", "タイガー小堺", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("タイガー小堺")}", "導演", "節奏流暢人氣導演"),
        DirectoryEntry("mamezawa", "豆沢豆太郎", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("豆沢豆太郎")}", "導演", "S1 新人出道御用名導"),
        DirectoryEntry("samori", "さもあり", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("さもあり")}", "導演", "MOODYZ / kawaii 人氣名導"),
        DirectoryEntry("nikuson", "肉尊", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("肉尊")}", "導演", "高張力濃密系名導"),
        DirectoryEntry("dragon", "ドラゴン西川", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("ドラゴン西川")}", "導演", "經典劇情與角色塑造名導"),
        DirectoryEntry("sabakan", "サバ缶", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("サバ缶")}", "導演", "高產實戰系導演"),
        DirectoryEntry("kitorune", "きとるね川口", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${encode("きとるね川口")}", "導演", "Madonna 劇情系人氣名導")
    )

    fun mergeDirectories(cloud: List<DirectoryEntry>, curated: List<DirectoryEntry>): List<DirectoryEntry> {
        val map = linkedMapOf<String, DirectoryEntry>()
        for (item in cloud) {
            val key = ScriptConverter.foldForMatch(item.name)
            if (key.isNotEmpty() && key !in map) map[key] = item
        }
        for (item in curated) {
            val key = ScriptConverter.foldForMatch(item.name)
            if (key.isNotEmpty() && key !in map) map[key] = item
        }
        return map.values.toList()
    }

    suspend fun fetchDirectoryMovies(entry: DirectoryEntry): List<VideoCodeEntity> = withContext(Dispatchers.IO) {
        val origin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
        val candidateUrls = buildList {
            if (entry.url.startsWith("http")) add(entry.url)
            add("$origin/search/${encode(entry.name)}")
        }.distinct()

        val merged = linkedMapOf<String, VideoCodeEntity>()
        for (u in candidateUrls) {
            val parsed = runCatching {
                val html = JavBusFetcher.fetchHtml(u, connectMs = 8_000, readMs = 12_000)
                JavBusFetcher.parseMoviesFromHtml(html, u, fallbackActress = "")
            }.getOrDefault(emptyList())
            for (m in parsed) {
                val key = m.code.uppercase()
                if (key !in merged) {
                    val cleanActress = if (m.actressName == "未知女优") "" else m.actressName
                    val cat = listOf(m.category, entry.type, entry.name)
                        .flatMap { it.split(",") }
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .distinct()
                        .joinToString(",")
                    merged[key] = m.copy(actressName = cleanActress, category = cat)
                }
            }
            if (merged.size >= 24) break
        }
        merged.values.take(30)
    }

    suspend fun fetchMagnetLinks(
        rawCode: String,
        detailUrl: String = ""
    ): Pair<List<MagnetItem>, List<String>> = withContext(Dispatchers.IO) {
        val code = rawCode.trim().uppercase()
        if (code.isEmpty()) return@withContext emptyList<MagnetItem>() to listOf("請輸入番號")

        val byHash = linkedMapOf<String, MagnetItem>()
        val errors = mutableListOf<String>()

        fun addItem(item: MagnetItem) {
            val hash = btihRegex.find(item.magnetUrl)?.groupValues?.getOrNull(1)?.lowercase()
                ?: item.magnetUrl.lowercase()
            val prev = byHash[hash]
            if (prev == null || (item.hasSubtitle && !prev.hasSubtitle) || item.seeders > prev.seeders) {
                byHash[hash] = item
            }
        }

        // Source 1: JavBus AJAX magnet table
        val detailCandidates = JavBusFetcher.buildMovieDetailUrls(code, detailUrl)
        var javBusFetched = false
        for (pageUrl in detailCandidates.take(2)) {
            if (javBusFetched) break
            runCatching {
                val html = JavBusFetcher.fetchHtml(pageUrl, connectMs = 8_000, readMs = 12_000)
                val gid = gidRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
                if (gid.isNotBlank()) {
                    val uc = ucRegex.find(html)?.groupValues?.getOrNull(1) ?: "0"
                    val img = imgVarRegex.find(html)?.groupValues?.getOrNull(1).orEmpty()
                    val origin = originOf(pageUrl)
                    val floor = (100..999).random()
                    val ajaxUrl = "$origin/ajax/uncledatoolsbyajax.php?gid=$gid&lang=zh&img=${encode(img)}&uc=$uc&floor=$floor"
                    val ajaxHtml = httpGetWithHeaders(
                        url = ajaxUrl,
                        headers = mapOf(
                            "Referer" to pageUrl,
                            "X-Requested-With" to "XMLHttpRequest",
                            "Accept" to "*/*"
                        )
                    )
                    val parsed = parseJavBusMagnetHtml(ajaxHtml)
                    parsed.forEach { addItem(it) }
                    if (parsed.isNotEmpty()) javBusFetched = true
                }
            }.onFailure { err ->
                errors += "JavBus: ${err.message}"
            }
        }

        // Source 2: Sukebei Nyaa RSS (reliable global magnet index with size & seeders)
        val nyaaUrls = listOf(
            "https://sukebei.nyaa.si/?page=rss&q=${encode(code)}&c=2_2",
            "https://sukebei.nyaa.si/?page=rss&q=${encode(code)}"
        )
        for (rssUrl in nyaaUrls) {
            val countBefore = byHash.size
            runCatching {
                val xml = httpGetWithHeaders(
                    url = rssUrl,
                    headers = mapOf("Accept" to "application/rss+xml, application/xml, text/xml")
                )
                parseNyaaRssXml(xml).forEach { addItem(it) }
            }.onFailure { err ->
                errors += "Nyaa: ${err.message}"
            }
            if (byHash.size > countBefore) break
        }

        val sorted = byHash.values.sortedWith(
            compareByDescending<MagnetItem> { it.hasSubtitle }
                .thenByDescending { it.isHd }
                .thenByDescending { it.seeders }
        )
        sorted to errors
    }

    fun parseJavBusMagnetHtml(html: String): List<MagnetItem> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse("<table>$html</table>", SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
        val results = mutableListOf<MagnetItem>()
        for (tr in doc.select("tr")) {
            val magnetAnchor = tr.selectFirst("a[href^=magnet:]") ?: continue
            val magnetUrl = magnetAnchor.attr("href").trim()
            if (!magnetUrl.startsWith("magnet:")) continue
            val tds = tr.select("td")
            val rowText = tr.text()
            val title = magnetAnchor.text().replace(Regex("\\s+"), " ").trim()
            val size = tds.getOrNull(1)?.text()?.trim().orEmpty()
            val date = tds.getOrNull(2)?.text()?.trim().orEmpty()
            val isHd = rowText.contains("高清") || rowText.contains("HD", ignoreCase = true) || rowText.contains("1080")
            val hasSub = rowText.contains("字幕") || rowText.contains("-C", ignoreCase = true) || rowText.contains("中文")
            results += MagnetItem(
                title = title.ifBlank { "磁力資源" },
                magnetUrl = magnetUrl,
                size = size,
                date = date,
                isHd = isHd,
                hasSubtitle = hasSub,
                source = "JavBus"
            )
        }
        return results
    }

    fun parseNyaaRssXml(xml: String): List<MagnetItem> {
        if (xml.isBlank() || !xml.contains("<item>")) return emptyList()
        val itemRegex = Regex("""<item>(.*?)</item>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
        fun extractTag(block: String, tag: String): String {
            val m = Regex("""<$tag[^>]*>(.*?)</$tag>""", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                .find(block) ?: return ""
            return m.groupValues[1]
                .replace("<![CDATA[", "")
                .replace("]]>", "")
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .trim()
        }

        val items = mutableListOf<MagnetItem>()
        for (match in itemRegex.findAll(xml)) {
            val block = match.groupValues[1]
            val title = extractTag(block, "title")
            val hash = extractTag(block, "nyaa:infoHash").trim()
            if (hash.length < 32) continue
            val size = extractTag(block, "nyaa:size")
            val seeders = extractTag(block, "nyaa:seeders").toIntOrNull() ?: 0
            val pubDate = extractTag(block, "pubDate").take(16)
            val magnet = "magnet:?xt=urn:btih:$hash&dn=${encode(title)}"
            val isHd = title.contains("1080", true) || title.contains("FHD", true) || title.contains("HD", true) || title.contains("4K", true)
            val hasSub = title.contains("-C", true) || title.contains("字幕") || title.contains("中文") || title.contains("sub", true)
            items += MagnetItem(
                title = title.ifBlank { hash },
                magnetUrl = magnet,
                size = size,
                date = pubDate,
                isHd = isHd,
                hasSubtitle = hasSub,
                seeders = seeders,
                source = "Sukebei"
            )
            if (items.size >= 25) break
        }
        return items
    }

    suspend fun recognizeFromImageUri(
        context: Context,
        uri: Uri,
        mode: String,
        resolver: ActressNameResolver
    ): ImageRecognitionResult = withContext(Dispatchers.IO) {
        val detectedCodes = LinkedHashSet<String>()
        val detectedActors = linkedMapOf<String, RecognizedActorHit>()
        val errors = mutableListOf<String>()

        // 1. Extract code from filename if present (e.g., IPZZ-965_01.jpg)
        val fileName = resolveDisplayName(context, uri)
        extractCodesFromText(fileName).forEach { detectedCodes += it }
        resolver.findMentionedActresses(fileName, limit = 3).forEach { name ->
            detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = "文件名命中"))
        }

        // 2. Decode & compress image to JPEG (max 1024px)
        val jpegBytes = runCatching { decodeAndCompressJpeg(context, uri, maxSide = 1024) }
            .onFailure { errors += "圖片讀取失敗：${it.message}" }
            .getOrNull()

        if (jpegBytes == null || jpegBytes.isEmpty()) {
            return@withContext ImageRecognitionResult(
                mode = mode,
                detectedCodes = detectedCodes.toList(),
                detectedActors = detectedActors.values.toList(),
                engineLinks = buildEngineLinks(""),
                statusMessage = "無法讀取所選圖片，請重試",
                errors = errors
            )
        }

        // 3. Direct AV Face Recognition via XSList (works great for 識演員 & screenshots with faces)
        val webResults = mutableListOf<RecognizedWebResult>()
        val seenWebUrls = HashSet<String>()

        fun addWebResult(res: RecognizedWebResult) {
            if (res.title.isBlank() || res.url.isBlank()) return
            if (seenWebUrls.add(res.url)) webResults += res
        }

        runCatching {
            val xsHtml = multipartUpload(
                url = "https://xslist.org/search/pic",
                fieldName = "file",
                fileName = "query.jpg",
                mimeType = "image/jpeg",
                bytes = jpegBytes,
                extraHeaders = mapOf("Referer" to "https://xslist.org/zh")
            )
            val parsedActors = parseXsListActors(xsHtml)
            parsedActors.forEach { hit ->
                val clean = JavBusFetcher.cleanActressName(hit.name)
                if (clean.isNotBlank()) {
                    detectedActors.putIfAbsent(clean, hit.copy(name = clean))
                    if (hit.profileUrl.startsWith("http")) {
                        addWebResult(
                            RecognizedWebResult(
                                title = "女優匹配：$clean",
                                url = hit.profileUrl,
                                snippet = "XSList 人臉識別命中",
                                engine = "XSList"
                            )
                        )
                    }
                }
            }
        }.onFailure { err ->
            errors += "XSList人臉: ${err.message}"
        }

        // 4. Upload image to temporary anonymous host so SauceNAO / Yandex can inspect it directly
        val uploadedUrl = uploadToTempImageHost(jpegBytes, errors)

        // 5. Query SauceNAO & Yandex directly in the background and extract real results
        if (uploadedUrl.isNotBlank()) {
            collectReverseSearchFromUrl(uploadedUrl, resolver, detectedCodes, detectedActors, ::addWebResult, errors)
        }

        val engineLinks = buildEngineLinks(uploadedUrl)
        val statusMsg = when {
            detectedCodes.isNotEmpty() || detectedActors.isNotEmpty() || webResults.isNotEmpty() ->
                "已識別：${detectedCodes.size} 個番號 · ${detectedActors.size} 位演員 · ${webResults.size} 條匹配結果"
            uploadedUrl.isNotBlank() ->
                "已完成自動檢索，未直接解析到文字番號；點擊下方按鈕可在內置視窗使用 AVScan / Whos.TV / XSList 識別"
            else ->
                "自動識別未命中，請確認網路連線或更換更清晰的封面/臉部截圖"
        }

        ImageRecognitionResult(
            mode = mode,
            uploadedImageUrl = uploadedUrl,
            detectedCodes = detectedCodes.toList(),
            detectedActors = detectedActors.values.toList(),
            webResults = webResults.take(20),
            engineLinks = engineLinks,
            statusMessage = statusMsg,
            errors = errors
        )
    }

    suspend fun recognizeFromImageUrl(
        rawUrl: String,
        mode: String,
        resolver: ActressNameResolver
    ): ImageRecognitionResult = withContext(Dispatchers.IO) {
        val cleanUrl = rawUrl.trim()
        val detectedCodes = LinkedHashSet<String>()
        val detectedActors = linkedMapOf<String, RecognizedActorHit>()
        val webResults = mutableListOf<RecognizedWebResult>()
        val seenWebUrls = HashSet<String>()
        val errors = mutableListOf<String>()

        fun addWebResult(res: RecognizedWebResult) {
            if (res.title.isBlank() || res.url.isBlank()) return
            if (seenWebUrls.add(res.url)) webResults += res
        }

        extractCodesFromText(cleanUrl).forEach { detectedCodes += it }
        resolver.findMentionedActresses(cleanUrl, limit = 3).forEach { name ->
            detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = "連結命中"))
        }

        if (cleanUrl.startsWith("http")) {
            collectReverseSearchFromUrl(cleanUrl, resolver, detectedCodes, detectedActors, ::addWebResult, errors)
        }

        ImageRecognitionResult(
            mode = mode,
            uploadedImageUrl = cleanUrl,
            detectedCodes = detectedCodes.toList(),
            detectedActors = detectedActors.values.toList(),
            webResults = webResults.take(20),
            engineLinks = buildEngineLinks(cleanUrl),
            statusMessage = if (detectedCodes.isNotEmpty() || detectedActors.isNotEmpty() || webResults.isNotEmpty()) {
                "已識別：${detectedCodes.size} 個番號 · ${detectedActors.size} 位演員 · ${webResults.size} 條匹配結果"
            } else {
                "已完成檢索，暫未直接解析到匹配番號"
            },
            errors = errors
        )
    }

    private fun collectReverseSearchFromUrl(
        imageUrl: String,
        resolver: ActressNameResolver,
        detectedCodes: LinkedHashSet<String>,
        detectedActors: LinkedHashMap<String, RecognizedActorHit>,
        addWebResult: (RecognizedWebResult) -> Unit,
        errors: MutableList<String>
    ) {
        val enc = encode(imageUrl)

        // Source A: SauceNAO
        runCatching {
            val sauceUrl = "https://saucenao.com/search.php?url=$enc"
            val html = httpGetWithHeaders(sauceUrl, mapOf("Referer" to "https://saucenao.com/"))
            val doc = Jsoup.parse(html, sauceUrl)
            for (row in doc.select(".resulttablecontent, .result")) {
                val title = row.selectFirst(".resulttitle")?.text().orEmpty().trim()
                val body = row.selectFirst(".resultcontentcolumn")?.text().orEmpty().trim()
                val sim = row.selectFirst(".resultsimilarityinfo")?.text().orEmpty().trim()
                val link = row.selectFirst("a[href^=http]")?.absUrl("href").orEmpty().trim()
                val combined = "$title $body".trim()
                if (combined.length < 4) continue
                val codes = extractCodesFromText(combined)
                codes.forEach { detectedCodes += it }
                resolver.findMentionedActresses(combined, limit = 3).forEach { name ->
                    detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = sim.ifBlank { "SauceNAO" }))
                }
                if (link.startsWith("http")) {
                    addWebResult(
                        RecognizedWebResult(
                            title = title.ifBlank { body.take(60) },
                            url = link,
                            snippet = listOf(sim, body.take(90)).filter { it.isNotBlank() }.joinToString(" · "),
                            engine = "SauceNAO",
                            detectedCode = codes.firstOrNull().orEmpty()
                        )
                    )
                }
            }
            val fullText = doc.text()
            extractCodesFromText(fullText).take(6).forEach { detectedCodes += it }
            resolver.findMentionedActresses(fullText, limit = 4).forEach { name ->
                detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = "SauceNAO"))
            }
        }.onFailure { err ->
            errors += "SauceNAO: ${err.message}"
        }

        // Source B: Yandex Images
        runCatching {
            val yandexUrl = "https://yandex.com/images/search?rpt=imageview&url=$enc"
            val html = httpGetWithHeaders(yandexUrl, mapOf("Referer" to "https://yandex.com/images/"))
            val doc = Jsoup.parse(html, yandexUrl)
            for (el in doc.select("a.Link[href^=http], .CbirSites-Item")) {
                val a = if (el.tagName().equals("a", true)) el else el.selectFirst("a[href^=http]")
                val href = a?.absUrl("href").orEmpty().trim()
                if (href.isEmpty() || href.contains("yandex.", true)) continue
                val title = el.selectFirst(".CbirSites-ItemTitle")?.text().orEmpty()
                    .ifBlank { a?.text().orEmpty() }
                    .replace(Regex("\\s+"), " ").trim()
                val desc = el.selectFirst(".CbirSites-ItemDescription")?.text().orEmpty().trim()
                if (title.length < 4) continue
                val codes = extractCodesFromText("$title $desc")
                codes.forEach { detectedCodes += it }
                resolver.findMentionedActresses("$title $desc", limit = 2).forEach { name ->
                    detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = "Yandex"))
                }
                addWebResult(
                    RecognizedWebResult(
                        title = title.take(90),
                        url = href,
                        snippet = desc.take(100),
                        engine = "Yandex",
                        detectedCode = codes.firstOrNull().orEmpty()
                    )
                )
            }
            val fullText = doc.text()
            extractCodesFromText(fullText).take(8).forEach { detectedCodes += it }
            resolver.findMentionedActresses(fullText, limit = 4).forEach { name ->
                detectedActors.putIfAbsent(name, RecognizedActorHit(name = name, confidence = "Yandex"))
            }
        }.onFailure { err ->
            errors += "Yandex: ${err.message}"
        }
    }

    fun buildEngineLinks(imageUrl: String): List<ReverseSearchEngineLink> {
        return listOf(
            ReverseSearchEngineLink(
                name = "AVScan 以圖識片",
                badge = "專識番號",
                url = "https://avscan.cc/zh/"
            ),
            ReverseSearchEngineLink(
                name = "Whos.TV 以圖識女優",
                badge = "人臉識別",
                url = "https://whos.tv/"
            ),
            ReverseSearchEngineLink(
                name = "XSList AV 人臉識演員",
                badge = "專識女優",
                url = "https://xslist.org/zh"
            )
        )
    }

    private fun isPlayableDetailUrl(rawUrl: String): Boolean {
        val u = rawUrl.trim().lowercase()
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
        val infoOnlyHosts = listOf("javbus", "javdb", "javlibrary", "dmm.co.jp", "adult.contents.fc2.com")
        if (infoOnlyHosts.any { it in u }) return false
        return true
    }

    private fun siteNameForUrl(rawUrl: String): String {
        val host = runCatching { URL(rawUrl).host.lowercase() }.getOrDefault("")
        return when {
            "missav" in host -> "MissAV"
            "jable" in host -> "Jable"
            "javct" in host -> "JavCT"
            "jav.guru" in host -> "JavGuru"
            "javmix" in host -> "JavMix"
            "javmost" in host -> "JavMost"
            "rou.video" in host -> "RouVideo"
            "avbebe" in host -> "AvBebe"
            "madou.club" in host -> "MadouClub"
            "91porny" in host -> "91Porny"
            "avtop10" in host -> "AvTop10"
            "porn87" in host -> "Porn87"
            "sexkbj" in host -> "SexKBJ"
            "koreanpornmovie" in host -> "KoreanPorn"
            "xvideos" in host -> "XVideos"
            "xnxx" in host -> "XNXX"
            "xhamster" in host -> "xHamster"
            "tnaflix" in host -> "TNAFlix"
            "drtuber" in host -> "DrTuber"
            "youporn" in host -> "YouPorn"
            "pornone" in host -> "PornOne"
            "pornhub" in host -> "Pornhub"
            "eporner" in host -> "Eporner"
            "redtube" in host -> "RedTube"
            host.isNotBlank() -> host.removePrefix("www.").substringBefore('.').replaceFirstChar { it.uppercase() }
            else -> "原站"
        }
    }

    fun buildOnlineWatchSources(rawCode: String, detailUrl: String = ""): List<OnlineWatchSource> {
        val cleanUrl = detailUrl.trim()
        if (isPlayableDetailUrl(cleanUrl)) {
            return listOf(
                OnlineWatchSource(
                    name = siteNameForUrl(cleanUrl),
                    badge = "原站播放",
                    url = cleanUrl,
                    status = WatchSourceStatus.AVAILABLE
                )
            )
        }
        return emptyList()
    }

    private fun fetchUrlBody(
        url: String,
        cookieProvider: (String) -> String? = { null },
        connectTimeoutMs: Int = 4_500,
        readTimeoutMs: Int = 5_000
    ): Pair<Int, String> {
        return runCatching {
            val cookie = cookieProvider(url).orEmpty()
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                instanceFollowRedirects = true
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                )
                if (cookie.isNotBlank()) {
                    setRequestProperty("Cookie", cookie)
                }
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "zh-TW,zh;q=0.9,ja;q=0.8,en;q=0.7")
            }
            val statusCode = conn.responseCode
            val body = runCatching {
                val stream = if (statusCode in 200..299) conn.inputStream else conn.errorStream
                stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            }.getOrDefault("")
            conn.disconnect()
            statusCode to body
        }.getOrDefault(0 to "")
    }

    private fun looksLikeDirectAvCode(raw: String): Boolean {
        val up = raw.trim().uppercase()
        if (up.isBlank() || up.any { it.code in 0x4E00..0x9FFF }) return false
        return Regex("^[A-Z0-9]{2,8}[-_]?\\d{2,7}$").matches(up) || up.startsWith("FC2")
    }

    /**
     * Dynamically probes all supported video sites in parallel and ONLY returns sites
     * that actually matched the requested code/keyword (or the item's own playable detailUrl).
     * MissAV is always sorted first whenever it matches.
     */
    suspend fun probeOnlineWatchSources(
        rawCode: String,
        detailUrl: String = "",
        cookieProvider: (String) -> String? = { null }
    ): List<OnlineWatchSource> = withContext(Dispatchers.IO) {
        val query = rawCode.trim()
        val cleanDetail = detailUrl.trim()
        val hits = mutableListOf<Pair<Int, OnlineWatchSource>>()

        if (isPlayableDetailUrl(cleanDetail)) {
            hits += 95 to OnlineWatchSource(
                name = siteNameForUrl(cleanDetail),
                badge = "原站播放",
                url = cleanDetail,
                status = WatchSourceStatus.AVAILABLE
            )
        }

        if (query.isEmpty()) {
            return@withContext hits.map { it.second }
        }

        val codeUp = query.uppercase()
        val codeLow = query.lowercase()
        val noDash = codeLow.replace("-", "").replace("_", "")
        val encoded = URLEncoder.encode(query, "UTF-8")
        val syntheticPrefixes = listOf(
            "KBJ-", "KPM-", "XV-", "XN-", "XH-", "EP-", "RT-", "PH-",
            "ROU-", "P87-", "91P-", "AVB-", "DRT-", "TNA-", "YP-", "PO-", "CN-", "EU-", "KR-"
        )
        val isSyntheticId = syntheticPrefixes.any { codeUp.startsWith(it) }
        if (isSyntheticId && hits.isNotEmpty()) {
            return@withContext hits.map { it.second }
        }
        val isAvCode = looksLikeDirectAvCode(query) && !isSyntheticId

        val probed: List<Pair<Int, OnlineWatchSource>?> = coroutineScope {
            val jobs = mutableListOf<kotlinx.coroutines.Deferred<Pair<Int, OnlineWatchSource>?>>()

            // 1. MissAV (ALWAYS priority 100 when found)
            if (isAvCode) {
                jobs += async(Dispatchers.IO) {
                    val url = "https://missav.ws/cn/$codeLow"
                    val (sc, body) = fetchUrlBody(url, cookieProvider)
                    val low = body.lowercase()
                    val is404 = sc == 404 || "找不到頁面" in low || "找不到页面" in low || "page not found" in low
                    if (sc in 200..299 && !is404 && (codeLow in low || noDash in low)) {
                        100 to OnlineWatchSource("MissAV", "中字線路", url, WatchSourceStatus.AVAILABLE)
                    } else null
                }
                // 2. Jable
                jobs += async(Dispatchers.IO) {
                    val url = "https://jable.tv/videos/$codeLow/"
                    val (sc, body) = fetchUrlBody(url, cookieProvider)
                    val low = body.lowercase()
                    val is404 = sc == 404 || "外太空也沒找到" in low || "404" in low.take(2500)
                    if (sc in 200..299 && !is404 && (codeLow in low || noDash in low)) {
                        80 to OnlineWatchSource("Jable", "高清直連", url, WatchSourceStatus.AVAILABLE)
                    } else null
                }
                // 3. JavCT
                jobs += async(Dispatchers.IO) {
                    val searchUrl = "https://javct.net/search/$encoded"
                    val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                    if (sc in 200..299) {
                        val m = Regex("href=\"(https://javct\\.net/v/[^\"]+|/v/[^\"]+)\"", RegexOption.IGNORE_CASE)
                            .findAll(body)
                            .map { it.groupValues[1] }
                            .firstOrNull { u ->
                                val ul = u.lowercase()
                                codeLow in ul || noDash in ul.replace("-", "")
                            }
                        if (m != null) {
                            val full = if (m.startsWith("http")) m else "https://javct.net$m"
                            75 to OnlineWatchSource("JavCT", "可播放", full, WatchSourceStatus.AVAILABLE)
                        } else null
                    } else null
                }
                // 3b. JavGuru
                jobs += async(Dispatchers.IO) {
                    val searchUrl = "https://jav.guru/?s=$encoded"
                    val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                    if (sc in 200..299) {
                        val m = Regex("href=\"(https://jav\\.guru/\\d+/[^\"]+)\"", RegexOption.IGNORE_CASE)
                            .findAll(body)
                            .map { it.groupValues[1] }
                            .firstOrNull { u ->
                                val ul = u.lowercase()
                                codeLow in ul || noDash in ul.replace("-", "")
                            }
                        if (m != null) {
                            74 to OnlineWatchSource("JavGuru", "可播放", m, WatchSourceStatus.AVAILABLE)
                        } else null
                    } else null
                }
                // 3c. JavMix
                jobs += async(Dispatchers.IO) {
                    val searchUrl = "https://javmix.tv/?s=$encoded"
                    val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                    if (sc in 200..299) {
                        val m = Regex("href=\"(https://javmix\\.tv/video/[^\"]+)\"", RegexOption.IGNORE_CASE)
                            .findAll(body)
                            .map { it.groupValues[1] }
                            .firstOrNull { u ->
                                val ul = u.lowercase()
                                codeLow in ul || noDash in ul.replace("-", "")
                            }
                        if (m != null) {
                            73 to OnlineWatchSource("JavMix", "可播放", m, WatchSourceStatus.AVAILABLE)
                        } else null
                    } else null
                }
                // 3d. JavMost
                jobs += async(Dispatchers.IO) {
                    val url = "https://www5.javmost.com/$codeUp/"
                    val (sc, body) = fetchUrlBody(url, cookieProvider)
                    val low = body.lowercase()
                    if (sc in 200..299 && (codeLow in low || noDash in low) && "404" !in low.take(2000)) {
                        72 to OnlineWatchSource("JavMost", "可播放", url, WatchSourceStatus.AVAILABLE)
                    } else null
                }
            }

            // 4. RouVideo (Chinese domestic / 探花 / 麻豆 / 自拍)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://rou.video/search?q=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<a[^>]+href=\"(/v/[a-zA-Z0-9_-]+)\"[^>]*>.*?alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || query.length >= 2 && query.lowercase() in t
                        }
                    if (m != null) {
                        70 to OnlineWatchSource("RouVideo", "可播放", "https://rou.video${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 5. AvTop10 (Chinese domestic / Madou / JAV)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://avtop10.com/search/$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<a\\s+href=\"(/[^\"/]{3,40})\"\\s+alt=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val href = match.groupValues[1]
                            val alt = match.groupValues[2].lowercase()
                            !href.startsWith("/actresses") && !href.startsWith("/genres") &&
                                (codeLow in alt || noDash in alt.replace("-", "") || codeLow in href.lowercase())
                        }
                    if (m != null) {
                        68 to OnlineWatchSource("AvTop10", "可播放", "https://avtop10.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 6. SexKBJ (Korean BJ)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://sexkbj.com/?s=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<a\\s+href=\"(https://sexkbj\\.com/[^\"]+/)\"[^>]*title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val u = match.groupValues[1].lowercase()
                            val t = match.groupValues[2].lowercase()
                            !u.contains("/category/") && !u.contains("/tag/") && !u.contains("/page/") &&
                                (codeLow in t || noDash in t.replace("-", "") || codeLow in u || (query.length >= 2 && query.lowercase() in t))
                        }
                    if (m != null) {
                        64 to OnlineWatchSource("SexKBJ", "韓國線路", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 7. KoreanPornMovie (Korean)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://koreanpornmovie.com/?s=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<a[^>]+href=\"(https://koreanpornmovie\\.com/[^\"]+/)\"[^>]*title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val u = match.groupValues[1].lowercase()
                            val t = match.groupValues[2].lowercase()
                            !u.contains("/category/") && !u.contains("/tag/") && !u.contains("/page/") &&
                                (codeLow in t || noDash in t.replace("-", "") || codeLow in u || (query.length >= 2 && query.lowercase() in t))
                        }
                    if (m != null) {
                        62 to OnlineWatchSource("KoreanPorn", "韓國線路", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 8. XVideos (Multi-region)
            jobs += async(Dispatchers.IO) {
                val qParam = if (query.any { it.code in 0x4E00..0x9FFF } && query.length >= 2) {
                    URLEncoder.encode("\"$query\"", "UTF-8")
                } else encoded
                val searchUrl = "https://www.xvideos.com/?k=$qParam"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<p class=\"title\"><a href=\"(/video[^\"\\s]+)\" title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || query.lowercase() in t
                        }
                    if (m != null) {
                        60 to OnlineWatchSource("XVideos", "可播放", "https://www.xvideos.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 9. XNXX (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://www.xnxx.com/search/$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("<p><a href=\"(/video-[^\"]+)\" title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || query.lowercase() in t
                        }
                    if (m != null) {
                        58 to OnlineWatchSource("XNXX", "可播放", "https://www.xnxx.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 10. xHamster (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://xhamster.com/search/$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("\"title\":\"([^\"]{2,140})\"[^\\}]{0,400}\"pageURL\":\"(https://xhamster\\.com/videos/[^\"]+)\"")
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[1].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || query.lowercase() in t
                        }
                    if (m != null) {
                        56 to OnlineWatchSource("xHamster", "可播放", m.groupValues[2], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 11. Eporner API (Multi-region)
            jobs += async(Dispatchers.IO) {
                val apiUrl = "https://www.eporner.com/api/v2/video/search/?query=$encoded&per_page=3&format=json"
                val (sc, body) = fetchUrlBody(apiUrl, cookieProvider)
                if (sc in 200..299 && body.startsWith("{")) {
                    val arr = runCatching { JSONObject(body).optJSONArray("videos") }.getOrNull()
                    if (arr != null && arr.length() > 0) {
                        var hitUrl = ""
                        for (i in 0 until arr.length()) {
                            val obj = arr.optJSONObject(i) ?: continue
                            val t = obj.optString("title", "").lowercase()
                            val u = obj.optString("url", "")
                            if (u.startsWith("http") && (codeLow in t || noDash in t.replace("-", "") || query.lowercase() in t)) {
                                hitUrl = u
                                break
                            }
                        }
                        if (hitUrl.isNotBlank()) {
                            54 to OnlineWatchSource("Eporner", "高清", hitUrl, WatchSourceStatus.AVAILABLE)
                        } else null
                    } else null
                } else null
            }

            // 12. MadouClub (Chinese Domestic / 麻豆 / 探花)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://madou.club/?s=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(https://madou\\.club/[^\"]+\\.html)\"[^>]*>.*?<h2[^>]*><a[^>]*>([^<]+)</a>", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        66 to OnlineWatchSource("MadouClub", "國產線路", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 13. 91Porny (Chinese Domestic / 91 / 探花)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://91porny.com/search?keywords=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(/video/view/[a-z0-9]+)\"[^>]*>([^<]{2,120})<", RegexOption.IGNORE_CASE)
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        65 to OnlineWatchSource("91Porny", "國產線路", "https://91porny.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 14. TNAFlix (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://www.tnaflix.com/search?what=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(https://www\\.tnaflix\\.com/[^\"]+/video\\d+[^\"]*)\"[^>]*>\\s*<img[^>]+alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        53 to OnlineWatchSource("TNAFlix", "可播放", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 15. DrTuber (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://www.drtuber.com/search/videos/$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(/video/\\d+/[^\"]+)\"[^>]*>.*?<img[^>]+alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        52 to OnlineWatchSource("DrTuber", "可播放", "https://www.drtuber.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 16. AvBebe (Chinese Domestic / 探花 / 華語AV / JAV)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://avbebe.com/?s=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(https://avbebe\\.com/archives/\\d+)\"[^>]*>.*?alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        67 to OnlineWatchSource("AvBebe", "華語線路", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 17. YouPorn (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://www.youporn.com/search/?query=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(/watch/\\d+/[^\"]+)\"[^>]*>.*?alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        51 to OnlineWatchSource("YouPorn", "可播放", "https://www.youporn.com${m.groupValues[1]}", WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            // 18. PornOne (Multi-region)
            jobs += async(Dispatchers.IO) {
                val searchUrl = "https://pornone.com/search?q=$encoded"
                val (sc, body) = fetchUrlBody(searchUrl, cookieProvider)
                if (sc in 200..299) {
                    val m = Regex("href=\"(https://pornone\\.com/[^\"/]+/[^\"/]+/\\d+/)\"[^>]*>.*?alt=\"([^\"]+)\"", setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE))
                        .findAll(body)
                        .firstOrNull { match ->
                            val t = match.groupValues[2].lowercase()
                            codeLow in t || noDash in t.replace("-", "") || (query.length >= 2 && query.lowercase() in t)
                        }
                    if (m != null) {
                        50 to OnlineWatchSource("PornOne", "可播放", m.groupValues[1], WatchSourceStatus.AVAILABLE)
                    } else null
                } else null
            }

            jobs.map { runCatching { it.await() }.getOrNull() }
        }

        probed.filterNotNull().forEach { hits += it }

        // Deduplicate by site name (keep highest priority, e.g. MissAV first, then 原站播放)
        val deduped = linkedMapOf<String, Pair<Int, OnlineWatchSource>>()
        hits.sortedByDescending { it.first }.forEach { pair ->
            val key = pair.second.name.lowercase()
            deduped.putIfAbsent(key, pair)
        }
        deduped.values.sortedByDescending { it.first }.map { it.second }
    }

    fun extractCodesFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        val out = LinkedHashSet<String>()
        for (m in javCodeRegex.findAll(text.uppercase())) {
            val raw = m.groupValues[1]
            val normalized = normalizeCode(raw)
            if (normalized.startsWith("FC2-PPV-") || JavBusFetcher.isLikelyJavCode(normalized)) {
                out += normalized
            }
        }
        return out.toList()
    }

    private fun normalizeCode(raw: String): String {
        val up = raw.trim().uppercase()
        if (up.startsWith("FC2")) {
            val digits = up.substring(3).filter { it.isDigit() }
            return if (digits.isNotEmpty()) "FC2-PPV-$digits" else up
        }
        if ('-' in up) return up
        val letters = up.takeWhile { it.isLetter() }
        val digits = up.dropWhile { it.isLetter() }
        return if (letters.isNotEmpty() && digits.isNotEmpty()) "$letters-$digits" else up
    }

    private fun parseXsListActors(html: String): List<RecognizedActorHit> {
        if (html.isBlank()) return emptyList()
        val doc = Jsoup.parse(html, "https://xslist.org")
        val hits = mutableListOf<RecognizedActorHit>()
        val seen = HashSet<String>()
        for (a in doc.select("a[href*=/model/]")) {
            val href = a.absUrl("href").trim()
            val img = a.selectFirst("img")
            val name = listOf(
                a.text(),
                a.attr("title"),
                img?.attr("alt").orEmpty()
            ).map { it.replace(Regex("\\s+"), " ").trim() }
                .firstOrNull { it.length in 2..32 && !it.startsWith("http") }
                .orEmpty()
            if (name.isEmpty() || !seen.add(name)) continue
            val avatar = listOf(
                img?.absUrl("data-src").orEmpty(),
                img?.absUrl("src").orEmpty()
            ).firstOrNull { it.startsWith("http") }.orEmpty()
            hits += RecognizedActorHit(
                name = name,
                confidence = "人臉匹配",
                avatarUrl = avatar,
                profileUrl = href
            )
            if (hits.size >= 8) break
        }
        return hits
    }

    private fun uploadToTempImageHost(jpegBytes: ByteArray, errors: MutableList<String>): String {
        // Host 1: uguu.se (fast temporary anonymous upload, returns JSON)
        runCatching {
            val resp = multipartUpload(
                url = "https://uguu.se/upload",
                fieldName = "files[]",
                fileName = "preview.jpg",
                mimeType = "image/jpeg",
                bytes = jpegBytes
            )
            val root = JSONObject(resp)
            val files = root.optJSONArray("files")
            val u = files?.optJSONObject(0)?.optString("url").orEmpty().trim()
            if (u.startsWith("http")) return u
        }.onFailure { errors += "圖床1(uguu): ${it.message}" }

        // Host 2: catbox.moe
        runCatching {
            val resp = multipartUpload(
                url = "https://catbox.moe/user/api.php",
                fieldName = "fileToUpload",
                fileName = "preview.jpg",
                mimeType = "image/jpeg",
                bytes = jpegBytes,
                formFields = mapOf("reqtype" to "fileupload")
            ).trim()
            if (resp.startsWith("https://")) return resp
        }.onFailure { errors += "圖床2(catbox): ${it.message}" }

        // Host 3: tmpfiles.org
        runCatching {
            val resp = multipartUpload(
                url = "https://tmpfiles.org/api/v1/upload",
                fieldName = "file",
                fileName = "preview.jpg",
                mimeType = "image/jpeg",
                bytes = jpegBytes
            )
            val rawUrl = JSONObject(resp).optJSONObject("data")?.optString("url").orEmpty().trim()
            if (rawUrl.startsWith("http")) {
                return rawUrl.replace("tmpfiles.org/", "tmpfiles.org/dl/")
            }
        }.onFailure { errors += "圖床3(tmpfiles): ${it.message}" }

        return ""
    }

    private fun resolveDisplayName(context: Context, uri: Uri): String {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0).orEmpty() else ""
            }.orEmpty()
        }.getOrDefault(uri.lastPathSegment.orEmpty())
    }

    private fun decodeAndCompressJpeg(context: Context, uri: Uri, maxSide: Int): ByteArray {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("無法打開圖片流")
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSide * 2 || opts.outHeight / sample > maxSide * 2) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
            ?: return rawBytes
        val w = bmp.width
        val h = bmp.height
        val scaled = if (w > maxSide || h > maxSide) {
            val ratio = maxSide.toFloat() / maxOf(w, h).toFloat()
            Bitmap.createScaledBitmap(bmp, (w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 85, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun multipartUpload(
        url: String,
        fieldName: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        formFields: Map<String, String> = emptyMap(),
        extraHeaders: Map<String, String> = emptyMap()
    ): String {
        val boundary = "----CatalogAppBoundary${UUID.randomUUID().toString().replace("-", "")}"
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            doInput = true
            connectTimeout = 6_000
            readTimeout = 7_000
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126.0.0.0 Mobile Safari/537.36")
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        try {
            DataOutputStream(conn.outputStream).use { out ->
                for ((k, v) in formFields) {
                    out.writeBytes("--$boundary\r\n")
                    out.writeBytes("Content-Disposition: form-data; name=\"$k\"\r\n\r\n")
                    out.write(v.toByteArray(Charsets.UTF_8))
                    out.writeBytes("\r\n")
                }
                out.writeBytes("--$boundary\r\n")
                out.writeBytes("Content-Disposition: form-data; name=\"$fieldName\"; filename=\"$fileName\"\r\n")
                out.writeBytes("Content-Type: $mimeType\r\n\r\n")
                out.write(bytes)
                out.writeBytes("\r\n--$boundary--\r\n")
                out.flush()
            }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    private fun httpGetWithHeaders(url: String, headers: Map<String, String> = emptyMap()): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8_000
            readTimeout = 12_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            body
        } finally {
            conn.disconnect()
        }
    }

    private fun originOf(rawUrl: String): String {
        return runCatching {
            val u = URL(rawUrl)
            val port = if (u.port in 1..65535) ":${u.port}" else ""
            "${u.protocol}://${u.host}$port"
        }.getOrDefault(SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
    }

    private fun encode(s: String): String = URLEncoder.encode(s, "UTF-8")
}
