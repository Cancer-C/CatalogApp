package com.example.avcatalog.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.avcatalog.data.ActressNameResolver
import com.example.avcatalog.data.AvNewsFetcher
import com.example.avcatalog.data.NewsArticle
import com.example.avcatalog.data.NewsArticleDetail
import java.net.URL

private val NewsBg = Color(0xFFFFFFFF)
private val NewsSurface = Color(0xFFF5F6F8)
private val NewsBorder = Color(0xFFEAECEF)
private val NewsBlue = Color(0xFF2F7CF6)
private val NewsTextPrimary = Color(0xFF222222)
private val NewsTextSecondary = Color(0xFF8C939D)

private fun categoryAccentColor(categoryId: String): Color = when (categoryId) {
    "news" -> Color(0xFF2F7CF6)
    "ranking" -> Color(0xFFEF6C00)
    "pedia" -> Color(0xFF00897B)
    "gossip" -> Color(0xFFC2185B)
    else -> NewsBlue
}

private fun sourceAccentColor(sourceId: String): Color = when (sourceId) {
    "avno1tw" -> Color(0xFF2F7CF6)
    "playno1" -> Color(0xFF1976D2)
    "idolblog" -> Color(0xFF5C6BC0)
    "avrankingmtm" -> Color(0xFFEF6C00)
    "zetsubou" -> Color(0xFFE64A19)
    "mygreatjav" -> Color(0xFFF57C00)
    "sfunhk" -> Color(0xFF00897B)
    "avleague" -> Color(0xFF00ACC1)
    "avshuju" -> Color(0xFF2E7D32)
    "panpan" -> Color(0xFFC2185B)
    "clickme" -> Color(0xFFD81B60)
    "jpnightlife" -> Color(0xFF7B1FA2)
    else -> NewsBlue
}

private fun refererOf(url: String): String {
    return runCatching {
        val u = URL(url)
        "${u.protocol}://${u.host}/"
    }.getOrDefault("https://avno1tw.com/")
}

@Composable
fun NewsFeedPanel(
    articles: List<NewsArticle>,
    allArticlesCountByCategory: Map<String, Int>,
    allArticlesCountBySource: Map<String, Int>,
    selectedCategoryId: String,
    selectedSourceId: String,
    isLoading: Boolean,
    updatedAt: String,
    statusNote: String,
    newsQuery: String = "",
    isSearchingNews: Boolean = false,
    onNewsQueryChange: (String) -> Unit = {},
    onSearchNewsOnline: (String) -> Unit = {},
    onSelectCategory: (String) -> Unit,
    onSelectSource: (String) -> Unit,
    onRefresh: () -> Unit,
    onArticleClick: (NewsArticle) -> Unit,
    onSearchKeyword: (String) -> Unit
) {
    val context = LocalContext.current
    val nameResolver = remember(context) { ActressNameResolver.getInstance(context) }
    val visibleSources = remember(selectedCategoryId) {
        AvNewsFetcher.sourcesInCategory(selectedCategoryId)
    }
    val hotNewsKeywords = listOf("新人", "巨乳", "排行", "引退", "三上悠亜", "瀬戸環奈", "河北彩伽")

    Column(modifier = Modifier.fillMaxSize()) {
        // Dedicated News Search Bar (local instant filter + live multi-site search)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(NewsSurface)
                    .border(0.5.dp, NewsBorder, RoundedCornerShape(18.dp))
                    .padding(horizontal = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Search, contentDescription = null, tint = NewsTextSecondary, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                BasicTextField(
                    value = newsQuery,
                    onValueChange = onNewsQueryChange,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (newsQuery.isNotBlank()) onSearchNewsOnline(newsQuery)
                    }),
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(color = NewsTextPrimary, fontSize = 13.sp),
                    decorationBox = { inner ->
                        if (newsQuery.isEmpty()) {
                            Text("搜尋資訊標題、番號、演員或關鍵詞...", color = NewsTextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        inner()
                    }
                )
                if (newsQuery.isNotEmpty()) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "清空資訊搜尋",
                        tint = NewsTextSecondary,
                        modifier = Modifier.size(15.dp).clickable { onNewsQueryChange("") }
                    )
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (isSearchingNews) NewsSurface else NewsBlue)
                    .clickable(enabled = !isSearchingNews && newsQuery.isNotBlank()) {
                        onSearchNewsOnline(newsQuery)
                    }
                    .padding(horizontal = 12.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (isSearchingNews) "搜尋中" else "搜全站",
                    color = if (isSearchingNews) NewsTextSecondary else Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        if (isSearchingNews) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = NewsBlue,
                trackColor = Color(0xFFEBF2FE)
            )
        }

        // Quick hot news keywords strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("熱搜:", color = NewsTextSecondary, fontSize = 11.sp)
            hotNewsKeywords.forEach { kw ->
                val active = newsQuery.equals(kw, ignoreCase = true)
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (active) Color(0xFFEBF2FE) else NewsSurface)
                        .clickable {
                            onNewsQueryChange(kw)
                            onSearchNewsOnline(kw)
                        }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text(kw, color = if (active) NewsBlue else NewsTextSecondary, fontSize = 11.sp)
                }
            }
        }

        // Row 1: Category tabs (全部 / 業界情報 / 排行推薦 / 百科圖鑑 / 八卦娛樂) + Refresh button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                val totalAll = allArticlesCountByCategory.values.sum()
                CategoryTabPill(
                    label = if (totalAll > 0) "全部 ($totalAll)" else "全部",
                    selected = selectedCategoryId == "all",
                    accent = NewsBlue,
                    onClick = { onSelectCategory("all") }
                )
                AvNewsFetcher.CATEGORIES.forEach { cat ->
                    val cnt = allArticlesCountByCategory[cat.id] ?: 0
                    CategoryTabPill(
                        label = if (cnt > 0) "${cat.name} ($cnt)" else cat.name,
                        selected = selectedCategoryId == cat.id,
                        accent = categoryAccentColor(cat.id),
                        onClick = { onSelectCategory(cat.id) }
                    )
                }
            }

            IconButton(
                onClick = onRefresh,
                enabled = !isLoading,
                modifier = Modifier.size(32.dp)
            ) {
                if (isLoading) {
                    CircularProgressIndicator(
                        color = NewsBlue,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "刷新資訊",
                        tint = NewsBlue,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Row 2: Site filter chips scoped to the selected category
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val allSiteLabel = if (selectedCategoryId == "all") "全部站點" else "全部${AvNewsFetcher.categoryNameOf(selectedCategoryId)}"
            SourceFilterChip(
                label = allSiteLabel,
                selected = selectedSourceId == "all",
                accent = categoryAccentColor(selectedCategoryId),
                onClick = { onSelectSource("all") }
            )
            visibleSources.forEach { src ->
                val cnt = allArticlesCountBySource[src.id] ?: 0
                SourceFilterChip(
                    label = if (cnt > 0) "${src.name} ($cnt)" else src.name,
                    selected = selectedSourceId == src.id,
                    accent = sourceAccentColor(src.id),
                    onClick = { onSelectSource(src.id) }
                )
            }
        }

        // Status line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val infoText = when {
                isSearchingNews -> "正在聯網搜尋全站「$newsQuery」相關資訊..."
                isLoading -> "正在聚合 ${AvNewsFetcher.SOURCES.size} 大資訊站最新內容..."
                newsQuery.isNotBlank() -> "資訊搜尋「$newsQuery」命中 ${articles.size} 條（點「搜全站」查更多）"
                statusNote.isNotBlank() -> statusNote
                updatedAt.isNotBlank() -> "當前顯示 ${articles.size} 條 · 更新：$updatedAt"
                else -> "當前顯示 ${articles.size} 條資訊（點擊文章可讀全文並一鍵搜番號）"
            }
            Text(
                text = infoText,
                color = NewsTextSecondary,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }

        if (articles.isEmpty()) {
            val activeSource = remember(selectedSourceId) { AvNewsFetcher.sourceById(selectedSourceId) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = when {
                        isSearchingNews -> "正在各資訊站實時搜尋「$newsQuery」..."
                        isLoading -> "正在拉取 12 大分類資訊站內容..."
                        newsQuery.isNotBlank() -> "本地暫無「$newsQuery」相關資訊，點擊下方「聯網搜全站」抓取"
                        activeSource != null -> "「${activeSource.name}」暫無抓取記錄，可刷新重試或直接打開原站"
                        else -> "當前分類暫無資訊，點擊刷新拉取最新內容"
                    },
                    color = NewsTextSecondary,
                    fontSize = 13.sp
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (newsQuery.isNotBlank()) {
                        Button(
                            onClick = { onSearchNewsOnline(newsQuery) },
                            enabled = !isSearchingNews,
                            colors = ButtonDefaults.buttonColors(containerColor = NewsBlue, contentColor = Color.White)
                        ) {
                            Text(if (isSearchingNews) "搜尋中..." else "聯網搜「$newsQuery」")
                        }
                        OutlinedButton(onClick = { onNewsQueryChange("") }) {
                            Text("清空搜尋")
                        }
                    } else {
                        Button(
                            onClick = onRefresh,
                            enabled = !isLoading,
                            colors = ButtonDefaults.buttonColors(containerColor = NewsBlue, contentColor = Color.White)
                        ) {
                            Text(if (isLoading) "拉取中..." else "立即刷新")
                        }
                        if (activeSource != null) {
                            OutlinedButton(
                                onClick = {
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(activeSource.homeUrl)))
                                    }
                                }
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("打開原站")
                            }
                        }
                    }
                }

                // Direct source portal shortcuts for visible category
                Spacer(modifier = Modifier.height(6.dp))
                Text("直達本分類站點：", color = NewsTextSecondary, fontSize = 11.sp)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    visibleSources.forEach { src ->
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.homeUrl)))
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(src.name, fontSize = 11.sp, color = sourceAccentColor(src.id))
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(articles, key = { it.url }) { article ->
                    val mentionedActresses = remember(article.id, article.title) {
                        val detected = nameResolver.findMentionedActresses("${article.title} ${article.summary}", limit = 2)
                        if (article.sourceId == "avleague" && article.title.length in 2..20 && article.title !in detected) {
                            (listOf(article.title) + detected).take(2)
                        } else {
                            detected
                        }
                    }
                    NewsArticleCard(
                        article = article,
                        mentionedActresses = mentionedActresses,
                        onClick = { onArticleClick(article) },
                        onSearchKeyword = onSearchKeyword
                    )
                }
            }
        }
    }
}

@Composable
private fun CategoryTabPill(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (selected) accent else NewsSurface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            color = if (selected) Color.White else NewsTextPrimary,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun SourceFilterChip(
    label: String,
    selected: Boolean,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) accent.copy(alpha = 0.14f) else NewsBg)
            .border(
                width = if (selected) 1.dp else 0.6.dp,
                color = if (selected) accent else NewsBorder,
                shape = RoundedCornerShape(12.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = if (selected) accent else NewsTextSecondary,
            fontSize = 11.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun NewsArticleCard(
    article: NewsArticle,
    mentionedActresses: List<String>,
    onClick: () -> Unit,
    onSearchKeyword: (String) -> Unit
) {
    val context = LocalContext.current
    val catAccent = categoryAccentColor(article.categoryId)
    val srcAccent = sourceAccentColor(article.sourceId)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(NewsBg)
            .border(0.8.dp, NewsBorder, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(catAccent.copy(alpha = 0.12f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = article.categoryName,
                            color = catAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(srcAccent.copy(alpha = 0.1f))
                            .padding(horizontal = 5.dp, vertical = 1.5.dp)
                    ) {
                        Text(
                            text = article.sourceName,
                            color = srcAccent,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (article.publishedAt.isNotBlank()) {
                        Text(
                            text = article.publishedAt,
                            color = NewsTextSecondary,
                            fontSize = 10.sp
                        )
                    }
                }

                Text(
                    text = article.title,
                    color = NewsTextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 19.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                if (article.summary.isNotBlank()) {
                    Text(
                        text = article.summary,
                        color = NewsTextSecondary,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (article.coverUrl.isNotBlank()) {
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(article.coverUrl)
                        .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                        .addHeader("Referer", refererOf(article.url))
                        .crossfade(true)
                        .build(),
                    contentDescription = article.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 96.dp, height = 74.dp)
                        .clip(RoundedCornerShape(7.dp))
                        .background(NewsSurface)
                )
            }
        }

        // Quick-search chips for extracted JAV codes & mentioned actresses
        if (article.extractedCodes.isNotEmpty() || mentionedActresses.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                article.extractedCodes.take(3).forEach { code ->
                    QuickLookupChip(
                        label = "搜番號 $code",
                        color = NewsBlue,
                        onClick = { onSearchKeyword(code) }
                    )
                }
                mentionedActresses.forEach { actor ->
                    QuickLookupChip(
                        label = "搜演員 $actor",
                        color = Color(0xFF00897B),
                        onClick = { onSearchKeyword(actor) }
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickLookupChip(
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Icon(
            imageVector = Icons.Default.Search,
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(11.dp)
        )
        Text(label, color = color, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun NewsArticleReaderDialog(
    article: NewsArticle,
    onDismiss: () -> Unit,
    onSearchKeyword: (String) -> Unit
) {
    val context = LocalContext.current
    val nameResolver = remember(context) { ActressNameResolver.getInstance(context) }
    val catAccent = categoryAccentColor(article.categoryId)
    val srcAccent = sourceAccentColor(article.sourceId)

    var detail by remember(article.url) {
        mutableStateOf<NewsArticleDetail?>(AvNewsFetcher.getCachedArticleDetail(article.url))
    }
    var isLoading by remember(article.url) { mutableStateOf(detail == null) }

    LaunchedEffect(article.url) {
        if (detail == null) {
            isLoading = true
            detail = runCatching { AvNewsFetcher.fetchArticleDetail(article) }.getOrNull()
            isLoading = false
        }
    }

    val allCodes = remember(article, detail) {
        (article.extractedCodes + detail?.extractedCodes.orEmpty()).distinct().take(8)
    }
    val allActresses = remember(article, detail) {
        val text = buildString {
            append(article.title).append(' ')
            append(article.summary).append(' ')
            detail?.paragraphs?.take(8)?.forEach { append(it).append(' ') }
        }
        val detected = nameResolver.findMentionedActresses(text, limit = 5)
        if (article.sourceId == "avleague" && article.title.length in 2..20 && article.title !in detected) {
            (listOf(article.title) + detected).take(5)
        } else {
            detected
        }
    }
    val displayImages = remember(article, detail) {
        val list = detail?.images.orEmpty()
        if (list.isNotEmpty()) list else listOfNotNull(article.coverUrl.takeIf { it.isNotBlank() })
    }
    val displayParagraphs = remember(article, detail) {
        val list = detail?.paragraphs.orEmpty()
        if (list.isNotEmpty()) list else listOfNotNull(article.summary.takeIf { it.isNotBlank() })
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .fillMaxHeight(0.86f),
            shape = RoundedCornerShape(14.dp),
            color = NewsBg
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(catAccent.copy(alpha = 0.14f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(article.categoryName, color = catAccent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(5.dp))
                                .background(srcAccent.copy(alpha = 0.12f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(article.sourceName, color = srcAccent, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                        if (article.publishedAt.isNotBlank()) {
                            Text(article.publishedAt, color = NewsTextSecondary, fontSize = 11.sp)
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = NewsTextSecondary)
                    }
                }
                HorizontalDivider(color = NewsBorder, thickness = 0.5.dp)

                // Scrollable body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = article.title,
                        color = NewsTextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 23.sp
                    )

                    if (allCodes.isNotEmpty() || allActresses.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allCodes.forEach { code ->
                                QuickLookupChip(
                                    label = "搜番號 $code",
                                    color = NewsBlue,
                                    onClick = {
                                        onDismiss()
                                        onSearchKeyword(code)
                                    }
                                )
                            }
                            allActresses.forEach { actor ->
                                QuickLookupChip(
                                    label = "搜演員 $actor",
                                    color = Color(0xFF00897B),
                                    onClick = {
                                        onDismiss()
                                        onSearchKeyword(actor)
                                    }
                                )
                            }
                        }
                    }

                    if (isLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(
                                color = NewsBlue,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("正在載入原文內容與圖片...", color = NewsTextSecondary, fontSize = 12.sp)
                        }
                    }

                    displayImages.firstOrNull()?.let { firstImg ->
                        AsyncImage(
                            model = ImageRequest.Builder(context)
                                .data(firstImg)
                                .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                                .addHeader("Referer", refererOf(article.url))
                                .crossfade(true)
                                .build(),
                            contentDescription = article.title,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 120.dp, max = 320.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(NewsSurface)
                        )
                    }

                    displayParagraphs.forEach { para ->
                        Text(
                            text = para,
                            color = NewsTextPrimary,
                            fontSize = 14.sp,
                            lineHeight = 22.sp
                        )
                    }

                    if (displayImages.size > 1) {
                        displayImages.drop(1).take(8).forEach { imgUrl ->
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(imgUrl)
                                    .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
                                    .addHeader("Referer", refererOf(article.url))
                                    .crossfade(true)
                                    .build(),
                                contentDescription = null,
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 100.dp, max = 340.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(NewsSurface)
                            )
                        }
                    }
                }

                HorizontalDivider(color = NewsBorder, thickness = 0.5.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("關閉", color = NewsTextSecondary)
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Button(
                        colors = ButtonDefaults.buttonColors(containerColor = NewsBlue, contentColor = Color.White),
                        onClick = {
                            runCatching {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(article.url)))
                            }
                        }
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("瀏覽器打開")
                    }
                }
            }
        }
    }
}
