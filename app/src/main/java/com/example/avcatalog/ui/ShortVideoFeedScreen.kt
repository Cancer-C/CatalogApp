package com.example.avcatalog.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.VerticalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import java.util.Locale
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.avcatalog.data.ShortComment
import com.example.avcatalog.data.ShortFeedSocialStore
import com.example.avcatalog.data.ShortScaleMode
import com.example.avcatalog.data.ShortVideoDownloader
import com.example.avcatalog.data.ShortVideoFetcher
import com.example.avcatalog.data.ShortVideoItem
import com.example.avcatalog.data.ShortVideoPrefs
import com.example.avcatalog.data.UserCollectionStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SHORT_SPEED_OPTIONS = listOf(0.75f, 1.0f, 1.5f, 2.0f, 3.0f)

private fun formatShortSpeed(speed: Float): String = when (speed) {
    0.75f -> "0.75x"
    1.0f -> "1x"
    1.5f -> "1.5x"
    2.0f -> "2x"
    3.0f -> "3x"
    else -> "${speed}x"
}

private fun formatShortTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val min = totalSec / 60L
    val sec = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", min, sec)
}

@Composable
fun ShortVideoFeedScreen(
    initialTargetVideo: ShortVideoItem? = null,
    targetNonce: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var allVideos by remember {
        val cached = ShortVideoFetcher.orderUnseenFirst(context, ShortVideoFetcher.loadCached(context))
        val initList = if (initialTargetVideo != null) {
            listOf(initialTargetVideo) + cached.filterNot { it.id == initialTargetVideo.id }
        } else {
            cached
        }
        mutableStateOf(initList)
    }
    var nextPage by remember { mutableIntStateOf((2..9).random()) }
    var isLoading by remember { mutableStateOf(allVideos.isEmpty()) }
    var isLoadingMore by remember { mutableStateOf(false) }

    LaunchedEffect(targetNonce, initialTargetVideo?.id) {
        if (targetNonce > 0 && initialTargetVideo != null) {
            allVideos = listOf(initialTargetVideo) + allVideos.filterNot { it.id == initialTargetVideo.id }
        }
    }

    var likedIds by remember { mutableStateOf(ShortFeedSocialStore.getLikes(context)) }
    var favoredIds by remember { mutableStateOf(ShortFeedSocialStore.getFavorites(context)) }
    var commentTarget by remember { mutableStateOf<ShortVideoItem?>(null) }
    var commentVersion by remember { mutableIntStateOf(0) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var scaleMode by remember { mutableStateOf(ShortVideoPrefs.loadScaleMode(context)) }
    var isClearScreen by remember { mutableStateOf(false) }
    var menuTarget by remember { mutableStateOf<Pair<ShortVideoItem, String>?>(null) }

    var downloadDirLabel by remember { mutableStateOf(ShortVideoPrefs.loadDownloadDirLabel(context)) }
    var hasCustomDir by remember { mutableStateOf(ShortVideoPrefs.loadDownloadTreeUri(context) != null) }
    var isDownloading by remember { mutableStateOf(false) }
    var downloadProgress by remember { mutableIntStateOf(0) }
    var downloadBannerText by remember { mutableStateOf("") }

    val dirPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { treeUri: Uri? ->
        if (treeUri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            ShortVideoPrefs.saveDownloadTreeUri(context, treeUri)
            downloadDirLabel = ShortVideoPrefs.loadDownloadDirLabel(context)
            hasCustomDir = true
            downloadBannerText = "下載目錄已設為：$downloadDirLabel"
        }
    }

    LaunchedEffect(downloadBannerText, isDownloading) {
        if (!isDownloading && downloadBannerText.isNotBlank()) {
            delay(3200L)
            downloadBannerText = ""
        }
    }

    val startDownload: (ShortVideoItem, String) -> Unit = { video, url ->
        if (!isDownloading) {
            scope.launch {
                isDownloading = true
                downloadProgress = 0
                downloadBannerText = "正在下載視頻..."
                val result = ShortVideoDownloader.downloadVideo(
                    context = context,
                    item = video,
                    streamUrl = url,
                    onProgress = { pct -> downloadProgress = pct }
                )
                isDownloading = false
                downloadBannerText = result.message
            }
        }
    }

    val refreshFeed: () -> Unit = {
        scope.launch {
            isLoading = true
            val fetched = ShortVideoFetcher.fetchInitialBatch(context, pages = 2)
            if (fetched.isNotEmpty()) {
                allVideos = fetched
                nextPage = (2..10).random()
            }
            isLoading = false
        }
    }

    val loadMore: () -> Unit = {
        if (!isLoadingMore && !isLoading) {
            scope.launch {
                isLoadingMore = true
                val more = ShortVideoFetcher.fetchPage(context, nextPage)
                nextPage = if (nextPage >= 12) 1 else nextPage + 1
                if (more.isNotEmpty()) {
                    val existingIds = allVideos.map { it.id }.toSet()
                    val fresh = more.filterNot { it.id in existingIds }
                    if (fresh.isNotEmpty()) {
                        allVideos = allVideos + fresh
                    }
                }
                isLoadingMore = false
            }
        }
    }

    // Always pull a fresh rotating-page batch on every launch so the feed never feels stuck
    LaunchedEffect(Unit) {
        if (allVideos.isEmpty()) {
            refreshFeed()
        } else {
            val fetched = ShortVideoFetcher.fetchInitialBatch(context, pages = 2)
            if (fetched.isNotEmpty()) {
                val existingIds = allVideos.map { it.id }.toSet()
                val brandNew = fetched.filterNot { it.id in existingIds }
                if (brandNew.isNotEmpty()) {
                    // Keep currently visible item undisturbed; append fresh unseen videos right behind it
                    allVideos = listOf(allVideos.first()) + brandNew + allVideos.drop(1)
                }
            }
        }
    }

    val displayVideos = allVideos

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        when {
            isLoading && displayVideos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text("正在載入短視頻流...", color = Color(0xCCFFFFFF), fontSize = 13.sp)
                    }
                }
            }

            displayVideos.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            text = "暫無短視頻內容",
                            color = Color(0xCCFFFFFF),
                            fontSize = 14.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF2F7CF6))
                                .clickable { refreshFeed() }
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                        ) {
                            Text("刷新載入", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { displayVideos.size })

                LaunchedEffect(targetNonce) {
                    if (targetNonce > 0 && displayVideos.isNotEmpty()) {
                        pagerState.scrollToPage(0)
                    }
                }

                // Mark swiped videos as seen & auto-load more when near the end
                LaunchedEffect(pagerState.currentPage, displayVideos.size) {
                    displayVideos.getOrNull(pagerState.currentPage)?.let { current ->
                        ShortVideoFetcher.markSeen(context, current.id)
                    }
                    if (displayVideos.isNotEmpty() && pagerState.currentPage >= displayVideos.size - 3) {
                        loadMore()
                    }
                }

                VerticalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize(),
                    beyondViewportPageCount = 1
                ) { page ->
                    val item = displayVideos[page]
                    val isActive = pagerState.currentPage == page && commentTarget == null
                    val isLiked = item.id in likedIds
                    val isFav = item.id in favoredIds
                    val localCommentCount = remember(item.id, commentVersion) {
                        ShortFeedSocialStore.getComments(context, item.id).size
                    }

                    ShortVideoPage(
                        item = item,
                        isActive = isActive,
                        isLiked = isLiked,
                        isFav = isFav,
                        localCommentCount = localCommentCount,
                        playbackSpeed = playbackSpeed,
                        scaleMode = scaleMode,
                        isClearScreen = isClearScreen,
                        onSetClearScreen = { isClearScreen = it },
                        onOpenMenu = { activeUrl -> menuTarget = item to activeUrl },
                        onToggleLike = {
                            val nowLiked = ShortFeedSocialStore.toggleLike(context, item.id)
                            if (nowLiked) {
                                UserCollectionStore.saveLikedShort(context, item)
                            } else {
                                UserCollectionStore.removeLikedShort(context, item.id)
                            }
                            likedIds = ShortFeedSocialStore.getLikes(context)
                        },
                        onDoubleTapLike = {
                            if (item.id !in likedIds) {
                                ShortFeedSocialStore.toggleLike(context, item.id)
                                UserCollectionStore.saveLikedShort(context, item)
                                likedIds = ShortFeedSocialStore.getLikes(context)
                            }
                        },
                        onToggleFavorite = {
                            val nowFav = ShortFeedSocialStore.toggleFavorite(context, item.id)
                            if (nowFav) {
                                UserCollectionStore.saveFavoriteShort(context, item)
                            } else {
                                UserCollectionStore.removeFavoriteShort(context, item.id)
                            }
                            favoredIds = ShortFeedSocialStore.getFavorites(context)
                        },
                        onOpenComments = { commentTarget = item }
                    )
                }
            }
        }

        // Non-blocking floating download progress / status banner
        AnimatedVisibility(
            visible = isDownloading || downloadBannerText.isNotBlank(),
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 18.dp, end = 18.dp)
        ) {
            Column(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xDD1A1B1E))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (isDownloading) "下載中 ${downloadProgress}%..." else downloadBannerText,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (isDownloading) {
                    LinearProgressIndicator(
                        progress = { (downloadProgress / 100f).coerceIn(0f, 1f) },
                        color = Color(0xFF2F7CF6),
                        trackColor = Color(0x33FFFFFF),
                        modifier = Modifier
                            .fillMaxWidth(0.7f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(2.dp))
                    )
                }
            }
        }

        // Long-press action menu (Speed / Adaptive Scale / Clear Screen / Download + Folder Picker)
        menuTarget?.let { (video, streamUrl) ->
            ShortActionMenuOverlay(
                currentSpeed = playbackSpeed,
                currentScaleMode = scaleMode,
                isClearScreen = isClearScreen,
                downloadDirLabel = downloadDirLabel,
                hasCustomDir = hasCustomDir,
                isDownloading = isDownloading,
                onSelectSpeed = { speed ->
                    playbackSpeed = speed
                    menuTarget = null
                },
                onSelectScaleMode = { mode ->
                    scaleMode = mode
                    ShortVideoPrefs.saveScaleMode(context, mode)
                    menuTarget = null
                },
                onToggleClearScreen = {
                    isClearScreen = !isClearScreen
                    menuTarget = null
                },
                onDownloadVideo = {
                    menuTarget = null
                    startDownload(video, streamUrl)
                },
                onPickDownloadDir = {
                    dirPickerLauncher.launch(null)
                },
                onResetDownloadDir = {
                    ShortVideoPrefs.saveDownloadTreeUri(context, null)
                    downloadDirLabel = ShortVideoPrefs.loadDownloadDirLabel(context)
                    hasCustomDir = false
                },
                onDismiss = { menuTarget = null }
            )
        }

        // In-window local comments sheet (never clips input behind system nav bar or Dialog window!)
        commentTarget?.let { target ->
            ShortCommentsDialog(
                video = target,
                onCommentAdded = { commentVersion++ },
                onDismiss = { commentTarget = null }
            )
        }
    }
}

@Composable
private fun ShortActionMenuOverlay(
    currentSpeed: Float,
    currentScaleMode: ShortScaleMode,
    isClearScreen: Boolean,
    downloadDirLabel: String,
    hasCustomDir: Boolean,
    isDownloading: Boolean,
    onSelectSpeed: (Float) -> Unit,
    onSelectScaleMode: (ShortScaleMode) -> Unit,
    onToggleClearScreen: () -> Unit,
    onDownloadVideo: () -> Unit,
    onPickDownloadDir: () -> Unit,
    onResetDownloadDir: () -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = Color(0xF51A1B1E)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "播放設置",
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = Color(0xAAFFFFFF))
                    }
                }

                // Speed row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("倍速播放", color = Color(0xAAFFFFFF), fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SHORT_SPEED_OPTIONS.forEach { spd ->
                            val selected = spd == currentSpeed
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFF2F7CF6) else Color(0xFF2C2E33))
                                    .clickable { onSelectSpeed(spd) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = formatShortSpeed(spd),
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Adaptive scale / stretch row
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("畫面拉伸", color = Color(0xAAFFFFFF), fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShortScaleMode.entries.forEach { mode ->
                            val selected = mode == currentScaleMode
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (selected) Color(0xFF2F7CF6) else Color(0xFF2C2E33))
                                    .clickable { onSelectScaleMode(mode) }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = mode.label,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Quick actions: Clear Screen + Download Video
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isClearScreen) Color(0xFF2F7CF6) else Color(0xFF2C2E33))
                            .clickable { onToggleClearScreen() }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isClearScreen) Icons.Default.Visibility else Icons.Default.VisibilityOff,
                            contentDescription = "清屏模式",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isClearScreen) "退出清屏" else "清屏模式",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(if (isDownloading) Color(0xFF3A3D45) else Color(0xFF1F9D55))
                            .clickable(enabled = !isDownloading) { onDownloadVideo() }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "下載視頻",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isDownloading) "下載中..." else "下載視頻",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                // Custom download directory row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF25272C))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        tint = Color(0xFFFFD54F),
                        modifier = Modifier.size(18.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text("保存目錄", color = Color(0x99FFFFFF), fontSize = 10.sp)
                        Text(
                            text = downloadDirLabel,
                            color = Color.White,
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasCustomDir) {
                        Text(
                            text = "默認",
                            color = Color(0xAAFFFFFF),
                            fontSize = 11.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFF3A3D45))
                                .clickable { onResetDownloadDir() }
                                .padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Text(
                        text = "選擇目錄",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF2F7CF6))
                            .clickable { onPickDownloadDir() }
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
private fun ShortVideoPage(
    item: ShortVideoItem,
    isActive: Boolean,
    isLiked: Boolean,
    isFav: Boolean,
    localCommentCount: Int,
    playbackSpeed: Float,
    scaleMode: ShortScaleMode,
    isClearScreen: Boolean,
    onSetClearScreen: (Boolean) -> Unit,
    onOpenMenu: (String) -> Unit,
    onToggleLike: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenComments: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    var useBackupLine by remember(item.id) { mutableStateOf(false) }
    val activeUrl = if (useBackupLine && item.backupStreamUrl.isNotBlank()) item.backupStreamUrl else item.streamUrl

    var isPausedByUser by remember(item.id) { mutableStateOf(false) }
    var isBuffering by remember(item.id) { mutableStateOf(true) }
    var videoWidth by remember(item.id) { mutableIntStateOf(0) }
    var videoHeight by remember(item.id) { mutableIntStateOf(0) }
    var progress by remember(item.id) { mutableFloatStateOf(0f) }
    var durationMs by remember(item.id) { mutableLongStateOf(0L) }
    var currentPosMs by remember(item.id) { mutableLongStateOf(0L) }
    var isDraggingProgress by remember(item.id) { mutableStateOf(false) }
    var dragProgress by remember(item.id) { mutableFloatStateOf(0f) }
    var trackWidthPx by remember(item.id) { mutableIntStateOf(1) }
    var heartBurstTick by remember { mutableIntStateOf(0) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var playError by remember(item.id) { mutableStateOf(false) }

    val resolvedResizeMode = when (scaleMode) {
        ShortScaleMode.ADAPTIVE -> {
            if (videoWidth > 0 && videoHeight > 0 && videoWidth > videoHeight * 1.15f) {
                AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
            } else {
                AspectRatioFrameLayout.RESIZE_MODE_ZOOM
            }
        }
        ShortScaleMode.ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
        ShortScaleMode.FILL -> AspectRatioFrameLayout.RESIZE_MODE_FILL
        ShortScaleMode.FIT -> AspectRatioFrameLayout.RESIZE_MODE_FIT
    }

    val player = remember(activeUrl) {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .build()
            .apply {
                volume = 1.0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(MediaItem.fromUri(Uri.parse(activeUrl)))
                prepare()
            }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    playError = false
                    if (player.duration > 0L) durationMs = player.duration
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    videoWidth = videoSize.width
                    videoHeight = videoSize.height
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                if (!useBackupLine && item.backupStreamUrl.isNotBlank()) {
                    useBackupLine = true
                } else {
                    playError = true
                    isBuffering = false
                }
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(player, isActive, isPausedByUser) {
        player.volume = if (isActive) 1.0f else 0.0f
        player.playWhenReady = isActive && !isPausedByUser
        if (isActive && !isPausedByUser) player.play() else player.pause()
    }

    LaunchedEffect(player, playbackSpeed) {
        player.playbackParameters = PlaybackParameters(playbackSpeed)
    }

    LaunchedEffect(player, isActive) {
        while (isActive) {
            val dur = player.duration
            val pos = player.currentPosition
            if (dur > 0L) {
                durationMs = dur
                if (!isDraggingProgress && pos >= 0L) {
                    currentPosMs = pos
                    progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
                }
            }
            delay(200L)
        }
    }

    LaunchedEffect(heartBurstTick) {
        if (heartBurstTick > 0) {
            showHeartBurst = true
            delay(650L)
            showHeartBurst = false
        }
    }

    val heartScale by animateFloatAsState(
        targetValue = if (showHeartBurst) 1.15f else 0.7f,
        label = "heartBurst"
    )

    val displayedFraction = if (isDraggingProgress) dragProgress else progress
    val displayedPosMs = if (isDraggingProgress && durationMs > 0L) {
        (dragProgress * durationMs).toLong().coerceIn(0L, durationMs)
    } else {
        currentPosMs
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    useController = false
                    resizeMode = resolvedResizeMode
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    this.player = player
                }
            },
            update = { pv ->
                if (pv.player !== player) pv.player = player
                if (pv.resizeMode != resolvedResizeMode) pv.resizeMode = resolvedResizeMode
            }
        )

        // Tap pause / Double-tap Like / Long-press Menu / Swipe-left Clear Screen gesture layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id, activeUrl) {
                    detectTapGestures(
                        onTap = { isPausedByUser = !isPausedByUser },
                        onDoubleTap = {
                            onDoubleTapLike()
                            heartBurstTick++
                        },
                        onLongPress = { onOpenMenu(activeUrl) }
                    )
                }
                .pointerInput(item.id) {
                    var dragX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { dragX = 0f },
                        onHorizontalDrag = { _, dragAmount ->
                            dragX += dragAmount
                        },
                        onDragEnd = {
                            if (dragX < -70f) {
                                onSetClearScreen(true)
                            } else if (dragX > 70f) {
                                onSetClearScreen(false)
                            }
                        }
                    )
                }
        )

        if (isBuffering && !playError) {
            CircularProgressIndicator(
                color = Color.White.copy(alpha = 0.8f),
                strokeWidth = 2.5.dp,
                modifier = Modifier.align(Alignment.Center).size(32.dp)
            )
        }

        if (playError) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("視頻加載失敗，上滑觀看下一條", color = Color(0xCCFFFFFF), fontSize = 13.sp)
            }
        }

        // Subtle pause icon overlay when paused (NO Chinese text)
        AnimatedVisibility(
            visible = isPausedByUser && !isBuffering,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(Color(0x66000000)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(40.dp))
            }
        }

        // Double-tap heart burst animation
        AnimatedVisibility(
            visible = showHeartBurst,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.Center)
        ) {
            Icon(
                Icons.Default.Favorite,
                contentDescription = null,
                tint = Color(0xFFFF3B5C),
                modifier = Modifier.size(92.dp).scale(heartScale)
            )
        }

        // Bottom gradient scrim for readability (hidden in Clear Screen mode)
        AnimatedVisibility(
            visible = !isClearScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(225.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color(0xCC000000))
                        )
                    )
            )
        }

        // Floating scrub time preview while dragging progress bar
        AnimatedVisibility(
            visible = isDraggingProgress && durationMs > 0L,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 110.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xCC000000))
                    .padding(horizontal = 16.dp, vertical = 7.dp)
            ) {
                Text(
                    text = "${formatShortTime(displayedPosMs)} / ${formatShortTime(durationMs)}",
                    color = Color.White,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Right-side Douyin action rail (hidden in Clear Screen mode)
        AnimatedVisibility(
            visible = !isClearScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 52.dp)
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Like
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onToggleLike() }
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = "點贊",
                        tint = if (isLiked) Color(0xFFFF3B5C) else Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isLiked) "已讚" else item.likeText,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Comment
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onOpenComments() }
                ) {
                    Icon(
                        imageVector = Icons.Default.ChatBubble,
                        contentDescription = "評論",
                        tint = Color.White,
                        modifier = Modifier.size(31.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    val cmtLabel = if (localCommentCount > 0) "$localCommentCount" else item.commentText
                    Text(text = cmtLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                }

                // Favorite
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onToggleFavorite() }
                ) {
                    Icon(
                        imageVector = if (isFav) Icons.Default.Bookmark else Icons.Outlined.BookmarkBorder,
                        contentDescription = "收藏",
                        tint = if (isFav) Color(0xFFFFC107) else Color.White,
                        modifier = Modifier.size(33.dp)
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = if (isFav) "已收藏" else item.favoriteText,
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                // Optional line switch
                if (item.backupStreamUrl.isNotBlank()) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { useBackupLine = !useBackupLine }
                    ) {
                        Icon(
                            imageVector = Icons.Default.SwapHoriz,
                            contentDescription = "線路",
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                        Text(
                            text = if (useBackupLine) "線路2" else "線路1",
                            color = Color.White,
                            fontSize = 10.sp
                        )
                    }
                }
            }
        }

        // Bottom-left caption & tags (hidden in Clear Screen mode)
        AnimatedVisibility(
            visible = !isClearScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 14.dp, bottom = 42.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF2F7CF6))
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Text(item.category, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                    if (playbackSpeed != 1.0f) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(0xAA000000))
                                .clickable { onOpenMenu(activeUrl) }
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = formatShortSpeed(playbackSpeed),
                                color = Color(0xFFFFD54F),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    if (item.durationText.isNotBlank()) {
                        Text(item.durationText, color = Color(0xDDFFFFFF), fontSize = 11.sp)
                    }
                }

                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (item.tags.isNotEmpty()) {
                    Text(
                        text = item.tags.joinToString("  ") { "#$it" },
                        color = Color(0xCCFFFFFF),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // Subtle floating exit chip in Clear Screen mode (also exits via swipe right or long-press menu)
        AnimatedVisibility(
            visible = isClearScreen,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 42.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0x66000000))
                    .clickable { onSetClearScreen(false) }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text("退出清屏", color = Color(0xDDFFFFFF), fontSize = 11.sp)
            }
        }

        // Fixed draggable bottom progress bar (tap or drag to seek)
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formatShortTime(displayedPosMs),
                color = Color(0xDDFFFFFF),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )

            val thumbDiameter = if (isDraggingProgress) 14.dp else 10.dp
            val trackHeight = if (isDraggingProgress) 5.dp else 3.dp
            val thumbRadiusPx = with(density) { (thumbDiameter / 2).roundToPx() }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(28.dp)
                    .onSizeChanged { trackWidthPx = it.width.coerceAtLeast(1) }
                    .pointerInput(item.id, durationMs) {
                        detectTapGestures { offset ->
                            if (durationMs > 0L) {
                                val frac = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                                val targetMs = (frac * durationMs).toLong().coerceIn(0L, durationMs)
                                player.seekTo(targetMs)
                                currentPosMs = targetMs
                                progress = frac
                            }
                        }
                    }
                    .pointerInput(item.id, durationMs) {
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDraggingProgress = true
                                dragProgress = (offset.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                dragProgress = (change.position.x / trackWidthPx.toFloat()).coerceIn(0f, 1f)
                            },
                            onDragEnd = {
                                val targetFrac = dragProgress
                                isDraggingProgress = false
                                if (durationMs > 0L) {
                                    val targetMs = (targetFrac * durationMs).toLong().coerceIn(0L, durationMs)
                                    player.seekTo(targetMs)
                                    currentPosMs = targetMs
                                    progress = targetFrac
                                }
                            },
                            onDragCancel = {
                                isDraggingProgress = false
                            }
                        )
                    },
                contentAlignment = Alignment.CenterStart
            ) {
                // Background track
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(trackHeight)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0x4DFFFFFF))
                )
                // Active filled track
                Box(
                    modifier = Modifier
                        .fillMaxWidth(displayedFraction.coerceIn(0f, 1f))
                        .height(trackHeight)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White)
                )
                // Draggable circular thumb
                val thumbX = ((displayedFraction.coerceIn(0f, 1f) * trackWidthPx).toInt() - thumbRadiusPx)
                    .coerceIn(0, (trackWidthPx - thumbRadiusPx * 2).coerceAtLeast(0))
                Box(
                    modifier = Modifier
                        .offset { IntOffset(thumbX, 0) }
                        .size(thumbDiameter)
                        .clip(CircleShape)
                        .background(Color.White)
                )
            }

            Text(
                text = if (durationMs > 0L) formatShortTime(durationMs) else item.durationText.ifBlank { "00:00" },
                color = Color(0xBBFFFFFF),
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun ShortCommentsDialog(
    video: ShortVideoItem,
    onCommentAdded: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var comments by remember(video.id) { mutableStateOf(ShortFeedSocialStore.getComments(context, video.id)) }
    var draft by remember { mutableStateOf("") }

    BackHandler(onBack = onDismiss)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x66000000))
            .clickable(onClick = onDismiss)
            .imePadding(),
        contentAlignment = Alignment.BottomCenter
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.60f)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
            color = Color(0xFFFFFFFF)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "評論 (${comments.size})",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF222222)
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = Color(0xFF6B7280))
                    }
                }
                HorizontalDivider(color = Color(0xFFEAECEF), thickness = 0.5.dp)

                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (comments.isEmpty()) {
                        item {
                            Text(
                                text = "暫無本地評論，來搶沙發吧～",
                                fontSize = 13.sp,
                                color = Color(0xFF8C939D)
                            )
                        }
                    } else {
                        items(comments, key = { it.id }) { cmt: ShortComment ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(Color(0xFFF5F6F8))
                                    .padding(10.dp)
                            ) {
                                Text(cmt.text, fontSize = 13.sp, color = Color(0xFF222222))
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(cmt.createdAt, fontSize = 10.sp, color = Color(0xFF8C939D))
                            }
                        }
                    }
                }

                HorizontalDivider(color = Color(0xFFEAECEF), thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.White)
                        .padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("寫下評論...", fontSize = 13.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(22.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color(0xFF2F7CF6),
                            unfocusedBorderColor = Color(0xFFD5D9E0),
                            focusedContainerColor = Color(0xFFF7F8FA),
                            unfocusedContainerColor = Color(0xFFF7F8FA)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    )
                    IconButton(
                        onClick = {
                            if (draft.isNotBlank()) {
                                comments = ShortFeedSocialStore.addComment(context, video.id, draft)
                                draft = ""
                                onCommentAdded()
                            }
                        },
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(if (draft.isNotBlank()) Color(0xFF2F7CF6) else Color(0xFFD5D9E0))
                    ) {
                        Icon(
                            Icons.Default.Send,
                            contentDescription = "發送",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}
