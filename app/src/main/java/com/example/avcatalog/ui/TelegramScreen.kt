package com.example.avcatalog.ui

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.avcatalog.data.TelegramManager
import com.example.avcatalog.data.TgAuthStage
import com.example.avcatalog.data.TgVideoItem
import java.io.File
import java.util.Locale

private val TgBg = Color(0xFFFFFFFF)
private val TgSurface = Color(0xFFF5F6F8)
private val TgBlue = Color(0xFF2F7CF6)
private val TgBlueSoft = Color(0xFFEBF2FE)
private val TgBorder = Color(0xFFEAECEF)
private val TgTextPrimary = Color(0xFF222222)
private val TgTextSecondary = Color(0xFF6B7280)

private fun formatTgSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    val gb = mb / 1024.0
    return if (gb >= 1.0) String.format(Locale.US, "%.2f GB", gb)
    else String.format(Locale.US, "%.0f MB", mb.coerceAtLeast(1.0))
}

private fun formatTgDuration(sec: Int): String {
    if (sec <= 0) return ""
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    else String.format(Locale.US, "%02d:%02d", m, s)
}

@Composable
fun TelegramScreen(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val state by TelegramManager.state.collectAsState()

    var showSettings by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedChipChatId by remember { mutableStateOf<Long?>(null) }
    var playingItem by remember { mutableStateOf<LocalVideoItem?>(null) }
    var playingFileId by remember { mutableIntStateOf(0) }
    var localError by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        TelegramManager.initializeIfSaved(context)
    }

    // Automatically open settings if not yet configured or logged out
    LaunchedEffect(state.stage) {
        if (state.stage == TgAuthStage.NOT_CONFIGURED ||
            state.stage == TgAuthStage.WAIT_PHONE ||
            state.stage == TgAuthStage.WAIT_CODE ||
            state.stage == TgAuthStage.WAIT_QR ||
            state.stage == TgAuthStage.WAIT_PASSWORD
        ) {
            showSettings = true
        } else if (state.stage == TgAuthStage.READY && state.videos.isEmpty() && !state.isSearching && state.channels.isNotEmpty()) {
            TelegramManager.searchVideos(searchQuery, selectedChipChatId)
        }
    }

    // Active Media3 player (pure online stream, cleans temp fragments on exit)
    playingItem?.let { item ->
        LocalVideoPlayerDialog(
            queue = listOf(item),
            initialIndex = 0,
            onDismiss = {
                val fid = playingFileId
                playingItem = null
                playingFileId = 0
                if (fid > 0) {
                    TelegramManager.stopOnlineStream(context, fid)
                }
            }
        )
        return
    }

    BackHandler {
        if (showSettings && state.stage == TgAuthStage.READY) {
            showSettings = false
        } else {
            onDismiss()
        }
    }

    if (showSettings) {
        TelegramSettingsPage(
            state = state,
            onBack = {
                if (state.stage == TgAuthStage.READY) showSettings = false else onDismiss()
            }
        )
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = TgBg) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TgTextPrimary)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("Telegram 頻道", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TgTextPrimary)
                    if (state.accountLabel.isNotBlank()) {
                        Text(state.accountLabel, fontSize = 11.sp, color = TgTextSecondary)
                    }
                }
                IconButton(onClick = {
                    TelegramManager.loadChannels()
                    TelegramManager.searchVideos(searchQuery, selectedChipChatId)
                }) {
                    Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = TgTextSecondary)
                }
                IconButton(onClick = { showSettings = true }) {
                    Icon(Icons.Default.Settings, contentDescription = "設置", tint = TgTextSecondary)
                }
            }
            HorizontalDivider(color = TgBorder, thickness = 0.5.dp)

            // Search bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("輸入番號搜索（如 SSIS-123）", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = {
                                searchQuery = ""
                                TelegramManager.searchVideos("", selectedChipChatId)
                            }) {
                                Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = TgBlue,
                        unfocusedBorderColor = TgBorder,
                        focusedContainerColor = TgSurface,
                        unfocusedContainerColor = TgSurface
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = { TelegramManager.searchVideos(searchQuery, selectedChipChatId) },
                    colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("搜索", fontSize = 13.sp)
                }
            }

            // Active buffering bar
            if (state.activeDownloadFileId != 0 && state.activeDownloadTotal > 0L) {
                val frac = (state.activeDownloadBytes.toFloat() / state.activeDownloadTotal.toFloat()).coerceIn(0f, 1f)
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp)) {
                    LinearProgressIndicator(
                        progress = { frac },
                        color = TgBlue,
                        trackColor = TgBlueSoft,
                        modifier = Modifier.fillMaxWidth().height(3.dp)
                    )
                    Text(
                        text = "${state.statusText} (${formatTgSize(state.activeDownloadBytes)} / ${formatTgSize(state.activeDownloadTotal)})",
                        fontSize = 11.sp,
                        color = TgBlue
                    )
                }
            } else if (state.statusText.isNotBlank() || localError.isNotBlank()) {
                Text(
                    text = localError.ifBlank { state.statusText },
                    fontSize = 12.sp,
                    color = if (localError.isNotBlank()) Color(0xFFD32F2F) else TgTextSecondary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            // Video list
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    state.isSearching || state.isLoadingChats -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = TgBlue, modifier = Modifier.size(30.dp))
                        }
                    }

                    state.videos.isEmpty() -> {
                        Box(modifier = Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Send, contentDescription = null, tint = TgTextSecondary.copy(alpha = 0.4f), modifier = Modifier.size(44.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("暫未找到視頻，可輸入番號搜索或前往設置勾選頻道", fontSize = 13.sp, color = TgTextSecondary)
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(state.videos, key = { it.id }) { item ->
                                val isThisDownloading = state.activeDownloadFileId == item.fileId
                                TgVideoRow(
                                    item = item,
                                    isDownloading = isThisDownloading,
                                    onWatchOnline = {
                                        localError = ""
                                        TelegramManager.prepareOnlineStream(
                                            item = item,
                                            onReadyToPlay = { streamUrl ->
                                                playingFileId = item.fileId
                                                playingItem = LocalVideoItem(
                                                    id = "tg_${item.id}",
                                                    title = item.title,
                                                    uri = Uri.parse(streamUrl),
                                                    durationMs = item.durationSec * 1000L,
                                                    sizeBytes = item.sizeBytes,
                                                    modifiedMs = System.currentTimeMillis(),
                                                    folderName = item.chatTitle,
                                                    isOfflineDownload = false
                                                )
                                            },
                                            onError = { err -> localError = err }
                                        )
                                    },
                                    onDownload = {
                                        localError = ""
                                        TelegramManager.downloadVideoToLocal(
                                            context = context,
                                            item = item,
                                            onComplete = { /* statusText updated in state */ },
                                            onError = { err -> localError = err }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Bottom cache status strip
            HorizontalDivider(color = TgBorder, thickness = 0.5.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(TgSurface)
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "純在線觀看 · 退出自動清緩存（目前 ${formatTgSize(state.cacheSizeBytes).ifBlank { "0 MB" }}）",
                    fontSize = 12.sp,
                    color = TgTextSecondary
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { TelegramManager.clearCache(context) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "清理緩存", tint = TgBlue, modifier = Modifier.size(16.dp))
                    Text("清理", fontSize = 12.sp, color = TgBlue, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun TgVideoRow(
    item: TgVideoItem,
    isDownloading: Boolean,
    onWatchOnline: () -> Unit,
    onDownload: () -> Unit
) {
    var thumbPath by remember(item.id) { mutableStateOf(item.thumbLocalPath) }
    val thumbBitmap = remember(thumbPath) {
        if (thumbPath.isNotBlank() && File(thumbPath).exists()) {
            runCatching { android.graphics.BitmapFactory.decodeFile(thumbPath) }.getOrNull()
        } else null
    }

    LaunchedEffect(item.id, item.thumbFileId) {
        if (thumbPath.isBlank() || !File(thumbPath).exists()) {
            if (item.thumbFileId > 0) {
                TelegramManager.downloadThumbnail(item.thumbFileId) { p ->
                    thumbPath = p
                }
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(TgSurface)
            .clickable(enabled = !item.isProtected, onClick = onWatchOnline)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(116.dp)
                .height(70.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF334155)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbBitmap != null) {
                androidx.compose.foundation.Image(
                    bitmap = thumbBitmap.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = if (item.isProtected) Icons.Default.Lock else Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp)
                )
            }
            val dur = formatTgDuration(item.durationSec)
            if (dur.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xBB000000))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(dur, color = Color.White, fontSize = 10.sp)
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = TgTextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(3.dp))
            val meta = listOf(item.chatTitle, formatTgSize(item.sizeBytes), "MP4")
                .filter { it.isNotBlank() }
                .joinToString(" · ")
            Text(meta, fontSize = 11.sp, color = TgTextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (item.isProtected) Color(0xFFE5E7EB) else TgBlue)
                        .clickable(enabled = !item.isProtected, onClick = onWatchOnline)
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = if (item.isProtected) "受保護" else "在線觀看",
                        color = if (item.isProtected) TgTextSecondary else Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (!item.isProtected) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (isDownloading) TgBlueSoft else Color(0xFFE8EEF5))
                            .clickable(enabled = !isDownloading, onClick = onDownload)
                            .padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (isDownloading) "下載中..." else "下載",
                            color = TgBlue,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelegramSettingsPage(
    state: com.example.avcatalog.data.TgUiState,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    var apiIdText by remember { mutableStateOf(TelegramManager.getSavedApiId(context)) }
    var apiHashText by remember { mutableStateOf(TelegramManager.getSavedApiHash(context)) }
    var phoneText by remember { mutableStateOf("") }
    var codeText by remember { mutableStateOf("") }
    var passwordText by remember { mutableStateOf("") }
    var batchText by remember { mutableStateOf("") }

    Surface(modifier = Modifier.fillMaxSize(), color = TgBg) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = TgTextPrimary)
                }
                Text("Telegram 連接設置", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = TgTextPrimary)
            }
            HorizontalDivider(color = TgBorder, thickness = 0.5.dp)

            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Onboarding card
                Surface(
                    color = TgBlueSoft,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier.size(36.dp).clip(CircleShape).background(Color.White),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Send, contentDescription = null, tint = TgBlue, modifier = Modifier.size(20.dp))
                        }
                        Text(
                            text = if (state.stage == TgAuthStage.READY) "已連接（${state.accountLabel}）" else "首次登錄（僅需一次）",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = TgTextPrimary
                        )
                        Text(
                            text = "登入後加密保存於本機私有目錄，不寫入程式碼，下次自動免登錄。",
                            fontSize = 12.sp,
                            color = TgTextSecondary,
                            lineHeight = 18.sp
                        )
                    }
                }

                if (state.statusText.isNotBlank()) {
                    Text(state.statusText, fontSize = 12.sp, color = TgBlue)
                }

                if (state.stage != TgAuthStage.READY) {
                    OutlinedTextField(
                        value = apiIdText,
                        onValueChange = { apiIdText = it.filter { c -> c.isDigit() } },
                        label = { Text("API ID（my.telegram.org 申請）") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = apiHashText,
                        onValueChange = { apiHashText = it },
                        label = { Text("API Hash") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (state.stage == TgAuthStage.NOT_CONFIGURED || state.stage == TgAuthStage.ERROR || state.stage == TgAuthStage.CLOSED) {
                        Button(
                            onClick = {
                                val id = apiIdText.trim().toIntOrNull() ?: 0
                                TelegramManager.configureAndStart(context, id, apiHashText)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("初始化並連接", fontSize = 14.sp)
                        }
                    }

                    if (state.stage == TgAuthStage.WAIT_PHONE) {
                        OutlinedTextField(
                            value = phoneText,
                            onValueChange = { phoneText = it },
                            label = { Text("手機號碼（含區號，如 +86... / +886...）") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { TelegramManager.sendPhone(phoneText) },
                            colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("發送驗證碼", fontSize = 14.sp)
                        }
                        OutlinedButton(
                            onClick = { TelegramManager.requestQrLogin() },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("免驗證碼：一鍵跳轉官方 Telegram 授權登入", fontSize = 13.sp, color = TgBlue)
                        }
                    }

                    if (state.stage == TgAuthStage.WAIT_CODE) {
                        Text(
                            text = "提示：若你手機/電腦已登入官方 Telegram，驗證碼會發在官方 App 內的「Telegram」系統聊天裡（不是手機短信）。若收不到，可點下方重發或改用免驗證碼一鍵授權。",
                            fontSize = 12.sp,
                            color = TgTextSecondary,
                            lineHeight = 17.sp
                        )
                        OutlinedTextField(
                            value = codeText,
                            onValueChange = { codeText = it },
                            label = { Text("驗證碼") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { TelegramManager.sendCode(codeText) },
                            colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("登入並連接", fontSize = 14.sp)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { TelegramManager.resendCode() },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("重發 / 轉短信", fontSize = 12.sp, color = TgBlue)
                            }
                            OutlinedButton(
                                onClick = { TelegramManager.resetAuth(context) },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text("換號 / 免驗證碼", fontSize = 12.sp, color = TgTextSecondary)
                            }
                        }
                    }

                    if (state.stage == TgAuthStage.WAIT_QR) {
                        var qrNotice by remember(state.qrLoginLink) { mutableStateOf("") }
                        var qrSecondsLeft by remember(state.qrLoginLink) { mutableIntStateOf(28) }
                        LaunchedEffect(state.qrLoginLink) {
                            qrSecondsLeft = 28
                            while (qrSecondsLeft > 0) {
                                kotlinx.coroutines.delay(1000L)
                                qrSecondsLeft--
                            }
                            TelegramManager.requestQrLogin()
                        }
                        val qrBitmap = remember(state.qrLoginLink) {
                            val link = state.qrLoginLink
                            if (link.isBlank()) {
                                null
                            } else {
                                runCatching {
                                    val size = 480
                                    val matrix = com.google.zxing.qrcode.QRCodeWriter().encode(
                                        link,
                                        com.google.zxing.BarcodeFormat.QR_CODE,
                                        size,
                                        size
                                    )
                                    val bmp = android.graphics.Bitmap.createBitmap(
                                        size,
                                        size,
                                        android.graphics.Bitmap.Config.RGB_565
                                    )
                                    val pixels = IntArray(size * size)
                                    for (y in 0 until size) {
                                        val offset = y * size
                                        for (x in 0 until size) {
                                            pixels[offset + x] = if (matrix.get(x, y)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
                                        }
                                    }
                                    bmp.setPixels(pixels, 0, size, 0, 0, size, size)
                                    bmp
                                }.getOrNull()
                            }
                        }

                        if (qrBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White)
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = qrBitmap.asImageBitmap(),
                                        contentDescription = "Telegram 登入二維碼",
                                        modifier = Modifier.size(210.dp)
                                    )
                                    Text(
                                        text = "二維碼剩餘有效時間 ${qrSecondsLeft}s（自動刷新，請在過期前用另一台設備的 Telegram → 設置 → 設備 → 連接桌面設備 掃碼）",
                                        fontSize = 11.sp,
                                        color = TgTextSecondary
                                    )
                                }
                            }
                        }

                        if (qrNotice.isNotBlank()) {
                            Text(
                                text = qrNotice,
                                fontSize = 12.sp,
                                color = Color(0xFF1B8A5A),
                                lineHeight = 17.sp
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    TelegramManager.requestQrLogin()
                                    qrNotice = "已刷新二維碼，請在 25 秒內掃碼或複製連結登入！"
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("刷新二維碼", fontSize = 13.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    val link = state.qrLoginLink
                                    if (link.isNotBlank()) {
                                        val cm = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                                        cm?.setPrimaryClip(android.content.ClipData.newPlainText("tg_login", link))
                                        qrNotice = "已複製最新連結！請在 ${qrSecondsLeft} 秒內貼到 Telegram 收藏夾點擊"
                                    }
                                },
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text("複製授權連結", fontSize = 13.sp, color = TgBlue)
                            }
                        }

                        OutlinedButton(
                            onClick = { TelegramManager.resetAuth(context) },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("返回手機號驗證碼登入", fontSize = 13.sp, color = TgTextSecondary)
                        }
                    }

                    if (state.stage == TgAuthStage.WAIT_PASSWORD) {
                        OutlinedTextField(
                            value = passwordText,
                            onValueChange = { passwordText = it },
                            label = { Text("兩步驗證密碼") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { TelegramManager.sendPassword(passwordText) },
                            colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("驗證並登入", fontSize = 14.sp)
                        }
                    }
                } else {
                    HorizontalDivider(color = TgBorder, thickness = 0.5.dp)
                    Text("批量導入頻道（每行一個）", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = TgTextPrimary)
                    OutlinedTextField(
                        value = batchText,
                        onValueChange = { batchText = it },
                        placeholder = { Text("支援 -1001234567890、@username 或 https://t.me/username", fontSize = 12.sp) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            TelegramManager.importChannelsBatch(context, batchText) { ok, _ ->
                                if (ok > 0) batchText = ""
                            }
                        },
                        enabled = batchText.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = TgBlue, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("批量導入並加入搜索", fontSize = 13.sp)
                    }

                    HorizontalDivider(color = TgBorder, thickness = 0.5.dp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.selectedChatIds.isEmpty()) "全部已加入群組/頻道（默認全局搜索）" else "已指定 ${state.selectedChatIds.size} 個頻道",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = TgTextPrimary
                        )
                        IconButton(onClick = { TelegramManager.loadChannels() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新頻道", tint = TgBlue)
                        }
                    }

                    state.channels.forEach { ch ->
                        val checked = ch.id in state.selectedChatIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(TgSurface)
                                .clickable { TelegramManager.toggleChannelSelection(context, ch.id) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { TelegramManager.toggleChannelSelection(context, ch.id) },
                                colors = CheckboxDefaults.colors(checkedColor = TgBlue)
                            )
                            Icon(
                                imageVector = if (ch.isSavedMessages) Icons.Default.Bookmark else Icons.Default.Send,
                                contentDescription = null,
                                tint = TgBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ch.title, fontSize = 13.sp, color = TgTextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = if (ch.hasProtectedContent) "已開啟內容保護" else "ID: ${ch.id}",
                                    fontSize = 11.sp,
                                    color = if (ch.hasProtectedContent) Color(0xFFD97706) else TgTextSecondary
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { TelegramManager.logout(context) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("登出 Telegram 帳號", color = Color(0xFFD32F2F))
                    }
                }

                Text(
                    text = "播放器直接調用內置 Media3，無網頁、無廣告、無驗證碼",
                    fontSize = 11.sp,
                    color = TgTextSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }
}
