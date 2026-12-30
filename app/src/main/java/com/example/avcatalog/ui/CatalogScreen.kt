package com.example.avcatalog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.avcatalog.data.ActressEntity
import com.example.avcatalog.data.VideoCodeEntity

private val JdbBg = Color(0xFFFFFFFF)
private val JdbSurface = Color(0xFFF5F6F8)
private val JdbBorder = Color(0xFFEAECEF)
private val JdbBlue = Color(0xFF2F7CF6)
private val JdbBlueSoft = Color(0xFFEBF2FE)
private val JdbTextPrimary = Color(0xFF222222)
private val JdbTextSecondary = Color(0xFF8C939D)
private val JdbBadgeRed = Color(0xFFE53935)
private val JdbBadgeOrange = Color(0xFFEF6C00)

private data class DetailItem(
    val code: String,
    val title: String,
    val subtitle: String,
    val imageUrl: String,
    val pageUrl: String,
    val copyText: String
)

private data class AdvancedFilterState(
    val minRating: String = "不限",
    val maxRating: String = "不限",
    val actorFilter: String = "不限",
    val studioFilter: String = "不限",
    val seriesFilter: String = "不限",
    val directorFilter: String = "不限",
    val publisherFilter: String = "不限",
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
    onExportJson: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    // 0: 首頁, 1: 排行榜, 2: 類別, 3: 演員, 4: 我的
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var searchText by rememberSaveable { mutableStateOf("") }

    // 首頁狀態
    var homeSection by rememberSaveable { mutableStateOf("全部") } // 全部 / 我的關注
    var followChip by rememberSaveable { mutableStateOf("字幕") }
    var sortDesc by rememberSaveable { mutableStateOf(true) }

    // 排行榜狀態
    val rankDomains = listOf("TOP250", "看熱播", "有碼", "無碼", "歐美", "FC2")
    val rankPeriods = listOf("日榜", "周榜", "月榜", "演員月榜")
    var rankDomain by rememberSaveable { mutableStateOf("有碼") }
    var rankPeriod by rememberSaveable { mutableStateOf("日榜") }

    // 類別狀態
    val categoryDomains = listOf("有碼", "無碼", "歐美", "FC2", "動漫")
    var categoryDomain by rememberSaveable { mutableStateOf("有碼") }
    var showAdvancedSheet by remember { mutableStateOf(false) }
    var advFilter by remember { mutableStateOf(AdvancedFilterState()) }

    // 演員狀態
    val actorDomains = listOf("推薦", "有碼(女)", "有碼(男)", "無碼", "歐美(女)")
    var actorDomain by rememberSaveable { mutableStateOf("推薦") }

    // 我的狀態
    val favorites = remember { mutableStateListOf<String>() }
    val watchHistory = remember { mutableStateListOf<String>() }
    var mineNotice by remember { mutableStateOf("") }

    // 詳情弹窗
    var detailItem by remember { mutableStateOf<DetailItem?>(null) }

    val queryLower = searchText.trim().lowercase()

    val filteredCodes = remember(
        codes, queryLower, selectedTab, homeSection, followChip, sortDesc,
        rankDomain, rankPeriod, categoryDomain, advFilter
    ) {
        val base = codes.filter { item ->
            val qOk = queryLower.isEmpty() ||
                item.code.lowercase().contains(queryLower) ||
                item.actressName.lowercase().contains(queryLower) ||
                item.title.lowercase().contains(queryLower) ||
                item.category.lowercase().contains(queryLower)
            if (!qOk) return@filter false

            if (selectedTab == 0 && homeSection == "我的關注") {
                val chipOk = when (followChip) {
                    "字幕" -> item.title.contains("中字") || item.category.contains("字幕")
                    "可播放" -> item.detailUrl.isNotBlank() || item.sourceSite.isNotBlank()
                    "有碼" -> !item.category.contains("無碼")
                    "可下載" -> item.coverUrl.isNotBlank()
                    "巨乳" -> item.title.contains("巨乳") || item.category.contains("巨乳")
                    "無碼" -> item.category.contains("無碼")
                    else -> true
                }
                if (!chipOk) return@filter false
            }

            if (selectedTab == 2) {
                if (advFilter.actorFilter != "不限" && !item.actressName.contains(advFilter.actorFilter)) return@filter false
                if (advFilter.studioFilter != "不限" && !item.title.contains(advFilter.studioFilter)) return@filter false
                if (advFilter.selectedCategories.isNotEmpty() &&
                    advFilter.selectedCategories.none { item.category.contains(it) || item.title.contains(it) }
                ) return@filter false
                if ("可播放" in advFilter.selectedConditions && item.detailUrl.isBlank() && item.sourceSite.isBlank()) {
                    return@filter false
                }
                if ("含磁鏈" in advFilter.selectedConditions && item.code.isBlank()) return@filter false
            }
            true
        }
        if (sortDesc || advFilter.sortBy == "發行日期") base.reversed() else base
    }

    val filteredActresses = remember(actresses, queryLower, actorDomain) {
        actresses.filter { item ->
            val qOk = queryLower.isEmpty() ||
                item.name.lowercase().contains(queryLower) ||
                item.tags.lowercase().contains(queryLower) ||
                item.notes.lowercase().contains(queryLower)
            val domOk = when (actorDomain) {
                "無碼" -> item.tags.contains("無碼")
                "有碼(男)" -> item.tags.contains("男優")
                "歐美(女)" -> item.tags.contains("歐美")
                else -> true
            }
            qOk && domOk
        }
    }

    Scaffold(
        containerColor = JdbBg,
        topBar = {
            if (selectedTab != 4) {
                TopSearchHeader(
                    query = searchText,
                    onQueryChange = { searchText = it },
                    onOpenFetch = onOpenFetch
                )
            } else {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = JdbBg),
                    title = { Text("我的", fontWeight = FontWeight.Bold, fontSize = 18.sp) },
                    actions = {
                        IconButton(onClick = onImportJson) {
                            Icon(Icons.Default.Upload, contentDescription = "匯入")
                        }
                        IconButton(onClick = onExportJson) {
                            Icon(Icons.Default.Download, contentDescription = "匯出")
                        }
                    }
                )
            }
        },
        bottomBar = {
            Column {
                HorizontalDivider(color = JdbBorder, thickness = 0.5.dp)
                NavigationBar(containerColor = JdbBg, tonalElevation = 0.dp) {
                    val navItems = listOf(
                        Triple(0, "首頁", Icons.Default.Home),
                        Triple(1, "排行榜", Icons.Default.EmojiEvents),
                        Triple(2, "類別", Icons.Default.Category),
                        Triple(3, "演員", Icons.Default.Person),
                        Triple(4, "我的", Icons.Outlined.PersonOutline)
                    )
                    navItems.forEach { (idx, label, icon) ->
                        val selected = selectedTab == idx
                        NavigationBarItem(
                            selected = selected,
                            onClick = { selectedTab = idx },
                            icon = { Icon(icon, contentDescription = label, modifier = Modifier.size(21.dp)) },
                            label = { Text(label, fontSize = 10.sp, maxLines = 1) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = JdbBlue,
                                selectedTextColor = JdbBlue,
                                indicatorColor = Color.Transparent,
                                unselectedIconColor = JdbTextSecondary,
                                unselectedTextColor = JdbTextSecondary
                            )
                        )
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
            when (selectedTab) {
                0 -> HomeTabContent(
                    codes = filteredCodes,
                    allCodesCount = codes.size,
                    homeSection = homeSection,
                    onHomeSectionChange = { homeSection = it },
                    followChip = followChip,
                    onFollowChipChange = { followChip = it },
                    sortDesc = sortDesc,
                    onToggleSort = { sortDesc = !sortDesc },
                    onOpenFetch = onOpenFetch,
                    onCardClick = { item ->
                        watchHistory.remove(item.code)
                        watchHistory.add(0, item.code)
                        detailItem = item.toDetailItem()
                    }
                )

                1 -> RankTabContent(
                    domains = rankDomains,
                    selectedDomain = rankDomain,
                    onSelectDomain = { rankDomain = it },
                    periods = rankPeriods,
                    selectedPeriod = rankPeriod,
                    onSelectPeriod = { rankPeriod = it },
                    codes = filteredCodes,
                    onOpenFilter = { showAdvancedSheet = true },
                    onCardClick = { detailItem = it.toDetailItem() }
                )

                2 -> CategoryTabContent(
                    domains = categoryDomains,
                    selectedDomain = categoryDomain,
                    onSelectDomain = { categoryDomain = it },
                    codes = filteredCodes,
                    sortDesc = sortDesc,
                    onToggleSort = { sortDesc = !sortDesc },
                    onOpenFilter = { showAdvancedSheet = true },
                    onCardClick = { detailItem = it.toDetailItem() }
                )

                3 -> ActorTabContent(
                    domains = actorDomains,
                    selectedDomain = actorDomain,
                    onSelectDomain = { actorDomain = it },
                    actresses = filteredActresses,
                    onReset = {
                        actorDomain = "推薦"
                        searchText = ""
                    },
                    onActorClick = { actor ->
                        detailItem = DetailItem(
                            code = if (actor.isAmateur) "素人" else "演員",
                            title = actor.name,
                            subtitle = "標籤：${actor.tags.ifBlank { "未分類" }}  ${actor.notes}".trim(),
                            imageUrl = actor.avatarUrl,
                            pageUrl = actor.sourceSite,
                            copyText = actor.name
                        )
                    }
                )

                else -> MineTabContent(
                    actressesCount = actresses.size,
                    codesCount = codes.size,
                    favoritesCount = favorites.size,
                    historyCount = watchHistory.size,
                    statsUrl = statsUrl,
                    lastSyncedAt = lastSyncedAt,
                    statusMessage = statusMessage,
                    mineNotice = mineNotice,
                    onSyncOnline = onSyncOnline,
                    onImportJson = onImportJson,
                    onExportJson = onExportJson,
                    onItemAction = { label ->
                        mineNotice = when (label) {
                            "我的關注" -> {
                                homeSection = "我的關注"
                                selectedTab = 0
                                ""
                            }
                            "近期瀏覽" -> {
                                selectedTab = 0
                                "已切換至首頁，最近瀏覽 ${watchHistory.size} 條"
                            }
                            else -> "$label：本地端已記錄（需後端/帳號服務的項目僅作入口）"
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
        AlertDialog(
            containerColor = JdbBg,
            onDismissRequest = { detailItem = null },
            title = {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.code, color = JdbBlue, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(item.title, maxLines = 2, overflow = TextOverflow.Ellipsis, fontSize = 16.sp)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (item.imageUrl.isNotBlank()) {
                        AsyncImage(
                            model = item.imageUrl,
                            contentDescription = item.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 230.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(JdbSurface)
                        )
                    }
                    Text(item.subtitle, color = JdbTextSecondary, fontSize = 13.sp)
                    if (item.pageUrl.isNotBlank()) {
                        Text(item.pageUrl, color = JdbTextSecondary, fontSize = 11.sp, maxLines = 2)
                    }
                }
            },
            confirmButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            if (isFav) favorites.remove(item.code) else favorites.add(item.code)
                        }
                    ) {
                        Text(if (isFav) "已收藏" else "收藏", color = JdbBlue)
                    }
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(item.copyText))
                            detailItem = null
                        }
                    ) {
                        Text("複製磁鏈/番號", color = JdbBlue)
                    }
                    if (item.pageUrl.startsWith("http")) {
                        Button(
                            colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White),
                            onClick = {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.pageUrl)))
                                detailItem = null
                            }
                        ) {
                            Text("打開")
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { detailItem = null }) { Text("關閉", color = JdbTextSecondary) }
            }
        )
    }
}

@Composable
private fun TopSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenFetch: () -> Unit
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
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(color = JdbTextPrimary, fontSize = 14.sp),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text("輸入演員或番號等關鍵字", color = JdbTextSecondary, fontSize = 13.sp, maxLines = 1)
                        }
                        inner()
                    }
                )
            }
            TextButton(onClick = onOpenFetch, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)) {
                Text("檢索", color = JdbBlue, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
            }
        }
    }
}

@Composable
private fun HomeTabContent(
    codes: List<VideoCodeEntity>,
    allCodesCount: Int,
    homeSection: String,
    onHomeSectionChange: (String) -> Unit,
    followChip: String,
    onFollowChipChange: (String) -> Unit,
    sortDesc: Boolean,
    onToggleSort: () -> Unit,
    onOpenFetch: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit
) {
    val quickActions = listOf(
        "公告", "看熱播", "手氣不錯", "AV資訊", "識片", "找磁鏈", "識演員", "識影片", "系列", "片商", "導演"
    )
    val followChips = listOf("字幕", "可播放", "有碼", "可下載", "巨乳", "無碼")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 16.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                quickActions.forEach { label ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.clickable {
                            if (label == "找磁鏈" || label == "識片" || label == "識演員") {
                                onOpenFetch()
                            } else {
                                onHomeSectionChange(if (homeSection == "全部") "我的關注" else "全部")
                            }
                        }
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(JdbBlueSoft),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Bolt, contentDescription = label, tint = JdbBlue, modifier = Modifier.size(20.dp))
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(label, fontSize = 11.sp, color = JdbTextPrimary)
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf("全部" to "佳片推薦 ($allCodesCount)", "我的關注" to "我的關注").forEach { (key, title) ->
                        val active = homeSection == key
                        Text(
                            text = title,
                            fontSize = 15.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                            color = if (active) JdbTextPrimary else JdbTextSecondary,
                            modifier = Modifier.clickable { onHomeSectionChange(key) }
                        )
                    }
                }
                Text(
                    text = if (sortDesc) "更新時間倒序↓" else "更新時間正序↑",
                    color = JdbBlue,
                    fontSize = 12.sp,
                    modifier = Modifier.clickable { onToggleSort() }
                )
            }
        }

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("暫無影片數據", color = JdbTextSecondary, fontSize = 14.sp)
                    Button(
                        onClick = onOpenFetch,
                        colors = ButtonDefaults.buttonColors(containerColor = JdbBlue, contentColor = Color.White)
                    ) {
                        Text("去檢索並入庫")
                    }
                }
            }
        } else {
            val rows = codes.chunked(2)
            items(rows) { rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowItems.forEach { item ->
                        MovieTwoColCard(
                            item = item,
                            rankNumber = null,
                            modifier = Modifier.weight(1f),
                            onClick = { onCardClick(item) }
                        )
                    }
                    if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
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
    codes: List<VideoCodeEntity>,
    onOpenFilter: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            domains.forEach { d ->
                val active = d == selectedDomain
                Text(
                    text = d,
                    color = if (active) JdbTextPrimary else JdbTextSecondary,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier.clickable { onSelectDomain(d) }
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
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
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(bottom = 12.dp)
        ) {
            val rows = codes.chunked(2)
            itemsIndexed(rows) { idx, rowItems ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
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
        BottomActionStrip(leftText = "篩選", rightText = null, onLeftClick = onOpenFilter, onRightClick = {})
    }
}

@Composable
private fun CategoryTabContent(
    domains: List<String>,
    selectedDomain: String,
    onSelectDomain: (String) -> Unit,
    codes: List<VideoCodeEntity>,
    sortDesc: Boolean,
    onToggleSort: () -> Unit,
    onOpenFilter: () -> Unit,
    onCardClick: (VideoCodeEntity) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            domains.forEach { d ->
                val active = d == selectedDomain
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.clickable { onSelectDomain(d) }
                ) {
                    Text(
                        d,
                        color = if (active) JdbTextPrimary else JdbTextSecondary,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Normal
                    )
                    if (active) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Box(modifier = Modifier.size(width = 18.dp, height = 2.dp).background(
