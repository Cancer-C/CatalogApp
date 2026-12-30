package com.example.avcatalog.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.avcatalog.data.ActressCandidate
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.VideoCodeEntity
import kotlinx.coroutines.launch

private enum class SearchMode(val label: String, val template: String) {
    LOCAL("本地库", ""),
    ACTRESS("女优", "https://www.javbus.com/search/{query}"),
    CODE("番号", "https://javdb.com/search?q={query}&f=all"),
    KEYWORD("关键词", "https://javdb.com/search?q={query}&f=all")
}

private data class LocalHit(
    val title: String,
    val subtitle: String,
    val actressName: String,
    val targetUrl: String
)

@Composable
fun FetchStarDialog(
    onDismiss: () -> Unit,
    localActresses: List<ActressEntity> = emptyList(),
    localCodes: List<VideoCodeEntity> = emptyList(),
    onFetch: (url: String, actress: String, cookie: String, onDone: (String, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val searchClient = remember(context) { OnlineSearchClient(context) }
    val initialTemplate = remember(searchClient) { searchClient.loadTemplate() }

    var searchModeName by rememberSaveable { mutableStateOf(SearchMode.LOCAL.name) }
    val searchMode = remember(searchModeName) {
        runCatching { SearchMode.valueOf(searchModeName) }.getOrDefault(SearchMode.LOCAL)
    }

    var onlyAmateur by rememberSaveable { mutableStateOf(false) }
    var tagFilter by rememberSaveable { mutableStateOf("") }

    var actress by rememberSaveable { mutableStateOf("") }
    var url by rememberSaveable { mutableStateOf("") }
    var cookie by rememberSaveable { mutableStateOf("") }
    var pipeQuery by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var loading by rememberSaveable { mutableStateOf(false) }

    var endpointTemplate by rememberSaveable {
        mutableStateOf(
            initialTemplate.endpointTemplate.ifBlank { SearchMode.ACTRESS.template }
        )
    }
    var headersJson by rememberSaveable { mutableStateOf(initialTemplate.headersJson) }
    var showTemplateConfig by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchError by rememberSaveable { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<ActressCandidate>>(emptyList()) }

    val clipboard = LocalClipboardManager.current

    val localHits by remember(actress, onlyAmateur, tagFilter, localActresses, localCodes) {
        derivedStateOf {
            val q = actress.trim().lowercase()
            val tagQ = tagFilter.trim().lowercase()

            val matchedActresses = localActresses
                .asSequence()
                .filter { entity ->
                    if (onlyAmateur && !entity.isAmateur) return@filter false
                    if (tagQ.isNotEmpty() && !entity.tags.lowercase().contains(tagQ)) return@filter false
                    if (q.isEmpty()) return@filter true
                    entity.name.lowercase().contains(q) ||
                        entity.tags.lowercase().contains(q) ||
                        entity.notes.lowercase().contains(q)
                }
                .map { entity ->
                    val kind = if (entity.isAmateur) "素人" else "女优"
                    val extra = listOfNotNull(
                        kind,
                        entity.tags.takeIf { it.isNotBlank() }?.let { "标签:$it" },
                        entity.sourceSite.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    LocalHit(
                        title = entity.name,
                        subtitle = extra,
                        actressName = entity.name,
                        targetUrl = entity.sourceSite
                    )
                }

            val matchedCodes = localCodes
                .asSequence()
                .filter { entity ->
                    if (onlyAmateur) return@filter false
                    if (tagQ.isNotEmpty() && !entity.category.lowercase().contains(tagQ)) return@filter false
                    if (q.isEmpty()) return@filter true
                    entity.code.lowercase().contains(q) ||
                        entity.actressName.lowercase().contains(q) ||
                        entity.title.lowercase().contains(q) ||
                        entity.category.lowercase().contains(q)
                }
                .map { entity ->
                    val extra = listOfNotNull(
                        entity.actressName.takeIf { it.isNotBlank() },
                        entity.category.takeIf { it.isNotBlank() },
                        entity.title.takeIf { it.isNotBlank() }
                    ).joinToString(" · ")
                    LocalHit(
                        title = entity.code,
                        subtitle = extra.ifBlank { entity.sourceSite },
                        actressName = entity.actressName.ifBlank { entity.code },
                        targetUrl = entity.sourceSite
                    )
                }

            (matchedActresses + matchedCodes).take(40).toList()
        }
    }

    fun triggerOnlineSearch() {
        val query = actress.trim()
        if (query.isEmpty() || loading || searching) return
        val fallbackTemplate = if (searchMode == SearchMode.LOCAL) {
            SearchMode.ACTRESS.template
        } else {
            searchMode.template
        }
        val finalTemplate = endpointTemplate.trim().ifBlank { fallbackTemplate }
        val cfg = SearchTemplateConfig(
            endpointTemplate = finalTemplate,
            headersJson = headersJson.trim(),
            titleKey = initialTemplate.titleKey,
            urlKey = initialTemplate.urlKey,
            avatarKey = initialTemplate.avatarKey
        )
        endpointTemplate = finalTemplate
        searchClient.saveTemplate(cfg)
        searching = true
        searchError = ""
        candidates = emptyList()
        scope.launch {
            searchClient.searchActress(query, cfg)
                .onSuccess { list ->
                    candidates = list
                    if (list.isEmpty()) {
                        searchError = "未查到匹配结果，可切到本地库或换镜像源"
                    }
                }
                .onFailure { err ->
                    searchError = err.message ?: "搜索失败"
                }
            searching = false
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("聚合检索与入库") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SearchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = mode == searchMode,
                            onClick = {
                                searchModeName = mode.name
                                searchError = ""
                                if (mode != SearchMode.LOCAL) {
                                    endpointTemplate = mode.template
                                }
                            },
                            label = { Text(mode.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = actress,
                        onValueChange = { actress = it },
                        modifier = Modifier.weight(1f),
                        label = {
                            Text(
                                when (searchMode) {
                                    SearchMode.LOCAL -> "本地秒搜 (女优/番号/前缀)"
                                    SearchMode.ACTRESS -> "女优名称"
                                    SearchMode.CODE -> "番号 (如 SSNI-888)"
                                    SearchMode.KEYWORD -> "片名 / 关键词"
                                }
                            )
                        },
                        singleLine = true
                    )
                    if (searchMode != SearchMode.LOCAL) {
                        Button(
                            enabled = !loading && !searching && actress.isNotBlank(),
                            onClick = { triggerOnlineSearch() }
                        ) {
                            Text(if (searching) "查询中" else "检索")
                        }
                    }
                }

                if (searchMode == SearchMode.LOCAL) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = onlyAmateur,
                            onClick = { onlyAmateur = !onlyAmateur },
                            label = { Text("仅素人") }
                        )
                        OutlinedTextField(
                            value = tagFilter,
                            onValueChange = { tagFilter = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("标签 / 分类过滤") },
                            singleLine = true
                        )
                    }

                    Surface(
                        tonalElevation = 2.dp,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "本地库匹配（${localHits.size} 条，断网可用）",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (localHits.isEmpty()) {
                                Text(
                                    text = "本地暂无匹配记录（库内女优 ${localActresses.size} / 番号 ${localCodes.size}）",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                localHits.forEach { hit ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                actress = hit.actressName
                                                if (hit.targetUrl.isNotBlank()) url = hit.targetUrl
                                                val noDash = hit.title.replace("-", "")
                                                pipeQuery = if (noDash != hit.title) "${hit.title}|$noDash" else hit.title
                                                status = "已回填本地记录：${hit.title}"
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = hit.title,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = hit.subtitle,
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
                } else {
                    TextButton(
                        onClick = { showTemplateConfig = !showTemplateConfig },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Text(if (showTemplateConfig) "收起源设置" else "镜像 / 接口模板设置（可选）")
                    }

                    if (showTemplateConfig) {
                        OutlinedTextField(
                            value = endpointTemplate,
                            onValueChange = { endpointTemplate = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("搜索模板 URL (含 {query})") },
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = headersJson,
                            onValueChange = { headersJson = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("可选请求头 JSON") },
                            maxLines = 3
                        )
                    }

                    if (searchError.isNotBlank()) {
                        Text(
                            text = searchError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (candidates.isNotEmpty()) {
                        Surface(
                            tonalElevation = 2.dp,
                            shape = MaterialTheme.shapes.medium,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "检索结果（${candidates.size} 条，点选回填）",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                candidates.forEach { item ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                if (item.name.isNotBlank()) actress = item.name
                                                if (item.profileUrl.isNotBlank()) url = item.profileUrl
                                                status = "已回填：${item.name}"
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = item.name,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.profileUrl,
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

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("目标主页 / 详情 URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("可选 Cookie") },
                    singleLine = true
                )
                if (status.isNotBlank()) {
                    Text(status, style = MaterialTheme.typography.bodySmall)
                }
                if (pipeQuery.isNotBlank()) {
                    OutlinedTextField(
                        value = pipeQuery,
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        label = { Text("检索串 (含无短横线)") },
                        maxLines = 3
                    )
                    Button(onClick = { clipboard.setText(AnnotatedString(pipeQuery)) }) {
                        Text("复制检索串")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && !searching && url.isNotBlank(),
                onClick = {
                    loading = true
                    status = "抓取中..."
                    onFetch(url, actress, cookie) { msg, query ->
                        loading = false
                        status = msg
                        pipeQuery = query
                    }
                }
            ) {
                Text(if (loading) "处理中" else "抓取并入库")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}
