package com.example.avcatalog

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.AppDatabase
import com.example.avcatalog.data.BackupPayload
import com.example.avcatalog.data.JavBusFetcher
import com.example.avcatalog.ui.CatalogScreen
import com.example.avcatalog.ui.FetchStarDialog
import com.google.gson.Gson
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
                    onOpenFetch = { showFetchDialog = true },
                    onImportJson = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                    onExportJson = { exportLauncher.launch("av_catalog_backup.json") }
                )

                if (showFetchDialog) {
                    FetchStarDialog(
                        onDismiss = { showFetchDialog = false },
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