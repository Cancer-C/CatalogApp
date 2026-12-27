package com.example.avcatalog.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp

@Composable
fun FetchStarDialog(
    onDismiss: () -> Unit,
    onFetch: (url: String, actress: String, cookie: String, onDone: (String, String) -> Unit) -> Unit
) {
    var url by rememberSaveable { mutableStateOf("") }
    var actress by rememberSaveable { mutableStateOf("") }
    var cookie by rememberSaveable { mutableStateOf("") }
    var pipeQuery by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var loading by rememberSaveable { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("按女优主页抓取番号") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = actress,
                    onValueChange = { actress = it },
                    label = { Text("女优名称") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = url,
                    onValueChange = { url = it },
                    label = { Text("女优主页 URL") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = cookie,
                    onValueChange = { cookie = it },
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
                enabled = !loading && url.isNotBlank(),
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