package com.example.avcatalog.ui

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.avcatalog.data.ActressNameResolver
import com.example.avcatalog.data.DirectoryEntry
import com.example.avcatalog.data.FeatureToolsFetcher
import com.example.avcatalog.data.ImageRecognitionResult
import com.example.avcatalog.data.JavBusFetcher
import com.example.avcatalog.data.MagnetItem
import com.example.avcatalog.data.NewsArticle
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.TorrentDownloadManager
import com.example.avcatalog.data.TorrentDownloadTask
import com.example.avcatalog.data.VideoCodeEntity
import kotlinx.coroutines.launch

private val ToolBg = Color(0xFFFFFFFF)
private val ToolSurface = Color(0xFFF5F6F8)
private val ToolBorder = Color(0xFFEAECEF)
private val ToolBlue = Color(0xFF2F7CF6)
private val ToolBlueSoft = Color(0xFFEBF2FE)
private val ToolTextPrimary = Color(0xFF222222)
private val ToolTextSecondary = Color(0xFF8C939D)
private val ToolGreen = Color(0xFF2E7D32)
private val ToolGreenSoft = Color(0xFFE8F5E9)
private val ToolOrange = Color(0xFFEF6C00)
private val ToolOrangeSoft = Color(0xFFFFF3E0)

@Composable
fun AnnouncementDialog(
    rankingsUpdatedAt: String,
    newsUpdatedAt: String,
    boardsCount: Int,
    actressesCount: Int,
    newsArticles: List<NewsArticle>,
    localCodesCount: Int,
    onRefreshAll: () -> Unit,
    onOpenArticle: (NewsArticle) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        containerColor = ToolBg,
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(Icons.Default.Campaign, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(22.dp))
                Text("站點公告與實時狀態", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ToolTextPrimary)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(ToolSurface)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("主源站點：${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}", fontSize = 12.sp, color = ToolBlue, fontWeight = FontWeight.Medium)
                    Text("榜單/類別：$boardsCount 個分區 · 更新 ${rankingsUpdatedAt.ifBlank { "待同步" }}", fontSize = 12.sp, color = ToolTextPrimary)
                    Text("演員庫：$actressesCount 位 · 本地番號：$localCodesCount 條", fontSize = 12.sp, color = ToolTextPrimary)
                    Text("資訊聚合：${newsArticles.size} 條 · 更新 ${newsUpdatedAt.ifBlank { "待同步" }}", fontSize = 12.sp, color = ToolTextSecondary)
                }

                Text("最新業界公告與情報", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary)

                if (newsArticles.isEmpty()) {
                    Text("暫無最新資訊，點擊下方「同步全部」立即拉取。", fontSize = 12.sp, color = ToolTextSecondary)
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(newsArticles.take(6), key = { it.id }) { art ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .border(0.5.dp, ToolBorder, RoundedCornerShape(8.dp))
                                    .clickable {
                                        onDismiss()
                                        onOpenArticle(art)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Text(art.title, fontSize = 12.sp, color = ToolTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${art.sourceName} · ${art.publishedAt.ifBlank { art.categoryName }}",
                                    fontSize = 10.sp,
                                    color = ToolTextSecondary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                onClick = {
                    onRefreshAll()
                    onDismiss()
                }
            ) {
                Text("同步全部")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("關閉", color = ToolTextSecondary) }
        }
    )
}

private fun normalizeToolCoverUrl(raw: String): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return ""
    val marker = "/img?u="
    val lastIdx = trimmed.lastIndexOf(marker)
    val target = if (lastIdx != -1) {
        val inner = trimmed.substring(lastIdx + marker.length).substringBefore("&")
        val decoded = runCatching { java.net.URLDecoder.decode(inner, "UTF-8") }.getOrDefault(inner)
        if (decoded.startsWith("http")) decoded else trimmed
    } else {
        trimmed
    }
    return target
}

@Composable
fun SmartCoverImage(
    rawUrl: String,
    contentDescription: String,
    contentScale: ContentScale = ContentScale.Crop,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val direct = remember(rawUrl) { normalizeToolCoverUrl(rawUrl) }
    val proxied = remember(direct) {
        if (direct.startsWith("http")) {
            JavBusFetcher.proxifyCoverUrl(direct, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
        } else {
            ""
        }
    }
    var stage by remember(rawUrl) { mutableIntStateOf(0) }
    val candidate = when (stage) {
        0 -> direct
        1 -> proxied
        else -> rawUrl.trim()
    }
    if (candidate.startsWith("http")) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(candidate)
                .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36")
                .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                .crossfade(true)
                .build(),
            contentDescription = contentDescription,
            contentScale = contentScale,
            onError = { if (stage < 2) stage++ },
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(ToolSurface), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Image, contentDescription = null, tint = ToolTextSecondary, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
fun LuckyPickDialog(
    pool: List<VideoCodeEntity>,
    onOpenDetail: (VideoCodeEntity) -> Unit,
    onOpenMagnet: (VideoCodeEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var currentPick by remember(pool) {
        mutableStateOf(pool.filter { it.coverUrl.isNotBlank() }.ifEmpty { pool }.randomOrNull())
    }

    AlertDialog(
        containerColor = ToolBg,
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Casino, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(20.dp))
                    Text("手氣不錯 · 隨機推薦", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
                if (pool.size > 1) {
                    Text(
                        text = "換一部 ↻",
                        color = ToolBlue,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable {
                            val rich = pool.filter { it.coverUrl.isNotBlank() }.ifEmpty { pool }
                            val others = rich.filter { it.code != currentPick?.code }
                            currentPick = (others.ifEmpty { rich }).randomOrNull()
                        }
                    )
                }
            }
        },
        text = {
            val item = currentPick
            if (item == null) {
                Text("暫無可抽取影片，請先等待榜單載入或檢索影片。", color = ToolTextSecondary, fontSize = 13.sp)
            } else {
                val releaseDate = remember(item.title) { JavBusFetcher.extractReleaseDate(item.title) }
                val cleanTitle = remember(item.title, item.code) { JavBusFetcher.stripTrailingMeta(item.title, item.code) }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1.48f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(ToolSurface)
                            .clickable {
                                onDismiss()
                                onOpenDetail(item)
                            }
                    ) {
                        SmartCoverImage(
                            rawUrl = item.coverUrl,
                            contentDescription = item.code,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.code, color = ToolBlue, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        if (releaseDate.isNotBlank()) {
                            Text(releaseDate, color = ToolTextSecondary, fontSize = 11.sp)
                        }
                    }
                    Text(cleanTitle.ifBlank { item.code }, fontSize = 13.sp, color = ToolTextPrimary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    if (item.actressName.isNotBlank() || item.category.isNotBlank()) {
                        Text(
                            listOf(item.actressName, item.category).filter { it.isNotBlank() }.joinToString(" · "),
                            fontSize = 11.sp,
                            color = ToolTextSecondary
                        )
                    }
                }
            }
        },
        confirmButton = {
            val item = currentPick
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item != null) {
                    TextButton(onClick = {
                        onDismiss()
                        onOpenMagnet(item)
                    }) { Text("找磁鏈", color = ToolBlue) }
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                        onClick = {
                            onDismiss()
                            onOpenDetail(item)
                        }
                    ) { Text("看詳情與劇照") }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("關閉", color = ToolTextSecondary) }
        }
    )
}

@Composable
fun MagnetSearchDialog(
    initialCode: String,
    initialDetailUrl: String,
    quickCodes: List<String>,
    initialTab: Int = 0,
    onOpenSettings: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        TorrentDownloadManager.initIfNeeded(context)
    }

    val downloadTasks by TorrentDownloadManager.tasks.collectAsState()
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab) }

    var codeInput by remember(initialCode) { mutableStateOf(initialCode.trim().uppercase()) }
    var directMagnetInput by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<MagnetItem>>(emptyList()) }
    var statusText by remember { mutableStateOf("") }
    var noticeText by remember { mutableStateOf("") }

    fun triggerSearch(target: String, detailUrl: String = "") {
        val clean = target.trim().uppercase()
        if (clean.isEmpty()) {
            statusText = "請先輸入番號（例如 IPZZ-965）"
            return
        }
        codeInput = clean
        activeTab = 0
        scope.launch {
            isLoading = true
            noticeText = ""
            statusText = "正在從 JavBus 與 Sukebei 抓取「$clean」磁力連結..."
            val (found, errors) = FeatureToolsFetcher.fetchMagnetLinks(clean, detailUrl)
            items = found
            statusText = if (found.isNotEmpty()) {
                "共找到 ${found.size} 條「$clean」磁力資源（點擊「內置下載」即可直接下載）"
            } else {
                "暫未抓到「$clean」磁鏈${errors.firstOrNull()?.let { "（$it）" }.orEmpty()}"
            }
            isLoading = false
        }
    }

    LaunchedEffect(initialCode) {
        if (initialCode.isNotBlank() && initialTab == 0) {
            triggerSearch(initialCode, initialDetailUrl)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = ToolBg
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(20.dp))
                        Text("找磁鏈 · 內置磁力下載器", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ToolTextPrimary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        0 to "磁鏈搜尋",
                        1 to "內置下載 (${downloadTasks.size})"
                    ).forEach { (idx, label) ->
                        val selected = activeTab == idx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) ToolBlue else ToolSurface)
                                .clickable { activeTab = idx }
                                .padding(horizontal = 14.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = label,
                                color = if (selected) Color.White else ToolTextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                if (noticeText.isNotBlank()) {
                    Text(noticeText, color = ToolGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                if (activeTab == 0) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            placeholder = { Text("輸入番號，例如 IPZZ-965", fontSize = 13.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                            onClick = { triggerSearch(codeInput, if (codeInput.equals(initialCode, true)) initialDetailUrl else "") }
                        ) {
                            Text(if (isLoading) "抓取中" else "搜磁鏈")
                        }
                    }

                    if (quickCodes.isNotEmpty()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            quickCodes.take(10).forEach { qc ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(ToolBlueSoft)
                                        .clickable { triggerSearch(qc) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp)
                                ) {
                                    Text(qc, color = ToolBlue, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    if (isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = ToolBlue, trackColor = ToolBlueSoft)
                    }

                    if (statusText.isNotBlank()) {
                        Text(statusText, color = ToolTextSecondary, fontSize = 12.sp)
                    }

                    if (items.isEmpty() && !isLoading) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("輸入任意番號即可即時抓取磁鏈，並直接用內置 BT 引擎下載", color = ToolTextSecondary, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(items, key = { it.magnetUrl }) { mag ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(ToolSurface)
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(mag.title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = ToolTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (mag.hasSubtitle) SmallTag("中字", ToolGreen, ToolGreenSoft)
                                        if (mag.isHd) SmallTag("高清", ToolOrange, ToolOrangeSoft)
                                        SmallTag(mag.source, ToolBlue, ToolBlueSoft)
                                        if (mag.size.isNotBlank()) Text(mag.size, fontSize = 11.sp, color = ToolTextSecondary)
                                        if (mag.seeders > 0) Text("做種 ${mag.seeders}", fontSize = 11.sp, color = ToolGreen)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                            onClick = {
                                                val res = TorrentDownloadManager.startDownload(context, mag.magnetUrl, mag.title)
                                                res.fold(
                                                    onSuccess = {
                                                        noticeText = "已開始內置下載：${mag.title.take(26)}"
                                                        activeTab = 1
                                                    },
                                                    onFailure = { err ->
                                                        noticeText = "下載啟動失敗：${err.message}"
                                                    }
                                                )
                                            }
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("內置下載", fontSize = 12.sp)
                                        }
                                        OutlinedButton(
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                            onClick = {
                                                clipboard.setText(AnnotatedString(mag.magnetUrl))
                                                noticeText = "已複製磁鏈：${mag.title.take(26)}"
                                            }
                                        ) {
                                            Text("複製磁鏈", fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // Tab 1: Built-in BitTorrent Download Manager
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = directMagnetInput,
                            onValueChange = { directMagnetInput = it },
                            placeholder = { Text("貼上 magnet:?xt=... 直接內置下載", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = directMagnetInput.trim().startsWith("magnet:", ignoreCase = true),
                            colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                            onClick = {
                                val raw = directMagnetInput.trim()
                                val res = TorrentDownloadManager.startDownload(context, raw, "自訂磁力任務")
                                res.fold(
                                    onSuccess = {
                                        directMagnetInput = ""
                                        noticeText = "已加入內置下載佇列"
                                    },
                                    onFailure = { noticeText = "啟動失敗：${it.message}" }
                                )
                            }
                        ) {
                            Text("下載", fontSize = 12.sp)
                        }
                    }

                    val dlDirPath = TorrentDownloadManager.getDownloadDirectory(context).absolutePath
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "保存目錄：$dlDirPath",
                            fontSize = 10.sp,
                            color = ToolTextSecondary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "更改存儲位置",
                            fontSize = 11.sp,
                            color = ToolBlue,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onOpenSettings() }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    if (downloadTasks.isEmpty()) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("暫無下載任務，請在「磁鏈搜尋」點擊「內置下載」或上方貼上磁鏈", color = ToolTextSecondary, fontSize = 12.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(downloadTasks, key = { it.infoHash }) { task ->
                                TorrentTaskCard(
                                    task = task,
                                    onPause = { TorrentDownloadManager.pauseTask(context, task.infoHash) },
                                    onResume = { TorrentDownloadManager.resumeTask(context, task.infoHash) },
                                    onCopyPath = {
                                        val videoFile = TorrentDownloadManager.findPlayableVideoFile(task)
                                        val copyTarget = videoFile?.absolutePath ?: task.savePath
                                        clipboard.setText(AnnotatedString(copyTarget))
                                        noticeText = "已複製本地檔案路徑：$copyTarget"
                                    },
                                    onDelete = {
                                        TorrentDownloadManager.removeTask(context, task.infoHash, deleteFiles = true)
                                        noticeText = "已刪除任務及本地檔案"
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TorrentTaskCard(
    task: TorrentDownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCopyPath: () -> Unit,
    onDelete: () -> Unit
) {
    val pct = (task.progress * 100f).coerceIn(0f, 100f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ToolSurface)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(task.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)

        LinearProgressIndicator(
            progress = { task.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = if (task.isFinished) ToolGreen else ToolBlue,
            trackColor = Color(0xFFE0E5EC)
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (task.errorMessage.isNotBlank()) "錯誤：${task.errorMessage}" else task.stateText,
                fontSize = 11.sp,
                color = if (task.errorMessage.isNotBlank()) Color(0xFFD32F2F) else if (task.isFinished) ToolGreen else ToolBlue,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = String.format(java.util.Locale.US, "%.1f%%", pct),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = ToolTextPrimary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val doneTxt = TorrentDownloadManager.formatBytes(task.totalDone)
            val totalTxt = if (task.totalWanted > 0L) TorrentDownloadManager.formatBytes(task.totalWanted) else "計算中"
            Text("$doneTxt / $totalTxt", fontSize = 11.sp, color = ToolTextSecondary)
            if (!task.isFinished && !task.isPaused) {
                Text("↓ ${TorrentDownloadManager.formatSpeed(task.downloadRate)}", fontSize = 11.sp, color = ToolGreen, fontWeight = FontWeight.Medium)
                Text("${task.numPeers} 節點", fontSize = 11.sp, color = ToolTextSecondary)
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!task.isFinished) {
                Button(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                    onClick = { if (task.isPaused) onResume() else onPause() }
                ) {
                    Text(if (task.isPaused) "繼續下載" else "暫停", fontSize = 12.sp)
                }
            } else {
                Button(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = ToolGreen, contentColor = Color.White),
                    onClick = onCopyPath
                ) {
                    Text("複製檔案路徑", fontSize = 12.sp)
                }
            }
            OutlinedButton(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                onClick = onDelete
            ) {
                Text("刪除", fontSize = 12.sp, color = Color(0xFFD32F2F))
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ImageRecognitionDialog(
    initialMode: String,
    onSearchKeyword: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val resolver = remember(context) { ActressNameResolver.getInstance(context) }

    val modes = listOf("識片", "識演員", "識影片")
    var selectedMode by remember(initialMode) { mutableStateOf(if (initialMode in modes) initialMode else "識片") }
    var pickedUri by remember { mutableStateOf<Uri?>(null) }
    var imageUrlInput by remember { mutableStateOf("") }
    var isRecognizing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ImageRecognitionResult?>(null) }

    // In-app embedded WebView state (no external browser jumping!)
    var activeWebUrl by remember { mutableStateOf<String?>(null) }
    var activeEngineIndex by remember { mutableIntStateOf(0) }
    var webLoadingProgress by remember { mutableIntStateOf(0) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var pendingFileCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    var pageScannedCodes by remember { mutableStateOf<List<String>>(emptyList()) }
    var pageScannedActors by remember { mutableStateOf<List<String>>(emptyList()) }

    val webFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        pendingFileCallback?.onReceiveValue(if (uri != null) arrayOf(uri) else null)
        pendingFileCallback = null
    }

    fun openEngineInApp(links: List<com.example.avcatalog.data.ReverseSearchEngineLink>, idx: Int) {
        val target = links.getOrNull(idx) ?: return
        activeEngineIndex = idx
        pageScannedCodes = emptyList()
        pageScannedActors = emptyList()
        activeWebUrl = target.url
    }

    fun scanWebViewForMatches(wv: WebView?) {
        wv?.evaluateJavascript(
            "(function(){ return (document.title || '') + ' ' + (document.body ? document.body.innerText.slice(0, 15000) : ''); })();"
        ) { raw ->
            if (raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
            val cleaned = raw.trim('"').replace("\\n", " ").replace("\\\"", "\"")
            val codes = FeatureToolsFetcher.extractCodesFromText(cleaned).take(8)
            val actors = resolver.findMentionedActresses(cleaned, limit = 6)
            if (codes.isNotEmpty()) pageScannedCodes = codes
            if (actors.isNotEmpty()) pageScannedActors = actors
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            pickedUri = uri
            scope.launch {
                isRecognizing = true
                val res = FeatureToolsFetcher.recognizeFromImageUri(context, uri, selectedMode, resolver)
                result = res
                isRecognizing = false
            }
        }
    }

    val defaultLinks = remember { FeatureToolsFetcher.buildEngineLinks("") }
    val currentLinks = result?.engineLinks ?: defaultLinks

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.90f),
            shape = RoundedCornerShape(14.dp),
            color = ToolBg
        ) {
            val webUrl = activeWebUrl
            if (webUrl != null) {
                DisposableEffect(Unit) {
                    onDispose {
                        runCatching {
                            webViewRef?.stopLoading()
                            webViewRef?.destroy()
                        }
                        webViewRef = null
                    }
                }
                // Built-in In-App Visual Search Browser (never leaves the app!)
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ToolBg)
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = { activeWebUrl = null },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回選圖", tint = ToolTextPrimary)
                            }
                            Text("內置以圖搜圖", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = ToolTextPrimary)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { scanWebViewForMatches(webViewRef) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text("掃描番號", color = ToolBlue, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                            IconButton(
                                onClick = { webViewRef?.reload() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = ToolTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                    }

                    // Engine switcher strip inside built-in WebView
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currentLinks.forEachIndexed { idx, link ->
                            val selected = idx == activeEngineIndex
                            val shortName = link.name.substringBefore(" ")
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) ToolBlue else ToolSurface)
                                    .clickable { openEngineInApp(currentLinks, idx) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = shortName,
                                    color = if (selected) Color.White else ToolTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }

                    if (webLoadingProgress in 1..99) {
                        LinearProgressIndicator(
                            progress = { webLoadingProgress / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = ToolBlue,
                            trackColor = ToolBlueSoft
                        )
                    }

                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.userAgentString =
                                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val u = request?.url?.toString().orEmpty()
                                        return !(u.startsWith("http://") || u.startsWith("https://"))
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        scanWebViewForMatches(view)
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        webLoadingProgress = newProgress
                                    }

                                    override fun onShowFileChooser(
                                        webView: WebView?,
                                        filePathCallback: ValueCallback<Array<Uri>>?,
                                        fileChooserParams: FileChooserParams?
                                    ): Boolean {
                                        val existing = pickedUri
                                        if (existing != null && filePathCallback != null) {
                                            filePathCallback.onReceiveValue(arrayOf(existing))
                                            return true
                                        }
                                        pendingFileCallback?.onReceiveValue(null)
                                        pendingFileCallback = filePathCallback
                                        webFilePicker.launch("image/*")
                                        return true
                                    }
                                }
                                webViewRef = this
                                loadUrl(webUrl)
                            }
                        },
                        update = { wv ->
                            webViewRef = wv
                            if (wv.tag != webUrl) {
                                wv.tag = webUrl
                                wv.loadUrl(webUrl)
                            }
                        }
                    )

                    // Smart extracted codes & actresses bar right under the built-in browser
                    val allCodes = (result?.detectedCodes.orEmpty() + pageScannedCodes).distinct()
                    val allActors = (result?.detectedActors.orEmpty().map { it.name } + pageScannedActors).distinct()
                    if (allCodes.isNotEmpty() || allActors.isNotEmpty()) {
                        HorizontalDivider(color = ToolBorder, thickness = 0.5.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ToolSurface)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("已從頁面識別（點擊立即站內檢索入庫）：", fontSize = 11.sp, color = ToolTextSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                allCodes.forEach { code ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ToolBlue)
                                            .clickable {
                                                onDismiss()
                                                onSearchKeyword(code)
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text(code, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                                allActors.forEach { actor ->
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(ToolBlueSoft)
                                            .clickable {
                                                onDismiss()
                                                onSearchKeyword(actor)
                                            }
                                            .padding(horizontal = 9.dp, vertical = 4.dp)
                                    ) {
                                        Text(actor, color = ToolBlue, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Step 1: Pick photo or paste URL
                Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(Icons.Default.ImageSearch, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(20.dp))
                            Text("內置以圖識別（$selectedMode）", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = ToolTextPrimary)
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        modes.forEach { m ->
                            val active = m == selectedMode
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) ToolBlue else ToolSurface)
                                    .clickable { selectedMode = m }
                                    .padding(horizontal = 14.dp, vertical = 6.dp)
                            ) {
                                Text(m, color = if (active) Color.White else ToolTextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    val modeTip = when (selectedMode) {
                        "識演員" -> "選取女優臉部截圖：優先調用 XSList 人臉識別，並可直接在內置視窗切換 Yandex / Google 檢索，全程不跳轉外部瀏覽器。"
                        "識影片" -> "選取影片畫面截圖：自動上傳並在 App 內置視窗展示多引擎識片結果，自動提取頁面番號一鍵入庫。"
                        else -> "選取封面或劇情截圖：全程在 App 內置以圖搜圖，支援 Yandex / Google / XSList / Bing / SauceNAO 自由切換。"
                    }
                    Text(modeTip, fontSize = 12.sp, color = ToolTextSecondary)

                    Button(
                        enabled = !isRecognizing,
                        colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                        onClick = { imagePicker.launch("image/*") },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (pickedUri == null) "從相冊選圖並內置識別" else "重新選擇圖片")
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = imageUrlInput,
                            onValueChange = { imageUrlInput = it },
                            placeholder = { Text("或貼上圖片網址 https://...", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            enabled = !isRecognizing && imageUrlInput.isNotBlank(),
                            onClick = {
                                scope.launch {
                                    isRecognizing = true
                                    val res = FeatureToolsFetcher.recognizeFromImageUrl(imageUrlInput, selectedMode, resolver)
                                    result = res
                                    isRecognizing = false
                                }
                            }
                        ) {
                            Text("識別")
                        }
                    }

                    if (isRecognizing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(color = ToolBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                            Text("正在壓縮上傳圖片並啟動內置識別...", fontSize = 12.sp, color = ToolBlue)
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (pickedUri != null) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(140.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ToolSurface),
                                    contentAlignment = Alignment.Center
                                ) {
                                    AsyncImage(
                                        model = pickedUri,
                                        contentDescription = "已選圖片",
                                        contentScale = ContentScale.Fit,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        val res = result
                        if (res != null) {
                            item {
                                Text(
                                    text = res.statusMessage,
                                    fontSize = 12.sp,
                                    color = ToolBlue,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (res.detectedCodes.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("識別到的番號（點擊立即站內檢索）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary)
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            res.detectedCodes.forEach { code ->
                                                Button(
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                    colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                                    onClick = {
                                                        onDismiss()
                                                        onSearchKeyword(code)
                                                    }
                                                ) {
                                                    Text(code, fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (res.detectedActors.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("識別到的演員（點擊立即搜她的作品）", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary)
                                        res.detectedActors.forEach { hit ->
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(ToolSurface)
                                                    .clickable {
                                                        onDismiss()
                                                        onSearchKeyword(hit.name)
                                                    }
                                                    .padding(8.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .background(ToolBlueSoft),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (hit.avatarUrl.startsWith("http")) {
                                                        AsyncImage(
                                                            model = hit.avatarUrl,
                                                            contentDescription = hit.name,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    } else {
                                                        Text(hit.name.take(1), color = ToolBlue, fontWeight = FontWeight.Bold)
                                                    }
                                                }
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(hit.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary)
                                                    if (hit.confidence.isNotBlank()) {
                                                        Text(hit.confidence, fontSize = 11.sp, color = ToolTextSecondary)
                                                    }
                                                }
                                                Text("搜作品 →", color = ToolBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                            }
                                        }
                                    }
                                }
                            }
                            if (res.webResults.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "直接匹配到的搜尋結果（${res.webResults.size} 條）",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ToolTextPrimary
                                        )
                                        res.webResults.forEach { web ->
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(ToolSurface)
                                                    .clickable {
                                                        val keyword = web.detectedCode.ifBlank {
                                                            web.title.take(24)
                                                        }
                                                        if (keyword.isNotBlank()) {
                                                            onDismiss()
                                                            onSearchKeyword(keyword)
                                                        }
                                                    }
                                                    .padding(10.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = web.title.ifBlank { web.url },
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ToolTextPrimary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    if (web.engine.isNotBlank()) {
                                                        Spacer(modifier = Modifier.width(6.dp))
                                                        SmallTag(web.engine, ToolBlue, ToolBlueSoft)
                                                    }
                                                }
                                                if (web.snippet.isNotBlank()) {
                                                    Text(
                                                        text = web.snippet,
                                                        fontSize = 11.sp,
                                                        color = ToolTextSecondary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (web.detectedCode.isNotBlank()) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        SmallTag("番號 ${web.detectedCode}", Color.White, ToolBlue)
                                                        Text("點擊站內檢索 →", fontSize = 11.sp, color = ToolBlue, fontWeight = FontWeight.Medium)
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (res.detectedCodes.isEmpty() && res.detectedActors.isEmpty()) {
                                item {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(ToolSurface)
                                            .padding(12.dp)
                                    ) {
                                        Text(
                                            text = "暫未在圖片中直接解析出匹配番號或演員，可嘗試更換更清晰的封面截圖，或點擊下方檢視完整以圖搜圖結果。",
                                            fontSize = 12.sp,
                                            color = ToolTextSecondary
                                        )
                                    }
                                }
                            }

                            if (res.uploadedImageUrl.startsWith("http") && res.engineLinks.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "內置檢視完整結果頁（已自動帶入圖片，無需重複上傳）",
                                            fontSize = 11.sp,
                                            color = ToolTextSecondary
                                        )
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            res.engineLinks.forEachIndexed { idx, link ->
                                                OutlinedButton(
                                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                    onClick = { openEngineInApp(res.engineLinks, idx) }
                                                ) {
                                                    Text(link.name.substringBefore(" "), fontSize = 11.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DirectoryExplorerDialog(
    initialTab: String,
    studios: List<DirectoryEntry>,
    series: List<DirectoryEntry>,
    directors: List<DirectoryEntry>,
    onCardClick: (VideoCodeEntity) -> Unit,
    onSearchKeyword: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val tabs = listOf("系列", "片商", "導演")
    var selectedTab by remember(initialTab) { mutableStateOf(if (initialTab in tabs) initialTab else "片商") }
    var filterText by remember { mutableStateOf("") }
    var activeEntry by remember { mutableStateOf<DirectoryEntry?>(null) }
    var isLoadingMovies by remember { mutableStateOf(false) }
    var entryMovies by remember { mutableStateOf<List<VideoCodeEntity>>(emptyList()) }
    var entryStatus by remember { mutableStateOf("") }

    val mergedStudios = remember(studios) { FeatureToolsFetcher.mergeDirectories(studios, FeatureToolsFetcher.CURATED_STUDIOS) }
    val mergedSeries = remember(series) { FeatureToolsFetcher.mergeDirectories(series, FeatureToolsFetcher.CURATED_SERIES) }
    val mergedDirectors = remember(directors) { FeatureToolsFetcher.mergeDirectories(directors, FeatureToolsFetcher.CURATED_DIRECTORS) }

    val currentList = remember(selectedTab, filterText, mergedStudios, mergedSeries, mergedDirectors) {
        val base = when (selectedTab) {
            "系列" -> mergedSeries
            "導演" -> mergedDirectors
            else -> mergedStudios
        }
        val q = filterText.trim()
        if (q.isEmpty()) base else base.filter {
            it.name.contains(q, ignoreCase = true) || it.note.contains(q, ignoreCase = true)
        }
    }

    fun openEntry(entry: DirectoryEntry) {
        activeEntry = entry
        entryMovies = emptyList()
        entryStatus = "正在爬取「${entry.name}」相關影片..."
        scope.launch {
            isLoadingMovies = true
            val list = runCatching { FeatureToolsFetcher.fetchDirectoryMovies(entry) }.getOrDefault(emptyList())
            entryMovies = list
            entryStatus = if (list.isNotEmpty()) "「${entry.name}」共爬取 ${list.size} 部影片" else "暫未抓到「${entry.name}」影片，可點下方去主站檢索"
            isLoadingMovies = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.88f),
            shape = RoundedCornerShape(14.dp),
            color = ToolBg
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val selected = activeEntry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (selected != null) {
                            IconButton(onClick = { activeEntry = null }, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回列表", tint = ToolTextPrimary)
                            }
                            Text("${selected.type} · ${selected.name}", fontWeight = FontWeight.Bold, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 220.dp))
                        } else {
                            Icon(Icons.Default.CollectionsBookmark, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(20.dp))
                            Text("原站專區（系列 / 片商 / 導演）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary)
                    }
                }

                if (selected == null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        tabs.forEach { t ->
                            val active = t == selectedTab
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (active) ToolBlue else ToolSurface)
                                    .clickable { selectedTab = t }
                                    .padding(horizontal = 16.dp, vertical = 6.dp)
                            ) {
                                Text(t, color = if (active) Color.White else ToolTextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = filterText,
                            onValueChange = { filterText = it },
                            placeholder = { Text("篩選或輸入任意$selectedTab 名稱...", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        if (filterText.isNotBlank()) {
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                onClick = {
                                    openEntry(
                                        DirectoryEntry(
                                            name = filterText.trim(),
                                            url = "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/search/${java.net.URLEncoder.encode(filterText.trim(), "UTF-8")}",
                                            type = selectedTab
                                        )
                                    )
                                }
                            ) {
                                Text("爬取")
                            }
                        }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(currentList, key = { "${it.type}_${it.name}" }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ToolSurface)
                                    .clickable { openEntry(entry) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(entry.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ToolTextPrimary)
                                    if (entry.note.isNotBlank()) {
                                        Text(entry.note, fontSize = 11.sp, color = ToolTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                Text("進入 →", color = ToolBlue, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                } else {
                    if (isLoadingMovies) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp), color = ToolBlue, trackColor = ToolBlueSoft)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(entryStatus, fontSize = 12.sp, color = ToolTextSecondary, modifier = Modifier.weight(1f))
                        Text(
                            text = "刷新",
                            color = ToolBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.clickable(enabled = !isLoadingMovies) { openEntry(selected) }
                        )
                    }

                    if (entryMovies.isEmpty() && !isLoadingMovies) {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("暫未抓到該專區影片", color = ToolTextSecondary, fontSize = 13.sp)
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                    onClick = {
                                        onDismiss()
                                        onSearchKeyword(selected.name)
                                    }
                                ) {
                                    Text("在首頁多源檢索「${selected.name}」")
                                }
                            }
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val rows = entryMovies.chunked(2)
                            items(rows) { pair ->
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    pair.forEach { mv ->
                                        val dt = remember(mv.title) { JavBusFetcher.extractReleaseDate(mv.title) }
                                        val cleanT = remember(mv.title, mv.code) { JavBusFetcher.stripTrailingMeta(mv.title, mv.code) }
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { onCardClick(mv) }
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .aspectRatio(1.45f)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(ToolSurface)
                                            ) {
                                                SmartCoverImage(
                                                    rawUrl = mv.coverUrl,
                                                    contentDescription = mv.code,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(cleanT.ifBlank { mv.code }, fontSize = 11.sp, color = ToolTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                Text(mv.code, fontSize = 11.sp, color = ToolBlue, fontWeight = FontWeight.SemiBold)
                                                if (dt.isNotBlank()) Text(dt, fontSize = 10.sp, color = ToolTextSecondary)
                                            }
                                        }
                                    }
                                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDialog(
    statsUrl: String,
    lastSyncedAt: String,
    statusMessage: String,
    onSyncOnline: (String) -> Unit,
    onImportJson: () -> Unit,
    onExportJson: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val presets = remember { TorrentDownloadManager.getPresetDirectories(context) }
    var editableUrl by remember(statsUrl) { mutableStateOf(statsUrl) }
    var currentDir by remember { mutableStateOf(TorrentDownloadManager.getDownloadDirectory(context).absolutePath) }
    var dirInput by remember { mutableStateOf(currentDir) }
    var dirNotice by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .heightIn(max = 680.dp),
            shape = RoundedCornerShape(14.dp),
            color = ToolBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(Icons.Default.Settings, contentDescription = null, tint = ToolBlue, modifier = Modifier.size(20.dp))
                        Text("設置", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = ToolTextPrimary)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary)
                    }
                }

                HorizontalDivider(color = ToolBorder, thickness = 0.5.dp)

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Section 1: Online stats.json sync & backup
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("在線庫同步與備份", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ToolTextPrimary)
                            OutlinedTextField(
                                value = editableUrl,
                                onValueChange = { editableUrl = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("stats.json 同步地址") },
                                singleLine = true
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { onSyncOnline(editableUrl.trim()) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White)
                                ) { Text("同步在線庫") }
                                OutlinedButton(onClick = onImportJson) { Text("匯入") }
                                OutlinedButton(onClick = onExportJson) { Text("匯出") }
                            }
                            if (lastSyncedAt.isNotBlank()) {
                                Text("上次同步：$lastSyncedAt", fontSize = 12.sp, color = ToolTextSecondary)
                            }
                            if (statusMessage.isNotBlank()) {
                                Text(statusMessage, fontSize = 12.sp, color = ToolBlue)
                            }
                        }
                    }

                    item {
                        HorizontalDivider(color = ToolBorder, thickness = 0.5.dp)
                    }

                    // Section 2: Built-in Magnet Download Storage Path
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("磁力下載存儲位置", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = ToolTextPrimary)
                            Text("目前目錄：$currentDir", fontSize = 11.sp, color = ToolTextSecondary)

                            presets.forEach { opt ->
                                val selected = currentDir == opt.path
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (selected) ToolBlueSoft else ToolSurface)
                                        .border(
                                            width = if (selected) 1.dp else 0.5.dp,
                                            color = if (selected) ToolBlue else ToolBorder,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                        .clickable {
                                            val res = TorrentDownloadManager.setDownloadDirectory(context, opt.path)
                                            res.fold(
                                                onSuccess = { saved ->
                                                    currentDir = saved
                                                    dirInput = saved
                                                    dirNotice = "已切換至：${opt.label}"
                                                },
                                                onFailure = { dirNotice = "切換失敗：${it.message}" }
                                            )
                                        }
                                        .padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(opt.label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (selected) ToolBlue else ToolTextPrimary)
                                        if (selected) Text("使用中", fontSize = 11.sp, color = ToolBlue, fontWeight = FontWeight.Bold)
                                    }
                                    Text(opt.description, fontSize = 11.sp, color = ToolTextSecondary)
                                    Text(opt.path, fontSize = 10.sp, color = ToolTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }

                            OutlinedTextField(
                                value = dirInput,
                                onValueChange = { dirInput = it },
                                modifier = Modifier.fillMaxWidth(),
                                label = { Text("自訂存儲路徑") },
                                singleLine = true
                            )
                            Button(
                                colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                onClick = {
                                    val res = TorrentDownloadManager.setDownloadDirectory(context, dirInput)
                                    res.fold(
                                        onSuccess = { saved ->
                                            currentDir = saved
                                            dirInput = saved
                                            dirNotice = "已保存自訂路徑：$saved"
                                        },
                                        onFailure = { dirNotice = "路徑無效：${it.message}" }
                                    )
                                }
                            ) {
                                Text("應用自訂路徑")
                            }
                            if (dirNotice.isNotBlank()) {
                                Text(dirNotice, fontSize = 12.sp, color = ToolGreen)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallTag(text: String, fg: Color, bg: Color) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .padding(horizontal = 5.dp, vertical = 1.dp)
    ) {
        Text(text, color = fg, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}
