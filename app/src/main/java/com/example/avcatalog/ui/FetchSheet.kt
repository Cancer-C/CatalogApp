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
import com.example.avcatalog.data.ActressNameResolver
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.VideoCodeEntity
import java.net.URLDecoder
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
    ACTRESS("女优", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/searchstar/{query}"),
    CODE("番号", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/{query}"),
    KEYWORD("关键词", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/{query}")
}

private data class LocalHit(
    val title: String,
    val subtitle: String,
    val actressName: String,
    val targetUrl: String,
    val imageUrl: String
)

private fun normalizeDisplayImageUrl(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val marker = "/img?u="
    val lastIdx = trimmed.lastIndexOf(marker)
    val target = if (lastIdx != -1) {
        val inner = trimmed.substring(lastIdx + marker.length).substringBefore("&")
        val decoded = runCatching { URLDecoder.decode(inner, "UTF-8") }.getOrDefault(inner)
        if (decoded.startsWith("http")) decoded else trimmed
    } else {
        trimmed
    }
    return target.takeIf { it.startsWith("http") }
}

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
    val nameResolver = remember(context) { ActressNameResolver.getInstance(context) }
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
        mutableStateOf(initialTemplate.endpointTemplate.ifBlank { SearchMode.ACTRESS.template })
    }
    var mirrorTemplatesText by rememberSaveable {
        mutableStateOf(
            initialTemplate.mirrorTemplates
                .filterNot {
                    it.contains("github.io", ignoreCase = true) ||
                        it.contains("cancer-c", ignoreCase = true) ||
                        it.contains("bican1314", ignoreCase = true)
                }
                .joinToString("\n")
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
            val matcher = nameResolver.buildLocalMatcher(actress)
            val tagMatcher = nameResolver.buildLocalMatcher(tagFilter)

            val matchedActresses = localActresses.asSequence()
                .filter { e ->
                    if (onlyAmateur && !e.isAmateur) return@filter false
                    if (tagFilter.isNotBlank() && !tagMatcher(arrayOf(e.tags))) return@filter false
                    matcher(arrayOf(e.name, e.tags, e.notes))
                }
                .map { e ->
                    val aliasHint = nameResolver.getDisplayAliases(e.name)
                    LocalHit(
                        title = e.name,
                        subtitle = listOfNotNull(
                            aliasHint.takeIf { it.isNotBlank() },
                            if (e.isAmateur) "素人" else "女优",
                            e.tags.takeIf { it.isNotBlank() }
                        ).joinToString(" · "),
                        actressName = e.name,
                        targetUrl = e.sourceSite,
                        imageUrl = e.avatarUrl
                    )
                }

            val matchedCodes = localCodes.asSequence()
                .filter { e ->
                    if (onlyAmateur) return@filter false
                    if (tagFilter.isNotBlank() && !tagMatcher(arrayOf(e.category))) return@filter false
                    matcher(arrayOf(e.code, e.actressName, e.title, e.category))
                }
                .map { e ->
                    LocalHit(
                        title = e.code,
                        subtitle = listOfNotNull(e.actressName.takeIf { it.isNotBlank() }, e.title.takeIf { it.isNotBlank() }).joinToString(" · "),
                        actressName = e.actressName.ifBlank { e.code },
                        targetUrl = e.detailUrl.ifBlank { e.sourceSite },
                        imageUrl = e.coverUrl
                    )
                }

            (matchedActresses + matchedCodes).take(40).toList()
        }
    }

    fun triggerOnlineSearch() {
        val query = actress.trim()
        if (query.isEmpty() || loading || searching) return
        val fallback = if (searchMode == SearchMode.LOCAL) SearchMode.ACTRESS.template else searchMode.template
        val finalTemplate = endpointTemplate.trim().ifBlank { fallback }
        val mirrors = mirrorTemplatesText.lines().map { it.trim() }.filter { it.isNotEmpty() }.ifEmpty { SearchTemplateConfig.DEFAULT_MIRRORS }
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
        if (candidates.isNotEmpty()) status = "已先显示缓存（${candidates.size} 条），正在竞速刷新..."

        scope.launch {
            searchClient.searchActress(query, cfg)
                .onSuccess { list ->
                    candidates = list
                    searchError = if (list.isEmpty()) "未查到匹配结果，可切到本地库或换镜像源" else ""
                    if (list.isNotEmpty()) status = "检索完成（${list.size} 条）"
                }
                .onFailure { err ->
                    searchError = if (candidates.isEmpty()) (err.message ?: "搜索失败") else "刷新失败（已保留缓存）：${err.message}"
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
                modifier = Modifier.fillMaxWidth().heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SearchMode.entries.forEach { mode ->
                        FilterChip(
                            selected = mode == searchMode,
                            onClick = {
                                searchModeName = mode.name
                                searchError = ""
                                if (mode != SearchMode.LOCAL) endpointTemplate = mode.template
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
                        label = { Text("女优 / 番号 / 关键词", color = SheetSub) },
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
                            colors = ButtonDefaults.buttonColors(containerColor = SheetBlue, contentColor = Color.White),
                            onClick = { triggerOnlineSearch() }
                        ) { Text(if (searching) "查询中" else "检索") }
                    }
                }

                if (searchMode == SearchMode.LOCAL) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilterChip(selected = onlyAmateur, onClick = { onlyAmateur = !onlyAmateur }, label = { Text("仅素人") })
                        OutlinedTextField(
                            value = tagFilter,
                            onValueChange = { tagFilter = it },
                            modifier = Modifier.weight(1f),
                            label = { Text("标签 / 分类过滤", color = SheetSub) },
                            singleLine = true
                        )
                    }
                    Surface(color = SheetSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("本地库匹配（${localHits.size} 条）", color = SheetBlue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            localHits.forEach { hit ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(SheetBg)
                                        .clickable {
                                            actress = hit.actressName
                                            if (hit.targetUrl.isNotBlank()) url = hit.targetUrl
                                            val noDash = hit.title.replace("-", "")
                                            pipeQuery = if (noDash != hit.title) "${hit.title}|$noDash" else hit.title
                                            status = "已回填：${hit.title}"
                                        }
                                        .padding(8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    AsyncImage(
                                        model = normalizeDisplayImageUrl(hit.imageUrl),
                                        contentDescription = hit.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(SheetSurface)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(hit.title, color = SheetText, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(hit.subtitle, color = SheetSub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    TextButton(onClick = { showTemplateConfig = !showTemplateConfig }) {
                        Text(if (showTemplateConfig) "收起源设置" else "镜像 / 接口模板设置（可选）", color = SheetBlue)
                    }
                    if (showTemplateConfig) {
                        OutlinedTextField(value = endpointTemplate, onValueChange = { endpointTemplate = it }, modifier = Modifier.fillMaxWidth(), label = { Text("主搜索模板 URL") }, singleLine = true)
                        OutlinedTextField(value = mirrorTemplatesText, onValueChange = { mirrorTemplatesText = it }, modifier = Modifier.fillMaxWidth(), label = { Text("竞速镜像列表") }, minLines = 2, maxLines = 4)
                        OutlinedTextField(value = headersJson, onValueChange = { headersJson = it }, modifier = Modifier.fillMaxWidth(), label = { Text("可选请求头 JSON") }, maxLines = 3)
                    }
                    if (searchError.isNotBlank()) {
                        Text(searchError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    if (candidates.isNotEmpty()) {
                        Surface(color = SheetSurface, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("检索结果（${candidates.size} 条）", color = SheetBlue, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                                candidates.forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(SheetBg)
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
                                            model = normalizeDisplayImageUrl(item.avatarUrl),
                                            contentDescription = item.name,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(6.dp)).background(SheetSurface)
                                        )
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, color = SheetText, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(item.profileUrl, color = SheetSub, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), label = { Text("目标主页 / 详情 URL") }, singleLine = true)
                OutlinedTextField(value = cookie, onValueChange = { cookie = it }, modifier = Modifier.fillMaxWidth(), label = { Text("可选 Cookie") }, singleLine = true)
                if (status.isNotBlank()) Text(status, color = SheetSub, style = MaterialTheme.typography.bodySmall)
                if (pipeQuery.isNotBlank()) {
                    OutlinedTextField(value = pipeQuery, onValueChange = { }, modifier = Modifier.fillMaxWidth(), readOnly = true, label = { Text("检索串") }, maxLines = 3)
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = SheetBlue, contentColor = Color.White),
                        onClick = { clipboard.setText(AnnotatedString(pipeQuery)) }
                    ) { Text("复制检索串") }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loading && !searching && url.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = SheetBlue, contentColor = Color.White),
                onClick = {
                    loading = true
                    status = "抓取中..."
                    onFetch(url, actress, cookie) { msg, query ->
                        loading = false
                        status = msg
                        pipeQuery = query
                    }
                }
            ) { Text(if (loading) "处理中" else "抓取并入库") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("关闭", color = SheetSub) } }
    )
}
