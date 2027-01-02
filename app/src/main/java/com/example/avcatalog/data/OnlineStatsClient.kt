package com.example.avcatalog.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class SearchTemplateConfig(
    val endpointTemplate: String = "$CUSTOM_DOMAIN_ORIGIN/search/{query}",
    val mirrorTemplates: List<String> = DEFAULT_MIRRORS,
    val headersJson: String = "",
    val titleKey: String = "title",
    val urlKey: String = "url",
    val avatarKey: String = "avatar"
) {
    companion object {
        const val CUSTOM_DOMAIN_ORIGIN = "https://av.xuchen520.vip"
        val DEFAULT_MIRRORS = listOf(
            "https://av.xuchen520.vip/search/{query}",
            "https://plain-shadow-1cd0.bican1314.workers.dev/search?q={query}",
            "${com.example.avcatalog.BuildConfig.DATA_BASE_URL}/stats.json"
        )
    }
}

data class ActressCandidate(
    val name: String,
    val profileUrl: String = "",
    val avatarUrl: String = ""
)

data class SearchBundle(
    val actresses: List<ActressEntity> = emptyList(),
    val codes: List<VideoCodeEntity> = emptyList(),
    val errors: List<String> = emptyList(),
    val resolvedName: String = ""
)

class OnlineSearchClient(private val context: Context) {

    private val prefs = context.getSharedPreferences("online_search_prefs", Context.MODE_PRIVATE)
    private val resolver = ActressNameResolver.getInstance(context)
    private val cacheStore = mutableMapOf<String, List<ActressCandidate>>()

    private val primaryOrigin = SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN
    private val backupEndpoints = listOf(
        "https://plain-shadow-1cd0.bican1314.workers.dev/search?q=",
        "${com.example.avcatalog.BuildConfig.DATA_BASE_URL}/stats.json"
    )

    fun loadTemplate(): SearchTemplateConfig {
        val ep = prefs.getString("endpoint", null) ?: "$primaryOrigin/search/{query}"
        val mirrorsRaw = prefs.getString("mirrors", null)
        val mirrors = mirrorsRaw?.lines()?.map { it.trim() }?.filter { it.isNotEmpty() }
            ?.ifEmpty { SearchTemplateConfig.DEFAULT_MIRRORS }
            ?: SearchTemplateConfig.DEFAULT_MIRRORS
        val headers = prefs.getString("headers", "") ?: ""
        return SearchTemplateConfig(
            endpointTemplate = ep,
            mirrorTemplates = mirrors,
            headersJson = headers
        )
    }

    fun saveTemplate(cfg: SearchTemplateConfig) {
        prefs.edit()
            .putString("endpoint", cfg.endpointTemplate)
            .putString("mirrors", cfg.mirrorTemplates.joinToString("\n"))
            .putString("headers", cfg.headersJson)
            .apply()
    }

    fun getCachedCandidates(query: String): List<ActressCandidate> =
        cacheStore[ScriptConverter.foldForMatch(query)].orEmpty()

    suspend fun searchActress(
        query: String,
        cfg: SearchTemplateConfig = loadTemplate()
    ): Result<List<ActressCandidate>> = runCatching {
        val bundle = searchAll(query)
        val list = buildList {
            bundle.actresses.forEach { a ->
                val aliasHint = resolver.getDisplayAliases(a.name)
                val displayName = if (aliasHint.isNotBlank() && !a.name.contains(aliasHint)) {
                    "${a.name} ($aliasHint)"
                } else {
                    a.name
                }
                add(ActressCandidate(name = displayName, profileUrl = a.sourceSite, avatarUrl = a.avatarUrl))
            }
            bundle.codes.forEach { c ->
                add(
                    ActressCandidate(
                        name = "${c.code} ${c.title}".trim(),
                        profileUrl = c.detailUrl.ifBlank { c.sourceSite },
                        avatarUrl = c.coverUrl
                    )
                )
            }
        }
        if (list.isNotEmpty()) {
            cacheStore[ScriptConverter.foldForMatch(query)] = list
        }
        list
    }

    suspend fun searchAll(
        query: String,
        directStarUrl: String = ""
    ): SearchBundle = withContext(Dispatchers.IO) {
        val q = JavBusFetcher.cleanActressName(query)
        if (q.isEmpty()) return@withContext SearchBundle()

        val isCode = ScriptConverter.isJavCode(q)
        val compactCode = q.uppercase().replace("-", "")
        val collectedCodes = linkedMapOf<String, VideoCodeEntity>()
        val collectedActresses = linkedMapOf<String, ActressEntity>()
        val errors = mutableListOf<String>()

        if (isCode) {
            val encoded = URLEncoder.encode(q, "UTF-8")
            val primaryUrls = listOf(
                "$primaryOrigin/$q",
                "$primaryOrigin/$compactCode",
                "$primaryOrigin/search/$encoded"
            )
            for (url in primaryUrls) {
                fetchText(url).fold(
                    onSuccess = { body ->
                        parseMoviePage(body, q, url, collectedCodes, collectedActresses, fallbackActress = "")
                    },
                    onFailure = { err ->
                        errors += "主源(${url.removePrefix("https://").take(32)}): ${err.message}"
                    }
                )
                if (collectedCodes.isNotEmpty()) break
            }

            if (collectedCodes.isEmpty()) {
                val terms = setOf(ScriptConverter.foldForMatch(q), q.lowercase())
                searchBackups(q, terms, compactCode, collectedCodes, collectedActresses, errors)
            }

            return@withContext SearchBundle(
                actresses = collectedActresses.values.toList(),
                codes = collectedCodes.values.toList(),
                errors = errors,
                resolvedName = q.uppercase()
            )
        }

        // Phase 0: If caller already has a known star profile URL (e.g. from 演員 / 演員月榜), fetch it directly!
        val trimmedDirect = directStarUrl.trim()
        if (trimmedDirect.startsWith("http") && trimmedDirect.contains("/star/", ignoreCase = true)) {
            val directFound = fetchStarPage(
                star = ParsedStar(name = q, starUrl = trimmedDirect, avatarUrl = ""),
                originalQuery = q,
                searchTerm = q,
                collectedCodes = collectedCodes,
                collectedActresses = collectedActresses,
                errors = errors
            )
            if (collectedCodes.isNotEmpty()) {
                return@withContext SearchBundle(
                    actresses = collectedActresses.values.toList(),
                    codes = collectedCodes.values.toList(),
                    errors = errors,
                    resolvedName = directFound.ifBlank { q }
                )
            }
        }

        // Non-code query: resolve Chinese / English / Japanese actress aliases (local dict + online Wikipedia/Wikidata)
        val resolved = resolver.resolveOnline(q)
        val jpCandidates = resolved.japaneseCandidates.distinct().take(4)
        val enCandidates = resolved.englishCandidates.distinct().take(3)
        var resolvedDisplayName = resolved.canonicalJapanese ?: q

        // Phase A: Star lookup using Japanese candidates (only treat as exact star if name closely matches query)
        var exactStarMatched = false
        for (jp in jpCandidates) {
            if (collectedCodes.isNotEmpty()) break
            val encodedJp = URLEncoder.encode(jp, "UTF-8")
            val starSearchUrl = "$primaryOrigin/searchstar/$encodedJp"
            val found = fetchAndFollowStar(
                searchUrl = starSearchUrl,
                originalQuery = q,
                searchTerm = jp,
                collectedCodes = collectedCodes,
                collectedActresses = collectedActresses,
                errors = errors
            )
            if (found.isNotBlank()) {
                val foldedFound = ScriptConverter.foldForMatch(found)
                val foldedQ = ScriptConverter.foldForMatch(q)
                if (foldedFound == foldedQ || foldedFound == ScriptConverter.foldForMatch(jp)) {
                    resolvedDisplayName = found
                    exactStarMatched = true
                }
                break
            }
        }

        // Phase B: English star lookup (try /searchstar/ first as some proxies block /en/searchstar/)
        if (collectedCodes.isEmpty() && enCandidates.isNotEmpty()) {
            for (en in enCandidates) {
                if (collectedCodes.isNotEmpty()) break
                val encodedEn = URLEncoder.encode(en, "UTF-8")
                for (enStarSearchUrl in listOf(
                    "$primaryOrigin/searchstar/$encodedEn",
                    "$primaryOrigin/en/searchstar/$encodedEn"
                )) {
                    if (collectedCodes.isNotEmpty()) break
                    val found = fetchAndFollowStar(
                        searchUrl = enStarSearchUrl,
                        originalQuery = q,
                        searchTerm = en,
                        collectedCodes = collectedCodes,
                        collectedActresses = collectedActresses,
                        errors = errors
                    )
                    if (found.isNotBlank()) {
                        val foldedFound = ScriptConverter.foldForMatch(found)
                        val foldedQ = ScriptConverter.foldForMatch(q)
                        if (foldedFound == foldedQ) {
                            resolvedDisplayName = found
                            exactStarMatched = true
                        }
                        break
                    }
                }
            }
        }

        // Phase C: ALWAYS run general movie title/keyword search (censored + uncensored)
        // unless an exact actress match already returned a full catalog (>= 20 items).
        if (!exactStarMatched || collectedCodes.size < 20) {
            val searchUrls = buildList {
                val rawEnc = URLEncoder.encode(q, "UTF-8")
                add("$primaryOrigin/search/$rawEnc" to q)
                add("$primaryOrigin/uncensored/search/$rawEnc" to q)
                for (jp in jpCandidates.take(2)) {
                    val enc = URLEncoder.encode(jp, "UTF-8")
                    add("$primaryOrigin/search/$enc" to jp)
                    add("$primaryOrigin/uncensored/search/$enc" to jp)
                }
                for (en in enCandidates.take(1)) {
                    val enc = URLEncoder.encode(en, "UTF-8")
                    add("$primaryOrigin/en/search/$enc" to en)
                }
            }.distinctBy { it.first }

            for ((url, term) in searchUrls) {
                if (collectedCodes.size >= 40) break
                if (url.contains("/searchstar/")) {
                    val found = fetchAndFollowStar(
                        searchUrl = url,
                        originalQuery = q,
                        searchTerm = term,
                        collectedCodes = collectedCodes,
                        collectedActresses = collectedActresses,
                        errors = errors
                    )
                    if (found.isNotBlank() && ScriptConverter.foldForMatch(found) == ScriptConverter.foldForMatch(q)) {
                        resolvedDisplayName = found
                    }
                } else {
                    fetchText(url).fold(
                        onSuccess = { body ->
                            val actressLabel = resolved.canonicalJapanese ?: term
                            val countBefore = collectedCodes.size
                            parseMoviePage(body, q, url, collectedCodes, collectedActresses, fallbackActress = actressLabel)
                            if (collectedCodes.size > countBefore) {
                                resolvedDisplayName = actressLabel
                                resolver.rememberAlias(q, actressLabel, term)
                            } else {
                                // Some search pages include a star card link — follow it if present
                                val star = pickBestStar(JavBusFetcher.parseStarsFromHtml(body, url), term, q)
                                if (star != null) {
                                    val followed = fetchStarPage(
                                        star = star,
                                        originalQuery = q,
                                        searchTerm = term,
                                        collectedCodes = collectedCodes,
                                        collectedActresses = collectedActresses,
                                        errors = errors
                                    )
                                    if (followed.isNotBlank()) resolvedDisplayName = followed
                                }
                            }
                        },
                        onFailure = { err ->
                            errors += "主源(${url.removePrefix("https://").take(32)}): ${err.message}"
                        }
                    )
                }
            }
        }

        // Phase D: Backup endpoints (workers.dev with Japanese term + stats.json with full multilingual terms)
        if (collectedCodes.isEmpty() && collectedActresses.isEmpty()) {
            val backupQuery = jpCandidates.firstOrNull() ?: q
            val refreshedTerms = resolver.resolveLocal(q).allMatchTerms
            searchBackups(backupQuery, refreshedTerms, compactCode, collectedCodes, collectedActresses, errors)
        }

        // Ensure discovered canonical Japanese name is remembered bidirectionally with user's query
        if (collectedCodes.isNotEmpty() || collectedActresses.isNotEmpty()) {
            val bestActor = collectedActresses.values.firstOrNull()?.name
                ?: collectedCodes.values.firstOrNull()?.actressName
                ?: resolvedDisplayName
            if (bestActor.isNotBlank()) {
                resolvedDisplayName = bestActor
                if (ScriptConverter.foldForMatch(bestActor) != ScriptConverter.foldForMatch(q)) {
                    resolver.rememberAlias(q, bestActor)
                }
            }
        }

        SearchBundle(
            actresses = collectedActresses.values.toList(),
            codes = collectedCodes.values.toList(),
            errors = errors,
            resolvedName = resolvedDisplayName
        )
    }

    private fun fetchAndFollowStar(
        searchUrl: String,
        originalQuery: String,
        searchTerm: String,
        collectedCodes: LinkedHashMap<String, VideoCodeEntity>,
        collectedActresses: LinkedHashMap<String, ActressEntity>,
        errors: MutableList<String>
    ): String {
        val html = fetchText(searchUrl).fold(
            onSuccess = { it },
            onFailure = { err ->
                errors += "主源(${searchUrl.removePrefix("https://").take(32)}): ${err.message}"
                return ""
            }
        )
        val stars = JavBusFetcher.parseStarsFromHtml(html, searchUrl)
        val bestStar = pickBestStar(stars, searchTerm, originalQuery) ?: return ""
        return fetchStarPage(
            star = bestStar,
            originalQuery = originalQuery,
            searchTerm = searchTerm,
            collectedCodes = collectedCodes,
            collectedActresses = collectedActresses,
            errors = errors
        )
    }

    private fun fetchStarPage(
        star: ParsedStar,
        originalQuery: String,
        searchTerm: String,
        collectedCodes: LinkedHashMap<String, VideoCodeEntity>,
        collectedActresses: LinkedHashMap<String, ActressEntity>,
        errors: MutableList<String>
    ): String {
        val starUrl = JavBusFetcher.toCanonicalStarUrl(star.starUrl)
        val starHtml = fetchText(starUrl).fold(
            onSuccess = { it },
            onFailure = { err ->
                errors += "演员页(${starUrl.removePrefix("https://").take(32)}): ${err.message}"
                return ""
            }
        )

        val pageCanonical = JavBusFetcher.extractCanonicalActressName(starHtml, starUrl)
        val canonicalName = pageCanonical.ifBlank { star.name }.ifBlank { searchTerm }

        // Remember bidirectional aliases immediately (original Chinese/English query <-> canonical Japanese name)
        resolver.rememberAlias(originalQuery, canonicalName, searchTerm, star.name)

        val movies = JavBusFetcher.parseMoviesFromHtml(starHtml, starUrl, canonicalName)
        for (m in movies) {
            collectedCodes.putIfAbsent(m.code, m)
        }

        if (movies.isEmpty()) {
            parseRegexFallback(starHtml, canonicalName, starUrl, collectedCodes)
        } else {
            val baseStarUrl = starUrl.trimEnd('/').replace(Regex("""/\d+$"""), "")
            var maxPage = extractMaxStarPage(starHtml, baseStarUrl).coerceAtMost(12)
            var page = 2
            while (page <= maxPage) {
                val pageUrl = "$baseStarUrl/$page"
                val pageHtml = fetchText(pageUrl).getOrNull() ?: break
                val discoveredMax = extractMaxStarPage(pageHtml, baseStarUrl).coerceAtMost(12)
                if (discoveredMax > maxPage) maxPage = discoveredMax
                val pageMovies = JavBusFetcher.parseMoviesFromHtml(pageHtml, pageUrl, canonicalName)
                if (pageMovies.isEmpty()) break
                var addedOnPage = 0
                for (m in pageMovies) {
                    if (collectedCodes.putIfAbsent(m.code, m) == null) {
                        addedOnPage++
                    }
                }
                if (addedOnPage == 0) break
                page++
            }
        }

        if (collectedCodes.isNotEmpty() || canonicalName.isNotBlank()) {
            val aliasNote = buildAliasNote(canonicalName, originalQuery)
            collectedActresses.putIfAbsent(
                canonicalName,
                ActressEntity(
                    name = canonicalName,
                    tags = "",
                    notes = aliasNote,
                    avatarUrl = star.avatarUrl,
                    sourceSite = starUrl,
                    isAmateur = false
                )
            )
        }
        return if (collectedCodes.isNotEmpty()) canonicalName else ""
    }

    private fun extractMaxStarPage(html: String, baseStarUrl: String): Int {
        val path = runCatching { URL(baseStarUrl).path.trimEnd('/') }.getOrDefault("")
        if (path.isBlank()) return 1
        val escapedPath = Regex.escape(path)
        val regex = Regex("""href\s*=\s*["'](?:https?://[^"'/]+)?$escapedPath/(\d+)["']""", RegexOption.IGNORE_CASE)
        var maxPage = 1
        for (match in regex.findAll(html)) {
            val pageNum = match.groupValues[1].toIntOrNull() ?: continue
            if (pageNum > maxPage) maxPage = pageNum
        }
        return maxPage
    }

    private fun pickBestStar(stars: List<ParsedStar>, searchTerm: String, originalQuery: String): ParsedStar? {
        if (stars.isEmpty()) return null
        val targetFolded = ScriptConverter.foldForMatch(searchTerm)
        val origFolded = ScriptConverter.foldForMatch(originalQuery)
        val swappedFolded = ScriptConverter.swapTwoWordOrder(searchTerm)?.let { ScriptConverter.foldForMatch(it) }

        return stars.firstOrNull { s ->
            val nf = ScriptConverter.foldForMatch(s.name)
            nf == targetFolded || nf == origFolded || (swappedFolded != null && nf == swappedFolded)
        } ?: stars.firstOrNull { s ->
            val nf = ScriptConverter.foldForMatch(s.name)
            nf.contains(targetFolded) || targetFolded.contains(nf)
        } ?: stars.first()
    }

    private fun buildAliasNote(canonicalName: String, originalQuery: String): String {
        val extras = LinkedHashSet<String>()
        if (ScriptConverter.foldForMatch(originalQuery) != ScriptConverter.foldForMatch(canonicalName)) {
            extras += originalQuery.trim()
        }
        val dictAliases = resolver.getDisplayAliases(canonicalName)
        if (dictAliases.isNotBlank()) {
            dictAliases.split(" / ").map { it.trim() }.filter { it.isNotEmpty() }.forEach { extras += it }
        }
        return if (extras.isNotEmpty()) {
            "别名: ${extras.take(3).joinToString(" / ")} · 检索自动收录"
        } else {
            "检索自动收录"
        }
    }

    private fun searchBackups(
        queryForEndpoint: String,
        terms: Set<String>,
        compactCode: String,
        collectedCodes: LinkedHashMap<String, VideoCodeEntity>,
        collectedActresses: LinkedHashMap<String, ActressEntity>,
        errors: MutableList<String>
    ) {
        val encoded = URLEncoder.encode(queryForEndpoint, "UTF-8")
        for (base in backupEndpoints) {
            val target = if (base.endsWith("stats.json")) base else "$base$encoded"
            fetchText(target).fold(
                onSuccess = { body ->
                    val trimmed = body.trimStart()
                    if (trimmed.startsWith("{") || trimmed.startsWith("[")) {
                        parseJsonFallback(
                            raw = body,
                            terms = terms,
                            compactCode = compactCode,
                            outCodes = collectedCodes,
                            outActresses = collectedActresses
                        )
                    } else {
                        parseMoviePage(body, queryForEndpoint, target, collectedCodes, collectedActresses, fallbackActress = queryForEndpoint)
                    }
                },
                onFailure = { err ->
                    errors += "备用(${base.removePrefix("https://").take(26)}): ${err.message}"
                }
            )
            if (collectedCodes.isNotEmpty() || collectedActresses.isNotEmpty()) break
        }
    }

    private fun parseJsonFallback(
        raw: String,
        terms: Set<String>,
        compactCode: String,
        outCodes: LinkedHashMap<String, VideoCodeEntity>,
        outActresses: LinkedHashMap<String, ActressEntity>
    ) {
        val root = runCatching { JSONObject(raw) }.getOrNull()
        val codeArr: JSONArray? = root?.optJSONArray("codes")
            ?: root?.optJSONArray("items")
            ?: runCatching { JSONArray(raw) }.getOrNull()

        val foldedTerms = terms.map { ScriptConverter.foldForMatch(it) }.filter { it.isNotEmpty() }.toSet()

        if (codeArr != null) {
            for (i in 0 until codeArr.length()) {
                val obj = codeArr.optJSONObject(i) ?: continue
                val code = obj.optString("code").trim().uppercase()
                val title = obj.optString("title").trim()
                val actress = obj.optString("actressName").trim()
                val category = obj.optString("category").trim()
                val hay = ScriptConverter.foldForMatch("$code $title $actress $category")
                val matched = foldedTerms.any { hay.contains(it) } ||
                    (compactCode.isNotEmpty() && code.replace("-", "").contains(compactCode))
                if (matched && code.isNotBlank()) {
                    outCodes[code] = VideoCodeEntity(
                        code = code,
                        title = title.ifBlank { code },
                        actressName = actress,
                        category = category,
                        coverUrl = obj.optString("coverUrl"),
                        detailUrl = obj.optString("detailUrl"),
                        sourceSite = obj.optString("sourceSite", "stats-fallback")
                    )
                }
            }
        }

        val actArr = root?.optJSONArray("actresses") ?: return
        for (i in 0 until actArr.length()) {
            val obj = actArr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            val tags = obj.optString("tags").trim()
            val notes = obj.optString("notes").trim()
            val hay = ScriptConverter.foldForMatch("$name $tags $notes")
            if (name.isNotBlank() && foldedTerms.any { hay.contains(it) }) {
                outActresses[name] = ActressEntity(
                    id = obj.optLong("id", 0L),
                    name = name,
                    tags = tags,
                    notes = notes,
                    avatarUrl = obj.optString("avatarUrl"),
                    sourceSite = obj.optString("sourceSite", "stats-fallback"),
                    isAmateur = obj.optBoolean("isAmateur", false)
                )
            }
        }
    }

    private fun parseMoviePage(
        html: String,
        originalQuery: String,
        sourceUrl: String,
        outCodes: LinkedHashMap<String, VideoCodeEntity>,
        outActresses: LinkedHashMap<String, ActressEntity>,
        fallbackActress: String
    ) {
        if (html.contains("404 Not Found", ignoreCase = true) && !html.contains("<title>", ignoreCase = true)) {
            return
        }

        // First try structured DOM parsing via JavBusFetcher (preserves real covers, titles, and detail URLs!)
        val parsed = runCatching {
            JavBusFetcher.parseMoviesFromHtml(html, sourceUrl, fallbackActress)
        }.getOrDefault(emptyList())

        if (parsed.isNotEmpty()) {
            for (item in parsed) {
                outCodes.putIfAbsent(item.code, item)
            }
            val actressName = fallbackActress.ifBlank { parsed.firstOrNull()?.actressName.orEmpty() }
            if (actressName.isNotBlank() && actressName != "未知女优" && !ScriptConverter.isJavCode(actressName)) {
                outActresses.putIfAbsent(
                    actressName,
                    ActressEntity(
                        name = actressName,
                        tags = "",
                        notes = buildAliasNote(actressName, originalQuery),
                        avatarUrl = parsed.firstOrNull()?.coverUrl.orEmpty(),
                        sourceSite = sourceUrl,
                        isAmateur = false
                    )
                )
            }
            return
        }

        // Fallback to noise-filtered regex extraction if DOM selectors didn't match
        val actressLabel = fallbackActress.ifBlank { originalQuery }
        val added = parseRegexFallback(html, actressLabel, sourceUrl, outCodes)
        if (added > 0 && actressLabel.isNotBlank() && !ScriptConverter.isJavCode(actressLabel)) {
            outActresses.putIfAbsent(
                actressLabel,
                ActressEntity(
                    name = actressLabel,
                    tags = "",
                    notes = buildAliasNote(actressLabel, originalQuery),
                    avatarUrl = "",
                    sourceSite = sourceUrl,
                    isAmateur = false
                )
            )
        }
    }

    private fun parseRegexFallback(
        html: String,
        actressLabel: String,
        sourceUrl: String,
        outCodes: LinkedHashMap<String, VideoCodeEntity>
    ): Int {
        // Strip script/style blocks before regex scanning to avoid CSS/JS false positives
        val stripped = html
            .replace(Regex("""<script\b[^>]*>[\s\S]*?</script>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<style\b[^>]*>[\s\S]*?</style>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<[^>]+>"""), " ")

        val regex = Regex("""\b([A-Z]{2,6}-\d{2,5})\b""")
        val matches = regex.findAll(stripped.uppercase())
            .map { it.groupValues[1] }
            .filter { JavBusFetcher.isLikelyJavCode(it) }
            .distinct()
            .take(100)
            .toList()

        var added = 0
        for (code in matches) {
            if (outCodes.putIfAbsent(
                    code,
                    VideoCodeEntity(
                        code = code,
                        title = if (actressLabel.isNotBlank()) "$actressLabel · $code" else code,
                        actressName = actressLabel,
                        category = "",
                        coverUrl = "",
                        detailUrl = sourceUrl,
                        sourceSite = sourceUrl
                    )
                ) == null
            ) {
                added++
            }
        }
        return added
    }

    private fun fetchText(urlStr: String): Result<String> = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
            )
            setRequestProperty("Accept", "application/json,text/html,*/*")
            setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,ja;q=0.8,en;q=0.7")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            if (code == 429) error("上游限流 (429)")
            if (code !in 200..299) error("HTTP $code")
            if (text.contains("error code: 1015", ignoreCase = true)) error("上游限流 (1015)")
            text
        } finally {
            conn.disconnect()
        }
    }
}
