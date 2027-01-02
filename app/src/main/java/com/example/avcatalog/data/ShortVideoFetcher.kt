package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ShortVideoItem(
    val id: String,
    val title: String,
    val streamUrl: String,
    val backupStreamUrl: String = "",
    val coverUrl: String = "",
    val durationText: String = "",
    val likeText: String = "0",
    val favoriteText: String = "0",
    val commentText: String = "0",
    val tags: List<String> = emptyList(),
    val category: String = "國產", // 日本 | 韓國 | 歐美 | 國產
    val sourceName: String = "douyin18"
)

data class ShortComment(
    val id: String,
    val text: String,
    val createdAt: String
)

object ShortFeedSocialStore {
    private const val PREFS = "short_feed_social"
    private const val KEY_LIKES = "likes"
    private const val KEY_FAVS = "favs"
    private const val KEY_COMMENTS_PREFIX = "comments_"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun getLikes(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_LIKES, emptySet()).orEmpty().toSet()

    fun toggleLike(context: Context, videoId: String): Boolean {
        val set = getLikes(context).toMutableSet()
        val nowLiked = if (set.contains(videoId)) {
            set.remove(videoId); false
        } else {
            set.add(videoId); true
        }
        prefs(context).edit().putStringSet(KEY_LIKES, set).apply()
        return nowLiked
    }

    fun getFavorites(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_FAVS, emptySet()).orEmpty().toSet()

    fun toggleFavorite(context: Context, videoId: String): Boolean {
        val set = getFavorites(context).toMutableSet()
        val nowFav = if (set.contains(videoId)) {
            set.remove(videoId); false
        } else {
            set.add(videoId); true
        }
        prefs(context).edit().putStringSet(KEY_FAVS, set).apply()
        return nowFav
    }

    fun getComments(context: Context, videoId: String): List<ShortComment> {
        val raw = prefs(context).getString(KEY_COMMENTS_PREFIX + videoId, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    add(
                        ShortComment(
                            id = o.optString("id"),
                            text = o.optString("text"),
                            createdAt = o.optString("createdAt")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun addComment(context: Context, videoId: String, text: String): List<ShortComment> {
        val clean = text.trim()
        if (clean.isEmpty()) return getComments(context, videoId)
        val existing = getComments(context, videoId).toMutableList()
        val ts = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())
        existing.add(
            0,
            ShortComment(
                id = "${System.currentTimeMillis()}",
                text = clean,
                createdAt = ts
            )
        )
        val arr = JSONArray()
        existing.take(100).forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("text", c.text)
                    .put("createdAt", c.createdAt)
            )
        }
        prefs(context).edit().putString(KEY_COMMENTS_PREFIX + videoId, arr.toString()).apply()
        return existing
    }
}

object ShortVideoFetcher {
    private const val ORIGIN = "https://douyin18.tw"
    private val DOUYIN_MIRRORS = listOf(
        "https://douyin18.tw",
        "https://douyin18.app",
        "https://douyin18.vip"
    )
    private const val REDGIFS_API = "https://api.redgifs.com"
    private const val XGROOVY_ORIGIN = "https://xgroovy.com"

    private const val CACHE_PREFS = "short_feed_cache"
    private const val KEY_ITEMS = "cached_items_audio_v2"

    @Volatile
    private var cachedRedGifsToken: String = ""

    @Volatile
    private var cachedRedGifsTokenAt: Long = 0L

    val CATEGORIES = listOf("首頁", "日本", "韓國", "歐美", "國產")

    fun classifyCategory(title: String, tags: List<String>): String {
        val text = (title + " " + tags.joinToString(" ")).lowercase(Locale.ROOT)

        // Korean signals (Hangul or explicit keywords)
        if (Regex("[\uAC00-\uD7AF]").containsMatchIn(text) ||
            listOf("韩国", "韓國", "韩妹", "韓妹", "韩国女", "韓國女", "bj", "korea", "korean").any { it in text }
        ) {
            return "韓國"
        }

        // Japanese signals (Kana, explicit keywords, or JAV code)
        if (Regex("[\u3040-\u309F\u30A0-\u30FF]").containsMatchIn(text) ||
            Regex("\\b[a-z]{2,6}-\\d{3,5}\\b").containsMatchIn(text) ||
            listOf("日本", "日韩", "日韓", "女优", "女優", "日本区", "日本區", "japanese", "jav", "pmv", "fc2", "av女优").any { it in text }
        ) {
            return "日本"
        }

        // Explicit Chinese signals
        if (listOf("国产", "國產", "中文", "台湾", "台灣", "香港", "中国", "中國", "chinese", "taiwan", "mandarin").any { it in text }) {
            return "國產"
        }

        // Western signals (explicit keywords or predominantly Latin/English title)
        val latinLetters = title.count { it in 'a'..'z' || it in 'A'..'Z' }
        val cjkChars = title.count { it.code in 0x4E00..0x9FFF }
        if (listOf("欧美", "歐美", "西方", "金发", "金髮", "白人", "黑人", "洋妞", "foreign", "western", "usa", "europe", "tiktok", "latina", "ebony").any { it in text } ||
            (latinLetters >= 12 && cjkChars < 4)
        ) {
            return "歐美"
        }

        // Default Chinese / domestic
        return "國產"
    }

    fun loadCached(context: Context): List<ShortVideoItem> {
        val raw = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_ITEMS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val stream = o.optString("streamUrl")
                    if (stream.isBlank()) continue
                    val tagsArr = o.optJSONArray("tags")
                    val tagsList = buildList {
                        if (tagsArr != null) {
                            for (j in 0 until tagsArr.length()) {
                                val t = tagsArr.optString(j)
                                if (t.isNotBlank()) add(t)
                            }
                        }
                    }
                    add(
                        ShortVideoItem(
                            id = o.optString("id"),
                            title = o.optString("title"),
                            streamUrl = stream,
                            backupStreamUrl = o.optString("backupStreamUrl"),
                            coverUrl = o.optString("coverUrl"),
                            durationText = o.optString("durationText"),
                            likeText = o.optString("likeText", "0"),
                            favoriteText = o.optString("favoriteText", "0"),
                            commentText = o.optString("commentText", "0"),
                            tags = tagsList,
                            category = o.optString("category", "國產"),
                            sourceName = o.optString("sourceName", "douyin18")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun saveCached(context: Context, items: List<ShortVideoItem>) {
        val arr = JSONArray()
        items.take(240).forEach { v ->
            val tagsArr = JSONArray()
            v.tags.forEach { tagsArr.put(it) }
            arr.put(
                JSONObject()
                    .put("id", v.id)
                    .put("title", v.title)
                    .put("streamUrl", v.streamUrl)
                    .put("backupStreamUrl", v.backupStreamUrl)
                    .put("coverUrl", v.coverUrl)
                    .put("durationText", v.durationText)
                    .put("likeText", v.likeText)
                    .put("favoriteText", v.favoriteText)
                    .put("commentText", v.commentText)
                    .put("tags", tagsArr)
                    .put("category", v.category)
                    .put("sourceName", v.sourceName)
            )
        }
        context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ITEMS, arr.toString())
            .apply()
    }

    private const val HISTORY_PREFS = "short_feed_history"
    private const val KEY_SEEN = "seen_ids_json"
    private const val KEY_CURSOR = "next_start_page"

    fun getSeenIds(context: Context): Set<String> {
        val raw = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SEEN, null) ?: return emptySet()
        return runCatching {
            val arr = JSONArray(raw)
            buildSet {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i)
                    if (id.isNotBlank()) add(id)
                }
            }
        }.getOrDefault(emptySet())
    }

    fun markSeen(context: Context, videoId: String) {
        if (videoId.isBlank()) return
        val prefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SEEN, null)
        val list = runCatching {
            val arr = if (raw != null) JSONArray(raw) else JSONArray()
            ArrayList<String>(arr.length() + 1).apply {
                for (i in 0 until arr.length()) {
                    val id = arr.optString(i)
                    if (id.isNotBlank() && id != videoId) add(id)
                }
            }
        }.getOrDefault(ArrayList())
        list.add(videoId)
        val trimmed = if (list.size > 600) list.takeLast(600) else list
        val out = JSONArray()
        trimmed.forEach { out.put(it) }
        prefs.edit().putString(KEY_SEEN, out.toString()).apply()
    }

    fun nextStartPage(context: Context): Int {
        val prefs = context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)
        val current = prefs.getInt(KEY_CURSOR, 1).coerceIn(1, 12)
        val next = if (current >= 10) 1 else current + 2
        prefs.edit().putInt(KEY_CURSOR, next).apply()
        return current
    }

    fun orderUnseenFirst(context: Context, items: List<ShortVideoItem>): List<ShortVideoItem> {
        if (items.isEmpty()) return emptyList()
        val seen = getSeenIds(context)
        val unseen = items.filterNot { it.id in seen }.shuffled()
        val watched = items.filter { it.id in seen }.shuffled()
        return if (unseen.isNotEmpty()) unseen + watched else watched
    }

    suspend fun fetchPage(context: Context, page: Int): List<ShortVideoItem> = withContext(Dispatchers.IO) {
        val result = fetchMultiSourcePage(page)
        if (result.isNotEmpty()) {
            orderUnseenFirst(context, result)
        } else {
            emptyList()
        }
    }

    suspend fun fetchInitialBatch(context: Context, pages: Int = 2): List<ShortVideoItem> =
        withContext(Dispatchers.IO) {
            val safePages = pages.coerceIn(1, 3)
            val startPage = nextStartPage(context)
            val merged = linkedMapOf<String, ShortVideoItem>()
            for (offset in 0 until safePages) {
                val p = startPage + offset
                fetchMultiSourcePage(p).forEach { item ->
                    merged.putIfAbsent(item.id, item)
                }
            }
            // Fallback to page 1 if high page returned empty
            if (merged.isEmpty() && startPage != 1) {
                fetchMultiSourcePage(1).forEach { item ->
                    merged.putIfAbsent(item.id, item)
                }
            }
            val ordered = orderUnseenFirst(context, merged.values.toList())
            if (ordered.isNotEmpty()) {
                saveCached(context, ordered)
            }
            ordered
        }

    private suspend fun fetchMultiSourcePage(page: Int): List<ShortVideoItem> = coroutineScope {
        val douyinCats = listOf(
            "/selected/cat_id_12/", // 抖音风
            "/selected/cat_id_21/", // 网红
            "/selected/cat_id_22/", // 嫩妹
            "/selected/cat_id_9/"   // 巨乳
        )
        val catPath = douyinCats[(page - 1).coerceAtLeast(0) % douyinCats.size]
        val d18HomeJob = async(Dispatchers.IO) { fetchDouyin18Path("/", page) }
        val d18SelectedJob = async(Dispatchers.IO) { fetchDouyin18Path("/selected/all/", page) }
        val d18CatJob = async(Dispatchers.IO) { fetchDouyin18Path(catPath, page) }
        val redgifsJob = async(Dispatchers.IO) { fetchRedGifsPage(page) }
        val xgroovyJob = async(Dispatchers.IO) { fetchXGroovyPage(page) }
        val xvShortJob = async(Dispatchers.IO) { fetchXVideosShortPage(page) }
        val xnxxShortJob = async(Dispatchers.IO) { fetchXnxxShortPage(page) }
        val sexShortJob = async(Dispatchers.IO) { fetchSexComShortsPage(page) }

        val batches = listOf(
            d18SelectedJob.await(),
            xvShortJob.await(),
            redgifsJob.await(),
            xnxxShortJob.await(),
            xgroovyJob.await(),
            sexShortJob.await(),
            d18CatJob.await(),
            d18HomeJob.await()
        )
        interleaveUnique(batches)
    }

    private fun interleaveUnique(batches: List<List<ShortVideoItem>>): List<ShortVideoItem> {
        val seen = HashSet<String>()
        val out = ArrayList<ShortVideoItem>()
        val maxLen = batches.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            for (b in batches) {
                if (idx < b.size) {
                    val item = b[idx]
                    if (seen.add(item.id)) {
                        out.add(item)
                    }
                }
            }
        }
        return out
    }

    private fun fetchDouyin18Path(path: String, page: Int): List<ShortVideoItem> {
        val suffix = if (page <= 1) path else "${path}?page=$page"
        for (origin in DOUYIN_MIRRORS) {
            val html = httpGet(origin + suffix).getOrDefault("")
            if (html.isBlank()) continue
            val parsed = parseNuxtFeed(html, origin)
            if (parsed.isNotEmpty()) return parsed
        }
        return emptyList()
    }

    private fun getRedGifsToken(forceRefresh: Boolean = false): String {
        val now = System.currentTimeMillis()
        if (!forceRefresh && cachedRedGifsToken.isNotBlank() && now - cachedRedGifsTokenAt < 30 * 60 * 1000L) {
            return cachedRedGifsToken
        }
        val raw = httpGet("$REDGIFS_API/v2/auth/temporary").getOrDefault("")
        val token = runCatching { JSONObject(raw).optString("token") }.getOrDefault("")
        if (token.isNotBlank()) {
            cachedRedGifsToken = token
            cachedRedGifsTokenAt = now
        }
        return token
    }

    private fun fetchRedGifsPage(page: Int): List<ShortVideoItem> {
        var token = getRedGifsToken()
        if (token.isBlank()) return emptyList()

        // Rotate/fetch across all 4 region tags so every tab is populated
        val tagSpecs = listOf(
            "Japanese" to "日本",
            "Korean" to "韓國",
            "Chinese" to "國產",
            "Tiktok" to "歐美"
        )
        val out = mutableListOf<ShortVideoItem>()
        for ((tag, forcedCategory) in tagSpecs) {
            val url = "$REDGIFS_API/v2/gifs/search?tags=$tag&order=trending&count=12&page=$page"
            var res = httpGet(url, mapOf("Authorization" to "Bearer $token"))
            if (res.isFailure) {
                token = getRedGifsToken(forceRefresh = true)
                if (token.isBlank()) continue
                res = httpGet(url, mapOf("Authorization" to "Bearer $token"))
            }
            val body = res.getOrDefault("")
            if (body.isBlank()) continue
            out.addAll(parseRedGifsJson(body, forcedCategory))
        }
        return out
    }

    private fun parseRedGifsJson(raw: String, fallbackCategory: String): List<ShortVideoItem> {
        val gifs = runCatching { JSONObject(raw).optJSONArray("gifs") }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until gifs.length()) {
                val g = gifs.optJSONObject(i) ?: continue
                if (!g.optBoolean("hasAudio", false)) continue
                val id = g.optString("id").trim()
                if (id.isBlank()) continue
                val urls = g.optJSONObject("urls") ?: continue
                val hd = urls.optString("hd").trim()
                val sd = urls.optString("sd").trim()
                val primary = if (hd.startsWith("http")) hd else sd
                val backup = if (hd.startsWith("http") && sd.startsWith("http") && sd != hd) sd else ""
                if (primary.isBlank()) continue

                val cover = urls.optString("thumbnail").ifBlank { urls.optString("poster") }
                val durSec = g.optDouble("duration", 0.0).toInt()
                val durationText = if (durSec > 0) String.format(Locale.US, "%02d:%02d", durSec / 60, durSec % 60) else ""
                val likes = g.optInt("likes", 0)
                val tagsArr = g.optJSONArray("tags")
                val tags = buildList {
                    if (tagsArr != null) {
                        for (j in 0 until tagsArr.length()) {
                            val t = tagsArr.optString(j).trim()
                            if (t.isNotBlank() && size < 4) add(t)
                        }
                    }
                }
                val desc = g.optString("description").replace(Regex("\\s+"), " ").trim()
                val title = desc.ifBlank {
                    if (tags.isNotEmpty()) tags.joinToString(" · ") else "Short Clip #$id"
                }

                add(
                    ShortVideoItem(
                        id = "rg_$id",
                        title = title,
                        streamUrl = primary,
                        backupStreamUrl = backup,
                        coverUrl = cover,
                        durationText = durationText,
                        likeText = likes.toString(),
                        favoriteText = "0",
                        commentText = "0",
                        tags = tags,
                        category = fallbackCategory,
                        sourceName = "RedGifs"
                    )
                )
            }
        }
    }

    private fun fetchXGroovyPage(page: Int): List<ShortVideoItem> {
        val extraCats = listOf("amateur", "big-tits")
        val extraCat = extraCats[(page - 1).coerceAtLeast(0) % extraCats.size]
        val pageSpecs = listOf(
            (if (page <= 1) "/gifs/" else "/gifs/$page/") to "歐美",
            (if (page <= 1) "/gifs/categories/japanese/" else "/gifs/categories/japanese/$page/") to "日本",
            (if (page <= 1) "/gifs/categories/chinese/" else "/gifs/categories/chinese/$page/") to "國產",
            (if (page <= 1) "/gifs/categories/$extraCat/" else "/gifs/categories/$extraCat/$page/") to "歐美",
            (if (page <= 1) "/gifs/categories/asian/" else "/gifs/categories/asian/$page/") to ""
        )
        val out = mutableListOf<ShortVideoItem>()
        for ((path, forcedCategory) in pageSpecs) {
            val html = httpGet(XGROOVY_ORIGIN + path).getOrDefault("")
            if (html.isBlank()) continue
            out.addAll(parseXGroovyHtml(html, forcedCategory))
        }
        return out
    }

    private fun parseXGroovyHtml(html: String, forcedCategory: String): List<ShortVideoItem> {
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
                if (!attr(attrs, "data-hasAudio").equals("true", ignoreCase = true)) continue
                val gid = attr(attrs, "data-gif-id")
                val preview = attr(attrs, "data-preview")
                val full = attr(attrs, "data-full")
                val primary = if (full.startsWith("http")) full else preview
                val backup = if (full.startsWith("http") && preview.startsWith("http") && preview != full) preview else ""
                if (gid.isBlank() || primary.isBlank()) continue

                val cover = attr(attrs, "data-poster")
                val likes = attr(attrs, "data-gif-rating-amount").ifBlank { "0" }
                val comments = attr(attrs, "data-comments-count").ifBlank { "0" }
                val altTitle = Regex("alt=\"([^\"]*)\"", RegexOption.IGNORE_CASE)
                    .find(inner)?.groupValues?.get(1)
                    .orEmpty()
                    .replace("&amp;", "&")
                    .replace("&quot;", "\"")
                    .replace("&#039;", "'")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                val title = altTitle.ifBlank { "Short Clip #$gid" }
                val category = if (forcedCategory.isNotBlank()) forcedCategory else classifyCategory(title, emptyList())

                add(
                    ShortVideoItem(
                        id = "xg_$gid",
                        title = title,
                        streamUrl = primary,
                        backupStreamUrl = backup,
                        coverUrl = cover,
                        durationText = "",
                        likeText = likes,
                        favoriteText = "0",
                        commentText = comments,
                        tags = listOf("vertical", "mp4"),
                        category = category,
                        sourceName = "xGroovy"
                    )
                )
            }
        }
    }

    private fun parseNuxtFeed(html: String, origin: String = ORIGIN): List<ShortVideoItem> {
        val match = Regex(
            """<script[^>]+id="__NUXT_DATA__"[^>]*>(.*?)</script>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)
        ).find(html) ?: return emptyList()

        val jsonText = match.groupValues[1].trim()
        val arr = runCatching { JSONArray(jsonText) }.getOrNull() ?: return emptyList()

        fun resolve(raw: Any?): Any? {
            if (raw is Int && raw in 0 until arr.length()) {
                return arr.opt(raw)
            }
            return raw
        }

        fun resolveString(raw: Any?): String {
            val v = resolve(raw)
            return if (v is String) v else ""
        }

        val out = linkedMapOf<String, ShortVideoItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (!obj.has("isAd") || !obj.has("name") || !obj.has("duration")) continue

            val isAdVal = resolveString(obj.opt("isAd")).lowercase(Locale.ROOT)
            if (isAdVal == "y" || isAdVal == "true" || isAdVal == "1") continue

            val id = resolveString(obj.opt("id")).ifBlank { "dy_$i" }
            val title = resolveString(obj.opt("name")).replace(Regex("\\s+"), " ").trim()
            if (title.isBlank()) continue

            // Extract playable .m3u8 URLs from play_links
            val streamUrls = mutableListOf<String>()
            val playLinksRef = resolve(obj.opt("play_links"))
            if (playLinksRef is JSONArray) {
                for (j in 0 until playLinksRef.length()) {
                    val linkObj = resolve(playLinksRef.opt(j))
                    if (linkObj is JSONObject) {
                        val m3u8 = resolveString(linkObj.opt("m3u8_url"))
                        if (m3u8.isNotBlank()) {
                            val full = when {
                                m3u8.startsWith("http://") || m3u8.startsWith("https://") -> m3u8
                                m3u8.startsWith("/") -> "$origin$m3u8"
                                else -> "$origin/$m3u8"
                            }
                            streamUrls.add(full)
                        }
                    }
                }
            }
            if (streamUrls.isEmpty()) continue

            // Extract tags
            val tags = mutableListOf<String>()
            val tagsRef = resolve(obj.opt("tags"))
            if (tagsRef is JSONArray) {
                for (j in 0 until tagsRef.length()) {
                    val tagObj = resolve(tagsRef.opt(j))
                    if (tagObj is JSONObject) {
                        val tName = resolveString(tagObj.opt("name")).trim()
                        if (tName.isNotBlank() && tags.size < 4) tags.add(tName)
                    }
                }
            }

            val cover = resolveString(obj.opt("img"))
            val duration = resolveString(obj.opt("duration"))
            val love = resolveString(obj.opt("love")).ifBlank { "0" }
            val favorite = resolveString(obj.opt("favorite")).ifBlank { "0" }
            val comment = resolveString(obj.opt("comment")).ifBlank { "0" }

            val category = classifyCategory(title, tags)

            out[id] = ShortVideoItem(
                id = id,
                title = title,
                streamUrl = streamUrls[0],
                backupStreamUrl = streamUrls.getOrNull(1).orEmpty(),
                coverUrl = cover,
                durationText = duration,
                likeText = love,
                favoriteText = favorite,
                commentText = comment,
                tags = tags,
                category = category,
                sourceName = "douyin18"
            )
        }
        return out.values.toList()
    }

    private suspend fun fetchXVideosShortPage(page: Int): List<ShortVideoItem> = coroutineScope {
        val queries = listOf(
            "https://www.xvideos.com/tags/vertical/${page.coerceAtLeast(1)}",
            "https://www.xvideos.com/?k=${java.net.URLEncoder.encode("国产 短视频", "UTF-8")}&p=${(page - 1).coerceAtLeast(0)}",
            "https://www.xvideos.com/?k=korean+bj&p=${(page - 1).coerceAtLeast(0)}",
            "https://www.xvideos.com/tags/tiktok/${page.coerceAtLeast(1)}",
            "https://www.xvideos.com/?k=japanese+short&p=${(page - 1).coerceAtLeast(0)}"
        )
        val url = queries[(page - 1).coerceAtLeast(0) % queries.size]
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return@coroutineScope emptyList()

        val linkRegex = Regex("<p\\s+class=\"title\"><a\\s+href=\"(/video[^\"\\s]+)\"\\s+title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        val candidates = linkRegex.findAll(html).map { it.groupValues[1] to it.groupValues[2] }.distinctBy { it.first }.take(6).toList()
        candidates.map { (href, rawTitle) ->
            async(Dispatchers.IO) {
                resolveHtml5PlayerStream(
                    pageUrl = "https://www.xvideos.com$href",
                    fallbackTitle = rawTitle,
                    sourceName = "xvideos",
                    idPrefix = "xv_s_"
                )
            }
        }.awaitAll().filterNotNull()
    }

    private suspend fun fetchXnxxShortPage(page: Int): List<ShortVideoItem> = coroutineScope {
        val queries = listOf(
            "vertical",
            "国产 自拍",
            "korean bj",
            "japanese"
        )
        val q = queries[(page - 1).coerceAtLeast(0) % queries.size]
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        val p = (page - 1).coerceAtLeast(0)
        val url = if (p <= 0) "https://www.xnxx.com/search/$enc" else "https://www.xnxx.com/search/$enc/$p"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return@coroutineScope emptyList()

        val linkRegex = Regex("<p><a\\s+href=\"(/video-[^\"]+)\"\\s+title=\"([^\"]+)\"", RegexOption.IGNORE_CASE)
        val candidates = linkRegex.findAll(html).map { it.groupValues[1] to it.groupValues[2] }.distinctBy { it.first }.take(6).toList()
        candidates.map { (href, rawTitle) ->
            async(Dispatchers.IO) {
                resolveHtml5PlayerStream(
                    pageUrl = "https://www.xnxx.com$href",
                    fallbackTitle = rawTitle,
                    sourceName = "xnxx",
                    idPrefix = "xn_s_"
                )
            }
        }.awaitAll().filterNotNull()
    }

    private fun resolveHtml5PlayerStream(
        pageUrl: String,
        fallbackTitle: String,
        sourceName: String,
        idPrefix: String
    ): ShortVideoItem? {
        val html = httpGet(pageUrl).getOrDefault("")
        if (html.isBlank()) return null
        val hls = Regex("setVideoHLS\\(['\"]([^'\"]+)['\"]\\)").find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val mp4High = Regex("setVideoUrlHigh\\(['\"]([^'\"]+)['\"]\\)").find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val mp4Low = Regex("setVideoUrlLow\\(['\"]([^'\"]+)['\"]\\)").find(html)?.groupValues?.get(1)?.trim().orEmpty()
        val primary = hls.ifBlank { mp4High }.ifBlank { mp4Low }
        if (primary.isBlank()) return null
        val backup = if (primary == hls) mp4High.ifBlank { mp4Low } else ""
        val thumb = Regex("setThumbUrl169\\(['\"]([^'\"]+)['\"]\\)").find(html)?.groupValues?.get(1)?.trim()
            ?: Regex("setThumbUrl\\(['\"]([^'\"]+)['\"]\\)").find(html)?.groupValues?.get(1)?.trim()
            ?: ""
        val title = fallbackTitle
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#039;", "'")
            .trim()
            .ifBlank { "精選短視頻" }
        val category = classifyCategory(title, emptyList())
        val id = "$idPrefix${(pageUrl.hashCode() and 0x7FFFFFFF)}"
        return ShortVideoItem(
            id = id,
            title = title,
            streamUrl = primary,
            backupStreamUrl = backup,
            coverUrl = thumb,
            category = category,
            sourceName = sourceName
        )
    }

    private fun fetchSexComShortsPage(page: Int): List<ShortVideoItem> {
        val url = if (page <= 1) "https://www.sex.com/en/shorts" else "https://www.sex.com/en/shorts?page=$page"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return emptyList()
        val mp4Regex = Regex("https?://videos\\d*\\.sex\\.com/(\\d+)/[^'\"\\s<>]+\\.mp4", RegexOption.IGNORE_CASE)
        val out = linkedMapOf<String, ShortVideoItem>()
        for (m in mp4Regex.findAll(html)) {
            val stream = m.value.trim()
            val vid = m.groupValues[1]
            if (out.containsKey(vid)) continue
            out[vid] = ShortVideoItem(
                id = "sex_$vid",
                title = "豎屏精選 #$vid",
                streamUrl = stream,
                category = "歐美",
                sourceName = "sex.com"
            )
            if (out.size >= 12) break
        }
        return out.values.toList()
    }

    private fun httpGet(
        urlStr: String,
        extraHeaders: Map<String, String> = emptyMap()
    ): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8")
            extraHeaders.forEach { (k, v) -> setRequestProperty(k, v) }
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
