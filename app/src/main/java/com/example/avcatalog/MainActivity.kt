package com.example.avcatalog

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.lifecycleScope
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.AppDatabase
import com.example.avcatalog.data.AvNewsFetcher
import com.example.avcatalog.data.CatalogDao
import com.example.avcatalog.data.JavBusFetcher
import com.example.avcatalog.data.NewsArticle
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.ScriptConverter
import com.example.avcatalog.data.SearchBundle
import com.example.avcatalog.data.VideoCodeEntity
import com.example.avcatalog.ui.CatalogScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var dao: CatalogDao
    private var pendingImportCallback: ((String) -> Unit)? = null
    private var pendingExportJson: String = ""

    private val importLauncher = registerForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val cb = pendingImportCallback
        pendingImportCallback = null
        if (uri == null) {
            cb?.invoke("已取消匯入")
            return@registerForActivityResult
        }
        lifecycleScope.launch {
            val msg = runCatching {
                val raw = withContext(Dispatchers.IO) {
                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
                }
                val bundle = parseCatalogJson(raw)
                saveSearchBundle(dao, bundle)
                "已匯入 ${bundle.codes.size} 條番號、${bundle.actresses.size} 位演員"
            }.getOrElse { "匯入失敗：${it.message}" }
            cb?.invoke(msg)
        }
    }

    private val exportLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri == null) return@registerForActivityResult
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(pendingExportJson) }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dao = resolveCatalogDao(AppDatabase.getInstance(this))

        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val searchClient = remember { OnlineSearchClient(this@MainActivity) }
                val actresses by dao.observeActresses().collectAsState(initial = emptyList())
                val codes by dao.observeCodes().collectAsState(initial = emptyList())
                var showFetchDialog by rememberSaveable { mutableStateOf(false) }
                var statsUrl by rememberSaveable {
                    mutableStateOf("https://cancer-c.github.io/CatalogApp/stats.json")
                }
                var lastSyncedAt by rememberSaveable { mutableStateOf("") }
                var statusMessage by rememberSaveable { mutableStateOf("") }

                var isSearching by rememberSaveable { mutableStateOf(false) }
                var searchStatus by rememberSaveable { mutableStateOf("") }
                var aliasVersion by remember { mutableIntStateOf(0) }

                val rankPrefs = remember { getSharedPreferences("rankings_cache_prefs", MODE_PRIVATE) }
                val emptyBoards: Map<String, List<VideoCodeEntity>> = emptyMap()
                var rankingsByKey by remember { mutableStateOf(emptyBoards) }
                var rankingsUpdatedAt by rememberSaveable { mutableStateOf("") }
                val rankingsUrl = "https://cancer-c.github.io/CatalogApp/rankings.json"

                val cachedNewsInit = remember { AvNewsFetcher.loadCachedArticles(this@MainActivity) }
                var newsArticles by remember { mutableStateOf<List<NewsArticle>>(cachedNewsInit.first) }
                var newsUpdatedAt by rememberSaveable { mutableStateOf(cachedNewsInit.second) }
                var isLoadingNews by remember { mutableStateOf(false) }
                var newsStatusNote by remember { mutableStateOf("") }

                val refreshNews: () -> Unit = {
                    if (!isLoadingNews) {
                        scope.launch {
                            isLoadingNews = true
                            newsStatusNote = ""
                            val res = runCatching { AvNewsFetcher.fetchAllNews(this@MainActivity) }
                            res.fold(
                                onSuccess = { feed ->
                                    if (feed.articles.isNotEmpty()) {
                                        newsArticles = feed.articles
                                        newsUpdatedAt = feed.updatedAt
                                        val activeSources = feed.sourceCounts.count { it.value > 0 }
                                        newsStatusNote = "已聚合 $activeSources/${AvNewsFetcher.SOURCES.size} 站 共 ${feed.articles.size} 條 · ${feed.updatedAt}"
                                    } else {
                                        newsStatusNote = "暫未拉取到資訊：${feed.errors.firstOrNull().orEmpty()}"
                                    }
                                },
                                onFailure = { err ->
                                    newsStatusNote = "資訊刷新失敗：${err.message}"
                                }
                            )
                            isLoadingNews = false
                        }
                    }
                }

                LaunchedEffect(Unit) {
                    refreshNews()
                }

                val syncStatsFromUrl: (String) -> Unit = { targetUrl ->
                    scope.launch {
                        val url = targetUrl.trim().ifEmpty { statsUrl }
                        statsUrl = url
                        statusMessage = "正在同步在線庫..."
                        val result = runCatching {
                            val raw = withContext(Dispatchers.IO) { httpGet(url) }
                            val bundle = parseCatalogJson(raw)
                            saveSearchBundle(dao, bundle)
                            bundle
                        }
                        result.fold(
                            onSuccess = { bundle ->
                                lastSyncedAt = nowText()
                                statusMessage = "同步完成：${bundle.codes.size} 條番號、${bundle.actresses.size} 位演員"
                            },
                            onFailure = { err ->
                                statusMessage = "同步失敗：${err.message}"
                            }
                        )
                        runCatching {
                            val rawRank = withContext(Dispatchers.IO) { httpGet(rankingsUrl) }
                            val parsedRank = parseRankingsJson(rawRank)
                            if (parsedRank.isNotEmpty()) {
                                rankingsByKey = parsedRank
                                rankingsUpdatedAt = nowText()
                                rankPrefs.edit().putString("rankings_json", rawRank).apply()
                            }
                        }
                    }
                }

                CatalogScreen(
                    actresses = actresses,
                    codes = codes,
                    statsUrl = statsUrl,
                    lastSyncedAt = lastSyncedAt,
                    statusMessage = statusMessage,
                    onSyncOnline = syncStatsFromUrl,
                    onOpenFetch = {
                        showFetchDialog = !showFetchDialog
                        syncStatsFromUrl(statsUrl)
                    },
                    onImportJson = {
                        pendingImportCallback = { msg -> statusMessage = msg }
                        importLauncher.launch("application/json")
                    },
                    onExportJson = {
                        pendingExportJson = buildExportJson(actresses, codes)
                        exportLauncher.launch("av_catalog_backup.json")
                    },
                    rankingsByKey = rankingsByKey,
                    rankingsUpdatedAt = rankingsUpdatedAt,
                    isSearching = isSearching,
                    searchStatus = searchStatus,
                    aliasVersion = aliasVersion,
                    onQuickSearch = { query ->
                        scope.launch {
                            isSearching = true
                            searchStatus = "正在多語言多源檢索「$query」..."
                            val bundle = searchClient.searchAll(query)
                            aliasVersion++

                            val existingCodeMap = codes.associateBy { it.code.uppercase() }
                            val codesToSave = bundle.codes.filter { incoming ->
                                val prev = existingCodeMap[incoming.code.uppercase()]
                                prev == null ||
                                    (prev.coverUrl.isBlank() && incoming.coverUrl.isNotBlank()) ||
                                    (JavBusFetcher.extractReleaseDate(prev.title).isBlank() &&
                                        JavBusFetcher.extractReleaseDate(incoming.title).isNotBlank())
                            }

                            val existingActorMap = actresses.associateBy { ScriptConverter.foldForMatch(it.name) }
                            val actorsToSave = bundle.actresses.filter { incoming ->
                                val prev = existingActorMap[ScriptConverter.foldForMatch(incoming.name)]
                                prev == null || (prev.avatarUrl.isBlank() && incoming.avatarUrl.isNotBlank())
                            }

                            val saved = saveSearchBundle(
                                dao = dao,
                                bundle = SearchBundle(actresses = actorsToSave, codes = codesToSave)
                            )

                            val displayTarget = if (
                                bundle.resolvedName.isNotBlank() &&
                                ScriptConverter.foldForMatch(bundle.resolvedName) != ScriptConverter.foldForMatch(query)
                            ) {
                                "「${bundle.resolvedName}」（匹配：$query）"
                            } else {
                                "「$query」"
                            }

                            searchStatus = when {
                                codesToSave.isNotEmpty() && saved -> "已自動入庫 ${codesToSave.size} 條${displayTarget}相關番號"
                                actorsToSave.isNotEmpty() && saved -> "已自動收錄演員${displayTarget}"
                                bundle.codes.isNotEmpty() -> "本地已包含 ${bundle.codes.size} 條${displayTarget}相關結果"
                                else -> "多源未命中「$query」：${bundle.errors.firstOrNull().orEmpty()}"
                            }
                            isSearching = false
                        }
                    },
                    onDismissSearchStatus = { searchStatus = "" },
                    onMovieDateDiscovered = { code, releaseDate ->
                        val existing = codes.firstOrNull { it.code.equals(code, ignoreCase = true) }
                        if (existing != null && JavBusFetcher.extractReleaseDate(existing.title).isBlank()) {
                            val updatedTitle = if (existing.title.isBlank()) {
                                "${existing.code} / $releaseDate"
                            } else {
                                "${existing.title.trim()} / $releaseDate"
                            }
                            scope.launch {
                                saveSearchBundle(
                                    dao = dao,
                                    bundle = SearchBundle(codes = listOf(existing.copy(title = updatedTitle)))
                                )
                            }
                        }
                    },
                    newsArticles = newsArticles,
                    newsUpdatedAt = newsUpdatedAt,
                    isLoadingNews = isLoadingNews,
                    newsStatusNote = newsStatusNote,
                    onRefreshNews = refreshNews
                )
            }
        }
    }
}

private fun resolveCatalogDao(db: AppDatabase): CatalogDao {
    val method = db.javaClass.methods.firstOrNull { m ->
        m.parameterTypes.isEmpty() && CatalogDao::class.java.isAssignableFrom(m.returnType)
    } ?: error("在 AppDatabase 中未找到返回 CatalogDao 的方法")
    return method.invoke(db) as CatalogDao
}

private suspend fun httpGet(urlStr: String): String = withContext(Dispatchers.IO) {
    val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 8000
        readTimeout = 10000
        setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14)")
    }
    try {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) error("HTTP $code")
        text
    } finally {
        conn.disconnect()
    }
}

private fun parseCatalogJson(raw: String): SearchBundle {
    val root = JSONObject(raw)
    val actArr = root.optJSONArray("actresses") ?: JSONArray()
    val codeArr = root.optJSONArray("codes") ?: JSONArray()

    val actresses = buildList {
        for (i in 0 until actArr.length()) {
            val obj = actArr.optJSONObject(i) ?: continue
            val name = obj.optString("name").trim()
            if (name.isEmpty()) continue
            add(
                ActressEntity(
                    id = obj.optLong("id", 0L),
                    name = name,
                    tags = obj.optString("tags"),
                    notes = obj.optString("notes"),
                    avatarUrl = obj.optString("avatarUrl"),
                    sourceSite = obj.optString("sourceSite"),
                    isAmateur = obj.optBoolean("isAmateur", false)
                )
            )
        }
    }

    val codes = buildList {
        for (i in 0 until codeArr.length()) {
            val obj = codeArr.optJSONObject(i) ?: continue
            val code = obj.optString("code").trim().uppercase()
            if (code.isEmpty()) continue
            add(
                VideoCodeEntity(
                    code = code,
                    title = obj.optString("title").ifBlank { code },
                    actressName = obj.optString("actressName"),
                    category = obj.optString("category"),
                    coverUrl = obj.optString("coverUrl"),
                    detailUrl = obj.optString("detailUrl"),
                    sourceSite = obj.optString("sourceSite")
                )
            )
        }
    }
    return SearchBundle(actresses = actresses, codes = codes)
}

private fun parseRankingsJson(raw: String): Map<String, List<VideoCodeEntity>> {
    val root = runCatching { JSONObject(raw) }.getOrNull() ?: return emptyMap()
    val boardsObj = root.optJSONObject("boards") ?: root
    val result = linkedMapOf<String, List<VideoCodeEntity>>()
    val keys = boardsObj.keys()
    while (keys.hasNext()) {
        val key = keys.next()
        val arr = boardsObj.optJSONArray(key) ?: continue
        val list = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString("code").trim().uppercase()
                if (code.isEmpty()) continue
                add(
                    VideoCodeEntity(
                        code = code,
                        title = obj.optString("title").ifBlank { code },
                        actressName = obj.optString("actressName"),
                        category = obj.optString("category"),
                        coverUrl = obj.optString("coverUrl"),
                        detailUrl = obj.optString("detailUrl"),
                        sourceSite = obj.optString("sourceSite")
                    )
                )
            }
        }
        if (list.isNotEmpty()) result[key] = list
    }
    return result
}

private fun buildExportJson(actresses: List<ActressEntity>, codes: List<VideoCodeEntity>): String {
    val actArr = JSONArray().apply {
        actresses.forEach { a ->
            put(
                JSONObject().apply {
                    put("id", a.id)
                    put("name", a.name)
                    put("tags", a.tags)
                    put("notes", a.notes)
                    put("avatarUrl", a.avatarUrl)
                    put("sourceSite", a.sourceSite)
                    put("isAmateur", a.isAmateur)
                }
            )
        }
    }
    val codeArr = JSONArray().apply {
        codes.forEach { c ->
            put(
                JSONObject().apply {
                    put("code", c.code)
                    put("title", c.title)
                    put("actressName", c.actressName)
                    put("category", c.category)
                    put("coverUrl", c.coverUrl)
                    put("detailUrl", c.detailUrl)
                    put("sourceSite", c.sourceSite)
                }
            )
        }
    }
    return JSONObject().apply {
        put("actresses", actArr)
        put("codes", codeArr)
    }.toString(2)
}

private suspend fun saveSearchBundle(dao: CatalogDao, bundle: SearchBundle): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val codeCandidates = listOf("upsertCodes", "insertCodes", "insertAllCodes", "insertAll")
            val actorCandidates = listOf("upsertActresses", "insertActresses", "insertAllActresses", "insertAll")
            var ok = true
            if (bundle.codes.isNotEmpty()) {
                ok = invokeSuspendListMethod(dao, codeCandidates, bundle.codes) || ok
            }
            if (bundle.actresses.isNotEmpty()) {
                ok = invokeSuspendListMethod(dao, actorCandidates, bundle.actresses) || ok
            }
            ok
        }.getOrDefault(false)
    }

private suspend fun invokeSuspendListMethod(
    target: Any,
    names: List<String>,
    items: List<*>
): Boolean {
    for (name in names) {
        val method = target.javaClass.methods.firstOrNull { m ->
            m.name == name && m.parameterTypes.size == 2 &&
                List::class.java.isAssignableFrom(m.parameterTypes[0])
        }
        if (method != null) {
            return runCatching {
                kotlin.coroutines.intrinsics.suspendCoroutineUninterceptedOrReturn<Any?> { cont ->
                    method.invoke(target, items, cont)
                }
                true
            }.getOrDefault(false)
        }
    }
    return false
}

private fun nowText(): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
