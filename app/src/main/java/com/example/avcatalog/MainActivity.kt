package com.example.avcatalog

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.AppDatabase
import com.example.avcatalog.data.BackupPayload
import com.example.avcatalog.data.JavBusFetcher
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.OnlineStatsClient
import com.example.avcatalog.data.VideoCodeEntity
import com.example.avcatalog.ui.CatalogScreen
import com.example.avcatalog.ui.FetchStarDialog
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private typealias BoardMap = Map<String, List<VideoCodeEntity>>

private fun encodeBoardsCache(boards: BoardMap): String {
    val root = JSONObject()
    boards.forEach { (key, list) ->
        val arr = JSONArray()
        list.forEach { item ->
            arr.put(
                JSONObject()
                    .put("code", item.code)
                    .put("actressName", item.actressName)
                    .put("category", item.category)
                    .put("title", item.title)
                    .put("coverUrl", item.coverUrl)
                    .put("detailUrl", item.detailUrl)
                    .put("sourceSite", item.sourceSite)
            )
        }
        root.put(key, arr)
    }
    return root.toString()
}

private fun decodeBoardsCache(raw: String): BoardMap {
    if (raw.isBlank()) return emptyMap()
    return runCatching {
        val root = JSONObject(raw)
        val result = linkedMapOf<String, List<VideoCodeEntity>>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val arr = root.optJSONArray(key) ?: continue
            val list = mutableListOf<VideoCodeEntity>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val code = obj.optString("code", "").trim()
                if (code.isEmpty()) continue
                list += VideoCodeEntity(
                    code = code,
                    actressName = obj.optString("actressName", ""),
                    category = obj.optString("category", ""),
                    title = obj.optString("title", ""),
                    coverUrl = obj.optString("coverUrl", ""),
                    detailUrl = obj.optString("detailUrl", ""),
                    sourceSite = obj.optString("sourceSite", "")
                )
            }
            result[key] = list
        }
        result
    }.getOrDefault(emptyMap())
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        System.setProperty("java.net.preferIPv4Stack", "true")

        val db = AppDatabase.getInstance(this)
        val dao = db.dao()
        val gson = Gson()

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

                val rankPrefs = remember { getSharedPreferences("rankings_cache_prefs", MODE_PRIVATE) }
                val emptyBoards: BoardMap = emptyMap()
                var rankingsByKey by remember { mutableStateOf(emptyBoards) }
                var rankingsUpdatedAt by rememberSaveable { mutableStateOf("") }
                val rankingsUrl = "https://cancer-c.github.io/CatalogApp/rankings.json"

                LaunchedEffect(Unit) {
                    val cachedBoardsJson = rankPrefs.getString("rankings_boards_json", "").orEmpty()
                    if (cachedBoardsJson.isNotBlank()) {
                        rankingsByKey = decodeBoardsCache(cachedBoardsJson)
                    }
                    rankingsUpdatedAt = rankPrefs.getString("rankings_updated_at", "").orEmpty()

                    runCatching {
                        withContext(Dispatchers.IO) { OnlineStatsClient.fetchRankings(rankingsUrl) }
                    }.onSuccess { payload ->
                        if (payload.boards.isNotEmpty()) {
                            rankingsByKey = payload.boards
                            rankingsUpdatedAt = payload.updatedAt
                            rankPrefs.edit()
                                .putString("rankings_boards_json", encodeBoardsCache(payload.boards))
                                .putString("rankings_updated_at", payload.updatedAt)
                                .apply()
                        }
                    }
                }

                val importLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        scope.launch {
                            runCatching {
                                val json = withContext(Dispatchers.IO) {
                                    contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                                }
                                val payload = gson.fromJson(json, BackupPayload::class.java)
                                withContext(Dispatchers.IO) {
                                    dao.insertActresses(payload.actresses)
                                    dao.insertCodes(payload.codes)
                                }
                            }.onSuccess {
                                Toast.makeText(this@MainActivity, "导入成功", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(this@MainActivity, "导入失败: ${it.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }

                val exportLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.CreateDocument("application/json")
                ) { uri ->
                    if (uri != null) {
                        scope.launch {
                            runCatching {
                                val payload = BackupPayload(
                                    actresses = dao.observeActresses().first(),
                                    codes = dao.observeCodes().first()
                                )
                                val json = gson.toJson(payload)
                                withContext(Dispatchers.IO) {
                                    contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                                }
                            }.onSuccess {
                                Toast.makeText(this@MainActivity, "导出成功", Toast.LENGTH_SHORT).show()
                            }.onFailure {
                                Toast.makeText(this@MainActivity, "导出失败: ${it.message}", Toast.LENGTH_LONG).show()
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
                    rankingsByKey = rankingsByKey,
                    rankingsUpdatedAt = rankingsUpdatedAt,
                    isSearching = isSearching,
                    searchStatus = searchStatus,
                    onQuickSearch = { query ->
                        val q = query.trim()
                        if (q.isNotEmpty() && !isSearching) {
                            scope.launch {
                                isSearching = true
                                searchStatus = "正在后台检索「$q」的番号与封面..."
                                searchClient.quickSearchAndFetch(q)
                                    .onSuccess { res ->
                                        withContext(Dispatchers.IO) {
                                            val firstCover = res.codes.firstOrNull { it.coverUrl.isNotBlank() }?.coverUrl.orEmpty()
                                            dao.insertActresses(
                                                listOf(
                                                    ActressEntity(
                                                        name = res.actressName,
                                                        isAmateur = false,
                                                        tags = "",
                                                        sourceSite = res.codes.firstOrNull()?.sourceSite.orEmpty(),
                                                        avatarUrl = firstCover,
                                                        notes = "共 ${res.codes.size} 部"
                                                    )
                                                )
                                            )
                                            dao.insertCodes(res.codes)
                                        }
                                        searchStatus = "已自动入库「$q」相关影片 ${res.codes.size} 部"
                                    }
                                    .onFailure { err ->
                                        searchStatus = err.message ?: "后台检索失败"
                                    }
                                isSearching = false
                            }
                        }
                    },
                    onDismissSearchStatus = { searchStatus = "" },
                    onSyncOnline = { targetUrl ->
                        scope.launch {
                            statusMessage = "正在联网拉取..."
                            runCatching {
                                val payload = OnlineStatsClient.fetchStats(targetUrl)
                                withContext(Dispatchers.IO) {
                                    if (payload.actresses.isNotEmpty()) dao.insertActresses(payload.actresses)
                                    if (payload.codes.isNotEmpty()) dao.insertCodes(payload.codes)
                                }
                                val rankResult = runCatching {
                                    withContext(Dispatchers.IO) { OnlineStatsClient.fetchRankings(rankingsUrl) }
                                }.getOrNull()
                                Pair(payload, rankResult)
                            }.onSuccess { (payload, rankResult) ->
                                statsUrl = targetUrl
                                lastSyncedAt = payload.updatedAt.ifBlank { "刚刚" }
                                if (rankResult != null && rankResult.boards.isNotEmpty()) {
                                    rankingsByKey = rankResult.boards
                                    rankingsUpdatedAt = rankResult.updatedAt
                                    rankPrefs.edit()
                                        .putString("rankings_boards_json", encodeBoardsCache(rankResult.boards))
                                        .putString("rankings_updated_at", rankResult.updatedAt)
                                        .apply()
                                }
                                val actressCount = if (payload.actressTotal > 0) payload.actressTotal else payload.actresses.size
                                val amateurCount = if (payload.amateurTotal > 0) payload.amateurTotal else payload.actresses.count { it.isAmateur }
                                val codeCount = if (payload.codeTotal > 0) payload.codeTotal else payload.codes.size
                                statusMessage = "同步完成：女优 $actressCount / 素人 $amateurCount / 番号 $codeCount"
                            }.onFailure { err ->
                                statusMessage = "同步失败: ${err.message}"
                            }
                        }
                    },
                    onOpenFetch = { showFetchDialog = true },
                    onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onExportJson = { exportLauncher.launch("av_catalog_backup.json") }
                )

                if (showFetchDialog) {
                    FetchStarDialog(
                        onDismiss = { showFetchDialog = false },
                        localActresses = actresses,
                        localCodes = codes,
                        onFetch = { url, actressName, cookie, onDone ->
                            scope.launch {
                                runCatching {
                                    val result = JavBusFetcher.fetchStarCodes(url, actressName, cookie)
                                    withContext(Dispatchers.IO) {
                                        dao.insertActresses(
                                            listOf(
                                                ActressEntity(
                                                    name = result.actressName,
                                                    isAmateur = false,
                                                    tags = "",
                                                    sourceSite = url,
                                                    notes = "共 ${result.codes.size} 部"
                                                )
                                            )
                                        )
                                        dao.insertCodes(result.codes)
                                    }
                                    result
                                }.onSuccess { res ->
                                    onDone("入库 ${res.codes.size} 条", res.searchQueryPipe)
                                }.onFailure { err ->
                                    onDone("失败: ${err.message}", "")
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
