package com.example.avcatalog.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.VideoCodeEntity

private val actressTagOptions = listOf("全部", "素人", "巨乳", "素颜", "大长腿", "丰满", "苗条")
private val codeTagOptions = listOf("全部", "素颜", "美颜", "巨乳", "无码", "有码", "素人")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    actresses: List<ActressEntity>,
    codes: List<VideoCodeEntity>,
    statsUrl: String,
    lastSyncedAt: String,
    statusMessage: String,
    onSyncOnline: (String) -> Unit,
    onOpenFetch: () -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedActressTag by rememberSaveable { mutableStateOf("全部") }
    var selectedCodeTag by rememberSaveable { mutableStateOf("全部") }
    var draftUrl by rememberSaveable(statsUrl) { mutableStateOf(statsUrl) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AV女优与番号统计") },
                actions = {
                    IconButton(onClick = onOpenFetch) {
                        Icon(Icons.Default.Search, contentDescription = "抓取女优番号")
                    }
                    IconButton(onClick = onImportJson) {
                        Icon(Icons.Default.Upload, contentDescription = "导入JSON")
                    }
                    IconButton(onClick = onExportJson) {
                        Icon(Icons.Default.Download, contentDescription = "导出JSON")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("女优 (${actresses.size})") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("番号 (${codes.size})") })
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }, text = { Text("统计") })
            }

            if (selectedTab != 2) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (selectedTab == 0) "搜索女优名字或标签..." else "搜索番号或分类...") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            when (selectedTab) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        actressTagOptions.forEach { tag ->
                            FilterChip(
                                selected = selectedActressTag == tag,
                                onClick = { selectedActressTag = tag },
                                label = { Text(tag) }
                            )
                        }
                    }

                    val filtered = actresses.filter { item ->
                        val matchQuery = searchQuery.isBlank() ||
                            item.name.contains(searchQuery, ignoreCase = true) ||
                            item.tags.contains(searchQuery, ignoreCase = true)
                        val matchTag = when (selectedActressTag) {
                            "全部" -> true
                            "素人" -> item.isAmateur
                            else -> item.tags.contains(selectedActressTag, ignoreCase = true)
                        }
                        matchQuery && matchTag
                    }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.id }) { item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(
                                        text = if (item.isAmateur) "${item.name}  [素人]" else item.name,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text("标签: ${item.tags.ifBlank { "未分类" }}", style = MaterialTheme.typography.bodyMedium)
                                    if (item.sourceSite.isNotBlank()) {
                                        Text("来源: ${item.sourceSite}", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        codeTagOptions.forEach { tag ->
                            FilterChip(
                                selected = selectedCodeTag == tag,
                                onClick = { selectedCodeTag = tag },
                                label = { Text(tag) }
                            )
                        }
                    }

                    val filtered = codes.filter { item ->
                        val matchQuery = searchQuery.isBlank() ||
                            item.code.contains(searchQuery, ignoreCase = true) ||
                            item.actressName.contains(searchQuery, ignoreCase = true)
                        val matchTag = selectedCodeTag == "全部" || item.category.contains(selectedCodeTag, ignoreCase = true)
                        matchQuery && matchTag
                    }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filtered, key = { it.code }) { item ->
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp)) {
                                    Text(item.code, style = MaterialTheme.typography.titleMedium)
                                    Text("出演: ${item.actressName}", style = MaterialTheme.typography.bodyMedium)
                                    Text("分类: ${item.category.ifBlank { "未分类" }}", style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }

                2 -> {
                    val amateurCount = actresses.count { it.isAmateur }
                    val actressTagStats = actresses
                        .flatMap { it.tags.split(",").map(String::trim).filter(String::isNotBlank) }
                        .groupingBy { it }
                        .eachCount()
                        .entries.sortedByDescending { it.value }

                    val codeTagStats = codes
                        .flatMap { it.category.split(",").map(String::trim).filter(String::isNotBlank) }
                        .groupingBy { it }
                        .eachCount()
                        .entries.sortedByDescending { it.value }

                    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("联网统计同步", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = draftUrl,
                                        onValueChange = { draftUrl = it },
                                        label = { Text("联网统计 JSON 地址 (如 GitHub Pages stats.json)") },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(onClick = { onSyncOnline(draftUrl) }) {
                                            Text("联网同步统计")
                                        }
                                    }
                                    if (lastSyncedAt.isNotBlank()) {
                                        Spacer(Modifier.height(6.dp))
                                        Text("上次同步: $lastSyncedAt", style = MaterialTheme.typography.bodySmall)
                                    }
                                    if (statusMessage.isNotBlank()) {
                                        Spacer(Modifier.height(4.dp))
                                        Text(statusMessage, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("总览统计", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text("女优总数: ${actresses.size}（其中素人: $amateurCount）")
                                    Text("番号总数: ${codes.size}")
                                }
                            }
                        }
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("女优标签统计", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    actressTagStats.forEach { (tag, count) -> Text("• $tag: $count") }
                                }
                            }
                        }
                        item {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    Text("番号分类统计", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    codeTagStats.forEach { (tag, count) -> Text("• $tag: $count") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
