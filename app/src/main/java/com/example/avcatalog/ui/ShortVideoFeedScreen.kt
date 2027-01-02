package com.example.avcatalog.ui

import android.net.Uri
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.SwapHoriz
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.example.avcatalog.data.ShortComment
import com.example.avcatalog.data.ShortFeedSocialStore
import com.example.avcatalog.data.ShortVideoFetcher
import com.example.avcatalog.data.ShortVideoItem
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ShortVideoFeedScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedCategory by remember { mutableStateOf("首頁") }
    var allVideos by remember { mutableStateOf(ShortVideoFetcher.loadCached(context)) }
    var nextPage by remember { mutableIntStateOf(4) }
    var isLoading by remember { mutableStateOf(allVideos.isEmpty()) }
    var isLoadingMore by remember { mutableStateOf(false) }

    var likedIds by remember { mutableStateOf(ShortFeedSocialStore.getLikes(context)) }
    var favoredIds by remember { mutableStateOf(ShortFeedSocialStore.getFavorites(context)) }
    var commentTarget by remember { mutableStateOf<ShortVideoItem?>(null) }
    var commentVersion by remember { mutableIntStateOf(0) }

    val refreshFeed: () -> Unit = {
        scope.launch {
            isLoading = true
            val fetched = ShortVideoFetcher.fetchInitialBatch(context, pages = 4)
            if (fetched.isNotEmpty()) {
                allVideos = fetched
                nextPage = 5
            }
            isLoading = false
        }
    }

    val loadMore: () -> Unit = {
        if (!isLoadingMore && !isLoading) {
            scope.launch {
                isLoadingMore = true
                val more = ShortVideoFetcher.fetchPage(context, nextPage)
                nextPage++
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

    LaunchedEffect(Unit) {
        if (allVideos.size < 12) {
            refreshFeed()
        }
    }

    val displayVideos = remember(allVideos, selectedCategory) {
        if (selectedCategory == "首頁") {
            allVideos
        } else {
            val matched = allVideos.filter { it.category == selectedCategory }
            matched
        }
    }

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
                            text = if (selectedCategory == "首頁") "暫無短視頻內容" else "「$selectedCategory」暫無更多視頻，點刷新載入更多",
                            color = Color(0xCCFFFFFF),
                            fontSize = 14.sp
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .background(Color(0xFF2F7CF6))
                                .clickable {
                                    if (selectedCategory == "首頁") refreshFeed() else loadMore()
                                }
                                .padding(horizontal = 20.dp, vertical = 8.dp)
                        ) {
                            Text("刷新載入", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            else -> {
                val pagerState = rememberPagerState(pageCount = { displayVideos.size })

                LaunchedEffect(selectedCategory) {
                    pagerState.scrollToPage(0)
                }

                // Auto-load more videos when near the end
                LaunchedEffect(pagerState.currentPage, displayVideos.size) {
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
                    val isActive = pagerState.currentPage == page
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
                        onToggleLike = {
                            ShortFeedSocialStore.toggleLike(context, item.id)
                            likedIds = ShortFeedSocialStore.getLikes(context)
                        },
                        onDoubleTapLike = {
                            if (item.id !in likedIds) {
                                ShortFeedSocialStore.toggleLike(context, item.id)
                                likedIds = ShortFeedSocialStore.getLikes(context)
                            }
                        },
                        onToggleFavorite = {
                            ShortFeedSocialStore.toggleFavorite(context, item.id)
                            favoredIds = ShortFeedSocialStore.getFavorites(context)
                        },
                        onOpenComments = { commentTarget = item }
                    )
                }
            }
        }

        // Top translucent category bar: 首頁 | 日本 | 韓國 | 歐美 | 國產
        Row(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color(0xAA000000), Color.Transparent)
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.width(34.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ShortVideoFetcher.CATEGORIES.forEach { cat ->
                    val selected = cat == selectedCategory
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable { selectedCategory = cat }
                    ) {
                        Text(
                            text = cat,
                            color = if (selected) Color.White else Color(0xBBFFFFFF),
                            fontSize = if (selected) 16.sp else 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(
                            modifier = Modifier
                                .width(if (selected) 20.dp else 0.dp)
                                .height(2.5.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(if (selected) Color.White else Color.Transparent)
                        )
                    }
                }
            }
            IconButton(
                onClick = refreshFeed,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    Icons.Default.Refresh,
                    contentDescription = "刷新",
                    tint = Color.White,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }

    // Local comments bottom sheet dialog
    commentTarget?.let { target ->
        ShortCommentsDialog(
            video = target,
            onCommentAdded = { commentVersion++ },
            onDismiss = { commentTarget = null }
        )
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
    onToggleLike: () -> Unit,
    onDoubleTapLike: () -> Unit,
    onToggleFavorite: () -> Unit,
    onOpenComments: () -> Unit
) {
    val context = LocalContext.current
    var useBackupLine by remember(item.id) { mutableStateOf(false) }
    val activeUrl = if (useBackupLine && item.backupStreamUrl.isNotBlank()) item.backupStreamUrl else item.streamUrl

    var isPausedByUser by remember(item.id) { mutableStateOf(false) }
    var isBuffering by remember(item.id) { mutableStateOf(true) }
    var isTempBoost by remember(item.id) { mutableStateOf(false) }
    var progress by remember(item.id) { mutableFloatStateOf(0f) }
    var heartBurstTick by remember { mutableIntStateOf(0) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var playError by remember(item.id) { mutableStateOf(false) }

    val player = remember(activeUrl) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setMediaItem(MediaItem.fromUri(Uri.parse(activeUrl)))
            prepare()
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) playError = false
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
        player.playWhenReady = isActive && !isPausedByUser
        if (isActive && !isPausedByUser) player.play() else player.pause()
    }

    LaunchedEffect(player, isTempBoost) {
        player.playbackParameters = PlaybackParameters(if (isTempBoost) 2.0f else 1.0f)
    }

    LaunchedEffect(player, isActive) {
        while (isActive) {
            val dur = player.duration
            val pos = player.currentPosition
            if (dur > 0L && pos >= 0L) {
                progress = (pos.toFloat() / dur.toFloat()).coerceIn(0f, 1f)
            }
            delay(350L)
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

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                PlayerView(ctx).apply {
                    useController = false
                    resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                    setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                    this.player = player
                }
            },
            update = { pv ->
                if (pv.player !== player) pv.player = player
            }
        )

        // Tap / Double-tap Like / Long-press 2.0x gesture layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(item.id) {
                    detectTapGestures(
                        onTap = { isPausedByUser = !isPausedByUser },
                        onDoubleTap = {
                            onDoubleTapLike()
                            heartBurstTick++
                        },
                        onLongPress = { isTempBoost = true },
                        onPress = {
                            tryAwaitRelease()
                            if (isTempBoost) isTempBoost = false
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

        // 2.0x boost badge
        AnimatedVisibility(
            visible = isTempBoost,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 74.dp)
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xAA000000))
                    .padding(horizontal = 12.dp, vertical = 4.dp)
            ) {
                Text("2.0x", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        // Bottom gradient scrim for readability
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(210.dp)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color(0xBB000000))
                    )
                )
        )

        // Right-side Douyin action rail (Like / Comment / Favorite / Switch Line)
        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 12.dp, bottom = 36.dp),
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

        // Bottom-left caption & tags
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth(0.78f)
                .padding(start = 14.dp, bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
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

        // Ultra-slim bottom playback progress bar
        LinearProgressIndicator(
            progress = { progress },
            color = Color.White,
            trackColor = Color(0x33FFFFFF),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(2.dp)
        )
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

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.6f),
                shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
                color = Color(0xFFFFFFFF)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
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
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            placeholder = { Text("寫下評論...", fontSize = 13.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(20.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = Color(0xFF2F7CF6),
                                unfocusedBorderColor = Color(0xFFE5E7EB)
                            ),
                            modifier = Modifier.weight(1f)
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
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(if (draft.isNotBlank()) Color(0xFF2F7CF6) else Color(0xFFE5E7EB))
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
}
