package com.example.avcatalog.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.avcatalog.data.ActressCandidate
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.VideoCodeEntity
import kotlinx.coroutines.launch

private val SheetBg = Color(0xFFFFFFFF)
private val SheetSurface = Color(0xFFF5F6F8)
private val SheetBorder = Color(0xFFEAECEF)
private val SheetBlue = Color(0xFF2F7CF6)
private val SheetBlueSoft = Color(0xFFEBF2FE)
private val SheetText = Color(0xFF222222)
private val SheetSub = Color(0xFF8C939D)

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
    val targetUrl: String,
    val imageUrl: String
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
    var mirrorTemplatesText by rememberSaveable {
        mutableStateOf(initialTemplate.mirrorTemplates.joinToString("\n"))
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
                        targetUrl = entity.sourceSite,
                        imageUrl = entity.avatarUrl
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
                        subtitle = extra.ifBlank { entity.detailUrl.ifBlank { entity.sourceSite } },
                        actressName = entity.actressName.ifBlank { entity.code },
                        targetUrl = entity.detailUrl.ifBlank { entity.sourceSite },
                        imageUrl = entity.coverUrl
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
        val mirrors = mirrorTemplatesText
            .lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { SearchTemplateConfig.DEFAULT_MIRRORS }

        val cfg = SearchTemplateConfig(
            endpointTemplate = finalTemplate,
            mirrorTemplates = mirrors,
            headersJson = headersJson.trim(),
            titleKey = initialTemplate.titleKey,
            urlKey = initialTemplate.urlKey,
            avatarKey = initialTemplate.avatarKey
        )
        endpointTemplate = finalTemplate
        searchClient.saveTemplate(cfg)

        searching = true
        searchError = ""
        candidates = searchClient.getCachedCandidates(query)
        if (candidates.isNotEmpty()) {
            status = "已先显示缓存（${candidates.size} 条），正在竞速刷新..."
        }

        scope.launch {
            searchClient.searchActress(query, cfg)
                .onSuccess { list ->
                    candidates = list
                    if (list.isEmpty()) {
                        searchError = "未查到匹配结果，可切到本地库或换镜像源"
                    } else {
                        status = "检索完成（${list.size} 条）"
                    }
                }
                .onFailure { err ->
                    if (candidates.isEmpty()) {
                        searchError = err.message ?: "搜索失败"
                    } else {
                        searchError = "刷新失败（已保留缓存）：${err.message}"
                    }
                }
            searching = false
        }
    }

    AlertDialog(
        containerColor = SheetBg,
        titleContentColor = SheetText,
        textContentColor = SheetText,
        onDismissRequest = onDismiss,
        title = { Text("聚合检索与入库", fontWeight = FontWeight.Bold) },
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
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SheetBlueSoft,
                                selectedLabelColor = SheetBlue,
                                containerColor = SheetSurface,
                                labelColor = SheetSub
                            )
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
                                },
                                color = SheetSub
                            )
                        },
                        singleLine = true,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SheetBlue,
                            unfocusedBorderColor = SheetBorder,
                            focusedTextColor = SheetText,
                            unfocusedTextColor = SheetText
                        )
                    )
                    if (searchMode != SearchMode.LOCAL) {
                        Button(
                            enabled = !loading && !searching && actress.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SheetBlue,
                                contentColor = Color.White
                            ),
                            onClick = { triggerOnlineSearch() }
                        ) {
                            Text(if (searching) "查询中" else "检索", fontWeight = FontWeight.SemiBold)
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
                            label = { Text("仅素人") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = SheetBlueSoft,
                                selectedLabelColor = SheetBlue,
                                containerColor = SheetSurface,
                                labelColor = SheetSub
                            )
                        )
                        OutlinedTextField(
                            value = tagFilter,
                            onValueChange = { tagFilter = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("标签 / 分类过滤", color = SheetSub) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SheetBlue,
                                unfocusedBorderColor = SheetBorder,
                                focusedTextColor = SheetText,
                                unfocusedTextColor = SheetText
                            )
                        )
                    }

                    Surface(
                        color = SheetSurface,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = "本地库匹配（${localHits.size} 条，断网可用）",
                                color = SheetBlue,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            if (localHits.isEmpty()) {
                                Text(
                                    text = "本地暂无匹配记录（库内女优 ${localActresses.size} / 番号 ${localCodes.size}）",
                                    color = SheetSub,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            } else {
                                localHits.forEach { hit ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SheetBg)
                                            .clickable {
                                                actress = hit.actressName
                                                if (hit.targetUrl.isNotBlank()) url = hit.targetUrl
                                                val noDash = hit.title.replace("-", "")
                                                pipeQuery = if (noDash != hit.title) "${hit.title}\vert{}$noDash" else hit.title
                                                status = "已回填本地记录：${hit.title}"
                                            }
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = hit.imageUrl.ifBlank { null },
                                            contentDescription = hit.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(SheetSurface)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = hit.title,
                                                color = SheetText,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = hit.subtitle,
                                                color = SheetSub,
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
                        Text(
                            if (showTemplateConfig) "收起源设置" else "镜像 / 接口模板设置（可选）",
                            color = SheetBlue
                        )
                    }

                    if (showTemplateConfig) {
                        OutlinedTextField(
                            value = endpointTemplate,
                            onValueChange = { endpointTemplate = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("主搜索模板 URL (含 {query})", color = SheetSub) },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SheetBlue,
                                unfocusedBorderColor = SheetBorder,
                                focusedTextColor = SheetText,
                                unfocusedTextColor = SheetText
                            )
                        )
                        OutlinedTextField(
                            value = mirrorTemplatesText,
                            onValueChange = { mirrorTemplatesText = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("竞速镜像/反代列表（每行一个）", color = SheetSub) },
                            minLines = 2,
                            maxLines = 4,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SheetBlue,
                                unfocusedBorderColor = SheetBorder,
                                focusedTextColor = SheetText,
                                unfocusedTextColor = SheetText
                            )
                        )
                        OutlinedTextField(
                            value = headersJson,
                            onValueChange = { headersJson = it },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("可选请求头 JSON", color = SheetSub) },
                            maxLines = 3,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = SheetBlue,
                                unfocusedBorderColor = SheetBorder,
                                focusedTextColor = SheetText,
                                unfocusedTextColor = SheetText
                            )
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
                            color = SheetSurface,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "检索结果（${candidates.size} 条，点选回填）",
                                    color = SheetBlue,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                candidates.forEach { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(SheetBg)
                                            .clickable {
                                                if (item.name.isNotBlank()) actress = item.name
                                                if (item.profileUrl.isNotBlank()) url = item.profileUrl
                                                status = "已回填：${item.name}"
                                            }
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = item.avatarUrl.ifBlank { null },
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(50.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(SheetSurface)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = item.name,
                                                color = SheetText,
                                                fontWeight = FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = item.profileUrl,
                                                color = SheetSub,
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
                    label = { Text("目标主页 / 详情 URL", color = SheetSub) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SheetBlue,
                        unfocusedBorderColor = SheetBorder,
                        focusedTextColor = SheetText,
                        unfocusedTextColor = SheetText
                    )
                )
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("可选 Cookie", color = SheetSub) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = SheetBlue,
                        unfocusedBorderColor = SheetBorder,
                        focusedTextColor = SheetText,
                        unfocusedTextColor = SheetText
                    )
                )
                if (status.isNotBlank()) {
                    Text(status, color = SheetSub, style = MaterialTheme.typography.bodySmall)
                }
                if (pipeQuery.isNotBlank()) {
                    OutlinedTextField(
                        value = pipeQuery,
                        onValueChange = {},
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        label = { Text("检索串 (含无短横线)", color = SheetSub) },
                        maxLines = 3,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = SheetBlue,
                            unfocusedBorderColor = SheetBorder,
                            focusedTextColor = SheetText,
                            unfocusedTextColor = SheetText
                        )
                    )
                    Button(
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SheetBlue,
                            contentColor = Color.White
                        ),
                        onClick = { clipboard.setText(AnnotatedString(pipeQuery)) }
                    ) {
                        Text("复制检索串", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && !searching && url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SheetBlue,
                    contentColor = Color.White
                ),
                onClick = {
                    loading = true
                    status = "抓取中..."
                    onFetch(url, actress, cookie) { msg, query ->
                        loading = false
                        status = msg
                        pipeQuery = query
                    }
