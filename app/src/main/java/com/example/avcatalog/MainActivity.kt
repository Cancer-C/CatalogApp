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
import com.example.avcatalog.data.OnlineStatsClient
import com.example.avcatalog.data.VideoCodeEntity
import com.example.avcatalog.ui.CatalogScreen
import com.example.avcatalog.ui.FetchStarDialog
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val db = AppDatabase.getInstance(this)
        val dao = db.dao()
        val gson = Gson()

        setContent {
            MaterialTheme {
                val scope = rememberCoroutineScope()
                val actresses by dao.observeActresses().collectAsState(initial = emptyList())
                val codes by dao.observeCodes().collectAsState(initial = emptyList())
                var showFetchDialog by rememberSaveable { mutableStateOf(false) }
                var statsUrl by rememberSaveable {
                    mutableStateOf("https://cancer-c.github.io/CatalogApp/stats.json")
                }
                var lastSyncedAt by rememberSaveable { mutableStateOf("") }
                var statusMessage by rememberSaveable { mutableStateOf("") }

                val rankPrefs = remember { getSharedPreferences("rankings_cache_prefs", MODE_PRIVATE) }
                var rankingsByKey by remember {
                    mutableStateOf>>(emptyMap())
                }
                var rankingsUpdatedAt by rememberSaveable { mutableStateOf("") }
                val rankingsUrl = "https://cancer-c.github.io/CatalogApp/rankings.json"

                LaunchedEffect(Unit) {
                    val cachedBoardsJson = rankPrefs.getString("rankings_boards_json", "").orEmpty()
                    if (cachedBoardsJson.isNotBlank()) {
                        runCatching {
                            val type = object : TypeToken>>() {}.type
                            val parsed: Map<String, List<VideoCodeEntity>>? = gson.fromJson(cachedBoardsJson, type)
                            if (parsed != null) rankingsByKey = parsed
                        }
                    }
                    rankingsUpdatedAt = rankPrefs.getString("rankings_updated_at", "").orEmpty()

                    runCatching {
                        withContext(Dispatchers.IO) { OnlineStatsClient.fetchRankings(rankingsUrl) }
                    }.onSuccess { payload ->
                        if (payload.boards.isNotEmpty()) {
                            rankingsByKey = payload.boards
                            rankingsUpdatedAt = payload.updatedAt
                            rankPrefs.edit()
                                .putString("rankings_boards_json", gson.toJson(payload.boards))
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
                                        .putString("rankings_boards_json", gson.toJson(rankResult.boards))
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
