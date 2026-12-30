package com.example.avcatalog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.VideoCodeEntity

private data class DetailItem(
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val pageUrl: String,
    val copyText: String
)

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
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var selectedTag by rememberSaveable { mutableStateOf("全部") }
    var detailItem by remember { mutableStateOf<DetailItem?>(null) }

    val tagOptions = listOf("全部", "素人", "巨乳", "素颜", "大长腿")

    val filteredActresses = remember(actresses, searchText, selectedTag) {
        val q = searchText.trim().lowercase()
        actresses.filter { item ->
            val tagOk = when (selectedTag) {
                "全部" -> true
                "素人" -> item.isAmateur || item.tags.contains("素人")
                else -> item.tags.contains(selectedTag)
            }
            val qOk = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.tags.lowercase().contains(q) ||
                item.notes.lowercase().contains(q)
            tagOk && qOk
        }
    }

    val filteredCodes = remember(codes, searchText) {
        val q = searchText.trim().lowercase()
        codes.filter { item ->
            q.isEmpty() ||
                item.code.lowercase().contains(q) ||
                item.actressName.lowercase().contains(q) ||
                item.title.lowercase().contains(q) ||
                item.category.lowercase().contains(q)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AV女优与番号统计") },
                actions = {
                    IconButton(onClick = onOpenFetch) {
                        Icon(Icons.Default.Search, contentDescription = "检索与抓取")
                    }
                    IconButton(onClick = onImportJson) {
                        Icon(Icons.Default.Upload, contentDescription = "导入 JSON")
                    }
                    IconButton(onClick = onExportJson) {
                        Icon(Icons.Default.Download, contentDescription = "导出 JSON")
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
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }) {
                    Text("女优 (${actresses.size})", modifier = Modifier.padding(12.dp))
                }
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }) {
                    Text("番号 (${codes.size})", modifier = Modifier.padding(12.dp))
                }
                Tab(selected = selectedTab == 2, onClick = { selectedTab = 2 }) {
                    Text("统计", modifier = Modifier.padding(12.dp))
                }
            }

            if (selectedTab != 2) {
                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    placeholder = {
                        Text(if (selectedTab == 0) "搜索女优名字或标签..." else "搜索番号、女优或片名...")
                    },
                    singleLine = true
                )
            }

            when (selectedTab) {
                0 -> {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        tagOptions.forEach { tag ->
                            FilterChip(
                                selected = selectedTag == tag,
                                onClick = { selectedTag = tag },
                                label = { Text(tag) }
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredActresses, key = { "${it.id}_${it.name}" }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        detailItem = DetailItem(
                                            title = item.name,
                                            subtitle = "标签: ${item.tags.ifBlank { "未分类" }} · ${item.notes}",
                                            imageUrl = item.avatarUrl,
                                            pageUrl = item.sourceSite,
                                            copyText = item.name
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = item.avatarUrl.ifBlank { null },
                                        contentDescription = item.name,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(MaterialTheme.shapes.small)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "标签: ${item.tags.ifBlank { "未分类" }}",
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (item.sourceSite.isNotBlank()) {
                                            Text(
                                                text = item.sourceSite,
                                                style = MaterialTheme.typography.bodySmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(filteredCodes, key = { it.code }) { item ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        val noDash = item.code.replace("-", "")
                                        detailItem = DetailItem(
                                            title = "${item.code} ${item.title}".trim(),
                                            subtitle = "女优: ${item.actressName.ifBlank { "未知" }}",
                                            imageUrl = item.coverUrl,
                                            pageUrl = item.detailUrl.ifBlank { item.sourceSite },
                                            copyText = if (noDash != item.code) "${item.code}|$noDash" else item.code
                                        )
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = item.coverUrl.ifBlank { null },
                                        contentDescription = item.code,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .width(108.dp)
                                            .height(72.dp)
                                            .clip(MaterialTheme.shapes.small)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = item.code,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (item.title.isNotBlank()) {
                                            Text(
                                                text = item.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = item.actressName.ifBlank { "未标注女优" },
                                            style = MaterialTheme.typography.bodySmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                else -> {
                    var editableUrl by rememberSaveable(statsUrl) { mutableStateOf(statsUrl) }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("女优总数: ${actresses.size}")
                        Text("素人总数: ${actresses.count { it.isAmateur }}")
                        Text("番号总数: ${codes.size}")
                        if (lastSyncedAt.isNotBlank()) {
                            Text("上次同步: $lastSyncedAt")
                        }
                        OutlinedTextField(
                            value = editableUrl,
                            onValueChange = { editableUrl = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("stats.json 同步地址") },
                            singleLine = true
                        )
                        Button(onClick = { onSyncOnline(editableUrl.trim()) }) {
                            Text("立即同步在线统计")
                        }
                        if (statusMessage.isNotBlank()) {
                            Text(statusMessage, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    detailItem?.let { item ->
        AlertDialog(
            onDismissRequest = { detailItem = null },
            title = { Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 240.dp)
                        )
                    }
                    Text(item.subtitle, style = MaterialTheme.typography.bodyMedium)
                    if (item.pageUrl.isNotBlank()) {
                        Text(
                            text = item.pageUrl,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(item.copyText))
                            detailItem = null
                        }
                    ) {
                        Text("复制检索词")
                    }
                    if (item.pageUrl.startsWith("http")) {
                        Button(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl))
                                context.startActivity(intent)
                                detailItem = null
                            }
                        ) {
                            Text("浏览器打开")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailItem = null }) { Text("关闭") }
            }
        )
    }
}
