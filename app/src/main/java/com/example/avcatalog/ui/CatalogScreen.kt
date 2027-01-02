package com.example.avcatalog.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.ActressNameResolver
import com.example.avcatalog.data.CatalogHubFetcher
import com.example.avcatalog.data.DirectoryEntry
import com.example.avcatalog.data.JavBusFetcher
import com.example.avcatalog.data.MoviePreviewGallery
import com.example.avcatalog.data.MoviePreviewImage
import com.example.avcatalog.data.NewsArticle
import com.example.avcatalog.data.SearchTemplateConfig
import com.example.avcatalog.data.VideoCodeEntity
import kotlinx.coroutines.launch
import java.net.URLDecoder

private val JdbBg = Color(0xFFFFFFFF)
private val JdbSurface = Color(0xFFF5F6F8)
private val JdbBorder = Color(0xFFEAECEF)
private val JdbBlue = Color(0xFF2F7CF6)
private val JdbBlueSoft = Color(0xFFEBF2FE)
private val JdbTextPrimary = Color(0xFF222222)
private val JdbTextSecondary = Color(0xFF8C939D)
private val JdbBadgeRed = Color(0xFFE53935)
private val JdbBadgeOrange = Color(0xFFEF6C00)

private fun normalizeCoverUrl(raw: String): String? {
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

private data class DetailItem(
    val code: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val pageUrl: String,
    val copyText: String
)

private data class AdvancedFilterState(
    val actorFilter: String = "不限",
    val studioFilter: String = "不限",
    val selectedCategories: Set<String> = emptySet(),
    val selectedConditions: Set<String> = emptySet(),
    val sortBy: String = "相關度"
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
    onExportJson: () -> Unit,
    rankingsByKey: Map<String, List<VideoCodeEntity>> = emptyMap(),
    rankingsUpdatedAt: String = "",
    categoryCodesByKey: Map<String, List<VideoCodeEntity>> = emptyMap(),
    hubActresses: List<ActressEntity> = emptyList(),
    hubStudios: List<DirectoryEntry> = emptyList(),
    hubSeries: List<DirectoryEntry> = emptyList(),
    hubDirectors: List<DirectoryEntry> = emptyList(),
    isLoadingHub: Boolean = false,
    hubStatusNote: String = "",
    onRefreshAllHub: () -> Unit = {},
    onRefreshRankBoard: (String, String) -> Unit = { _, _ -> },
    onRefreshCategory: (String, String) -> Unit = { _, _ -> },
    onRefreshActors: (String) -> Unit = {},
    isSearching: Boolean = false,
    searchStatus: String = "",
    aliasVersion: Int = 0,
    onQuickSearch: (String) -> Unit = {},
    onSearchActor: (String, String) -> Unit = { name, _ -> onQuickSearch(name) },
    onDismissSearchStatus: () -> Unit = {},
    onMovieDateDiscovered: (code: String, releaseDate: String) -> Unit = { _, _ -> },
    newsArticles: List<NewsArticle> = emptyList(),
    newsUpdatedAt: String = "",
    isLoadingNews: Boolean = false,
    isSearchingNews: Boolean = false,
    newsStatusNote: String = "",
    onRefreshNews: () -> Unit = {},
    onSearchNewsOnline: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val nameResolver = remember(context) { ActressNameResolver.getInstance(context) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchText by rememberSaveable { mutableStateOf("") }
    var newsQuery by rememberSaveable { mutableStateOf("") }

    var homeSection by rememberSaveable { mutableStateOf("全部") }
    var followChip by rememberSaveable { mutableStateOf("字幕") }
    var sortDesc by rememberSaveable { mutableStateOf(true) }
    var selectedNewsCategoryId by rememberSaveable { mutableStateOf("all") }
    var selectedNewsSourceId by rememberSaveable { mutableStateOf("all") }

    val rankDomains = listOf("TOP250", "看熱播", "有碼", "無碼", "歐美", "FC2")
    val rankPeriods = listOf("日榜", "周榜", "月榜", "演員月榜")
    var rankDomain by rememberSaveable { mutableStateOf("有碼") }
    var rankPeriod by rememberSaveable { mutableStateOf("日榜") }

    val categoryDomains = listOf("有碼", "無碼", "歐美", "FC2", "動漫")
    val categoryGenreChips = listOf("全部", "字幕", "巨乳", "人妻", "素人", "制服", "VR", "中出")
    var categoryDomain by rememberSaveable { mutableStateOf("有碼") }
    var categoryGenreChip by rememberSaveable { mutableStateOf("全部") }
    var showAdvancedSheet by remember { mutableStateOf(false) }
    var advFilter by remember { mutableStateOf(AdvancedFilterState()) }

    val actorDomains = listOf("推薦", "有碼(女)", "無碼", "歐美(女)", "FC2")
    var actorDomain by rememberSaveable { mutableStateOf("推薦") }

    val autoAttemptedKeys = remember { mutableStateMapOf<String, Boolean>() }

    val favorites = remember { mutableStateListOf<String>() }
    val watchHistory = remember { mutableStateListOf<String>() }
    var mineNotice by remember { mutableStateOf("") }
    var detailItem by remember { mutableStateOf<DetailItem?>(null) }
    var readerArticle by remember { mutableStateOf<NewsArticle?>(null) }

    var showAnnouncementDialog by remember { mutableStateOf(false) }
    var showLuckyDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showLocalVideoDialog by remember { mutableStateOf(false) }
    var showTelegramScreen by remember { mutableStateOf(false) }
    var activeResultMode by remember { mutableStateOf<String?>(null) }
    var activeResultActorSite by remember { mutableStateOf("") }
    var magnetDialogTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var magnetDialogInitialTab by remember { mutableIntStateOf(0) }
    var imageRecognitionMode by remember { mutableStateOf<String?>(null) }
    var directoryExplorerTab by remember { mutableStateOf<String?>(null) }

    val queryMatcher = remember(searchText, aliasVersion) {
        nameResolver.buildLocalMatcher(searchText)
    }
    val effectiveNewsQuery = remember(newsQuery, searchText) {
        newsQuery.ifBlank { searchText }
    }
    val newsQueryMatcher = remember(effectiveNewsQuery, aliasVersion) {
        nameResolver.buildLocalMatcher(effectiveNewsQuery)
    }
    val advActorMatcher = remember(advFilter.actorFilter, aliasVersion) {
        if (advFilter.actorFilter == "不限") null else nameResolver.buildLocalMatcher(advFilter.actorFilter)
    }

    val filteredNews = remember(newsArticles, selectedNewsCategoryId, selectedNewsSourceId, effectiveNewsQuery, aliasVersion) {
        newsArticles.filter { art ->
            val catOk = selectedNewsCategoryId == "all" || art.categoryId == selectedNewsCategoryId
            val srcOk = selectedNewsSourceId == "all" || art.sourceId == selectedNewsSourceId
            val qOk = newsQueryMatcher(
                arrayOf(art.title, art.summary, art.sourceName, art.categoryName, art.extractedCodes.joinToString(" "))
            )
            catOk && srcOk && qOk
        }
    }
    val newsCountsByCategory = remember(newsArticles) {
        newsArticles.groupingBy { it.categoryId }.eachCount()
    }
    val newsCountsBySource = remember(newsArticles) {
        newsArticles.groupingBy { it.sourceId }.eachCount()
    }

    val allDiscoveryPool = remember(codes, rankingsByKey, categoryCodesByKey) {
        val map = linkedMapOf<String, VideoCodeEntity>()
        rankingsByKey.values.flatten().forEach { map.putIfAbsent(it.code.uppercase(), it) }
        categoryCodesByKey.values.flatten().forEach { map.putIfAbsent(it.code.uppercase(), it) }
        codes.forEach { map.putIfAbsent(it.code.uppercase(), it) }
        map.values.toList()
    }

    val filteredCodes = remember(
        codes, rankingsByKey, categoryCodesByKey, searchText, aliasVersion, selectedTab, homeSection, followChip, sortDesc, advFilter
    ) {
        val sourceList = if (selectedTab == 0 && homeSection == "我的關注") {
            val remoteForChip = when (followChip) {
                "字幕" -> categoryCodesByKey["字幕"].orEmpty().ifEmpty { rankingsByKey["TOP250|日榜"].orEmpty() }
                "巨乳" -> categoryCodesByKey["巨乳"].orEmpty()
                "無碼" -> categoryCodesByKey["無碼"].orEmpty().ifEmpty { rankingsByKey["無碼|日榜"].orEmpty() }
                "有碼" -> categoryCodesByKey["有碼"].orEmpty().ifEmpty { rankingsByKey["有碼|日榜"].orEmpty() }
                else -> rankingsByKey["有碼|日榜"].orEmpty() + rankingsByKey["看熱播|日榜"].orEmpty()
            }
            val merged = linkedMapOf<String, VideoCodeEntity>()
            remoteForChip.forEach { merged.putIfAbsent(it.code.uppercase(), it) }
            codes.filter { item ->
                when (followChip) {
                    "字幕" -> item.title.contains("中字") || item.title.contains("字幕") || item.category.contains("字幕")
                    "可播放" -> item.detailUrl.isNotBlank() || item.sourceSite.isNotBlank()
                    "有碼" -> !item.category.contains("無碼")
                    "可下載" -> item.coverUrl.isNotBlank()
                    "巨乳" -> item.title.contains("巨乳") || item.category.contains("巨乳")
                    "無碼" -> item.category.contains("無碼") || item.title.contains("無碼")
                    else -> true
                }
            }.forEach { merged.putIfAbsent(it.code.uppercase(), it) }
            merged.values.toList()
        } else {
            codes
        }

        val base = sourceList.filter { item ->
            val qOk = queryMatcher(arrayOf(item.code, item.actressName, item.title, item.category))
            if (!qOk) return@filter false

            if (selectedTab == 2) {
                if (advActorMatcher != null && !advActorMatcher(arrayOf(item.actressName, item.title))) return@filter false
                if (advFilter.studioFilter != "不限" && !item.title.contains(advFilter.studioFilter, ignoreCase = true)) return@filter false
                if (advFilter.selectedCategories.isNotEmpty() &&
                    advFilter.selectedCategories.none { item.category.contains(it) || item.title.contains(it) }
                ) return@filter false
                if ("可播放" in advFilter.selectedConditions && item.detailUrl.isBlank() && item.sourceSite.isBlank()) {
                    return@filter false
                }
            }
            true
        }
        if (sortDesc || advFilter.sortBy == "發行日期") base.reversed() else base
    }

    val mergedActresses = remember(actresses, hubActresses) {
        CatalogHubFetcher.mergeActressLists(actresses, hubActresses)
    }

    val filteredActresses = remember(mergedActresses, searchText, aliasVersion, actorDomain) {
        val list = mergedActresses.filter { item ->
            if (item.tags.contains("男優") || item.tags.contains("有碼(男)")) return@filter false
            val qOk = queryMatcher(arrayOf(item.name, item.tags, item.notes))
            val domOk = when (actorDomain) {
                "推薦" -> !item.tags.contains("FC2賣家")
                "有碼(女)" -> item.tags.contains("有碼(女)") ||
                    (!item.tags.contains("無碼") && !item.tags.contains("歐美") && !item.tags.contains("FC2"))
                "無碼" -> item.tags.contains("無碼")
                "歐美(女)" -> item.tags.contains("歐美")
                "FC2" -> item.tags.contains("FC2")
                else -> true
            }
            qOk && domOk
        }
        if (actorDomain == "推薦") {
            list.sortedByDescending {
                (if (it.tags.contains("推薦")) 2 else 0) + (if (it.avatarUrl.isNotBlank()) 1 else 0)
            }
        } else {
            list
        }
    }

    val searchResultCodes = remember(
        codes, allDiscoveryPool, searchText, aliasVersion, activeResultMode, favorites.size
    ) {
        when (activeResultMode) {
            "我的收藏" -> {
                val favSet = favorites.toSet()
                allDiscoveryPool.filter { it.code in favSet }
            }
            "我的關注" -> {
                allDiscoveryPool.take(150)
            }
            else -> {
                val merged = linkedMapOf<String, VideoCodeEntity>()
                codes.forEach { merged.putIfAbsent(it.code.uppercase(), it) }
                allDiscoveryPool.forEach { merged.putIfAbsent(it.code.uppercase(), it) }
                merged.values.filter { item ->
                    queryMatcher(arrayOf(item.code, item.actressName, item.title, item.category))
                }.sortedByDescending { item ->
                    JavBusFetcher.extractReleaseDate(item.title)
                }
            }
        }
    }

    val openActorMovies: (ActressEntity) -> Unit = { actor ->
        val cleanName = JavBusFetcher.cleanActressName(actor.name)
        val actorMatcher = nameResolver.buildLocalMatcher(cleanName)
        val localCount = codes.count { c ->
            actorMatcher(arrayOf(c.code, c.actressName, c.title, c.category))
        }
        searchText = cleanName
        activeResultActorSite = actor.sourceSite
        activeResultMode = "演員作品"
        if (localCount < 8) {
            onSearchActor(cleanName, actor.sourceSite)
        }
    }

    val closeResultsView: () -> Unit = {
        activeResultMode = null
        activeResultActorSite = ""
        searchText = ""
        if (!isSearching) onDismissSearchStatus()
    }

    if (activeResultMode != null) {
        BackHandler(onBack = closeResultsView)
    }

    if (showLocalVideoDialog) {
        LocalVideoDialog(
            onDismiss = { showLocalVideoDialog = false }
        )
        return
    }

    if (showTelegramScreen) {
        TelegramScreen(
            onDismiss = { showTelegramScreen = false }
        )
        return
    }

    Scaffold(
        containerColor = JdbBg,
        topBar = {
            if (activeResultMode != null) {
                Column(modifier = Modifier.background(JdbBg)) {
                    TopSearchHeader(
                        query = searchText,
                        isSearching = isSearching,
                        onQueryChange = {
                            if (it != searchText && !isSearching) onDismissSearchStatus()
                            searchText = it
                        },
                        onTriggerSearch = {
                            if (searchText.isNotBlank()) {
                                activeResultMode = "搜索結果"
                                activeResultActorSite = ""
                                onQuickSearch(searchText)
                            }
                        }
                    )
                    if (isSearching) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = JdbBlue,
                            trackColor = JdbBlueSoft
                        )
                    }
                    if (searchStatus.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(JdbBlueSoft)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = searchStatus,
                                color = JdbBlue,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!isSearching) {
                                Text(
                                    text = "關閉",
                                    color = JdbTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clickable { onDismissSearchStatus() }
                                )
                            }
                        }
                    }
                }
            } else if (selectedTab == 0) {
                // Pure full-screen Douyin short video feed
            } else if (selectedTab == 2) {
                // 資訊 tab uses its own dedicated news search bar inside NewsFeedPanel
                Column(modifier = Modifier.background(JdbBg).statusBarsPadding()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("資訊", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = JdbTextPrimary)
                    }
                }
            } else if (selectedTab != 4) {
                Column(modifier = Modifier.background(JdbBg)) {
                    TopSearchHeader(
                        query = searchText,
                        isSearching = isSearching,
                        onQueryChange = {
                            if (it != searchText && !isSearching) onDismissSearchStatus()
                            searchText = it
                        },
                        onTriggerSearch = {
                            if (searchText.isNotBlank()) {
                                activeResultMode = "搜索結果"
                                activeResultActorSite = ""
                                onQuickSearch(searchText)
                            } else {
                                onOpenFetch()
                            }
                        }
                    )
                    if (isSearching) {
                        LinearProgressIndicator(
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = JdbBlue,
                            trackColor = JdbBlueSoft
                        )
                    }
                    if (searchStatus.isNotBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(JdbBlueSoft)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = searchStatus,
                                color = JdbBlue,
                                fontSize = 12.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (!isSearching) {
                                Text(
                                    text = "關閉",
                                    color = JdbTextSecondary,
                                    fontSize = 12.sp,
                                    modifier = Modifier
                                        .padding(start = 8.dp)
                                        .clickable { onDismissSearchStatus() }
                                )
                            }
                        }
                    }
                }
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = JdbBg),
                    title = { Text("我的", fontWeight = FontWeight.Bold, fontSize = 18.sp) }
                )
            }
        },
        bottomBar = {
            Surface(
                color = JdbBg,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = JdbBorder, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp),
                        horizontalArrangement = Arrangement.SpaceAround,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val navItems = listOf(
                            Triple(0, "首頁", Icons.Default.Home),
                            Triple(1, "排行榜", Icons.Default.EmojiEvents),
                            Triple(2, "資訊", Icons.Default.Article),
                            Triple(3, "演員", Icons.Default.Person),
                            Triple(4, "我的", Icons.Outlined.PersonOutline)
                        )
                        navItems.forEach { (idx, label, icon) ->
                            val selected = activeResultMode == null && selectedTab == idx
                            val tint = if (selected) JdbBlue else JdbTextSecondary
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clickable {
                                        if (activeResultMode != null || searchText.isNotBlank()) {
                                            activeResultMode = null
                                            activeResultActorSite = ""
                                            searchText = ""
                                            if (!isSearching) onDismissSearchStatus()
                                        }
                                        selectedTab = idx
                                    },
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(18.dp))
                                Text(label, color = tint, fontSize = 9.sp, maxLines = 1, lineHeight = 11.sp)
                            }
                        }
                    }
                }
            }
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(JdbBg)
                .padding(padding)
        ) {
            if (activeResultMode != null) {
                SearchResultsPanel(
                    modeTitle = activeResultMode.orEmpty(),
                    query = searchText,
                    codes = searchResultCodes,
                    isSearching = isSearching,
                    onBack = closeResultsView,
                    onFetchOnline = {
                        val q = searchText.trim()
                        if (q.isNotBlank()) {
                            if (activeResultMode == "演員作品") {
                                onSearchActor(q, activeResultActorSite)
                            } else {
                                onQuickSearch(q)
                            }
                        }
                    },
                    onCardClick = { mv ->
                        watchHistory.remove(mv.code)
                        watchHistory.add(0, mv.code)
                        detailItem = mv.toDetailItem()
                    }
                )
            } else when (selectedTab) {
                0 -> ShortVideoFeedScreen()

                1 -> {
                    val boardKey = "$rankDomain|$rankPeriod"
                    val rawBoard = rankingsByKey[boardKey].orEmpty()
                        .ifEmpty { rankingsByKey["$rankDomain|日榜"].orEmpty() }
                        .ifEmpty { categoryCodesByKey[rankDomain].orEmpty() }
                    val boardCodes = remember(rawBoard, filteredCodes, searchText, aliasVersion, advFilter) {
                        val source = if (rawBoard.isNotEmpty()) rawBoard else filteredCodes
                        source.filter { item ->
                            val qOk = queryMatcher(arrayOf(item.code, item.actressName, item.title, item.category))
                            val actorOk = advActorMatcher == null || advActorMatcher(arrayOf(item.actressName, item.title))
                            val studioOk = advFilter.studioFilter == "不限" || item.title.contains(advFilter.studioFilter, ignoreCase = true)
                            val catOk = advFilter.selectedCategories.isEmpty() ||
                                advFilter.selectedCategories.any { item.category.contains(it) || item.title.contains(it) }
                            qOk && actorOk && studioOk && catOk
                        }
                    }
                    val rankedActresses = remember(mergedActresses, rankDomain, searchText, aliasVersion) {
                        mergedActresses.filter { item ->
                            if (item.tags.contains("男優") || item.tags.contains("有碼(男)")) return@filter false
                            val qOk = queryMatcher(arrayOf(item.name, item.tags, item.notes))
                            val domOk = when (rankDomain) {
                                "無碼" -> item.tags.contains("無碼")
                                "歐美" -> item.tags.contains("歐美")
                                "FC2" -> item.tags.contains("FC2")
                                else -> !item.tags.contains("FC2賣家")
                            }
                            qOk && domOk
                        }.sortedByDescending {
                            (if (it.tags.contains("推薦")) 2 else 0) + (if (it.avatarUrl.isNotBlank()) 1 else 0)
                        }
                    }
                    LaunchedEffect(selectedTab, rankDomain, rankPeriod, rawBoard.size, rankedActresses.size) {
                        if (!isLoadingHub) {
                            if (rankPeriod == "演員月榜") {
                                val attemptKey = "rank_actor_$rankDomain"
                                if (rankedActresses.isEmpty() && autoAttemptedKeys[attemptKey] != true) {
                                    autoAttemptedKeys[attemptKey] = true
                                    onRefreshRankBoard(rankDomain, rankPeriod)
                                }
                            } else {
                                val attemptKey = "rank_$boardKey"
                                if (rawBoard.isEmpty() && autoAttemptedKeys[attemptKey] != true) {
                                    autoAttemptedKeys[attemptKey] = true
                                    onRefreshRankBoard(rankDomain, rankPeriod)
                                }
                            }
                        }
                    }
                    RankTabContent(
                        domains = rankDomains,
                        selectedDomain = rankDomain,
                        onSelectDomain = { rankDomain = it },
                        periods = rankPeriods,
                        selectedPeriod = rankPeriod,
                        onSelectPeriod = { rankPeriod = it },
                        updatedAt = rankingsUpdatedAt,
                        statusNote = hubStatusNote,
                        isLoading = isLoadingHub,
                        codes = boardCodes,
                        rankedActresses = rankedActresses,
                        onRefresh = { onRefreshRankBoard(rankDomain, rankPeriod) },
                        onOpenFilter = { showAdvancedSheet = true },
                        onCardClick = { detailItem = it.toDetailItem() },
                        onActorClick = openActorMovies
                    )
                }

                2 -> {
                    LaunchedEffect(selectedTab) {
                        if (newsArticles.isEmpty() && !isLoadingNews) {
                            onRefreshNews()
                        }
                    }
                    NewsFeedPanel(
                        articles = filteredNews,
                        allArticlesCountByCategory = newsCountsByCategory,
                        allArticlesCountBySource = newsCountsBySource,
                        selectedCategoryId = selectedNewsCategoryId,
                        selectedSourceId = selectedNewsSourceId,
                        isLoading = isLoadingNews,
                        updatedAt = newsUpdatedAt,
                        statusNote = newsStatusNote,
                        newsQuery = newsQuery,
                        isSearchingNews = isSearchingNews,
                        onNewsQueryChange = { newsQuery = it },
                        onSearchNewsOnline = onSearchNewsOnline,
                        onSelectCategory = { cat ->
                            selectedNewsCategoryId = cat
                            selectedNewsSourceId = "all"
                        },
                        onSelectSource = { selectedNewsSourceId = it },
                        onRefresh = onRefreshNews,
                        onArticleClick = { readerArticle = it },
                        onSearchKeyword = { kw ->
                            searchText = kw
                            activeResultActorSite = ""
                            activeResultMode = "搜索結果"
                            onQuickSearch(kw)
                        }
                    )
                }

                3 -> {
                    LaunchedEffect(selectedTab, actorDomain, filteredActresses.size) {
                        val attemptKey = "actor_$actorDomain"
                        if (!isLoadingHub && filteredActresses.isEmpty() && searchText.isBlank() && autoAttemptedKeys[attemptKey] != true) {
                            autoAttemptedKeys[attemptKey] = true
                            onRefreshActors(actorDomain)
                        }
                    }
                    ActorTabContent(
                        domains = actorDomains,
                        selectedDomain = actorDomain,
                        onSelectDomain = { actorDomain = it },
                        actresses = filteredActresses,
                        isLoading = isLoadingHub,
                        statusNote = hubStatusNote,
                        onRefresh = { onRefreshActors(actorDomain) },
                        onReset = {
                            actorDomain = "推薦"
                            searchText = ""
                        },
                        onActorClick = openActorMovies
                    )
                }

                else -> MineTabContent(
                    actressesCount = actresses.size,
                    codesCount = codes.size,
                    favoritesCount = favorites.size,
                    historyCount = watchHistory.size,
                    mineNotice = mineNotice,
                    onItemAction = { label ->
                        mineNotice = when (label) {
                            "我的關注" -> {
                                activeResultMode = "我的關注"
                                ""
                            }
                            "我的收藏" -> {
                                activeResultMode = "我的收藏"
                                ""
                            }
                            "以圖識片" -> {
                                imageRecognitionMode = "識片"
                                ""
                            }
                            "找磁鏈" -> {
                                magnetDialogInitialTab = 0
                                magnetDialogTarget = "" to ""
                                ""
                            }
                            "本地視頻" -> {
                                showLocalVideoDialog = true
                                ""
                            }
                            "Telegram 頻道" -> {
                                showTelegramScreen = true
                                ""
                            }
                            "設置" -> {
                                showSettingsDialog = true
                                ""
                            }
                            else -> "$label：本地端已記錄"
                        }
                    }
                )
            }
        }
    }

    if (showAdvancedSheet) {
        AdvancedFilterDialog(
            state = advFilter,
            onDismiss = { showAdvancedSheet = false },
            onReset = { advFilter = AdvancedFilterState() },
            onApply = { updated ->
                advFilter = updated
                showAdvancedSheet = false
            }
        )
    }

    detailItem?.let { item ->
        val isFav = item.code in favorites
        var fetchedGallery by remember(item.code, item.pageUrl) {
            mutableStateOf(JavBusFetcher.getCachedPreviewGallery(item.code))
        }
        var isLoadingGallery by remember(item.code, item.pageUrl) {
            mutableStateOf(fetchedGallery == null)
        }

        LaunchedEffect(item.code, item.pageUrl) {
            val cached = JavBusFetcher.getCachedPreviewGallery(item.code)
            if (cached != null) {
                fetchedGallery = cached
                isLoadingGallery = false
                if (cached.releaseDate.isNotBlank() && JavBusFetcher.extractReleaseDate(item.title).isBlank()) {
                    onMovieDateDiscovered(item.code, cached.releaseDate)
                }
            } else {
                isLoadingGallery = true
                val result = runCatching {
                    JavBusFetcher.fetchMoviePreviewGallery(code = item.code, pageUrl = item.pageUrl)
                }.getOrNull()
                fetchedGallery = result
                isLoadingGallery = false
                if (result != null && result.releaseDate.isNotBlank() && JavBusFetcher.extractReleaseDate(item.title).isBlank()) {
                    onMovieDateDiscovered(item.code, result.releaseDate)
                }
            }
        }

        val titleDate = remember(item.title) { JavBusFetcher.extractReleaseDate(item.title) }
        val displayDate = fetchedGallery?.releaseDate?.takeIf { it.isNotBlank() } ?: titleDate
        val displayDuration = fetchedGallery?.duration.orEmpty()
        val cleanTitle = remember(item.title, item.code) {
            JavBusFetcher.stripTrailingMeta(item.title, item.code)
        }

        AlertDialog(
            containerColor = JdbBg,
            onDismissRequest = { detailItem = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(item.code, color = JdbBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        if (displayDate.isNotBlank()) {
                            val metaText = if (displayDuration.isNotBlank()) "$displayDate · $displayDuration" else displayDate
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(JdbBlueSoft)
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(metaText, color = JdbBlue, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                            }
                        } else if (isLoadingGallery) {
                            Text("獲取日期...", color = JdbTextSecondary, fontSize = 11.sp)
                        }
                    }
                    Text(
                        text = cleanTitle,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        fontSize = 15.sp,
                        lineHeight = 20.sp
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    MovieDetailImageGallery(
                        initialCoverUrl = item.imageUrl,
                        fetchedGallery = fetchedGallery,
                        isLoading = isLoadingGallery,
                        title = cleanTitle
                    )
                    Text(item.subtitle, color = JdbTextSecondary, fontSize = 13.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            onClick = {
                                val targetCode = item.code
                                val targetUrl = item.pageUrl
                                detailItem = null
                                magnetDialogInitialTab = 0
                                magnetDialogTarget = targetCode to targetUrl
                            }
                        ) {
                            Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("查磁力連結", fontSize = 12.sp)
                        }
                        if (item.pageUrl.isNotBlank()) {
                            Text(
                                item.pageUrl,
                                color = JdbTextSecondary,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        if (isFav) favorites.remove(item.code) else favorites.add(item.code)
                    }) {
                        Text(if (isFav) "已收藏" else "收藏", color = JdbBlue)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(item.copyText))
                        detailItem = null
                    }) {
                        Text("複製番號", color = JdbBlue)
                    }
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White),
                        onClick = {
                            magnetDialogInitialTab = 1
                            magnetDialogTarget = item.code to item.pageUrl
                            detailItem = null
                        }
                    ) {
                        Text("在線觀看")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailItem = null }) { Text("關閉", color = JdbTextSecondary) }
            }
        )
    }

    readerArticle?.let { article ->
        NewsArticleReaderDialog(
            article = article,
            onDismiss = { readerArticle = null },
            onSearchKeyword = { kw ->
                readerArticle = null
                searchText = kw
                activeResultActorSite = ""
                activeResultMode = "搜索結果"
                onQuickSearch(kw)
            }
        )
    }

    if (showAnnouncementDialog) {
        AnnouncementDialog(
            rankingsUpdatedAt = rankingsUpdatedAt,
            newsUpdatedAt = newsUpdatedAt,
            boardsCount = rankingsByKey.size + categoryCodesByKey.size,
            actressesCount = mergedActresses.size,
            newsArticles = newsArticles,
            localCodesCount = codes.size,
            onRefreshAll = onRefreshAllHub,
            onOpenArticle = { readerArticle = it },
            onDismiss = { showAnnouncementDialog = false }
        )
    }

    if (showLuckyDialog) {
        LuckyPickDialog(
            pool = allDiscoveryPool,
            onOpenDetail = { mv ->
                watchHistory.remove(mv.code)
                watchHistory.add(0, mv.code)
                detailItem = mv.toDetailItem()
            },
            onOpenMagnet = { mv ->
                magnetDialogInitialTab = 0
                magnetDialogTarget = mv.code to mv.detailUrl
            },
            onDismiss = { showLuckyDialog = false }
        )
    }

    magnetDialogTarget?.let { (initCode, initUrl) ->
        MagnetSearchDialog(
            initialCode = initCode,
            initialDetailUrl = initUrl,
            quickCodes = allDiscoveryPool.map { it.code }.distinct().take(12),
            initialTab = magnetDialogInitialTab,
            onOpenSettings = { showSettingsDialog = true },
            onDismiss = { magnetDialogTarget = null }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            statsUrl = statsUrl,
            lastSyncedAt = lastSyncedAt,
            statusMessage = statusMessage,
            onSyncOnline = onSyncOnline,
            onImportJson = onImportJson,
            onExportJson = onExportJson,
            onDismiss = { showSettingsDialog = false }
        )
    }

    imageRecognitionMode?.let { recMode ->
        ImageRecognitionDialog(
            initialMode = recMode,
            onSearchKeyword = { kw ->
                imageRecognitionMode = null
                searchText = kw
                activeResultActorSite = ""
                activeResultMode = "搜索結果"
                onQuickSearch(kw)
            },
            onDismiss = { imageRecognitionMode = null }
        )
    }

    directoryExplorerTab?.let { dirTab ->
        DirectoryExplorerDialog(
            initialTab = dirTab,
            studios = hubStudios,
            series = hubSeries,
            directors = hubDirectors,
            onCardClick = { mv ->
                watchHistory.remove(mv.code)
                watchHistory.add(0, mv.code)
                detailItem = mv.toDetailItem()
            },
            onSearchKeyword = { kw ->
                directoryExplorerTab = null
                searchText = kw
                activeResultActorSite = ""
                activeResultMode = "搜索結果"
                onQuickSearch(kw)
            },
            onDismiss = { directoryExplorerTab = null }
        )
    }
}

@Composable
private fun MovieDetailImageGallery(
    initialCoverUrl: String,
    fetchedGallery: MoviePreviewGallery?,
    isLoading: Boolean,
    title: String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val initialNormalized = remember(initialCoverUrl) { normalizeCoverUrl(initialCoverUrl) }

    val images = remember(initialNormalized, fetchedGallery) {
        buildList {
            val hdCover = fetchedGallery?.hdCoverUrl?.takeIf { it.isNotBlank() }
            val coverFull = hdCover ?: initialNormalized
            if (!coverFull.isNullOrBlank()) {
                add(
                    MoviePreviewImage(
                        fullUrl = coverFull,
                        thumbUrl = initialNormalized ?: coverFull,
                        isCover = true
                    )
                )
            }
            fetchedGallery?.screenshots?.forEach { shot ->
                if (none { it.fullUrl == shot.fullUrl }) {
                    add(shot)
                }
            }
        }
    }

    if (images.isEmpty() && !isLoading) return

    val safeCount = images.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(initialPage = 0, pageCount = { safeCount })
    val thumbListState = rememberLazyListState()
    var fullscreenStartIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(pagerState.currentPage, images.size) {
        if (images.size > 1 && pagerState.currentPage in images.indices) {
            thumbListState.animateScrollToItem(pagerState.currentPage)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(225.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(JdbSurface),
            contentAlignment = Alignment.Center
        ) {
            if (images.isNotEmpty()) {
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val imgItem = images.getOrNull(page) ?: return@HorizontalPager
                    var fallbackStage by remember(imgItem.fullUrl) { mutableIntStateOf(0) }
                    val candidateUrl = when (fallbackStage) {
                        0 -> imgItem.fullUrl
                        1 -> imgItem.thumbUrl.ifBlank {
                            JavBusFetcher.proxifyCoverUrl(imgItem.fullUrl, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
                        }
                        else -> JavBusFetcher.proxifyCoverUrl(imgItem.fullUrl, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
                    }
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(candidateUrl)
                            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                            .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                            .crossfade(true)
                            .build(),
                        contentDescription = if (imgItem.isCover) title else "$title 劇照 $page",
                        contentScale = ContentScale.Fit,
                        onError = {
                            if (fallbackStage < 2) fallbackStage++
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .clickable { fullscreenStartIndex = page.coerceIn(0, images.lastIndex) }
                    )
                }
            }

            if (images.size > 1) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = 6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A000000))
                        .clickable {
                            val prev = if (pagerState.currentPage > 0) pagerState.currentPage - 1 else images.lastIndex
                            scope.launch { pagerState.animateScrollToPage(prev) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "上一張",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 6.dp)
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(0x8A000000))
                        .clickable {
                            val next = (pagerState.currentPage + 1) % images.size
                            scope.launch { pagerState.animateScrollToPage(next) }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "下一張",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (images.isNotEmpty()) {
                val curIdx = pagerState.currentPage.coerceIn(0, images.lastIndex)
                val badgeLabel = if (images[curIdx].isCover) "封面" else "劇照"
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x8A000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text(badgeLabel, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x8A000000))
                        .padding(horizontal = 7.dp, vertical = 2.dp)
                ) {
                    Text("${curIdx + 1} / ${images.size}", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }

                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0x8A000000))
                        .clickable { fullscreenStartIndex = curIdx }
                        .padding(horizontal = 7.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Fullscreen,
                        contentDescription = "全屏查看",
                        tint = Color.White,
                        modifier = Modifier.size(13.dp)
                    )
                    Text("全屏", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                }
            }

            if (isLoading) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0x99000000))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 1.5.dp,
                        modifier = Modifier.size(12.dp)
                    )
                    Text("載入劇情截圖...", color = Color.White, fontSize = 10.sp)
                }
            }
        }

        if (images.size > 1) {
            LazyRow(
                state = thumbListState,
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                itemsIndexed(images) { idx, imgItem ->
                    val selected = idx == pagerState.currentPage
                    Box(
                        modifier = Modifier
                            .size(width = 56.dp, height = 38.dp)
                            .clip(RoundedCornerShape(5.dp))
                            .background(JdbSurface)
                            .border(
                                width = if (selected) 2.dp else 0.5.dp,
                                color = if (selected) JdbBlue else JdbBorder,
                                shape = RoundedCornerShape(5.dp)
                            )
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    ) {
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(imgItem.thumbUrl.ifBlank { imgItem.fullUrl })
                                .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                                .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                                .crossfade(true)
                                .build(),
                            contentDescription = "縮圖 ${idx + 1}",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        } else if (!isLoading) {
            Text("暫無更多劇情截圖", color = JdbTextSecondary, fontSize = 11.sp)
        }
    }

    val activeStart = fullscreenStartIndex
    if (activeStart != null && images.isNotEmpty()) {
        FullscreenImageGalleryDialog(
            images = images,
            initialPage = activeStart.coerceIn(0, images.lastIndex),
            title = title,
            onDismiss = { finalPage ->
                fullscreenStartIndex = null
                if (finalPage in images.indices) {
                    scope.launch { pagerState.scrollToPage(finalPage) }
                }
            }
        )
    }
}

@Composable
private fun FullscreenImageGalleryDialog(
    images: List<MoviePreviewImage>,
    initialPage: Int,
    title: String,
    onDismiss: (Int) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val safeCount = images.size.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = initialPage.coerceIn(0, safeCount - 1),
        pageCount = { safeCount }
    )
    val thumbState = rememberLazyListState()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var showOverlay by remember { mutableStateOf(true) }

    LaunchedEffect(pagerState.currentPage, images.size) {
        scale = 1f
        offset = Offset.Zero
        if (images.size > 1 && pagerState.currentPage in images.indices) {
            thumbState.animateScrollToItem(pagerState.currentPage)
        }
    }

    Dialog(
        onDismissRequest = { onDismiss(pagerState.currentPage) },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = scale <= 1.02f,
                modifier = Modifier.fillMaxSize()
            ) { page ->
                val imgItem = images.getOrNull(page) ?: return@HorizontalPager
                var fallbackStage by remember(imgItem.fullUrl) { mutableIntStateOf(0) }
                val candidateUrl = when (fallbackStage) {
                    0 -> imgItem.fullUrl
                    1 -> imgItem.thumbUrl.ifBlank {
                        JavBusFetcher.proxifyCoverUrl(imgItem.fullUrl, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
                    }
                    else -> JavBusFetcher.proxifyCoverUrl(imgItem.fullUrl, SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN)
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onSizeChanged { containerSize = it }
                        .pointerInput(page) {
                            detectTapGestures(
                                onTap = { showOverlay = !showOverlay },
                                onDoubleTap = {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                        offset = Offset.Zero
                                    }
                                }
                            )
                        }
                        .pointerInput(page) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false)
                                do {
                                    val event = awaitPointerEvent()
                                    val pressedCount = event.changes.count { it.pressed }
                                    if (pressedCount >= 2 || scale > 1.02f) {
                                        val zoomChange = event.calculateZoom()
                                        val panChange = event.calculatePan()
                                        val nextScale = (scale * zoomChange).coerceIn(1f, 5f)
                                        val nextOffset = if (nextScale <= 1.02f) {
                                            Offset.Zero
                                        } else {
                                            val maxX = (containerSize.width * (nextScale - 1f)) / 2f
                                            val maxY = (containerSize.height * (nextScale - 1f)) / 2f
                                            Offset(
                                                x = (offset.x + panChange.x).coerceIn(-maxX, maxX),
                                                y = (offset.y + panChange.y).coerceIn(-maxY, maxY)
                                            )
                                        }
                                        scale = nextScale
                                        offset = nextOffset
                                        event.changes.forEach { change ->
                                            if (change.positionChanged()) change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(candidateUrl)
                            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                            .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                            .crossfade(true)
                            .build(),
                        contentDescription = if (imgItem.isCover) title else "$title 全屏劇照 $page",
                        contentScale = ContentScale.Fit,
                        onError = {
                            if (fallbackStage < 2) fallbackStage++
                        },
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                if (page == pagerState.currentPage) {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                }
                            }
                    )
                }
            }

            if (showOverlay) {
                val curIdx = pagerState.currentPage.coerceIn(0, images.lastIndex)
                val badgeLabel = if (images[curIdx].isCover) "封面" else "劇照"

                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color(0x88000000))
                        .statusBarsPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x55FFFFFF))
                                .padding(horizontal = 8.dp, vertical = 3.dp)
                        ) {
                            Text(badgeLabel, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        Text(
                            text = "${curIdx + 1} / ${images.size}",
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (scale > 1.05f) {
                            Text(
                                text = String.format(java.util.Locale.US, "%.1fx", scale),
                                color = Color(0xFF90CAF9),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0x55FFFFFF))
                                .clickable {
                                    if (scale > 1.05f) {
                                        scale = 1f
                                        offset = Offset.Zero
                                    } else {
                                        scale = 2.5f
                                        offset = Offset.Zero
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (scale > 1.05f) Icons.Default.ZoomOut else Icons.Default.ZoomIn,
                                contentDescription = if (scale > 1.05f) "還原大小" else "放大查看",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color(0x55FFFFFF))
                                .clickable { onDismiss(pagerState.currentPage) },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "關閉全屏",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (images.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 10.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .clickable {
                                scale = 1f
                                offset = Offset.Zero
                                val prev = if (pagerState.currentPage > 0) pagerState.currentPage - 1 else images.lastIndex
                                scope.launch { pagerState.animateScrollToPage(prev) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                            contentDescription = "上一張",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(end = 10.dp)
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(Color(0x88000000))
                            .clickable {
                                scale = 1f
                                offset = Offset.Zero
                                val next = (pagerState.currentPage + 1) % images.size
                                scope.launch { pagerState.animateScrollToPage(next) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                            contentDescription = "下一張",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .background(Color(0x99000000))
                        .navigationBarsPadding()
                        .padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (images.size > 1) {
                        LazyRow(
                            state = thumbState,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(images) { idx, imgItem ->
                                val selected = idx == pagerState.currentPage
                                Box(
                                    modifier = Modifier
                                        .size(width = 62.dp, height = 42.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(Color(0xFF222222))
                                        .border(
                                            width = if (selected) 2.dp else 0.5.dp,
                                            color = if (selected) JdbBlue else Color(0x66FFFFFF),
                                            shape = RoundedCornerShape(5.dp)
                                        )
                                        .clickable {
                                            scale = 1f
                                            offset = Offset.Zero
                                            scope.launch { pagerState.animateScrollToPage(idx) }
                                        }
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(context)
                                            .data(imgItem.thumbUrl.ifBlank { imgItem.fullUrl })
                                            .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                                            .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                                            .crossfade(true)
                                            .build(),
                                        contentDescription = "全屏縮圖 ${idx + 1}",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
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

@Composable
private fun TopSearchHeader(
    query: String,
    isSearching: Boolean,
    onQueryChange: (String) -> Unit,
    onTriggerSearch: () -> Unit
) {
    Surface(color = JdbBg) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(38.dp)
                    .clip(RoundedCornerShape(19.dp))
                    .background(JdbSurface)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = JdbTextSecondary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onTriggerSearch() }),
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(color = JdbTextPrimary, fontSize = 14.sp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("輸入中/英/日文演員名或番號，點檢索抓取", color = JdbTextSecondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                )
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "清空",
                        tint = JdbTextSecondary,
                        modifier = Modifier.size(16.dp).clickable { onQueryChange("") }
                    )
                }
            }
            TextButton(
                enabled = !isSearching,
                onClick = onTriggerSearch,
                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    text = if (isSearching) "檢索中" else "檢索",
                    color = JdbBlue,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp
                )
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    codes: List<VideoCodeEntity>,
    allCodesCount: Int,
    searchText: String,
    homeSection: String,
    onHomeSectionChange: (String) -> Unit,
    followChip: String,
    onFollowChipChange: (String) -> Unit,
    sortDesc: Boolean,
    onToggleSort: () -> Unit,
    onQuickOrOpenFetch: () -> Unit,
    onQuickAction: (String) -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit,
    newsArticles: List<NewsArticle>,
    allNewsTotal: Int,
    newsCountsByCategory: Map<String, Int>,
    newsCountsBySource: Map<String, Int>,
    selectedNewsCategoryId: String,
    selectedNewsSourceId: String,
    isLoadingNews: Boolean,
    isSearchingNews: Boolean,
    newsQuery: String,
    newsUpdatedAt: String,
    newsStatusNote: String,
    onNewsQueryChange: (String) -> Unit,
    onSearchNewsOnline: (String) -> Unit,
    onSelectNewsCategory: (String) -> Unit,
    onSelectNewsSource: (String) -> Unit,
    onRefreshNews: () -> Unit,
    onNewsArticleClick: (NewsArticle) -> Unit,
    onSearchFromNews: (String) -> Unit
) {
    val quickActions = listOf(
        "AV資訊" to Icons.Default.Article,
        "手氣不錯" to Icons.Default.Casino,
        "識片" to Icons.Default.ImageSearch,
        "找磁鏈" to Icons.Default.Link,
        "識演員" to Icons.Default.FaceRetouchingNatural,
        "識影片" to Icons.Default.VideoLibrary,
        "系列" to Icons.Default.CollectionsBookmark,
        "片商" to Icons.Default.Business,
        "導演" to Icons.Default.MovieCreation
    )
    val followChips = listOf("字幕", "可播放", "有碼", "可下載", "巨乳", "無碼")

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            quickActions.forEach { (label, icon) ->
                val activeNews = label == "AV資訊" && homeSection == "AV資訊"
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onQuickAction(label) }
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(if (activeNews) JdbBlue else JdbBlueSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = label,
                            tint = if (activeNews) Color.White else JdbBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        label,
                        fontSize = 11.sp,
                        color = if (activeNews) JdbBlue else JdbTextPrimary,
                        fontWeight = if (activeNews) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val newsTitle = if (allNewsTotal > 0) "AV資訊 ($allNewsTotal)" else "AV資訊"
                listOf(
                    "全部" to "佳片推薦 ($allCodesCount)",
                    "AV資訊" to newsTitle,
                    "我的關注" to "我的關注"
                ).forEach { (key, title) ->
                    val active = homeSection == key
                    Text(
                        text = title,
                        fontSize = 14.sp,
                        maxLines = 1,
                        softWrap = false,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                        color = if (active) JdbTextPrimary else JdbTextSecondary,
                        modifier = Modifier.clickable { onHomeSectionChange(key) }
                    )
                }
            }
            if (homeSection != "AV資訊") {
                Text(
                    text = if (sortDesc) "倒序↓" else "正序↑",
                    color = JdbBlue,
                    fontSize = 12.sp,
                    maxLines = 1,
                    softWrap = false,
                    modifier = Modifier
                        .padding(start = 8.dp)
                        .clickable { onToggleSort() }
                )
            }
        }

        if (homeSection == "AV資訊") {
            Box(modifier = Modifier.weight(1f)) {
                NewsFeedPanel(
                    articles = newsArticles,
                    allArticlesCountByCategory = newsCountsByCategory,
                    allArticlesCountBySource = newsCountsBySource,
                    selectedCategoryId = selectedNewsCategoryId,
                    selectedSourceId = selectedNewsSourceId,
                    isLoading = isLoadingNews,
                    updatedAt = newsUpdatedAt,
                    statusNote = newsStatusNote,
                    newsQuery = newsQuery,
                    isSearchingNews = isSearchingNews,
                    onNewsQueryChange = onNewsQueryChange,
                    onSearchNewsOnline = onSearchNewsOnline,
                    onSelectCategory = onSelectNewsCategory,
                    onSelectSource = onSelectNewsSource,
                    onRefresh = onRefreshNews,
                    onArticleClick = onNewsArticleClick,
                    onSearchKeyword = onSearchFromNews
                )
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 16.dp)) {
                if (homeSection == "我的關注") {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            followChips.forEach { chip ->
                                val selected = followChip == chip
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (selected) JdbBlueSoft else JdbSurface)
                                        .clickable { onFollowChipChange(chip) }
                                        .padding(horizontal = 12.dp, vertical = 5.dp)
                                ) {
                                    Text(chip, color = if (selected) JdbBlue else JdbTextSecondary, fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }

                if (codes.isEmpty()) {
                    item {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = if (searchText.isNotBlank()) "本地暫無「$searchText」，點擊直接聯網抓取" else "暫無影片數據",
                                color = JdbTextSecondary,
                                fontSize = 14.sp
                            )
                            Button(
                                onClick = onQuickOrOpenFetch,
                                colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White)
                            ) {
                                Text(if (searchText.isNotBlank()) "後台檢索「$searchText」" else "去檢索並入庫")
                            }
                        }
                    }
                } else {
                    val rows = codes.chunked(2)
                    items(rows) { rowItems ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            rowItems.forEach { item ->
                                MovieTwoColCard(item = item, rankNumber = null, modifier = Modifier.weight(1f), onClick = { onCardClick(item) })
                            }
                            if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RankTabContent(
    domains: List<String>,
    selectedDomain: String,
    onSelectDomain: (String) -> Unit,
    periods: List<String>,
    selectedPeriod: String,
    onSelectPeriod: (String) -> Unit,
    updatedAt: String,
    statusNote: String,
    isLoading: Boolean,
    codes: List<VideoCodeEntity>,
    rankedActresses: List<ActressEntity>,
    onRefresh: () -> Unit,
    onOpenFilter: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit,
    onActorClick: (ActressEntity) -> Unit
) {
    val isActorRank = selectedPeriod == "演員月榜"
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            domains.forEach { d ->
                val active = d == selectedDomain
                Text(
                    d,
                    color = if (active) JdbTextPrimary else JdbTextSecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clickable { onSelectDomain(d) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            periods.forEach { p ->
                val active = p == selectedPeriod
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) JdbBlueSoft else JdbSurface)
                        .clickable { onSelectPeriod(p) }
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(p, color = if (active) JdbBlue else JdbTextSecondary, fontSize = 12.sp)
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val countText = if (isActorRank) "${rankedActresses.size} 位演員" else "${codes.size} 部影片"
            val infoText = when {
                statusNote.isNotBlank() && isLoading -> statusNote
                updatedAt.isNotBlank() -> "$countText · 更新 $updatedAt"
                else -> countText
            }
            Text(
                text = infoText,
                color = JdbTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isLoading) "爬取中..." else "刷新榜單",
                color = JdbBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(enabled = !isLoading) { onRefresh() }
            )
        }
        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = JdbBlue,
                trackColor = JdbBlueSoft
            )
        }
        if (isActorRank) {
            if (rankedActresses.isEmpty()) {
                HubEmptyState(
                    message = if (isLoading) "正在爬取演員排行榜..." else "暫無該分區演員榜單",
                    buttonText = "立即爬取演員榜",
                    isLoading = isLoading,
                    onAction = onRefresh,
                    modifier = Modifier.weight(1f)
                )
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(rankedActresses.withIndex().toList(), key = { "rank_act_${it.index}_${it.value.name}" }) { indexed ->
                        ActorGridCard(
                            actor = indexed.value,
                            rankNumber = indexed.index + 1,
                            onClick = { onActorClick(indexed.value) }
                        )
                    }
                }
            }
        } else if (codes.isEmpty()) {
            HubEmptyState(
                message = if (isLoading) "正在爬取 $selectedDomain $selectedPeriod..." else "暫無 $selectedDomain $selectedPeriod 數據",
                buttonText = "立即爬取榜單",
                isLoading = isLoading,
                onAction = onRefresh,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                val rows = codes.chunked(2)
                itemsIndexed(rows) { idx, rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEachIndexed { colIdx, item ->
                            MovieTwoColCard(
                                item = item,
                                rankNumber = idx * 2 + colIdx + 1,
                                modifier = Modifier.weight(1f),
                                onClick = { onCardClick(item) }
                            )
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        BottomActionStrip(
            leftText = "篩選",
            rightText = if (isLoading) "爬取中..." else "刷新",
            onLeftClick = onOpenFilter,
            onRightClick = { if (!isLoading) onRefresh() }
        )
    }
}

@Composable
private fun CategoryTabContent(
    domains: List<String>,
    selectedDomain: String,
    onSelectDomain: (String) -> Unit,
    genreChips: List<String>,
    selectedGenreChip: String,
    onSelectGenreChip: (String) -> Unit,
    codes: List<VideoCodeEntity>,
    isLoading: Boolean,
    statusNote: String,
    sortDesc: Boolean,
    onToggleSort: () -> Unit,
    onRefresh: () -> Unit,
    onOpenFilter: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            domains.forEach { d ->
                val active = d == selectedDomain
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable { onSelectDomain(d) }) {
                    Text(d, color = if (active) JdbTextPrimary else JdbTextSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    if (active) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(modifier = Modifier.size(width = 18.dp, height = 2.dp).background(JdbBlue))
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            genreChips.forEach { chip ->
                val active = chip == selectedGenreChip
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (active) JdbBlueSoft else JdbSurface)
                        .clickable { onSelectGenreChip(chip) }
                        .padding(horizontal = 11.dp, vertical = 4.dp)
                ) {
                    Text(chip, color = if (active) JdbBlue else JdbTextSecondary, fontSize = 12.sp)
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val label = if (selectedGenreChip != "全部") "$selectedDomain · $selectedGenreChip" else selectedDomain
            Text(
                text = if (isLoading && statusNote.isNotBlank()) statusNote else "$label · 共 ${codes.size} 部",
                color = JdbTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isLoading) "爬取中..." else "刷新分類",
                color = JdbBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(enabled = !isLoading) { onRefresh() }
            )
        }
        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = JdbBlue,
                trackColor = JdbBlueSoft
            )
        }
        if (codes.isEmpty()) {
            HubEmptyState(
                message = if (isLoading) "正在爬取分類影片..." else "暫無該分類影片",
                buttonText = "立即爬取此分類",
                isLoading = isLoading,
                onAction = onRefresh,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = 12.dp)) {
                val rows = codes.chunked(2)
                items(rows) { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        rowItems.forEach { item ->
                            MovieTwoColCard(item = item, rankNumber = null, modifier = Modifier.weight(1f), onClick = { onCardClick(item) })
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        BottomActionStrip(
            leftText = "篩選",
            rightText = if (sortDesc) "發布日期倒序↑↓" else "發布日期正序↑↓",
            onLeftClick = onOpenFilter,
            onRightClick = onToggleSort
        )
    }
}

@Composable
private fun ActorTabContent(
    domains: List<String>,
    selectedDomain: String,
    onSelectDomain: (String) -> Unit,
    actresses: List<ActressEntity>,
    isLoading: Boolean,
    statusNote: String,
    onRefresh: () -> Unit,
    onReset: () -> Unit,
    onActorClick: (ActressEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            domains.forEach { d ->
                val active = d == selectedDomain
                Text(d, color = if (active) JdbTextPrimary else JdbTextSecondary, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.clickable { onSelectDomain(d) })
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isLoading && statusNote.isNotBlank()) statusNote else "$selectedDomain · 共 ${actresses.size} 位（點擊自動搜片）",
                color = JdbTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = if (isLoading) "爬取中..." else "刷新演員",
                color = JdbBlue,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .padding(start = 8.dp)
                    .clickable(enabled = !isLoading) { onRefresh() }
            )
        }
        if (isLoading) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = JdbBlue,
                trackColor = JdbBlueSoft
            )
        }
        if (actresses.isEmpty()) {
            HubEmptyState(
                message = if (isLoading) "正在爬取「$selectedDomain」演員..." else "暫無「$selectedDomain」演員數據",
                buttonText = "立即爬取演員",
                isLoading = isLoading,
                onAction = onRefresh,
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(actresses.withIndex().toList(), key = { "act_${it.index}_${it.value.name}" }) { indexed ->
                    ActorGridCard(
                        actor = indexed.value,
                        rankNumber = null,
                        onClick = { onActorClick(indexed.value) }
                    )
                }
            }
        }
        BottomActionStrip(
            leftText = if (isLoading) "爬取中..." else "刷新",
            rightText = "重置",
            onLeftClick = { if (!isLoading) onRefresh() },
            onRightClick = onReset
        )
    }
}

@Composable
private fun ActorGridCard(
    actor: ActressEntity,
    rankNumber: Int?,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val nameResolver = remember(context) { ActressNameResolver.getInstance(context) }
    val avatarModel = normalizeCoverUrl(actor.avatarUrl)
    val aliasSubtitle = remember(actor.name, actor.notes) {
        nameResolver.getDisplayAliases(actor.name).ifBlank {
            actor.notes.removePrefix("來源：").takeIf { it.isNotBlank() && !it.startsWith("推薦") }.orEmpty()
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(8.dp))
                .background(JdbSurface),
            contentAlignment = Alignment.Center
        ) {
            if (avatarModel == null) {
                Text(
                    text = actor.name.take(2),
                    color = JdbBlue,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold
                )
            } else {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(avatarModel)
                        .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                        .addHeader("Referer", "${SearchTemplateConfig.CUSTOM_DOMAIN_ORIGIN}/")
                        .crossfade(true)
                        .build(),
                    contentDescription = actor.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            if (rankNumber != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(5.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (rankNumber <= 3) JdbBadgeRed else Color(0xCC000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text("$rankNumber", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Spacer(modifier = Modifier.height(5.dp))
        Text(actor.name, fontSize = 12.sp, color = JdbTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (aliasSubtitle.isNotBlank()) {
            Text(aliasSubtitle, fontSize = 10.sp, color = JdbTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HubEmptyState(
    message: String,
    buttonText: String,
    isLoading: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.padding(24.dp)
        ) {
            Text(message, color = JdbTextSecondary, fontSize = 13.sp, textAlign = TextAlign.Center)
            Button(
                enabled = !isLoading,
                onClick = onAction,
                colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White)
            ) {
                Text(if (isLoading) "正在爬取..." else buttonText)
            }
        }
    }
}

@Composable
private fun SearchResultsPanel(
    modeTitle: String,
    query: String,
    codes: List<VideoCodeEntity>,
    isSearching: Boolean,
    onBack: () -> Unit,
    onFetchOnline: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize().background(JdbBg)) {
        // Header strip with Back button, title + count, and online fetch button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(JdbSurface)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onBack)
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = "返回",
                    tint = JdbTextPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text("返回", fontSize = 13.sp, color = JdbTextPrimary, fontWeight = FontWeight.Medium)
            }
            val headerLabel = if (query.isNotBlank()) "$modeTitle · $query" else modeTitle
            Text(
                text = "$headerLabel (${codes.size})",
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
                color = JdbTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (query.isNotBlank()) {
                Text(
                    text = if (isSearching) "檢索中..." else "在線檢索",
                    fontSize = 12.sp,
                    color = if (isSearching) JdbTextSecondary else JdbBlue,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = !isSearching, onClick = onFetchOnline)
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                )
            }
        }
        HorizontalDivider(color = JdbBorder, thickness = 0.5.dp)

        if (codes.isEmpty()) {
            HubEmptyState(
                message = if (isSearching) {
                    "正在在線檢索「$query」相關作品，請稍候..."
                } else if (query.isNotBlank()) {
                    "本地暫未找到「$query」相關作品，可點擊下方在線檢索"
                } else {
                    "暫無相關記錄"
                },
                buttonText = if (query.isNotBlank()) "在線檢索「$query」" else "返回",
                isLoading = isSearching,
                onAction = {
                    if (query.isNotBlank()) onFetchOnline() else onBack()
                },
                modifier = Modifier.weight(1f)
            )
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(codes, key = { "${it.id}_${it.code}" }) { item ->
                    MovieTwoColCard(
                        item = item,
                        rankNumber = null,
                        onClick = { onCardClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MineTabContent(
    actressesCount: Int,
    codesCount: Int,
    favoritesCount: Int,
    historyCount: Int,
    mineNotice: String,
    onItemAction: (String) -> Unit
) {
    val menuItems = listOf(
        "我的關注" to Icons.Outlined.Visibility,
        "我的收藏" to Icons.Outlined.FavoriteBorder,
        "以圖識片" to Icons.Outlined.ImageSearch,
        "找磁鏈" to Icons.Outlined.Link,
        "本地視頻" to Icons.Outlined.VideoLibrary,
        "Telegram 頻道" to Icons.Outlined.Send,
        "設置" to Icons.Outlined.Settings
    )

    LazyColumn(modifier = Modifier.fillMaxSize().background(JdbSurface), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Column(modifier = Modifier.fillMaxWidth().background(JdbBg).padding(16.dp)) {
                Text("本地庫用戶", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = JdbTextPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        items(menuItems) { (label, icon) ->
            Row(
                modifier = Modifier.fillMaxWidth().background(JdbBg).clickable { onItemAction(label) }.padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, contentDescription = label, tint = JdbTextSecondary, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(12.dp))
                Text(label, modifier = Modifier.weight(1f), fontSize = 14.sp, color = JdbTextPrimary)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = JdbTextSecondary)
            }
            HorizontalDivider(color = JdbBorder, thickness = 0.5.dp)
        }

        if (mineNotice.isNotBlank()) {
            item {
                Text(
                    text = mineNotice,
                    fontSize = 12.sp,
                    color = JdbBlue,
                    modifier = Modifier.fillMaxWidth().padding(16.dp)
                )
            }
        }
    }
}

@Composable
private fun MovieTwoColCard(
    item: VideoCodeEntity,
    rankNumber: Int?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    val coverModel = normalizeCoverUrl(item.coverUrl)
    Column(modifier = modifier.clickable(onClick = onClick)) {
        Box(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.45f).clip(RoundedCornerShape(6.dp)).background(JdbSurface)
        ) {
            AsyncImage(
                model = if (coverModel == null) null else ImageRequest.Builder(context)
                    .data(coverModel)
                    .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                    .crossfade(true)
                    .build(),
                contentDescription = item.code,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            if (rankNumber != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (rankNumber <= 3) JdbBadgeRed else Color(0xCC000000))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) { Text("$rankNumber", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(6.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(JdbBadgeOrange)
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            ) { Text("可播放", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold) }
        }
        Spacer(modifier = Modifier.height(4.dp))
        val cardDate = remember(item.title) { JavBusFetcher.extractReleaseDate(item.title) }
        val cleanTitle = remember(item.title, item.code) { JavBusFetcher.stripTrailingMeta(item.title, item.code) }
        Text(cleanTitle.ifBlank { item.code }, fontSize = 12.sp, color = JdbTextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(item.code, fontSize = 11.sp, color = JdbBlue, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (cardDate.isNotBlank()) {
                Text(cardDate, fontSize = 10.sp, color = JdbTextSecondary, maxLines = 1)
            }
        }
        Text(item.actressName.ifBlank { "含磁鏈" }, fontSize = 10.sp, color = JdbTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun BottomActionStrip(
    leftText: String,
    rightText: String?,
    onLeftClick: () -> Unit,
    onRightClick: () -> Unit
) {
    HorizontalDivider(color = JdbBorder, thickness = 0.5.dp)
    Row(
        modifier = Modifier.fillMaxWidth().background(JdbBg).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(leftText, color = JdbTextPrimary, fontWeight = FontWeight.Medium, modifier = Modifier.clickable(onClick = onLeftClick))
        if (rightText != null) {
            Text(rightText, color = JdbBlue, fontSize = 13.sp, modifier = Modifier.clickable(onClick = onRightClick))
        }
    }
}

@Composable
private fun StatCell(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = JdbTextPrimary)
        Text(label, fontSize = 11.sp, color = JdbTextSecondary)
    }
}

@Composable
private fun AdvancedFilterDialog(
    state: AdvancedFilterState,
    onDismiss: () -> Unit,
    onReset: () -> Unit,
    onApply: (AdvancedFilterState) -> Unit
) {
    var draft by remember(state) { mutableStateOf(state) }
    val condList = listOf("可播放", "含磁鏈", "字幕", "單體")
    val catList = listOf("巨乳", "素人", "人妻", "制服", "中出")

    AlertDialog(
        containerColor = JdbBg,
        onDismissRequest = onDismiss,
        title = {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("進階檢索", fontWeight = FontWeight.Bold)
                Text("重置", color = JdbTextSecondary, fontSize = 14.sp, modifier = Modifier.clickable {
                    draft = AdvancedFilterState()
                    onReset()
                })
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = if (draft.actorFilter == "不限") "" else draft.actorFilter,
                    onValueChange = { draft = draft.copy(actorFilter = it.ifBlank { "不限" }) },
                    label = { Text("演員關鍵字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = if (draft.studioFilter == "不限") "" else draft.studioFilter,
                    onValueChange = { draft = draft.copy(studioFilter = it.ifBlank { "不限" }) },
                    label = { Text("片商 / 關鍵字") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    condList.forEach { c ->
                        val sel = c in draft.selectedConditions
                        FilterChip(
                            selected = sel,
                            onClick = {
                                val next = if (sel) draft.selectedConditions - c else draft.selectedConditions + c
                                draft = draft.copy(selectedConditions = next)
                            },
                            label = { Text(c, fontSize = 12.sp) }
                        )
                    }
                }
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    catList.forEach { c ->
                        val sel = c in draft.selectedCategories
                        FilterChip(
                            selected = sel,
                            onClick = {
                                val next = if (sel) draft.selectedCategories - c else draft.selectedCategories + c
                                draft = draft.copy(selectedCategories = next)
                            },
                            label = { Text(c, fontSize = 12.sp) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White),
                onClick = { onApply(draft) }
            ) { Text("搜尋") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = JdbTextSecondary) }
        }
    )
}

private fun VideoCodeEntity.toDetailItem(): DetailItem {
    val noDash = code.replace("-", "")
    return DetailItem(
        code = code,
        title = title.ifBlank { code },
        subtitle = "演員：${actressName.ifBlank { "未知" }}",
        imageUrl = coverUrl,
        pageUrl = detailUrl.ifBlank { sourceSite },
        copyText = if (noDash != code) "$code|$noDash" else code
    )
}
