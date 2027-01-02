package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.parser.Parser
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.concurrent.ConcurrentHashMap

data class NewsCategorySpec(
    val id: String,
    val name: String
)

data class NewsSourceSpec(
    val id: String,
    val name: String,
    val categoryId: String,
    val homeUrl: String,
    val wpApiUrls: List<String> = emptyList(),
    val wpCategorySlug: String = "",
    val wpApiBase: String = "",
    val rssUrls: List<String> = emptyList(),
    val htmlUrls: List<String> = listOf(homeUrl),
    val cookie: String = ""
)

data class NewsArticle(
    val id: String,
    val sourceId: String,
    val sourceName: String,
    val categoryId: String,
    val categoryName: String,
    val title: String,
    val summary: String,
    val url: String,
    val coverUrl: String,
    val publishedAt: String,
    val extractedCodes: List<String> = emptyList()
)

sealed class NewsContentBlock {
    data class TextBlock(val text: String, val isHeading: Boolean = false) : NewsContentBlock()
    data class ImageBlock(val url: String) : NewsContentBlock()
}

data class NewsArticleDetail(
    val url: String,
    val paragraphs: List<String>,
    val images: List<String>,
    val extractedCodes: List<String>,
    val blocks: List<NewsContentBlock> = emptyList()
)

data class NewsFeedResult(
    val articles: List<NewsArticle>,
    val updatedAt: String,
    val sourceCounts: Map<String, Int>,
    val errors: List<String> = emptyList()
)

object AvNewsFetcher {

    val REMOTE_NEWS_JSON_URL = "${com.example.avcatalog.BuildConfig.DATA_BASE_URL}/news.json"

    val CATEGORIES: List<NewsCategorySpec> = listOf(
        NewsCategorySpec("news", "業界情報"),
        NewsCategorySpec("ranking", "排行推薦"),
        NewsCategorySpec("pedia", "百科圖鑑"),
        NewsCategorySpec("gossip", "八卦娛樂")
    )

    val SOURCES: List<NewsSourceSpec> = listOf(
        // --- 1. 業界情報 (news) ---
        NewsSourceSpec(
            id = "avno1tw",
            name = "AVNo1台灣",
            categoryId = "news",
            homeUrl = "https://avno1tw.com/",
            wpApiUrls = listOf("https://avno1tw.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf("https://avno1tw.com/feed/"),
            htmlUrls = listOf("https://avno1tw.com/")
        ),
        NewsSourceSpec(
            id = "playno1",
            name = "PlayNo1",
            categoryId = "news",
            homeUrl = "http://www.playno1.com/portal.php?mod=list&catid=3",
            rssUrls = listOf(
                "http://www.playno1.com/portal.php?mod=rss&catid=3",
                "https://www.playno1.com/portal.php?mod=rss&catid=3"
            ),
            htmlUrls = listOf(
                "http://www.playno1.com/portal.php?mod=list&catid=3",
                "https://www.playno1.com/portal.php?mod=list&catid=3",
                "http://www.playno1.com/"
            ),
            cookie = "playno1_age=1; isadult=1; over18=1; playno1=1; playno1_enter=1; r18=1"
        ),
        NewsSourceSpec(
            id = "idolblog",
            name = "Idol-Blog",
            categoryId = "news",
            homeUrl = "https://m.idol-blog.com/category/av-actress",
            wpCategorySlug = "av-actress",
            wpApiBase = "https://m.idol-blog.com/wp-json/wp/v2",
            wpApiUrls = listOf("https://m.idol-blog.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf(
                "https://m.idol-blog.com/category/av-actress/feed/",
                "https://m.idol-blog.com/feed/"
            ),
            htmlUrls = listOf("https://m.idol-blog.com/category/av-actress")
        ),

        // --- 2. 排行推薦 (ranking) ---
        NewsSourceSpec(
            id = "avrankingmtm",
            name = "AV排行巨乳",
            categoryId = "ranking",
            homeUrl = "https://avrankingmtm.com/bigbreasts/",
            wpCategorySlug = "bigbreasts",
            wpApiBase = "https://avrankingmtm.com/wp-json/wp/v2",
            wpApiUrls = listOf("https://avrankingmtm.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf(
                "https://avrankingmtm.com/bigbreasts/feed/",
                "https://avrankingmtm.com/feed/"
            ),
            htmlUrls = listOf("https://avrankingmtm.com/bigbreasts/", "https://avrankingmtm.com/")
        ),
        NewsSourceSpec(
            id = "zetsubou",
            name = "絕望巨乳榜",
            categoryId = "ranking",
            homeUrl = "https://zetsubou.jp/kyonyu/#home",
            wpCategorySlug = "kyonyu",
            wpApiBase = "https://zetsubou.jp/wp-json/wp/v2",
            wpApiUrls = listOf("https://zetsubou.jp/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf(
                "https://zetsubou.jp/kyonyu/feed/",
                "https://zetsubou.jp/feed/"
            ),
            htmlUrls = listOf("https://zetsubou.jp/kyonyu/", "https://zetsubou.jp/")
        ),
        NewsSourceSpec(
            id = "mygreatjav",
            name = "MyGreatJAV",
            categoryId = "ranking",
            homeUrl = "https://mygreatjav.com/archives/",
            wpApiUrls = listOf("https://mygreatjav.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf(
                "https://mygreatjav.com/feed/",
                "https://mygreatjav.com/rss.xml"
            ),
            htmlUrls = listOf("https://mygreatjav.com/archives/", "https://mygreatjav.com/")
        ),

        // --- 3. 百科圖鑑 (pedia) ---
        NewsSourceSpec(
            id = "sfunhk",
            name = "SFunHK百科",
            categoryId = "pedia",
            homeUrl = "https://www.sfunhk.com/blog/categories/av-pedia",
            rssUrls = listOf(
                "https://www.sfunhk.com/blog-feed.xml",
                "https://www.sfunhk.com/feed/"
            ),
            htmlUrls = listOf(
                "https://www.sfunhk.com/blog/categories/av-pedia",
                "https://www.sfunhk.com/blog"
            )
        ),
        NewsSourceSpec(
            id = "avleague",
            name = "AV-League",
            categoryId = "pedia",
            homeUrl = "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_1.html",
            htmlUrls = listOf(
                "https://www.av-league.com/zh-hant/actress-list/ctag/10_all_default_1.html"
            )
        ),
        NewsSourceSpec(
            id = "avshuju",
            name = "AV数据",
            categoryId = "pedia",
            homeUrl = "https://avshuju.com/",
            wpApiUrls = listOf("https://avshuju.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf("https://avshuju.com/feed/"),
            htmlUrls = listOf("https://avshuju.com/")
        ),

        // --- 4. 八卦娛樂 (gossip) ---
        NewsSourceSpec(
            id = "panpan",
            name = "Pan-Pan八卦",
            categoryId = "gossip",
            homeUrl = "https://pan-pan.co/category/gossip/page/2",
            wpCategorySlug = "gossip",
            wpApiBase = "https://pan-pan.co/wp-json/wp/v2",
            wpApiUrls = listOf("https://pan-pan.co/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf(
                "https://pan-pan.co/category/gossip/feed/",
                "https://pan-pan.co/feed/"
            ),
            htmlUrls = listOf(
                "https://pan-pan.co/category/gossip/",
                "https://pan-pan.co/category/gossip/page/2"
            )
        ),
        NewsSourceSpec(
            id = "clickme",
            name = "ClickMe R18",
            categoryId = "gossip",
            homeUrl = "https://r18.clickme.net/",
            rssUrls = listOf(
                "https://r18.clickme.net/rss",
                "https://r18.clickme.net/c/r18/rss",
                "https://clickme.net/c/r18/rss"
            ),
            htmlUrls = listOf(
                "https://r18.clickme.net/",
                "https://r18.clickme.net/c/r18",
                "https://r18.clickme.net/c/av",
                "https://clickme.net/c/r18",
                "https://clickme.net/r18"
            ),
            cookie = "r18=1; over18=1; age_verified=1; is_r18=1"
        ),
        NewsSourceSpec(
            id = "jpnightlife",
            name = "日本夜生活",
            categoryId = "gossip",
            homeUrl = "https://jp-nightlife.com/",
            wpApiUrls = listOf("https://jp-nightlife.com/wp-json/wp/v2/posts?per_page=15&_embed"),
            rssUrls = listOf("https://jp-nightlife.com/feed/"),
            htmlUrls = listOf("https://jp-nightlife.com/")
        )
    )

    fun categoryNameOf(categoryId: String): String =
        CATEGORIES.firstOrNull { it.id == categoryId }?.name ?: "業界情報"

    fun sourceById(sourceId: String): NewsSourceSpec? =
        SOURCES.firstOrNull { it.id == sourceId }

    fun sourcesInCategory(categoryId: String): List<NewsSourceSpec> =
        if (categoryId == "all") SOURCES else SOURCES.filter { it.categoryId == categoryId }

    private const val PREFS_NAME = "av_news_cache_prefs"
    private const val KEY_ARTICLES_JSON = "cached_articles_v2"
    private const val KEY_UPDATED_AT = "cached_updated_at_v2"

    private val codeRegex = Regex("""\b([A-Z]{2,6}-\d{2,5})\b""", RegexOption.IGNORE_CASE)
    private val dateRegex = Regex("""\b((?:19|20)\d{2})[-/.年](0?[1-9]|1[0-2])[-/.月](0?[1-9]|[12]\d|3[01])""")
    private val metaCharsetRegex = Regex("""charset\s*=\s*["']?([A-Za-z0-9_\-]+)""", RegexOption.IGNORE_CASE)
    private val detailCache = ConcurrentHashMap<String, NewsArticleDetail>()

    fun extractCodesFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return codeRegex.findAll(text.uppercase())
            .map { it.groupValues[1] }
            .filter { JavBusFetcher.isLikelyJavCode(it) }
            .distinct()
            .take(8)
            .toList()
    }

    fun normalizeDateText(raw: String): String {
        val m = dateRegex.find(raw) ?: return ""
        val y = m.groupValues[1]
        val mo = m.groupValues[2].padStart(2, '0')
        val d = m.groupValues[3].padStart(2, '0')
        return "$y-$mo-$d"
    }

    fun loadCachedArticles(context: Context): Pair<List<NewsArticle>, String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_ARTICLES_JSON, null) ?: return emptyList<NewsArticle>() to ""
        val updatedAt = prefs.getString(KEY_UPDATED_AT, "").orEmpty()
        return parseNewsJson(raw) to updatedAt
    }

    private fun saveCachedArticles(context: Context, articles: List<NewsArticle>, updatedAt: String) {
        if (articles.isEmpty()) return
        val arr = JSONArray()
        for (a in articles.take(240)) {
            arr.put(
                JSONObject().apply {
                    put("id", a.id)
                    put("sourceId", a.sourceId)
                    put("sourceName", a.sourceName)
                    put("categoryId", a.categoryId)
                    put("categoryName", a.categoryName)
                    put("title", a.title)
                    put("summary", a.summary)
                    put("url", a.url)
                    put("coverUrl", a.coverUrl)
                    put("publishedAt", a.publishedAt)
                    put("codes", JSONArray(a.extractedCodes))
                }
            )
        }
        val root = JSONObject().apply {
            put("updatedAt", updatedAt)
            put("articles", arr)
        }
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_ARTICLES_JSON, root.toString())
            .putString(KEY_UPDATED_AT, updatedAt)
            .apply()
    }

    fun parseNewsJson(raw: String): List<NewsArticle> {
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyList()
        val arr = root.optJSONArray("articles") ?: return emptyList()
        val out = ArrayList<NewsArticle>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val title = obj.optString("title").trim()
            val url = obj.optString("url").trim()
            if (title.isEmpty() || !url.startsWith("http")) continue
            val sourceId = obj.optString("sourceId").trim()
            val spec = sourceById(sourceId)
            val sourceName = obj.optString("sourceName").trim().ifBlank { spec?.name ?: sourceId }
            val categoryId = obj.optString("categoryId").trim().ifBlank { spec?.categoryId ?: "news" }
            val categoryName = obj.optString("categoryName").trim().ifBlank { categoryNameOf(categoryId) }
            val summary = obj.optString("summary").trim()
            val codesArr = obj.optJSONArray("codes")
            val codes = if (codesArr != null && codesArr.length() > 0) {
                buildList {
                    for (j in 0 until codesArr.length()) {
                        val c = codesArr.optString(j).trim().uppercase()
                        if (c.isNotEmpty() && JavBusFetcher.isLikelyJavCode(c)) add(c)
                    }
                }
            } else {
                extractCodesFromText("$title $summary")
            }
            out += NewsArticle(
                id = obj.optString("id").ifBlank { "${sourceId}_${url.hashCode()}" },
                sourceId = sourceId,
                sourceName = sourceName,
                categoryId = categoryId,
                categoryName = categoryName,
                title = title,
                summary = summary,
                url = url,
                coverUrl = obj.optString("coverUrl").trim(),
                publishedAt = normalizeDateText(obj.optString("publishedAt")),
                extractedCodes = codes
            )
        }
        return out
    }

    fun parseWpPostsJson(rawJson: String, source: NewsSourceSpec): List<NewsArticle> {
        val arr = runCatching { JSONArray(rawJson) }.getOrNull() ?: return emptyList()
        val out = mutableListOf<NewsArticle>()
        val catName = categoryNameOf(source.categoryId)
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val link = obj.optString("link").trim()
            val titleHtml = obj.optJSONObject("title")?.optString("rendered").orEmpty()
            val title = Jsoup.parse(titleHtml).text().trim()
            if (title.isEmpty() || !link.startsWith("http")) continue

            val excerptHtml = obj.optJSONObject("excerpt")?.optString("rendered").orEmpty()
            val contentHtml = obj.optJSONObject("content")?.optString("rendered").orEmpty()
            val summary = Jsoup.parse(excerptHtml.ifBlank { contentHtml }).text()
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(180)

            var cover = ""
            val embedded = obj.optJSONObject("_embedded")
            val mediaArr = embedded?.optJSONArray("wp:featuredmedia")
            if (mediaArr != null && mediaArr.length() > 0) {
                val mediaObj = mediaArr.optJSONObject(0)
                cover = mediaObj?.optString("source_url").orEmpty().trim()
            }
            if (!isValidNewsImage(cover)) {
                cover = listOf(
                    obj.optString("jetpack_featured_media_url").trim(),
                    obj.optString("featured_image_url").trim(),
                    obj.optJSONObject("yoast_head_json")
                        ?.optJSONArray("og_image")
                        ?.optJSONObject(0)
                        ?.optString("url")
                        .orEmpty()
                        .trim()
                ).firstOrNull { isValidNewsImage(it) }.orEmpty()
            }
            if (!isValidNewsImage(cover) && contentHtml.isNotBlank()) {
                cover = extractFirstValidImage(Jsoup.parse(contentHtml, link))
            }

            val date = normalizeDateText(obj.optString("date"))
            out += NewsArticle(
                id = "${source.id}_${obj.optLong("id", link.hashCode().toLong())}",
                sourceId = source.id,
                sourceName = source.name,
                categoryId = source.categoryId,
                categoryName = catName,
                title = title,
                summary = summary,
                url = link,
                coverUrl = cover,
                publishedAt = date,
                extractedCodes = extractCodesFromText("$title $summary")
            )
        }
        return out
    }

    fun parseRssXml(xml: String, source: NewsSourceSpec): List<NewsArticle> {
        val doc = Jsoup.parse(xml, source.homeUrl, Parser.xmlParser())
        val items = doc.select("item, entry")
        val out = mutableListOf<NewsArticle>()
        val seen = LinkedHashSet<String>()
        val catName = categoryNameOf(source.categoryId)

        for (item in items) {
            val title = Jsoup.parse(item.selectFirst("title")?.text().orEmpty()).text().trim()
            val link = item.selectFirst("link")?.let { el ->
                el.attr("href").ifBlank { el.text() }
            }.orEmpty().trim()
            if (title.length < 4 || !link.startsWith("http") || !seen.add(link)) continue

            val descRaw = item.selectFirst("content|encoded, description, summary, content")?.text().orEmpty()
            val descDoc = Jsoup.parse(descRaw, link)
            val summary = descDoc.text().replace(Regex("\\s+"), " ").trim().take(180)

            val cover = listOf(
                item.selectFirst("media|thumbnail, media|content, enclosure[type^=image]")?.attr("url").orEmpty(),
                item.selectFirst("enclosure")?.attr("url").orEmpty(),
                extractFirstValidImage(descDoc)
            ).firstOrNull { isValidNewsImage(it) }.orEmpty()

            val dateRaw = item.selectFirst("pubDate, published, updated, dc|date")?.text().orEmpty()
            val date = normalizeDateText(dateRaw).ifBlank { parseRfc822Date(dateRaw) }

            out += NewsArticle(
                id = "${source.id}_${link.hashCode()}",
                sourceId = source.id,
                sourceName = source.name,
                categoryId = source.categoryId,
                categoryName = catName,
                title = title,
                summary = summary,
                url = link,
                coverUrl = cover,
                publishedAt = date,
                extractedCodes = extractCodesFromText("$title $summary")
            )
            if (out.size >= 20) break
        }
        return out
    }

    fun parseHtmlList(html: String, baseUrl: String, source: NewsSourceSpec): List<NewsArticle> {
        val doc = Jsoup.parse(html, baseUrl)
        val out = mutableListOf<NewsArticle>()
        val seenUrls = LinkedHashSet<String>()
        val catName = categoryNameOf(source.categoryId)

        // Specialized parser for AV-League actress encyclopedia list
        if (source.id == "avleague") {
            val actressAnchors = doc.select("a[href*=/actress/]")
            for (a in actressAnchors) {
                val href = a.absUrl("href").trim()
                if (!href.startsWith("http") || !seenUrls.add(href)) continue
                val parent = a.parent()
                val grand = parent?.parent()
                val container = grand ?: parent ?: a
                val img = a.selectFirst("img") ?: container.selectFirst("img")
                val name = listOf(
                    a.attr("title").trim(),
                    img?.attr("alt").orEmpty().trim(),
                    a.text().trim()
                ).firstOrNull { it.length in 2..40 }.orEmpty().replace(Regex("\\s+"), " ").trim()
                if (name.length < 2) continue

                val cover = extractFirstValidImage(a).ifBlank { extractFirstValidImage(container) }
                val rawInfo = container.text().replace(Regex("\\s+"), " ").trim()
                val summary = rawInfo.replace(name, "").trim().take(160)
                out += NewsArticle(
                    id = "${source.id}_${href.hashCode()}",
                    sourceId = source.id,
                    sourceName = source.name,
                    categoryId = source.categoryId,
                    categoryName = catName,
                    title = name,
                    summary = summary,
                    url = href,
                    coverUrl = cover,
                    publishedAt = normalizeDateText(rawInfo),
                    extractedCodes = extractCodesFromText("$name $summary")
                )
                if (out.size >= 24) break
            }
            if (out.isNotEmpty()) return out
        }

        val containerSelectors = when (source.id) {
            "playno1" -> listOf(
                ".fire_float",
                ".fire_all",
                ".xld dl",
                ".bm_c .bbda",
                "dl.bbda",
                ".portal_list li",
                "article"
            )
            "sfunhk" -> listOf(
                "[data-hook=post-list-item]",
                "article",
                ".blog-post-homepage-card",
                ".post-item"
            )
            "clickme" -> listOf(
                "article",
                ".article-item",
                ".list-item",
                ".post-item",
                ".card",
                "div.item",
                "li.item"
            )
            "zetsubou", "avrankingmtm", "mygreatjav", "panpan", "jpnightlife" -> listOf(
                "article",
                ".entry-card",
                ".post-card",
                ".post",
                ".entry",
                ".list-item",
                ".archive-item",
                ".card",
                "li.post"
            )
            else -> listOf(
                "article",
                ".post",
                ".entry",
                ".article-item",
                ".post-item",
                ".list-item",
                ".news-item",
                ".blog-post"
            )
        }

        val containers = containerSelectors.asSequence()
            .map { doc.select(it) }
            .firstOrNull { it.size >= 2 }
            ?: emptyList()

        for (box in containers) {
            val anchor = box.selectFirst(
                "h3 a[href], h2 a[href], dt.xs2 a[href], .entry-title a[href], .post-title a[href], .title a[href], a[href*=/post/], a[href*=article-], a[href*=mod=view], a[href]"
            ) ?: continue
            val href = anchor.absUrl("href").trim()
            if (!isArticleUrl(href, source) || !seenUrls.add(href)) continue

            val title = listOf(
                anchor.attr("title").trim(),
                anchor.text().trim(),
                box.selectFirst("h2, h3, dt.xs2, .title, [data-hook=post-title]")?.text().orEmpty().trim()
            ).firstOrNull { it.length >= 4 }.orEmpty().replace(Regex("\\s+"), " ").trim()
            if (title.length < 4) continue

            val summary = listOf(
                box.selectFirst("dd.xs2, .fire_p, .entry-summary, .entry-content, .excerpt, .summary, .desc, [data-hook=post-description], p")?.text().orEmpty()
            ).firstOrNull { it.isNotBlank() && it.trim() != title }.orEmpty()
                .replace(Regex("\\s+"), " ")
                .trim()
                .take(180)

            val cover = extractFirstValidImage(box)
            val date = normalizeDateText(
                listOf(
                    box.selectFirst("time")?.attr("datetime").orEmpty(),
                    box.selectFirst("time, .date, .time, .meta, .xg1, span.xg1")?.text().orEmpty(),
                    box.text()
                ).joinToString(" ")
            )

            out += NewsArticle(
                id = "${source.id}_${href.hashCode()}",
                sourceId = source.id,
                sourceName = source.name,
                categoryId = source.categoryId,
                categoryName = catName,
                title = title,
                summary = summary,
                url = href,
                coverUrl = cover,
                publishedAt = date,
                extractedCodes = extractCodesFromText("$title $summary")
            )
            if (out.size >= 20) break
        }

        // Generic anchor fallback if structured containers didn't match
        if (out.isEmpty()) {
            val links = doc.select("a[href]")
            for (a in links) {
                val href = a.absUrl("href").trim()
                if (!isArticleUrl(href, source) || !seenUrls.add(href)) continue
                val title = a.attr("title").ifBlank { a.text() }.replace(Regex("\\s+"), " ").trim()
                if (title.length < 6 || title.length > 140) continue
                val parent = a.parent()
                val cover = extractFirstValidImage(a).ifBlank {
                    if (parent != null) extractFirstValidImage(parent) else ""
                }
                val date = normalizeDateText(parent?.text().orEmpty())
                out += NewsArticle(
                    id = "${source.id}_${href.hashCode()}",
                    sourceId = source.id,
                    sourceName = source.name,
                    categoryId = source.categoryId,
                    categoryName = catName,
                    title = title,
                    summary = "",
                    url = href,
                    coverUrl = cover,
                    publishedAt = date,
                    extractedCodes = extractCodesFromText(title)
                )
                if (out.size >= 15) break
            }
        }
        return out
    }

    private fun isArticleUrl(url: String, source: NewsSourceSpec): Boolean {
        if (!url.startsWith("http://") && !url.startsWith("https://")) return false
        val low = url.lowercase()
        val homeClean = source.homeUrl.substringBefore("#").lowercase().trimEnd('/')
        if (low.substringBefore("#").trimEnd('/') == homeClean) return false
        if (low.contains("javascript:") || low.contains("/tag/") ||
            low.contains("/page/") || low.contains("/author/") || low.contains("/wp-login") ||
            low.contains("mod=list") || low.contains("member.php") || low.contains("search.php")
        ) {
            return false
        }
        val sourceHost = runCatching { URL(source.homeUrl).host.lowercase().removePrefix("www.").removePrefix("m.") }.getOrDefault("")
        val linkHost = runCatching { URL(url).host.lowercase().removePrefix("www.").removePrefix("m.") }.getOrDefault("")
        val baseDomain = sourceHost.split(".").takeLast(2).joinToString(".")
        if (baseDomain.isNotEmpty() && linkHost != baseDomain && !linkHost.endsWith(".$baseDomain")) {
            return false
        }
        return when (source.id) {
            "playno1" -> low.contains("article-") || low.contains("mod=view") || low.contains("thread-") || low.contains("viewthread")
            "clickme" -> low.contains("/r/") || low.contains("/c/") || low.contains("/article") || Regex("""/\d{4,}""").containsMatchIn(low)
            "sfunhk" -> low.contains("/post/")
            "avleague" -> low.contains("/actress/")
            else -> {
                val path = runCatching { URL(url).path.trim('/') }.getOrDefault("")
                path.isNotEmpty() && !path.startsWith("category/") && !path.endsWith("/categories")
            }
        }
    }

    private fun extractFirstValidImage(element: org.jsoup.nodes.Element): String {
        val imgs = element.select("img")
        for (img in imgs) {
            val candidates = listOf(
                img.absUrl("data-src"),
                img.absUrl("data-original"),
                img.absUrl("data-lazy-src"),
                img.absUrl("data-actualsrc"),
                img.absUrl("src")
            )
            val hit = candidates.firstOrNull { isValidNewsImage(it) }
            if (hit != null) return hit
        }
        return ""
    }

    private fun isValidNewsImage(raw: String): Boolean {
        val u = raw.trim()
        if (!u.startsWith("http://") && !u.startsWith("https://")) return false
        val low = u.lowercase()
        if (low.endsWith(".svg") || low.endsWith(".ico") || low.contains("gravatar") ||
            low.contains("emoji") || low.contains("logo") ||
            low.contains("smiley") || low.contains("loading") || low.contains("pixel") ||
            low.contains("blank.gif") || low.contains("spacer")
        ) {
            return false
        }
        return true
    }

    private fun parseRfc822Date(raw: String): String {
        val months = mapOf(
            "jan" to "01", "feb" to "02", "mar" to "03", "apr" to "04",
            "may" to "05", "jun" to "06", "jul" to "07", "aug" to "08",
            "sep" to "09", "oct" to "10", "nov" to "11", "dec" to "12"
        )
        val m = Regex("""(\d{1,2})\s+([A-Za-z]{3})\s+((?:19|20)\d{2})""").find(raw) ?: return ""
        val day = m.groupValues[1].padStart(2, '0')
        val mon = months[m.groupValues[2].lowercase()] ?: return ""
        val year = m.groupValues[3]
        return "$year-$mon-$day"
    }

    private fun fetchSourceLive(source: NewsSourceSpec): Pair<List<NewsArticle>, String?> {
        val errors = mutableListOf<String>()

        // 0. Category-filtered WordPress REST API
        if (source.wpCategorySlug.isNotBlank() && source.wpApiBase.isNotBlank()) {
            val catRes = runCatching {
                val catUrl = "${source.wpApiBase}/categories?slug=${source.wpCategorySlug}"
                val cats = JSONArray(fetchTextAutoCharset(catUrl, connectMs = 5_000, readMs = 7_000, cookie = source.cookie))
                if (cats.length() > 0) {
                    val catId = cats.optJSONObject(0)?.optLong("id", 0L) ?: 0L
                    if (catId > 0L) {
                        val postsUrl = "${source.wpApiBase}/posts?categories=$catId&per_page=15&_embed"
                        parseWpPostsJson(
                            fetchTextAutoCharset(postsUrl, connectMs = 6_000, readMs = 8_000, cookie = source.cookie),
                            source
                        )
                    } else emptyList()
                } else emptyList()
            }
            catRes.onSuccess { list ->
                if (list.isNotEmpty()) return list to null
            }.onFailure { errors += it.message.orEmpty() }
        }

        // 1. WordPress JSON API
        for (wpUrl in source.wpApiUrls) {
            val res = runCatching { fetchTextAutoCharset(wpUrl, connectMs = 6_000, readMs = 8_000, cookie = source.cookie) }
            res.onSuccess { body ->
                val list = parseWpPostsJson(body, source)
                if (list.isNotEmpty()) return list to null
            }.onFailure { errors += it.message.orEmpty() }
        }

        // 2. RSS / Atom XML feed
        for (rssUrl in source.rssUrls) {
            val res = runCatching { fetchTextAutoCharset(rssUrl, connectMs = 6_000, readMs = 8_000, cookie = source.cookie, desktopUa = true) }
            res.onSuccess { body ->
                if (body.contains("<rss", ignoreCase = true) || body.contains("<feed", ignoreCase = true) || body.contains("<item", ignoreCase = true)) {
                    val list = parseRssXml(body, source)
                    if (list.isNotEmpty()) return list to null
                }
            }.onFailure { errors += it.message.orEmpty() }
        }

        // 3. Direct HTML list parsing
        for (htmlUrl in source.htmlUrls) {
            val res = runCatching { fetchTextAutoCharset(htmlUrl, connectMs = 7_000, readMs = 10_000, cookie = source.cookie, desktopUa = true) }
            res.onSuccess { body ->
                val list = parseHtmlList(body, htmlUrl, source)
                if (list.isNotEmpty()) return list to null
            }.onFailure { errors += it.message.orEmpty() }
        }

        return emptyList<NewsArticle>() to errors.firstOrNull { it.isNotBlank() }
    }

    suspend fun fetchAllNews(context: Context): NewsFeedResult = withContext(Dispatchers.IO) {
        val mergedByUrl = LinkedHashMap<String, NewsArticle>()
        val errors = mutableListOf<String>()
        var remoteUpdatedAt = ""

        withTimeoutOrNull(20_000L) {
            coroutineScope {
                val remoteJob = async {
                    runCatching {
                        val raw = fetchTextAutoCharset(REMOTE_NEWS_JSON_URL, connectMs = 6_000, readMs = 8_000)
                        val updated = runCatching { JSONObject(raw).optString("updatedAt") }.getOrDefault("")
                        parseNewsJson(raw) to updated
                    }
                }
                val liveJobs = SOURCES.map { src ->
                    async { src to runCatching { fetchSourceLive(src) } }
                }

                // Prefer live-fetched articles first, then backfill from pre-aggregated GitHub Pages news.json
                val liveResults = liveJobs.awaitAll()
                for ((src, res) in liveResults) {
                    res.fold(
                        onSuccess = { (items, err) ->
                            items.forEach { a -> mergedByUrl[a.url] = a }
                            if (items.isEmpty() && !err.isNullOrBlank()) {
                                errors += "${src.name}: $err"
                            }
                        },
                        onFailure = { err ->
                            errors += "${src.name}: ${err.message}"
                        }
                    )
                }

                remoteJob.await().onSuccess { (remoteItems, updated) ->
                    remoteUpdatedAt = updated
                    remoteItems.forEach { a ->
                        if (!mergedByUrl.containsKey(a.url)) {
                            mergedByUrl[a.url] = a
                        }
                    }
                }
            }
        }

        val sorted = interleaveAndSort(mergedByUrl.values.toList())
        val finalUpdatedAt = remoteUpdatedAt.ifBlank {
            java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault()).format(java.util.Date())
        }
        if (sorted.isNotEmpty()) {
            saveCachedArticles(context, sorted, finalUpdatedAt)
        }
        val counts = sorted.groupingBy { it.sourceId }.eachCount()
        NewsFeedResult(
            articles = sorted,
            updatedAt = finalUpdatedAt,
            sourceCounts = counts,
            errors = errors
        )
    }

    suspend fun searchNewsOnline(rawQuery: String): List<NewsArticle> = withContext(Dispatchers.IO) {
        val q = rawQuery.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val enc = java.net.URLEncoder.encode(q, "UTF-8")
        val merged = LinkedHashMap<String, NewsArticle>()
        val wpSources = SOURCES.filter { it.wpApiUrls.isNotEmpty() }
        withTimeoutOrNull(14_000L) {
            coroutineScope {
                val jobs = wpSources.map { src ->
                    async {
                        val baseApi = src.wpApiUrls.first()
                        val sep = if ('?' in baseApi) "&" else "?"
                        val searchUrl = "$baseApi${sep}search=$enc"
                        runCatching {
                            val body = fetchTextAutoCharset(
                                searchUrl,
                                connectMs = 5_000,
                                readMs = 8_000,
                                cookie = src.cookie,
                                desktopUa = true
                            )
                            if (body.trimStart().startsWith("[")) {
                                parseWpPostsJson(body, src)
                            } else {
                                emptyList()
                            }
                        }.getOrDefault(emptyList())
                    }
                }
                jobs.awaitAll().flatten().forEach { art ->
                    if (!merged.containsKey(art.url)) merged[art.url] = art
                }
            }
        }
        interleaveAndSort(merged.values.toList())
    }

    private fun interleaveAndSort(list: List<NewsArticle>): List<NewsArticle> {
        val bySource = SOURCES.map { src ->
            list.filter { it.sourceId == src.id }
                .sortedByDescending { it.publishedAt.ifBlank { "0000-00-00" } }
        }.filter { it.isNotEmpty() }

        val knownIds = SOURCES.map { it.id }.toSet()
        val others = list.filter { it.sourceId !in knownIds }

        val interleaved = ArrayList<NewsArticle>(list.size)
        val maxLen = bySource.maxOfOrNull { it.size } ?: 0
        for (idx in 0 until maxLen) {
            val layer = bySource.mapNotNull { it.getOrNull(idx) }
                .sortedByDescending { it.publishedAt.ifBlank { "0000-00-00" } }
            interleaved.addAll(layer)
        }
        interleaved.addAll(others)
        return interleaved
    }

    fun getCachedArticleDetail(url: String): NewsArticleDetail? = detailCache[url.trim()]

    suspend fun fetchArticleDetail(article: NewsArticle): NewsArticleDetail = withContext(Dispatchers.IO) {
        detailCache[article.url]?.let { return@withContext it }

        val cookie = sourceById(article.sourceId)?.cookie.orEmpty()
        val html = runCatching {
            fetchTextAutoCharset(article.url, connectMs = 7_000, readMs = 10_000, cookie = cookie, desktopUa = true)
        }.getOrDefault("")

        if (html.isBlank()) {
            return@withContext NewsArticleDetail(
                url = article.url,
                paragraphs = listOfNotNull(article.summary.takeIf { it.isNotBlank() }),
                images = listOfNotNull(article.coverUrl.takeIf { it.isNotBlank() }),
                extractedCodes = article.extractedCodes
            )
        }

        val detail = parseArticleDetailHtml(html, article)
        if (detail.paragraphs.isNotEmpty() || detail.images.isNotEmpty()) {
            detailCache[article.url] = detail
        }
        detail
    }

    fun parseArticleDetailHtml(html: String, article: NewsArticle): NewsArticleDetail {
        val doc = Jsoup.parse(html, article.url)
        doc.select("script, style, nav, header, footer, aside, .sidebar, .related, .comments, #comments, .share, .ad, .ads").remove()

        val contentRoot = listOf(
            ".entry-content",
            ".post-content",
            ".article-content",
            "#article_content",
            "td#article_content",
            ".t_f",
            "article .content",
            "article",
            "main"
        ).asSequence()
            .mapNotNull { doc.selectFirst(it) }
            .firstOrNull { it.text().trim().length >= 40 }
            ?: doc.body()

        val blocks = mutableListOf<NewsContentBlock>()
        val paragraphs = mutableListOf<String>()
        val images = LinkedHashSet<String>()
        val seenText = HashSet<String>()

        fun emitText(raw: String, isHeading: Boolean = false) {
            val txt = raw.replace(Regex("\\s+"), " ").trim()
            val minLen = if (isHeading) 2 else 6
            if (txt.length >= minLen && seenText.add(txt) && paragraphs.size < 45) {
                paragraphs += txt
                blocks += NewsContentBlock.TextBlock(text = txt, isHeading = isHeading)
            }
        }

        fun resolveImgUrl(img: org.jsoup.nodes.Element): String? = listOf(
            img.absUrl("data-src"),
            img.absUrl("data-original"),
            img.absUrl("data-lazy-src"),
            img.absUrl("src")
        ).firstOrNull { isValidNewsImage(it) }

        fun emitImage(src: String) {
            if (isValidNewsImage(src) && images.size < 16 && images.add(src)) {
                blocks += NewsContentBlock.ImageBlock(url = src)
            }
        }

        fun walkInlineParagraph(el: org.jsoup.nodes.Element) {
            val buf = StringBuilder()
            fun flushBuf() {
                if (buf.isNotEmpty()) {
                    emitText(buf.toString(), isHeading = false)
                    buf.setLength(0)
                }
            }
            for (child in el.childNodes()) {
                when (child) {
                    is org.jsoup.nodes.TextNode -> buf.append(child.text())
                    is org.jsoup.nodes.Element -> {
                        val tag = child.tagName().lowercase()
                        when {
                            tag == "img" -> {
                                flushBuf()
                                resolveImgUrl(child)?.let { emitImage(it) }
                            }
                            tag == "br" -> buf.append(' ')
                            child.selectFirst("img") != null -> {
                                flushBuf()
                                walkInlineParagraph(child)
                            }
                            else -> buf.append(child.text()).append(' ')
                        }
                    }
                }
            }
            flushBuf()
        }

        fun walkNode(node: org.jsoup.nodes.Node) {
            if (paragraphs.size >= 45 && images.size >= 16) return
            when (node) {
                is org.jsoup.nodes.TextNode -> emitText(node.text())
                is org.jsoup.nodes.Element -> {
                    val tag = node.tagName().lowercase()
                    when (tag) {
                        "script", "style", "noscript", "iframe", "form", "button", "svg" -> Unit
                        "img" -> resolveImgUrl(node)?.let { emitImage(it) }
                        "h1", "h2", "h3", "h4" -> emitText(node.text(), isHeading = true)
                        "p", "li", "blockquote", "figcaption" -> {
                            if (node.selectFirst("img") != null) {
                                walkInlineParagraph(node)
                            } else {
                                emitText(node.text())
                            }
                        }
                        else -> {
                            for (child in node.childNodes()) {
                                walkNode(child)
                            }
                        }
                    }
                }
            }
        }

        if (contentRoot != null) {
            walkNode(contentRoot)
        }

        if (paragraphs.isEmpty()) {
            val fallbackText = contentRoot?.text().orEmpty().replace(Regex("\\s+"), " ").trim()
            if (fallbackText.isNotBlank()) {
                emitText(fallbackText.take(1500))
            } else if (article.summary.isNotBlank()) {
                emitText(article.summary)
            }
        }

        // Prepend cover image at top only if the article doesn't already lead with an image
        val hasEarlyImage = blocks.take(2).any { it is NewsContentBlock.ImageBlock }
        if (!hasEarlyImage && article.coverUrl.isNotBlank() && isValidNewsImage(article.coverUrl) && article.coverUrl !in images) {
            images.add(article.coverUrl)
            blocks.add(0, NewsContentBlock.ImageBlock(url = article.coverUrl))
        }

        val allText = buildString {
            append(article.title).append(' ')
            append(article.summary).append(' ')
            paragraphs.forEach { append(it).append(' ') }
        }
        val codes = (article.extractedCodes + extractCodesFromText(allText)).distinct().take(10)

        return NewsArticleDetail(
            url = article.url,
            paragraphs = paragraphs,
            images = images.toList(),
            extractedCodes = codes,
            blocks = blocks
        )
    }

    private fun fetchTextAutoCharset(
        urlStr: String,
        connectMs: Int = 7_000,
        readMs: Int = 10_000,
        cookie: String = "",
        desktopUa: Boolean = false
    ): String {
        val parsed = runCatching { URL(urlStr) }.getOrNull()
        val referer = if (parsed != null) "${parsed.protocol}://${parsed.host}/" else ""
        val ua = if (desktopUa) {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        } else {
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
        }
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectMs
            readTimeout = readMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", ua)
            setRequestProperty("Accept", "application/json,application/rss+xml,application/xml,text/html,*/*;q=0.8")
            setRequestProperty("Accept-Language", "zh-TW,zh-CN;q=0.9,ja;q=0.8,en;q=0.7")
            if (referer.isNotBlank()) setRequestProperty("Referer", referer)
            if (cookie.isNotBlank()) setRequestProperty("Cookie", cookie)
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val bytes = stream?.use { it.readBytes() } ?: ByteArray(0)
            if (code !in 200..299) error("HTTP $code")

            val headerCharset = conn.contentType?.let { ct ->
                metaCharsetRegex.find(ct)?.groupValues?.getOrNull(1)
            }
            val sniffAscii = String(bytes, 0, minOf(bytes.size, 2048), Charsets.ISO_8859_1)
            val metaCharset = metaCharsetRegex.find(sniffAscii)?.groupValues?.getOrNull(1)
            val charsetName = (headerCharset ?: metaCharset ?: "UTF-8").trim()
            val charset = runCatching { Charset.forName(charsetName) }.getOrDefault(Charsets.UTF_8)
            return String(bytes, charset)
        } finally {
            conn.disconnect()
        }
    }
}
