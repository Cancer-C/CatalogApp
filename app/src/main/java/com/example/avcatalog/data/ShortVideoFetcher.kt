package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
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
    private const val CACHE_PREFS = "short_feed_cache"
    private const val KEY_ITEMS = "cached_items_json"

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
            listOf("日本", "日韩", "日韓", "女优", "女優", "日本区", "日本區", "jav", "pmv", "fc2", "av女优").any { it in text }
        ) {
            return "日本"
        }

        // Western signals (explicit keywords or predominantly Latin/English title)
        val latinLetters = title.count { it in 'a'..'z' || it in 'A'..'Z' }
        val cjkChars = title.count { it.code in 0x4E00..0x9FFF }
        if (listOf("欧美", "歐美", "西方", "金发", "金髮", "白人", "黑人", "洋妞", "foreign", "western", "usa", "europe").any { it in text } ||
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
        items.take(80).forEach { v ->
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

    suspend fun fetchPage(context: Context, page: Int): List<ShortVideoItem> = withContext(Dispatchers.IO) {
        val url = if (page <= 1) "$ORIGIN/" else "$ORIGIN/?page=$page"
        val html = httpGet(url).getOrDefault("")
        if (html.isBlank()) return@withContext emptyList()
        val parsed = parseNuxtFeed(html)
        if (page == 1 && parsed.isNotEmpty()) {
            saveCached(context, parsed)
        }
        parsed
    }

    suspend fun fetchInitialBatch(context: Context, pages: Int = 3): List<ShortVideoItem> =
        withContext(Dispatchers.IO) {
            val merged = linkedMapOf<String, ShortVideoItem>()
            for (p in 1..pages) {
                val url = if (p <= 1) "$ORIGIN/" else "$ORIGIN/?page=$p"
                val html = httpGet(url).getOrDefault("")
                if (html.isBlank()) continue
                parseNuxtFeed(html).forEach { item ->
                    merged.putIfAbsent(item.id, item)
                }
            }
            val result = merged.values.toList()
            if (result.isNotEmpty()) {
                saveCached(context, result)
            }
            result
        }

    private fun parseNuxtFeed(html: String): List<ShortVideoItem> {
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
                                m3u8.startsWith("/") -> "$ORIGIN$m3u8"
                                else -> "$ORIGIN/$m3u8"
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

    private fun httpGet(urlStr: String): Result<String> = runCatching {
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
