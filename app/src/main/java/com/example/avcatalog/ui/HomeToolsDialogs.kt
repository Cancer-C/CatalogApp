package com.example.avcatalog.ui

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
import com.example.avcatalog.data.OnlineWatchSource
import com.example.avcatalog.data.PlayerGesturePrefs
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.VideoCodeEntity
import com.example.avcatalog.data.WatchSourceStatus
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.KeyboardType
import android.webkit.WebSettings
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

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MagnetSearchDialog(
    initialCode: String,
    initialDetailUrl: String,
    quickCodes: List<String>,
    initialTab: Int = 1,
    onOpenSettings: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var fullscreenView by remember { mutableStateOf<View?>(null) }
    var fullscreenCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    fun setSystemBarsHidden(hidden: Boolean) {
        val win = activity?.window ?: return
        runCatching {
            val controller = WindowCompat.getInsetsController(win, win.decorView)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hidden) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    fun exitVideoFullscreen() {
        val cb = fullscreenCallback
        fullscreenView = null
        fullscreenCallback = null
        runCatching { cb?.onCustomViewHidden() }
        setSystemBarsHidden(false)
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    }

    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var codeInput by remember(initialCode) { mutableStateOf(initialCode.trim().uppercase()) }
    var isLoading by remember { mutableStateOf(false) }
    var items by remember { mutableStateOf<List<MagnetItem>>(emptyList()) }
    var statusText by remember { mutableStateOf("") }
    var noticeText by remember { mutableStateOf("") }

    // In-App Online Player state: dynamically probes all supported sites in parallel,
    // immediately loads playable original detailUrl if present, and ONLY displays matched sites.
    var watchSourceIndex by remember { mutableIntStateOf(0) }
    var watchLoadingProgress by remember { mutableIntStateOf(0) }
    var watchWebViewRef by remember { mutableStateOf<WebView?>(null) }
    var isProbingSources by remember { mutableStateOf(false) }
    var probedWatchSources by remember(initialCode, initialDetailUrl) {
        mutableStateOf(FeatureToolsFetcher.buildOnlineWatchSources(initialCode, initialDetailUrl))
    }
    var directStreamItem by remember { mutableStateOf<LocalVideoItem?>(null) }

    fun isDirectStreamUrl(raw: String): Boolean {
        val u = raw.trim().lowercase()
        if (!(u.startsWith("http://") || u.startsWith("https://"))) return false
        return listOf(".m3u8", ".mp4", ".mpd", ".webm", ".mov", ".mkv").any { it in u }
    }

    fun launchDirectStream(rawUrl: String) {
        val trimmed = rawUrl.trim()
        if (!(trimmed.startsWith("http://") || trimmed.startsWith("https://"))) return
        val name = trimmed.substringAfterLast('/').substringBefore('?').ifBlank { "直鏈播放" }
        directStreamItem = LocalVideoItem(
            id = "stream_${trimmed.hashCode()}",
            title = name,
            uri = Uri.parse(trimmed),
            durationMs = 0L,
            sizeBytes = 0L,
            modifiedMs = System.currentTimeMillis(),
            folderName = "在線直鏈",
            isOfflineDownload = false
        )
    }

    val visibleSources = remember(probedWatchSources) {
        probedWatchSources.filter { it.status == WatchSourceStatus.AVAILABLE }
    }
    val currentWatchUrl = visibleSources.getOrNull(watchSourceIndex)?.url
        ?: visibleSources.firstOrNull()?.url
        ?: ""

    fun probeSourcesFor(target: String, detailUrl: String = "") {
        val trimmed = target.trim()
        if (trimmed.isEmpty() && detailUrl.isBlank()) return
        if (isDirectStreamUrl(trimmed)) {
            launchDirectStream(trimmed)
            return
        }
        probedWatchSources = FeatureToolsFetcher.buildOnlineWatchSources(trimmed, detailUrl)
        watchSourceIndex = 0
        scope.launch {
            isProbingSources = true
            val checked = FeatureToolsFetcher.probeOnlineWatchSources(
                rawCode = trimmed,
                detailUrl = detailUrl
            ) { url ->
                runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()
            }
            probedWatchSources = checked
            watchSourceIndex = 0
            isProbingSources = false
        }
    }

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
                "共找到 ${found.size} 條「$clean」磁力資源（支援一鍵複製或切換「在線觀看」）"
            } else {
                "暫未抓到「$clean」磁鏈${errors.firstOrNull()?.let { "（$it）" }.orEmpty()}，可直接點上方「在線觀看」"
            }
            isLoading = false
        }
    }

    LaunchedEffect(initialCode, initialDetailUrl, initialTab) {
        if (initialCode.isNotBlank() || initialDetailUrl.isNotBlank()) {
            if (initialTab == 0) {
                triggerSearch(initialCode, initialDetailUrl)
            } else {
                probeSourcesFor(initialCode, initialDetailUrl)
            }
        }
    }

    directStreamItem?.let { streamItem ->
        Dialog(
            onDismissRequest = { directStreamItem = null },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = true
            )
        ) {
            LocalVideoPlayerDialog(
                queue = listOf(streamItem),
                initialIndex = 0,
                onDismiss = { directStreamItem = null }
            )
        }
        return
    }

    val isVideoFullscreen = fullscreenView != null
    Dialog(
        onDismissRequest = {
            if (isVideoFullscreen) exitVideoFullscreen() else onDismiss()
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isVideoFullscreen) Color.Black else Color(0x66000000)),
            contentAlignment = Alignment.Center
        ) {
        Surface(
            modifier = if (isVideoFullscreen) {
                Modifier.fillMaxSize()
            } else {
                Modifier
                    .fillMaxWidth(0.96f)
                    .fillMaxHeight(0.90f)
            },
            shape = RoundedCornerShape(if (isVideoFullscreen) 0.dp else 14.dp),
            color = if (isVideoFullscreen) Color.Black else ToolBg
        ) {
            Column(
                modifier = if (isVideoFullscreen) {
                    Modifier.size(0.dp)
                } else {
                    Modifier.fillMaxSize().padding(12.dp)
                },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            imageVector = if (activeTab == 1) Icons.Default.VideoLibrary else Icons.Default.Download,
                            contentDescription = null,
                            tint = ToolBlue,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = if (activeTab == 1) "內置在線觀看" else "找磁鏈 · 在線觀看",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = ToolTextPrimary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (activeTab == 1) {
                            IconButton(
                                onClick = {
                                    if (watchWebViewRef?.canGoBack() == true) {
                                        watchWebViewRef?.goBack()
                                    }
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "後退", tint = ToolTextSecondary, modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = { watchWebViewRef?.reload() },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = ToolTextSecondary, modifier = Modifier.size(18.dp))
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "關閉", tint = ToolTextSecondary)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        1 to "在線觀看",
                        0 to "磁鏈搜尋"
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
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text("輸入任意番號抓取磁鏈，或直接切換「在線觀看」免下載播放", color = ToolTextSecondary, fontSize = 13.sp)
                                Button(
                                    colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                                    onClick = { activeTab = 1 }
                                ) {
                                    Text("立即在線觀看")
                                }
                            }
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
                                            onClick = { activeTab = 1 }
                                        ) {
                                            Text("在線觀看", fontSize = 12.sp)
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
                    // Tab 1: Built-in In-App Online Video Player (immediately loads direct video page)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = codeInput,
                            onValueChange = { codeInput = it },
                            placeholder = { Text("番號或 .m3u8 / .mp4 直鏈", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            enabled = codeInput.isNotBlank() || initialDetailUrl.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = ToolBlue, contentColor = Color.White),
                            onClick = {
                                val detailForQuery = if (codeInput.trim().equals(initialCode.trim(), ignoreCase = true)) initialDetailUrl else ""
                                probeSourcesFor(codeInput, detailForQuery)
                            }
                        ) {
                            Text(if (isProbingSources) "檢索中" else "播放", fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (isProbingSources && visibleSources.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(ToolBlueSoft)
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "正在全站搜索可用片源...",
                                    color = ToolBlue,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        visibleSources.forEachIndexed { idx, src ->
                            val selected = idx == watchSourceIndex
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) ToolBlue else ToolSurface)
                                    .clickable {
                                        watchSourceIndex = idx
                                        watchWebViewRef?.loadUrl(src.url)
                                    }
                                    .padding(horizontal = 10.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    text = "${src.name}·${src.badge}",
                                    color = if (selected) Color.White else ToolTextSecondary,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ToolGreenSoft)
                                .clickable {
                                    val candidate = codeInput.trim().takeIf { isDirectStreamUrl(it) }
                                        ?: clipboard.getText()?.text?.trim()?.takeIf { isDirectStreamUrl(it) }
                                    if (candidate != null) {
                                        launchDirectStream(candidate)
                                    } else {
                                        noticeText = "請輸入或複製 .m3u8 / .mp4 播放直鏈"
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = "直鏈播放",
                                color = ToolGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (noticeText.isNotBlank()) {
                        Text(noticeText, fontSize = 11.sp, color = ToolOrange)
                    }

                    if (watchLoadingProgress in 1..99 || isProbingSources) {
                        LinearProgressIndicator(
                            progress = { if (watchLoadingProgress in 1..99) watchLoadingProgress / 100f else 0.35f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = ToolBlue,
                            trackColor = ToolBlueSoft
                        )
                    }

                    DisposableEffect(Unit) {
                        onDispose {
                            runCatching {
                                CookieManager.getInstance().flush()
                                watchWebViewRef?.stopLoading()
                                watchWebViewRef?.destroy()
                            }
                            watchWebViewRef = null
                        }
                    }

                    val adHostBlocklist = remember {
                        listOf(
                            "stripchat", "chaturbate", "livejasmin", "bongacams", "cam4", "myfreecams",
                            "myavlive", "xlovecam", "camwhores", "doppiocdn", "strpst", "rmhfrtnd",
                            "sacdnssedge", "exoclick", "exosrv", "realsrv", "magsrv", "tsyndicate",
                            "popads", "popcash", "propellerads", "juicyads", "trafficjunky", "trafficstars",
                            "adsterra", "clickadilla", "hilltopads", "jads.co", "a-ads.com", "plugrush",
                            "twinrdengine", "onclkds", "trackwilltrk", "xlivrdr", "mnaspm", "bngpt",
                            "whitetrafsa", "widgets/wrapper", "widgets/v4",
                            "doubleclick.net", "googlesyndication", "googleadservices", "adservice.google",
                            "googletagmanager", "google-analytics", "histats.com", "mc.yandex",
                            "ero-advertising", "adserver", "popunder", "vast-ad", "preroll"
                        )
                    }

                    fun rootDomainOf(rawUrl: String): String {
                        val host = runCatching { java.net.URL(rawUrl).host.lowercase() }.getOrDefault("")
                        if (host.isBlank()) return ""
                        val parts = host.split('.').filter { it.isNotBlank() }
                        return if (parts.size >= 2) parts.takeLast(2).joinToString(".") else host
                    }

                    val cleanPlayerJs = """
                        (function() {
                            if (window.__catalogCleanerRunning) {
                                if (typeof window.__catalogRunClean === 'function') window.__catalogRunClean();
                                return;
                            }
                            window.__catalogCleanerRunning = true;

                            // 1. Permanently neutralize popups and external ad redirects
                            try {
                                window.open = function() { return null; };
                                var curRoot = (location.hostname || '').split('.').slice(-2).join('.');
                                document.addEventListener('click', function(ev) {
                                    var t = ev.target;
                                    var a = t && t.closest ? t.closest('a[href]') : null;
                                    if (!a) return;
                                    var href = (a.getAttribute('href') || '').trim();
                                    if (!href || href.indexOf('javascript:') === 0 || href === '#') return;
                                    try {
                                        var u = new URL(href, location.href);
                                        var linkRoot = (u.hostname || '').split('.').slice(-2).join('.');
                                        if (curRoot && linkRoot && linkRoot !== curRoot) {
                                            ev.preventDefault();
                                            ev.stopImmediatePropagation();
                                            return false;
                                        }
                                        if (a.getAttribute('target') === '_blank') {
                                            a.removeAttribute('target');
                                        }
                                    } catch (e) {}
                                }, true);
                            } catch (e) {}

                            function isCloudflarePage() {
                                var t = (document.title || '').toLowerCase();
                                var b = (document.body ? document.body.innerText.slice(0, 600) : '').toLowerCase();
                                return t.indexOf('just a moment') !== -1 || b.indexOf('cf-turnstile') !== -1 || b.indexOf('请验证您是真人') !== -1;
                            }

                            function ensureBaseStyle() {
                                var id = 'catalog-adblock-base-style';
                                if (document.getElementById(id)) return;
                                var st = document.createElement('style');
                                st.id = id;
                                st.textContent = [
                                    'iframe[src*="stripchat"], iframe[src*="chaturbate"], iframe[src*="livejasmin"], iframe[src*="bongacams"], iframe[src*="myavlive"], iframe[src*="xlovecam"], iframe[src*="doppiocdn"], iframe[src*="strpst"], iframe[src*="exoclick"], iframe[src*="magsrv"], iframe[src*="realsrv"], iframe[src*="tsyndicate"], iframe[src*="mnaspm"], iframe[src*="cams"], iframe[src*="juicyads"], iframe[src*="trafficjunky"], iframe[src*="adsterra"], iframe[src*="popads"], iframe[src*="doubleclick"], iframe[src*="googlesyndication"] { display: none !important; width: 0 !important; height: 0 !important; }',
                                    'a[href*="stripchat"], a[href*="chaturbate"], a[href*="livejasmin"], a[href*="bongacams"], a[href*="myavlive"], a[href*="mnaspm"], a[href*="exoclick"], a[href*="tsyndicate"], a[href*="rmhfrtnd"], a[href*="strpst"], a[target="_blank"][href^="http"] { pointer-events: none !important; }',
                                    '.exo-native-widget, .live-cam, .live-cams, .cam-widget, .popunder, .ad-container, .ads-container, .ad-box, .ad-banner, .app-banner, .banner-ad, .floating-ad, .sticky-ad, .video-ad, .preroll-ad, .ad-overlay, .vjs-ad-playing .vjs-ad-loading, [class*="exo-"], [id*="exo_"], [class*="livecam"], [id*="ts_ad"], [class*="pop-ad"], [class*="advert"], [id*="advert"], [class*="banner"], [id*="banner"] { display: none !important; }'
                                ].join('\n');
                                (document.head || document.documentElement).appendChild(st);
                            }

                            var adTextRe = /黄果短剧|開元棋牌|开元棋牌|澳门官方|澳門官方|澳门新葡京|澳門新葡京|麻豆短剧|黄豆短剧|抖淫直播|乱轮直播|此视频有高清版本|免费观看高清|下载APP|下載APP|跳过广告|跳過廣告|棋牌送|真人荷官|彩票/i;

                            function skipPrerollAds() {
                                try {
                                    // Click any skip-ad button immediately
                                    var skips = document.querySelectorAll('[class*="skip"], [id*="skip"], .vjs-skip-ad, .ad-skip, button');
                                    for (var s = 0; s < skips.length; s++) {
                                        var btn = skips[s];
                                        var txt = (btn.innerText || btn.textContent || '').trim();
                                        if (/^(跳过|跳過|skip|关闭广告|關閉廣告)/i.test(txt)) {
                                            try { btn.click(); } catch (e) {}
                                        }
                                    }
                                    // Fast-forward obvious ad videos (short pre-roll / ad src)
                                    var vids = document.querySelectorAll('video');
                                    for (var i = 0; i < vids.length; i++) {
                                        var v = vids[i];
                                        var src = (v.currentSrc || v.src || '').toLowerCase();
                                        var cls = ((v.className || '') + ' ' + (v.id || '')).toLowerCase();
                                        var isAdVid = /preroll|vast|adserv|\/ads\/|\/gg\/|banner|promo/.test(src) ||
                                            /preroll|ad-video|vjs-ad/.test(cls) ||
                                            (vids.length > 1 && !isNaN(v.duration) && v.duration > 0 && v.duration <= 22);
                                        if (isAdVid && !isNaN(v.duration) && v.duration > 0 && v.currentTime < v.duration - 0.3) {
                                            v.muted = true;
                                            v.currentTime = v.duration;
                                        }
                                    }
                                } catch (e) {}
                            }

                            function removeAdsAndOverlays(player) {
                                var curRoot = (location.hostname || '').split('.').slice(-2).join('.');
                                // Hide fixed/sticky overlays & ad text boxes outside player controls
                                var all = document.body ? document.body.querySelectorAll('div, section, aside, header, nav, footer, iframe, a') : [];
                                for (var i = 0; i < all.length; i++) {
                                    var el = all[i];
                                    if (!el || el === document.body) continue;
                                    var cls = (el.className || '').toString().toLowerCase();
                                    // Never hide native player control bars
                                    if (/vjs-control|dplayer-controller|plyr__control|art-bottom|jw-control/.test(cls)) continue;
                                    var containsPlayer = player && (el === player || el.contains(player));
                                    var insidePlayer = player && player.contains(el);
                                    if (containsPlayer) continue;

                                    var cs = null;
                                    try { cs = window.getComputedStyle(el); } catch (e) {}
                                    if (!insidePlayer && cs && (cs.position === 'fixed' || cs.position === 'sticky')) {
                                        el.style.setProperty('display', 'none', 'important');
                                        continue;
                                    }

                                    // Inside player: kill overlay ad links/banners blocking the video or progress bar
                                    if (insidePlayer) {
                                        var tag = (el.tagName || '').toLowerCase();
                                        var txt = (el.innerText || '').trim();
                                        if (tag === 'a') {
                                            var href = (el.getAttribute('href') || '').trim();
                                            if (href.indexOf('http') === 0 && curRoot && href.indexOf(curRoot) === -1) {
                                                el.style.setProperty('display', 'none', 'important');
                                                continue;
                                            }
                                        }
                                        if (txt.length > 0 && txt.length < 80 && adTextRe.test(txt)) {
                                            el.style.setProperty('display', 'none', 'important');
                                            continue;
                                        }
                                        if (cs && cs.position === 'absolute' && (tag === 'a' || el.querySelector('a[target="_blank"], img[src*="gif"]'))) {
                                            if (!/vjs-|plyr|dplayer|art-|jw-/.test(cls)) {
                                                el.style.setProperty('display', 'none', 'important');
                                                continue;
                                            }
                                        }
                                        continue;
                                    }

                                    // Outside player: kill ad iframes & ad text banners
                                    var tagName = (el.tagName || '').toLowerCase();
                                    if (tagName === 'iframe') {
                                        var src = (el.getAttribute('src') || '').toLowerCase();
                                        if (/live|cam|ads|banner|pop|doubleclick|syndication/.test(src)) {
                                            el.style.setProperty('display', 'none', 'important');
                                            continue;
                                        }
                                    }
                                    var inner = (el.innerText || '').trim();
                                    if (inner.length > 0 && inner.length < 140 && adTextRe.test(inner)) {
                                        el.style.setProperty('display', 'none', 'important');
                                    }
                                }
                            }

                            var adIframeRe = /whitetrafsa|stripchat|chaturbate|livejasmin|bongacams|myavlive|xlovecam|doppiocdn|strpst|exoclick|tsyndicate|magsrv|realsrv|doubleclick|googlesyndication|widgets\/|banner|popunder|ads\./i;

                            function isVisiblePlayerBox(el) {
                                if (!el) return false;
                                var cls = ((el.className || '') + ' ' + (el.id || '')).toLowerCase();
                                if (/\bpreview\b|\bhidden\b/.test(cls)) return false;
                                try {
                                    var cs = window.getComputedStyle(el);
                                    if (cs && (cs.display === 'none' || cs.visibility === 'hidden')) return false;
                                } catch (e) {}
                                var r = el.getBoundingClientRect();
                                return r.width >= 180 && r.height >= 120;
                            }

                            function findRealPlayer() {
                                var selectors = '.plyr, .video-player, #player, .video-js, .dplayer, .artplayer-app, .jwplayer, #video-play, #video_player, #html5video, #EPvideo, #player-container, .player-container';
                                var directs = document.querySelectorAll(selectors);
                                for (var d = 0; d < directs.length; d++) {
                                    if (isVisiblePlayerBox(directs[d])) return directs[d];
                                }
                                var videos = document.querySelectorAll('video');
                                var best = null;
                                var bestArea = 0;
                                for (var i = 0; i < videos.length; i++) {
                                    var v = videos[i];
                                    if (!isVisiblePlayerBox(v)) continue;
                                    var r = v.getBoundingClientRect();
                                    var area = r.width * r.height;
                                    if (area > bestArea) {
                                        bestArea = area;
                                        best = v;
                                    }
                                }
                                if (best) {
                                    return best.closest(selectors + ', .aspect-w-16, .aspect-video, .player-box, .video-box, .embed-responsive') || best;
                                }
                                // Match any large non-ad video iframe (covers JavCT f4scdn.com/e/..., SexKBJ, AvBebe, etc.)
                                var iframes = document.querySelectorAll('iframe');
                                var bestIfr = null;
                                var bestIfrArea = 0;
                                for (var j = 0; j < iframes.length; j++) {
                                    var ifr = iframes[j];
                                    var s = (ifr.getAttribute('src') || ifr.getAttribute('data-src') || '').toLowerCase();
                                    if (adIframeRe.test(s)) continue;
                                    if (!isVisiblePlayerBox(ifr)) continue;
                                    var ir = ifr.getBoundingClientRect();
                                    var ia = ir.width * ir.height;
                                    var isVideoHost = /\/e\/|embed|player|stream|video|hls|m3u8|f4scdn|dood|voe|filemoon|mixdrop|streamtape|vidguard|ok\.ru|vk\.com/.test(s);
                                    var score = ia + (isVideoHost ? 500000 : 0);
                                    if (score > bestIfrArea) {
                                        bestIfrArea = score;
                                        bestIfr = ifr;
                                    }
                                }
                                if (bestIfr) {
                                    return bestIfr.closest('.embed-responsive, .player-box, .video-box, .aspect-video, .video-player, #player') || bestIfr;
                                }
                                return null;
                            }

                            function findTitleElement() {
                                var cand = document.querySelector('.video-info .info-header .header-left h4, .video-info h4, main h1, article h1, h1.text-base, h1.title, .video-title, h1');
                                if (cand && adTextRe.test(cand.innerText || '')) return null;
                                return cand;
                            }

                            function runClean() {
                                if (isCloudflarePage()) return;
                                if (document.fullscreenElement || document.webkitFullscreenElement) return;
                                ensureBaseStyle();
                                skipPrerollAds();

                                var player = findRealPlayer();
                                removeAdsAndOverlays(player);
                                // Wait until a REAL visible player is mounted before pruning page (prevents black screens on Alpine/Vue/React pages!)
                                if (!player || !isVisiblePlayerBox(player)) return;

                                var cid = 'catalog-clean-player-style';
                                if (!document.getElementById(cid)) {
                                    var st = document.createElement('style');
                                    st.id = cid;
                                    st.textContent = [
                                        'html, body { background: #111111 !important; color: #f5f5f5 !important; margin: 0 !important; padding: 0 !important; overflow-x: hidden !important; }',
                                        'header, nav, footer, aside, .header, .site-header, .navbar, .footer, .site-footer, .sidebar, .breadcrumb, .comments, #comments, .related, .related-videos, #list_videos_related_videos, .video-tabs, .tab-content, .tags, .models, .sponsors, .share-buttons, .social, .action-buttons, .cookie-consent { display: none !important; }'
                                    ].join('\n');
                                    (document.head || document.documentElement).appendChild(st);
                                }

                                var title = findTitleElement();
                                var keep = new Set();
                                function mark(el) {
                                    var n = el;
                                    while (n && n !== document.body && n !== document.documentElement) {
                                        keep.add(n);
                                        n = n.parentElement;
                                    }
                                }
                                mark(player);
                                if (title) mark(title);

                                // Walk ALL ancestors of player up to document.body and hide EVERY sibling not on keep path!
                                // Preserve ancestor display/background so flex/grid/Plyr players never turn black.
                                var anc = player;
                                while (anc && anc !== document.documentElement) {
                                    var parent = anc.parentElement;
                                    if (parent) {
                                        var kids = parent.children;
                                        for (var k = 0; k < kids.length; k++) {
                                            var ch = kids[k];
                                            var ct = (ch.tagName || '').toLowerCase();
                                            if (ct === 'script' || ct === 'style' || ct === 'link') continue;
                                            if (keep.has(ch) || ch === player || (title && ch === title)) continue;
                                            ch.style.setProperty('display', 'none', 'important');
                                        }
                                    }
                                    if (anc !== document.body && anc !== player) {
                                        anc.style.setProperty('visibility', 'visible', 'important');
                                        anc.style.setProperty('opacity', '1', 'important');
                                        anc.style.setProperty('margin-top', '0', 'important');
                                        anc.style.setProperty('padding-top', '0', 'important');
                                    }
                                    anc = parent;
                                }

                                player.style.setProperty('width', '100%', 'important');
                                player.style.setProperty('min-height', '220px', 'important');
                                player.style.setProperty('margin-bottom', '14px', 'important');
                                player.style.setProperty('position', 'relative', 'important');
                                player.style.setProperty('z-index', '10', 'important');

                                if (title) {
                                    title.style.setProperty('display', 'block', 'important');
                                    title.style.setProperty('color', '#f5f5f5', 'important');
                                    title.style.setProperty('font-size', '15px', 'important');
                                    title.style.setProperty('line-height', '1.45', 'important');
                                    title.style.setProperty('font-weight', '600', 'important');
                                    title.style.setProperty('padding', '10px 14px', 'important');
                                    title.style.setProperty('margin', '0', 'important');
                                }

                                var urlNow = location.href || '';
                                if (window.__catalogCleanUrl !== urlNow) {
                                    window.scrollTo(0, 0);
                                    window.__catalogCleanUrl = urlNow;
                                }
                            }

                            window.__catalogRunClean = runClean;
                            runClean();
                            var count = 0;
                            var timer = setInterval(function() {
                                runClean();
                                count++;
                                if (count >= 35) clearInterval(timer);
                            }, 450);
                            try {
                                var obs = new MutationObserver(function() {
                                    runClean();
                                });
                                obs.observe(document.documentElement, { childList: true, subtree: true });
                            } catch (e) {}
                        })();
                    """.trimIndent()

                    if (currentWatchUrl.isBlank()) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(ToolSurface),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(20.dp)
                            ) {
                                if (isProbingSources) {
                                    CircularProgressIndicator(
                                        color = ToolBlue,
                                        strokeWidth = 2.5.dp,
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Text(
                                        text = "正在全站檢索「${codeInput.ifBlank { "影片" }}」的可用播放線路...",
                                        color = ToolTextSecondary,
                                        fontSize = 13.sp
                                    )
                                } else {
                                    Text(
                                        text = if (codeInput.isBlank()) {
                                            "請輸入番號、片名或直鏈後點擊「播放」"
                                        } else {
                                            "暫未在任何站點搜索到「$codeInput」的在線片源"
                                        },
                                        color = ToolTextPrimary,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        text = "可嘗試更換關鍵詞重新檢索，或切換上方「磁鏈搜尋」",
                                        color = ToolTextSecondary,
                                        fontSize = 12.sp
                                    )
                                }
                            }
                        }
                    } else {
                    AndroidView(
                        modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.databaseEnabled = true
                                settings.cacheMode = WebSettings.LOAD_DEFAULT
                                settings.mediaPlaybackRequiresUserGesture = false
                                settings.javaScriptCanOpenWindowsAutomatically = false
                                settings.setSupportMultipleWindows(false)
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
                                CookieManager.getInstance().setAcceptCookie(true)
                                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    override fun shouldInterceptRequest(
                                        view: WebView?,
                                        request: WebResourceRequest?
                                    ): WebResourceResponse? {
                                        val u = request?.url?.toString()?.lowercase().orEmpty()
                                        if (adHostBlocklist.any { it in u }) {
                                            return WebResourceResponse("text/plain", "utf-8", java.io.ByteArrayInputStream(ByteArray(0)))
                                        }
                                        return super.shouldInterceptRequest(view, request)
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val u = request?.url?.toString().orEmpty()
                                        if (!(u.startsWith("http://") || u.startsWith("https://"))) return true
                                        val low = u.lowercase()
                                        if (adHostBlocklist.any { it in low }) return true
                                        if (listOf("/go/", "/out/", "/click", "/pop", "/ads/", "adclick", "redirect", "google.com", "play.google").any { it in low }) {
                                            return true
                                        }
                                        // Strictly lock main-frame navigation to the active video source's root domain
                                        // so sites like SexKBJ can NEVER redirect out to Google or external ad sites!
                                        val expectedRoot = rootDomainOf(view?.tag as? String ?: currentWatchUrl)
                                        val targetRoot = rootDomainOf(u)
                                        if (request?.isForMainFrame == true && expectedRoot.isNotBlank() && targetRoot.isNotBlank() && targetRoot != expectedRoot) {
                                            return true
                                        }
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, url: String?) {
                                        super.onPageFinished(view, url)
                                        runCatching { CookieManager.getInstance().flush() }
                                        view?.evaluateJavascript(cleanPlayerJs, null)
                                    }
                                }
                                webChromeClient = object : WebChromeClient() {
                                    override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                        watchLoadingProgress = newProgress
                                        if (newProgress >= 85) {
                                            view?.evaluateJavascript(cleanPlayerJs, null)
                                        }
                                    }

                                    override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                        if (view == null) return
                                        if (fullscreenView != null) {
                                            runCatching { callback?.onCustomViewHidden() }
                                            return
                                        }
                                        fullscreenView = view
                                        fullscreenCallback = callback
                                        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                                        setSystemBarsHidden(true)
                                    }

                                    override fun onHideCustomView() {
                                        exitVideoFullscreen()
                                    }
                                }
                                tag = currentWatchUrl
                                watchWebViewRef = this
                                loadUrl(currentWatchUrl)
                            }
                        },
                        update = { wv ->
                            watchWebViewRef = wv
                            if (wv.tag != currentWatchUrl) {
                                wv.tag = currentWatchUrl
                                wv.loadUrl(currentWatchUrl)
                            }
                        }
                    )
                    }
                }
            }
        }

        val activeFullscreenView = fullscreenView
        if (activeFullscreenView != null) {
            var showHud by remember(activeFullscreenView) { mutableStateOf(true) }
            var hudInteractionTick by remember(activeFullscreenView) { mutableIntStateOf(0) }
            var isVideoPaused by remember(activeFullscreenView) { mutableStateOf(false) }
            var currentSec by remember(activeFullscreenView) { mutableFloatStateOf(0f) }
            var durationSec by remember(activeFullscreenView) { mutableFloatStateOf(0f) }
            var isSeeking by remember(activeFullscreenView) { mutableStateOf(false) }
            var seekValue by remember(activeFullscreenView) { mutableFloatStateOf(0f) }

            val jsGetVideo = """
                (function(){
                    var vs = document.querySelectorAll('video');
                    var best = null, area = 0;
                    for (var i = 0; i < vs.length; i++) {
                        var v = vs[i];
                        if (!isNaN(v.duration) && v.duration > 0) {
                            var r = v.getBoundingClientRect();
                            var a = r.width * r.height;
                            if (a >= area) { area = a; best = v; }
                        }
                    }
                    return best || document.querySelector('video');
                })()
            """.trimIndent()

            fun pollVideoState() {
                watchWebViewRef?.evaluateJavascript(
                    "(function(){var v=$jsGetVideo;if(!v)return '';return (v.paused?'1':'0')+','+(v.currentTime||0)+','+(isFinite(v.duration)?v.duration:0);})();"
                ) { raw ->
                    val cleaned = raw?.trim()?.trim('"').orEmpty()
                    val parts = cleaned.split(",")
                    if (parts.size == 3) {
                        isVideoPaused = parts[0] == "1"
                        if (!isSeeking) {
                            currentSec = parts[1].toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
                        }
                        durationSec = parts[2].toFloatOrNull()?.coerceAtLeast(0f) ?: 0f
                    }
                }
            }

            fun runVideoJs(action: String) {
                hudInteractionTick++
                watchWebViewRef?.evaluateJavascript(
                    "(function(){var v=$jsGetVideo;if(!v)return;$action;})();"
                ) {
                    pollVideoState()
                }
            }

            var showQualityMenu by remember(activeFullscreenView) { mutableStateOf(false) }
            var qualityOptions by remember(activeFullscreenView) {
                mutableStateOf<List<Pair<String, Int>>>(listOf("自動" to -1))
            }
            var selectedQualityLabel by remember(activeFullscreenView) { mutableStateOf("自動") }

            val jsFindHls = """
                function findHlsInstance(v) {
                    if (window.hls && Array.isArray(window.hls.levels)) return window.hls;
                    if (v && v._hls && Array.isArray(v._hls.levels)) return v._hls;
                    if (window.player && window.player.hls && Array.isArray(window.player.hls.levels)) return window.player.hls;
                    var keys = Object.keys(window);
                    for (var i = 0; i < keys.length; i++) {
                        try {
                            var obj = window[keys[i]];
                            if (obj && typeof obj === 'object' && Array.isArray(obj.levels) && obj.levels.length > 0 && ('currentLevel' in obj)) {
                                return obj;
                            }
                        } catch (e) {}
                    }
                    return null;
                }
            """.trimIndent()

            fun detectVideoQualities() {
                val js = """
                    (function(){
                        $jsFindHls
                        var v = $jsGetVideo;
                        var hls = findHlsInstance(v);
                        var heights = {};
                        var out = [];
                        if (hls && Array.isArray(hls.levels) && hls.levels.length > 0) {
                            for (var i = 0; i < hls.levels.length; i++) {
                                var h = hls.levels[i] && hls.levels[i].height ? parseInt(hls.levels[i].height, 10) : 0;
                                if (h > 0 && !heights[h]) { heights[h] = true; out.push(h); }
                            }
                        }
                        if (out.length === 0 && window.player && window.player.config && window.player.config.quality && Array.isArray(window.player.config.quality.options)) {
                            window.player.config.quality.options.forEach(function(q){
                                var h = parseInt(q, 10);
                                if (h > 0 && !heights[h]) { heights[h] = true; out.push(h); }
                            });
                        }
                        if (out.length === 0) {
                            var btns = document.querySelectorAll('[data-plyr="quality"]');
                            for (var j = 0; j < btns.length; j++) {
                                var val = parseInt(btns[j].getAttribute('value') || btns[j].getAttribute('data-value') || '0', 10);
                                if (val > 0 && !heights[val]) { heights[val] = true; out.push(val); }
                            }
                        }
                        out.sort(function(a, b){ return b - a; });
                        return out.join(',');
                    })();
                """.trimIndent()
                watchWebViewRef?.evaluateJavascript(js) { raw ->
                    val cleaned = raw?.trim()?.trim('"').orEmpty()
                    val parsed = cleaned.split(",")
                        .mapNotNull { it.trim().toIntOrNull() }
                        .filter { it > 0 }
                        .distinct()
                        .sortedDescending()
                    qualityOptions = buildList {
                        add("自動" to -1)
                        parsed.forEach { h -> add("${h}p" to h) }
                    }
                }
            }

            fun applyVideoQuality(label: String, targetHeight: Int) {
                selectedQualityLabel = label
                showQualityMenu = false
                hudInteractionTick++
                val js = """
                    (function(){
                        $jsFindHls
                        var v = $jsGetVideo;
                        var hls = findHlsInstance(v);
                        if (hls && Array.isArray(hls.levels) && hls.levels.length > 0) {
                            if ($targetHeight <= 0) {
                                hls.currentLevel = -1;
                            } else {
                                var bestIdx = -1;
                                for (var i = 0; i < hls.levels.length; i++) {
                                    var h = hls.levels[i] && hls.levels[i].height ? parseInt(hls.levels[i].height, 10) : 0;
                                    if (h === $targetHeight) { bestIdx = i; break; }
                                }
                                if (bestIdx >= 0) {
                                    hls.currentLevel = bestIdx;
                                    hls.nextLevel = bestIdx;
                                }
                            }
                        }
                        if (window.player && typeof window.player.quality !== 'undefined') {
                            try { window.player.quality = ($targetHeight <= 0 ? 0 : $targetHeight); } catch (e) {}
                        }
                        var btns = document.querySelectorAll('[data-plyr="quality"]');
                        for (var j = 0; j < btns.length; j++) {
                            var bv = parseInt(btns[j].getAttribute('value') || btns[j].getAttribute('data-value') || '0', 10);
                            if (($targetHeight <= 0 && bv === 0) || bv === $targetHeight) {
                                try { btns[j].click(); } catch (e) {}
                                break;
                            }
                        }
                    })();
                """.trimIndent()
                watchWebViewRef?.evaluateJavascript(js, null)
            }

            LaunchedEffect(activeFullscreenView) {
                detectVideoQualities()
                while (true) {
                    pollVideoState()
                    kotlinx.coroutines.delay(500L)
                }
            }

            LaunchedEffect(showHud, hudInteractionTick, isVideoPaused, showQualityMenu) {
                if (showHud && !isVideoPaused && !showQualityMenu) {
                    kotlinx.coroutines.delay(4_000L)
                    showHud = false
                }
            }

            var seekHint by remember(activeFullscreenView) { mutableStateOf("") }
            var seekHintTick by remember(activeFullscreenView) { mutableIntStateOf(0) }

            LaunchedEffect(seekHintTick) {
                if (seekHintTick > 0) {
                    kotlinx.coroutines.delay(900L)
                    seekHint = ""
                }
            }

            DisposableEffect(activeFullscreenView) {
                onDispose {
                    setSystemBarsHidden(false)
                    activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        FrameLayout(ctx).apply {
                            setBackgroundColor(android.graphics.Color.BLACK)
                            (activeFullscreenView.parent as? ViewGroup)?.removeView(activeFullscreenView)
                            addView(
                                activeFullscreenView,
                                FrameLayout.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            )
                        }
                    }
                )

                // Dedicated touch-intercept layer ABOVE AndroidView so WebView/Plyr never sees dblclick
                // and accidentally exits fullscreen. Splits landscape into 3 equal zones using user settings.
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeFullscreenView) {
                            detectTapGestures(
                                onTap = { offset ->
                                    if (showQualityMenu) {
                                        showQualityMenu = false
                                        hudInteractionTick++
                                        return@detectTapGestures
                                    }
                                    val cfg = PlayerGesturePrefs.load(context)
                                    val third = size.width / 3f
                                    if (offset.x in third..(third * 2f) && !cfg.pauseOnDoubleTap) {
                                        val willPause = !isVideoPaused
                                        isVideoPaused = willPause
                                        runVideoJs("if(v.paused){v.play();}else{v.pause();}")
                                        showHud = true
                                        hudInteractionTick++
                                    } else {
                                        showHud = !showHud
                                        if (showHud) hudInteractionTick++
                                    }
                                },
                                onDoubleTap = { offset ->
                                    val cfg = PlayerGesturePrefs.load(context)
                                    val third = size.width / 3f
                                    when {
                                        offset.x < third -> {
                                            runVideoJs("v.currentTime=Math.max(0,(v.currentTime||0)-${cfg.rewindSeconds})")
                                            seekHint = "-${cfg.rewindSeconds}s"
                                            seekHintTick++
                                        }
                                        offset.x > third * 2f -> {
                                            runVideoJs("var d=isFinite(v.duration)?v.duration:999999;v.currentTime=Math.min(d,(v.currentTime||0)+${cfg.forwardSeconds})")
                                            seekHint = "+${cfg.forwardSeconds}s"
                                            seekHintTick++
                                        }
                                        else -> {
                                            val willPause = !isVideoPaused
                                            isVideoPaused = willPause
                                            runVideoJs("if(v.paused){v.play();}else{v.pause();}")
                                            showHud = true
                                            hudInteractionTick++
                                        }
                                    }
                                }
                            )
                        }
                )

                if (seekHint.isNotBlank()) {
                    val hintAlign = when {
                        seekHint.startsWith("-") -> Alignment.CenterStart
                        seekHint.startsWith("+") -> Alignment.CenterEnd
                        else -> Alignment.Center
                    }
                    Box(
                        modifier = Modifier
                            .align(hintAlign)
                            .padding(horizontal = 42.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0x99000000))
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = seekHint,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                if (showHud) {
                    // Top bar: title + exit fullscreen button
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .background(Color(0x88000000))
                            .displayCutoutPadding()
                            .padding(horizontal = 20.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = codeInput.ifBlank { "全屏播放" },
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color(0x55FFFFFF))
                                .clickable { exitVideoFullscreen() }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.FullscreenExit,
                                contentDescription = "退出全屏",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("退出全屏", color = Color.White, fontSize = 12.sp)
                        }
                    }

                    // Bottom bar: compact play/pause + always-visible progress slider + time readout
                    val safeDuration = durationSec.coerceAtLeast(1f)
                    val shownCurrent = (if (isSeeking) seekValue else currentSec).coerceIn(0f, safeDuration)
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(Color(0x99000000))
                            .navigationBarsPadding()
                            .displayCutoutPadding()
                            .padding(start = 16.dp, end = 20.dp, top = 6.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        IconButton(
                            onClick = { runVideoJs("if(v.paused){v.play();}else{v.pause();}") },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = if (isVideoPaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                                contentDescription = if (isVideoPaused) "播放" else "暫停",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = formatVideoSeconds(shownCurrent),
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Slider(
                            value = shownCurrent,
                            onValueChange = { v ->
                                isSeeking = true
                                seekValue = v
                                hudInteractionTick++
                            },
                            onValueChangeFinished = {
                                val target = seekValue
                                isSeeking = false
                                currentSec = target
                                if (durationSec > 0f) {
                                    runVideoJs("v.currentTime=$target")
                                }
                            },
                            valueRange = 0f..safeDuration,
                            modifier = Modifier.weight(1f),
                            colors = SliderDefaults.colors(
                                thumbColor = ToolBlue,
                                activeTrackColor = ToolBlue,
                                inactiveTrackColor = Color(0x66FFFFFF)
                            )
                        )
                        Text(
                            text = if (durationSec > 0f) formatVideoSeconds(durationSec) else "--:--",
                            color = Color.White,
                            fontSize = 12.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (showQualityMenu || selectedQualityLabel != "自動") ToolBlue else Color(0x44FFFFFF))
                                .clickable {
                                    if (!showQualityMenu) {
                                        detectVideoQualities()
                                    }
                                    showQualityMenu = !showQualityMenu
                                    hudInteractionTick++
                                }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = selectedQualityLabel,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (showQualityMenu) {
                        Column(
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .displayCutoutPadding()
                                .padding(end = 20.dp, bottom = 68.dp)
                                .width(136.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(Color(0xEE18181B))
                                .padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            qualityOptions.forEach { (label, heightVal) ->
                                val isSelected = label == selectedQualityLabel
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (isSelected) Color(0x442F7CF6) else Color.Transparent)
                                        .clickable { applyVideoQuality(label, heightVal) }
                                        .padding(horizontal = 14.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = label,
                                        color = if (isSelected) Color(0xFF90CAF9) else Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                    if (isSelected) {
                                        Text("✓", color = Color(0xFF90CAF9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            if (qualityOptions.size <= 1) {
                                Text(
                                    text = "當前片源僅單一畫質",
                                    color = Color(0x99FFFFFF),
                                    fontSize = 10.sp,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
        }
    }
}

private fun formatVideoSeconds(seconds: Float): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(java.util.Locale.US, "%02d:%02d", m, s)
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
                                settings.allowFileAccess = true
                                settings.allowContentAccess = true
                                settings.javaScriptCanOpenWindowsAutomatically = true
                                settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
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
                        "識演員" -> "選取女優臉部截圖：支援 XSList / Whos.TV / AVScan 專用人臉識別，內置開啟自動帶入已選圖片。"
                        "識影片" -> "選取影片畫面截圖：使用 AVScan / Whos.TV / XSList 專用識別，自動提取頁面番號一鍵入庫。"
                        else -> "選取封面或劇情截圖：已移除 Google/Bing，專注 AVScan / Whos.TV / XSList 三大 AV 識圖站點。"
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

                            if (res.engineLinks.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = "專用 AV 識圖引擎（內置開啟，自動帶入已選圖片）",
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
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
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

    val tabs = listOf("系列", "片商")
    var selectedTab by remember(initialTab) { mutableStateOf(if (initialTab in tabs) initialTab else "片商") }
    var filterText by remember { mutableStateOf("") }
    var activeEntry by remember { mutableStateOf<DirectoryEntry?>(null) }
    var isLoadingMovies by remember { mutableStateOf(false) }
    var entryMovies by remember { mutableStateOf<List<VideoCodeEntity>>(emptyList()) }
    var entryStatus by remember { mutableStateOf("") }

    val mergedStudios = remember(studios) { FeatureToolsFetcher.mergeDirectories(studios, FeatureToolsFetcher.CURATED_STUDIOS) }
    val mergedSeries = remember(series) { FeatureToolsFetcher.mergeDirectories(series, FeatureToolsFetcher.CURATED_SERIES) }

    val currentList = remember(selectedTab, filterText, mergedStudios, mergedSeries) {
        val base = when (selectedTab) {
            "系列" -> mergedSeries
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
                            Text("原站專區（系列 / 片商）", fontWeight = FontWeight.Bold, fontSize = 16.sp)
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
    var gestureConfig by remember { mutableStateOf(PlayerGesturePrefs.load(context)) }
    var rewindText by remember { mutableStateOf(gestureConfig.rewindSeconds.toString()) }
    var forwardText by remember { mutableStateOf(gestureConfig.forwardSeconds.toString()) }

    val updateGesture: (com.example.avcatalog.data.PlayerGestureConfig) -> Unit = { updated ->
        gestureConfig = updated
        PlayerGesturePrefs.save(context, updated)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .heightIn(max = 580.dp),
            shape = RoundedCornerShape(18.dp),
            color = ToolBg,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(ToolBlueSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = null,
                                tint = ToolBlue,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Text(
                            text = "設置",
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = ToolTextPrimary
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "關閉",
                            tint = ToolTextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                // Section 1: Player Gesture Settings Card
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "播放器手勢設置",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ToolTextSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ToolSurface,
                        border = BorderStroke(0.5.dp, ToolBorder)
                    ) {
                        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                            // Row 1: Rewind seconds
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("雙擊左側後退", fontSize = 13.sp, color = ToolTextPrimary)
                                CompactSecondsInput(
                                    value = rewindText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        rewindText = digits
                                        val sec = digits.toIntOrNull()?.coerceIn(1, 300)
                                        if (sec != null) {
                                            updateGesture(gestureConfig.copy(rewindSeconds = sec))
                                        }
                                    }
                                )
                            }

                            HorizontalDivider(color = ToolBorder, thickness = 0.5.dp)

                            // Row 2: Forward seconds
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("雙擊右側前進", fontSize = 13.sp, color = ToolTextPrimary)
                                CompactSecondsInput(
                                    value = forwardText,
                                    onValueChange = { raw ->
                                        val digits = raw.filter { it.isDigit() }.take(3)
                                        forwardText = digits
                                        val sec = digits.toIntOrNull()?.coerceIn(1, 300)
                                        if (sec != null) {
                                            updateGesture(gestureConfig.copy(forwardSeconds = sec))
                                        }
                                    }
                                )
                            }

                            HorizontalDivider(color = ToolBorder, thickness = 0.5.dp)

                            // Row 3: Center tap pause mode (compact segmented toggle)
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("中間區域暫停", fontSize = 13.sp, color = ToolTextPrimary)
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ToolBg)
                                        .border(0.5.dp, ToolBorder, RoundedCornerShape(8.dp))
                                        .padding(2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    listOf(false to "單擊", true to "雙擊").forEach { (isDouble, label) ->
                                        val selected = gestureConfig.pauseOnDoubleTap == isDouble
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(if (selected) ToolBlue else Color.Transparent)
                                                .clickable {
                                                    updateGesture(gestureConfig.copy(pauseOnDoubleTap = isDouble))
                                                }
                                                .padding(horizontal = 12.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                                color = if (selected) Color.White else ToolTextSecondary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "本地與在線全屏播放器即時生效",
                        fontSize = 11.sp,
                        color = ToolTextSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }

                // Section 2: Sync & Backup Card
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "在線庫同步與備份",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ToolTextSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = ToolSurface,
                        border = BorderStroke(0.5.dp, ToolBorder)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.4f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(ToolBlue)
                                        .clickable { onSyncOnline(statsUrl) }
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "同步在線庫",
                                        color = Color.White,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(ToolBg)
                                        .border(0.5.dp, ToolBorder, RoundedCornerShape(9.dp))
                                        .clickable(onClick = onImportJson)
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("匯入", color = ToolTextPrimary, fontSize = 13.sp)
                                }
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(ToolBg)
                                        .border(0.5.dp, ToolBorder, RoundedCornerShape(9.dp))
                                        .clickable(onClick = onExportJson)
                                        .padding(vertical = 9.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("匯出", color = ToolTextPrimary, fontSize = 13.sp)
                                }
                            }
                            if (lastSyncedAt.isNotBlank()) {
                                Text("上次同步：$lastSyncedAt", fontSize = 11.sp, color = ToolTextSecondary)
                            }
                            if (statusMessage.isNotBlank()) {
                                Text(statusMessage, fontSize = 11.sp, color = ToolBlue)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactSecondsInput(
    value: String,
    onValueChange: (String) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(54.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(7.dp))
                .background(ToolBg)
                .border(0.8.dp, ToolBorder, RoundedCornerShape(7.dp))
                .padding(horizontal = 6.dp),
            contentAlignment = Alignment.Center
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                cursorBrush = SolidColor(ToolBlue),
                textStyle = TextStyle(
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = ToolTextPrimary,
                    textAlign = TextAlign.Center
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
        Text("秒", fontSize = 13.sp, color = ToolTextSecondary)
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
