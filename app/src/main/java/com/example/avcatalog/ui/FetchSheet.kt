package com.example.avcatalog.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.avcatalog.data.ActressCandidate
import com.example.avcatalog.data.OnlineSearchClient
import com.example.avcatalog.data.SearchTemplateConfig
import kotlinx.coroutines.launch

@Composable
fun FetchStarDialog(
    onDismiss: () -> Unit,
    onFetch: (url: String, actress: String, cookie: String, onDone: (String, String) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val searchClient = remember(context) { OnlineSearchClient(context) }
    val initialTemplate = remember(searchClient) { searchClient.loadTemplate() }

    var url by rememberSaveable { mutableStateOf("") }
    var actress by rememberSaveable { mutableStateOf("") }
    var cookie by rememberSaveable { mutableStateOf("") }
    var pipeQuery by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var loading by rememberSaveable { mutableStateOf(false) }

    var endpointTemplate by rememberSaveable { mutableStateOf(initialTemplate.endpointTemplate) }
    var headersJson by rememberSaveable { mutableStateOf(initialTemplate.headersJson) }
    var showTemplateConfig by rememberSaveable { mutableStateOf(false) }
    var searching by rememberSaveable { mutableStateOf(false) }
    var searchError by rememberSaveable { mutableStateOf("") }
    var candidates by remember { mutableStateOf<List<ActressCandidate>>(emptyList()) }

    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("按女优主页抓取番号") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = actress,
                        onValueChange = { actress = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("女优名称") },
                        singleLine = true
                    )
                    Button(
                        enabled = !loading && !searching && actress.isNotBlank(),
                        onClick = {
                            val finalTemplate = endpointTemplate.trim()
                                .ifBlank { SearchTemplateConfig.DEFAULT_SEARCH_TEMPLATE }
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
                                searchClient.searchActress(actress, cfg)
                                    .onSuccess { list ->
                                        candidates = list
                                        if (list.isEmpty()) {
                                            searchError = "未查到候选主页"
                                        }
                                    }
                                    .onFailure { err ->
                                        searchError = err.message ?: "搜索失败"
                                    }
                                searching = false
                            }
                        }
                    ) {
                        Text(if (searching) "查询中" else "查候选")
                    }
                }

                TextButton(
                    onClick = { showTemplateConfig = !showTemplateConfig },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                ) {
                    Text(if (showTemplateConfig) "收起搜索源设置" else "更换搜索源（可选）")
                }

                if (showTemplateConfig) {
                    OutlinedTextField(
                        value = endpointTemplate,
                        onValueChange = { endpointTemplate = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("搜索源 URL (含 {query})") },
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
                        tonalElevation = 1.dp,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "候选主页（点选回填）",
                                style = MaterialTheme.typography.labelMedium
                            )
                            candidates.forEach { item ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (item.name.isNotBlank()) actress = item.name
                                            if (item.profileUrl.isNotBlank()) url = item.profileUrl
                                            status = "已回填：${item.name}"
                                        }
                                        .padding(horizontal = 6.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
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
                                HorizontalDivider()
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("女优主页 URL") },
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
