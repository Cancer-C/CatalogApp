package com.example.avcatalog.ui

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Size
import android.widget.VideoView
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val LocalVideoBlue = Color(0xFF1976D2)
private val LocalVideoBg = Color(0xFFFFFFFF)
private val LocalVideoSurface = Color(0xFFF5F6F8)
private val LocalVideoBorder = Color(0xFFE5E7EB)
private val LocalVideoTextPrimary = Color(0xFF1F2329)
private val LocalVideoTextSecondary = Color(0xFF6B7280)

private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "flv", "wmv", "3gp")

data class LocalVideoItem(
    val id: String,
    val title: String,
    val uri: Uri,
    val durationMs: Long,
    val sizeBytes: Long,
    val modifiedMs: Long,
    val folderName: String,
    val isOfflineDownload: Boolean
)

private fun requiredVideoPermission(): String =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Manifest.permission.READ_MEDIA_VIDEO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

private fun hasVideoPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, requiredVideoPermission()) == PackageManager.PERMISSION_GRANTED

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "00:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    val mb = kb / 1024.0
    val gb = mb / 1024.0
    return when {
        gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
        mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
        else -> String.format(Locale.US, "%.0f KB", kb.coerceAtLeast(1.0))
    }
}

private fun formatDate(ms: Long): String {
    if (ms <= 0L) return ""
    return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(ms))
}

private suspend fun scanLocalVideos(
    context: Context,
    includeDeviceMedia: Boolean
): List<LocalVideoItem> = withContext(Dispatchers.IO) {
    val result = linkedMapOf<String, LocalVideoItem>()

    // 1. Always scan app-specific offline download directories (no permission required)
    val appDirs = listOfNotNull(
        context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS),
        context.getExternalFilesDir(Environment.DIRECTORY_MOVIES),
        File(context.filesDir, "downloads")
    )
    for (root in appDirs) {
        if (!root.exists() || !root.isDirectory) continue
        root.walkTopDown()
            .maxDepth(4)
            .filter { it.isFile && it.extension.lowercase(Locale.US) in VIDEO_EXTENSIONS && it.length() > 0L }
            .forEach { file ->
                val uri = Uri.fromFile(file)
                val duration = runCatching {
                    val retriever = MediaMetadataRetriever()
                    try {
                        retriever.setDataSource(file.absolutePath)
                        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
                    } finally {
                        retriever.release()
                    }
                }.getOrDefault(0L)
                result[file.absolutePath] = LocalVideoItem(
                    id = "app_${file.absolutePath}",
                    title = file.nameWithoutExtension.ifBlank { file.name },
                    uri = uri,
                    durationMs = duration,
                    sizeBytes = file.length(),
                    modifiedMs = file.lastModified(),
                    folderName = file.parentFile?.name.orEmpty().ifBlank { "下載" },
                    isOfflineDownload = true
                )
            }
    }

    // 2. If storage/media permission is granted, query MediaStore for all local & downloaded videos
    if (includeDeviceMedia) {
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DURATION,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.BUCKET_DISPLAY_NAME,
            MediaStore.Video.Media.RELATIVE_PATH
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val bucketCol = cursor.getColumnIndex(MediaStore.Video.Media.BUCKET_DISPLAY_NAME)
                val relPathCol = cursor.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val displayName = cursor.getString(nameCol).orEmpty().ifBlank { "Video_$mediaId" }
                    val durationMs = cursor.getLong(durCol).coerceAtLeast(0L)
                    val sizeBytes = cursor.getLong(sizeCol).coerceAtLeast(0L)
                    val modifiedMs = cursor.getLong(modCol).coerceAtLeast(0L) * 1000L
                    val bucket = if (bucketCol >= 0) cursor.getString(bucketCol).orEmpty() else ""
                    val relPath = if (relPathCol >= 0) cursor.getString(relPathCol).orEmpty() else ""
                    val isOffline = bucket.contains("download", ignoreCase = true) ||
                        relPath.contains("download", ignoreCase = true) ||
                        bucket.contains("catalog", ignoreCase = true) ||
                        relPath.contains("catalog", ignoreCase = true) ||
                        bucket.contains("av", ignoreCase = true)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    val key = contentUri.toString()
                    result.putIfAbsent(
                        key,
                        LocalVideoItem(
                            id = "ms_$mediaId",
                            title = displayName.substringBeforeLast('.').ifBlank { displayName },
                            uri = contentUri,
                            durationMs = durationMs,
                            sizeBytes = sizeBytes,
                            modifiedMs = modifiedMs,
                            folderName = bucket.ifBlank { if (isOffline) "Download" else "本地" },
                            isOfflineDownload = isOffline
                        )
                    )
                }
            }
        }
    }

    result.values.sortedByDescending { it.modifiedMs }
}

private suspend fun loadVideoThumbnail(context: Context, item: LocalVideoItem): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && item.uri.scheme == "content") {
                context.contentResolver.loadThumbnail(item.uri, Size(256, 160), null)
            } else {
                val retriever = MediaMetadataRetriever()
                try {
                    if (item.uri.scheme == "file") {
                        retriever.setDataSource(item.uri.path)
                    } else {
                        retriever.setDataSource(context, item.uri)
                    }
                    retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                } finally {
                    retriever.release()
                }
            }
        }.getOrNull()
    }

@Composable
fun LocalVideoDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var permissionGranted by remember { mutableStateOf(hasVideoPermission(context)) }
    var permissionRequested by remember { mutableStateOf(false) }
    var videos by remember { mutableStateOf<List<LocalVideoItem>>(emptyList()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("全部") }
    var activeVideo by remember { mutableStateOf<LocalVideoItem?>(null) }

    val reloadVideos: (Boolean) -> Unit = { granted ->
        scope.launch {
            isLoading = true
            videos = scanLocalVideos(context, includeDeviceMedia = granted)
            isLoading = false
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionRequested = true
        permissionGranted = granted
        reloadVideos(granted)
    }

    val pickVideoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            val displayTitle = runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { c ->
                    if (c.moveToFirst()) c.getString(0) else null
                }
            }.getOrNull().orEmpty().substringBeforeLast('.').ifBlank { uri.lastPathSegment ?: "本地視頻" }

            activeVideo = LocalVideoItem(
                id = "picked_$uri",
                title = displayTitle,
                uri = uri,
                durationMs = 0L,
                sizeBytes = 0L,
                modifiedMs = System.currentTimeMillis(),
                folderName = "已選擇文件",
                isOfflineDownload = false
            )
        }
    }

    LaunchedEffect(Unit) {
        val granted = hasVideoPermission(context)
        permissionGranted = granted
        reloadVideos(granted)
    }

    val filteredVideos = remember(videos, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        videos.filter { item ->
            val matchFilter = when (selectedFilter) {
                "離線下載" -> item.isOfflineDownload
                "本地視頻" -> !item.isOfflineDownload
                else -> true
            }
            val matchQuery = q.isEmpty() ||
                item.title.lowercase(Locale.US).contains(q) ||
                item.folderName.lowercase(Locale.US).contains(q)
            matchFilter && matchQuery
        }
    }

    if (activeVideo != null) {
        LocalVideoPlayerDialog(
            video = activeVideo!!,
            onDismiss = { activeVideo = null }
        )
        return
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(LocalVideoBg),
            color = LocalVideoBg
        ) {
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "關閉", tint = LocalVideoTextPrimary)
                    }
                    Text(
                        text = "本地視頻",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalVideoTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { pickVideoLauncher.launch(arrayOf("video/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "選擇文件", tint = LocalVideoBlue)
                    }
                    IconButton(onClick = {
                        val granted = hasVideoPermission(context)
                        permissionGranted = granted
                        reloadVideos(granted)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = LocalVideoTextSecondary)
                    }
                }
                HorizontalDivider(color = LocalVideoBorder, thickness = 0.5.dp)

                // Permission banner when not granted
                if (!permissionGranted) {
                    Surface(
                        color = Color(0xFFEFF6FF),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Text(
                                text = "需要存儲 / 視頻讀取權限",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = LocalVideoTextPrimary
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "授權後可自動掃描手機內的本地視頻與離線下載視頻；也可點右上角文件夾直接選擇單個視頻播放。",
                                fontSize = 12.sp,
                                color = LocalVideoTextSecondary,
                                lineHeight = 18.sp
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { permissionLauncher.launch(requiredVideoPermission()) },
                                    colors = ButtonDefaults.buttonColors(containerColor = LocalVideoBlue),
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                                ) {
                                    Text("授予權限", fontSize = 13.sp)
                                }
                                if (permissionRequested) {
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                                    data = Uri.fromParts("package", context.packageName, null)
                                                }
                                                context.startActivity(intent)
                                            }
                                        },
                                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                                    ) {
                                        Text("前往系統設置", fontSize = 13.sp, color = LocalVideoBlue)
                                    }
                                }
                            }
                        }
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索視頻名稱或文件夾...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "清除", modifier = Modifier.size(16.dp))
                            }
                        }
                    },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = LocalVideoBlue,
                        unfocusedBorderColor = LocalVideoBorder,
                        focusedContainerColor = LocalVideoSurface,
                        unfocusedContainerColor = LocalVideoSurface
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                )

                // Filter chips
                val filters = listOf(
                    "全部" to videos.size,
                    "離線下載" to videos.count { it.isOfflineDownload },
                    "本地視頻" to videos.count { !it.isOfflineDownload }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    filters.forEach { (label, count) ->
                        FilterChip(
                            selected = selectedFilter == label,
                            onClick = { selectedFilter = label },
                            label = { Text("$label ($count)", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFE3F2FD),
                                selectedLabelColor = LocalVideoBlue
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = LocalVideoBlue, modifier = Modifier.size(30.dp))
                                Spacer(modifier = Modifier.height(10.dp))
                                Text("正在掃描本地與離線視頻...", fontSize = 13.sp, color = LocalVideoTextSecondary)
                            }
                        }
                    }

                    filteredVideos.isEmpty() -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    Icons.Default.VideoFile,
                                    contentDescription = null,
                                    tint = LocalVideoTextSecondary.copy(alpha = 0.5f),
                                    modifier = Modifier.size(52.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (!permissionGranted) "授權後可查看所有本地視頻" else "暫未找到匹配的視頻",
                                    fontSize = 14.sp,
                                    color = LocalVideoTextSecondary
                                )
                                Spacer(modifier = Modifier.height(14.dp))
                                OutlinedButton(onClick = { pickVideoLauncher.launch(arrayOf("video/*")) }) {
                                    Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("手動選擇視頻播放", fontSize = 13.sp)
                                }
                            }
                        }
                    }

                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredVideos, key = { it.id }) { item ->
                                LocalVideoRow(
                                    item = item,
                                    onClick = { activeVideo = item }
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
private fun LocalVideoRow(
    item: LocalVideoItem,
    onClick: () -> Unit
) {
    val context = LocalContext.current
    var thumbnail by remember(item.id) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.id) {
        thumbnail = loadVideoThumbnail(context, item)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(LocalVideoSurface)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(120.dp)
                .height(74.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF1E293B)),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnail != null) {
                Image(
                    bitmap = thumbnail!!.asImageBitmap(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    Icons.Default.PlayArrow,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(30.dp)
                )
            }

            if (item.durationMs > 0L) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xBB000000))
                        .padding(horizontal = 5.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = formatDuration(item.durationMs),
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            if (item.isOfflineDownload) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(4.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFEA580C))
                        .padding(horizontal = 5.dp, vertical = 1.dp)
                ) {
                    Text(
                        text = "離線",
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = LocalVideoTextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 19.sp
            )
            Spacer(modifier = Modifier.height(6.dp))
            val metaParts = buildList {
                if (item.folderName.isNotBlank()) add(item.folderName)
                val sizeStr = formatFileSize(item.sizeBytes)
                if (sizeStr.isNotBlank()) add(sizeStr)
                val dateStr = formatDate(item.modifiedMs)
                if (dateStr.isNotBlank()) add(dateStr)
            }
            Text(
                text = metaParts.joinToString(" · "),
                fontSize = 11.sp,
                color = LocalVideoTextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun LocalVideoPlayerDialog(
    video: LocalVideoItem,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context as? Activity }

    var isFullscreen by remember { mutableStateOf(false) }
    var isPaused by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(video.durationMs.coerceAtLeast(0L)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableStateOf(0f) }
    var showHud by remember { mutableStateOf(true) }
    var hudInteractionTick by remember { mutableIntStateOf(0) }
    var seekHint by remember { mutableStateOf("") }
    var seekHintTick by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf("") }
    var videoViewRef by remember { mutableStateOf<VideoView?>(null) }

    val setSystemBarsHidden: (Boolean) -> Unit = { hide ->
        activity?.window?.let { window ->
            val controller = WindowCompat.getInsetsController(window, view)
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            if (hide) {
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else {
                controller.show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }

    LaunchedEffect(isFullscreen) {
        if (isFullscreen) {
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            setSystemBarsHidden(true)
        } else {
            setSystemBarsHidden(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            setSystemBarsHidden(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    // Periodically poll VideoView playback position
    LaunchedEffect(videoViewRef) {
        while (true) {
            val vv = videoViewRef
            if (vv != null && !isScrubbing) {
                runCatching {
                    val dur = vv.duration.toLong()
                    if (dur > 0L) totalDurationMs = dur
                    val pos = vv.currentPosition.toLong()
                    if (pos >= 0L) currentPosMs = pos
                    isPaused = !vv.isPlaying
                }
            }
            delay(500L)
        }
    }

    // Auto-hide transient seek/play toast
    LaunchedEffect(seekHintTick) {
        if (seekHint.isNotBlank()) {
            delay(900L)
            seekHint = ""
        }
    }

    // Auto-hide top bar in fullscreen after idle
    LaunchedEffect(isFullscreen, showHud, hudInteractionTick) {
        if (isFullscreen && showHud) {
            delay(3500L)
            showHud = false
        }
    }

    val togglePlayPause: () -> Unit = {
        val vv = videoViewRef
        if (vv != null) {
            if (vv.isPlaying) {
                vv.pause()
                isPaused = true
                seekHint = "⏸ 已暫停"
            } else {
                vv.start()
                isPaused = false
                seekHint = "▶ 繼續播放"
            }
            seekHintTick++
            showHud = true
            hudInteractionTick++
        }
    }

    val seekRelative: (Int) -> Unit = { deltaMs ->
        val vv = videoViewRef
        if (vv != null) {
            val dur = (if (totalDurationMs > 0L) totalDurationMs else vv.duration.toLong()).coerceAtLeast(0L)
            val base = vv.currentPosition.toLong().coerceAtLeast(0L)
            val target = (base + deltaMs).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
            vv.seekTo(target.toInt())
            currentPosMs = target
            seekHint = if (deltaMs < 0) "⏪ 快退 30 秒" else "⏩ 快進 30 秒"
            seekHintTick++
        }
    }

    BackHandler {
        if (isFullscreen) {
            isFullscreen = false
        } else {
            onDismiss()
        }
    }

    Dialog(
        onDismissRequest = {
            if (isFullscreen) isFullscreen = false else onDismiss()
        },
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
            // Video player surface
            AndroidView(
                modifier = if (isFullscreen) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier
                        .fillMaxWidth()
                        .fillMaxHeight(0.55f)
                        .align(Alignment.Center)
                },
                factory = { ctx ->
                    VideoView(ctx).apply {
                        videoViewRef = this
                        setOnPreparedListener { mp ->
                            mp.isLooping = false
                            totalDurationMs = mp.duration.toLong().coerceAtLeast(0L)
                            start()
                            isPaused = false
                        }
                        setOnCompletionListener {
                            isPaused = true
                            showHud = true
                        }
                        setOnErrorListener { _, what, extra ->
                            errorMessage = "無法解碼該視頻格式（錯誤碼：$what/$extra）"
                            true
                        }
                        setVideoURI(video.uri)
                    }
                }
            )

            // 3-zone gesture layer: Left 1/3 double-tap -30s | Center 1/3 single-tap play/pause | Right 1/3 double-tap +30s
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(video.id) {
                        detectTapGestures(
                            onTap = { offset ->
                                val third = size.width / 3f
                                if (offset.x in third..(third * 2f)) {
                                    togglePlayPause()
                                } else {
                                    showHud = !showHud
                                    if (showHud) hudInteractionTick++
                                }
                            },
                            onDoubleTap = { offset ->
                                val third = size.width / 3f
                                when {
                                    offset.x < third -> seekRelative(-30_000)
                                    offset.x > third * 2f -> seekRelative(30_000)
                                    else -> togglePlayPause()
                                }
                            }
                        )
                    }
            )

            // Transient seek / pause pill indicator
            if (seekHint.isNotBlank()) {
                val align = when {
                    seekHint.startsWith("⏪") -> Alignment.CenterStart
                    seekHint.startsWith("⏩") -> Alignment.CenterEnd
                    else -> Alignment.Center
                }
                Box(
                    modifier = Modifier
                        .align(align)
                        .padding(horizontal = 42.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xAA000000))
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Text(
                        text = seekHint,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (errorMessage.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC000000))
                        .padding(18.dp)
                ) {
                    Text(errorMessage, color = Color.White, fontSize = 13.sp)
                }
            }

            // Top bar (title + fullscreen toggle + close)
            if (!isFullscreen || showHud) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .background(Color(0x88000000))
                        .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier.statusBarsPadding())
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (isFullscreen) isFullscreen = false else onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "返回", tint = Color.White)
                    }
                    Text(
                        text = video.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { isFullscreen = !isFullscreen }) {
                        Icon(
                            if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                            contentDescription = if (isFullscreen) "退出全屏" else "全屏播放",
                            tint = Color.White
                        )
                    }
                }
            }

            // Always-visible slim bottom progress bar (matches online fullscreen player UX)
            val progressValue = if (isScrubbing) {
                scrubProgress
            } else if (totalDurationMs > 0L) {
                (currentPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }

            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(0x99000000))
                    .displayCutoutPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatDuration(
                        if (isScrubbing) (scrubProgress * totalDurationMs).toLong() else currentPosMs
                    ),
                    color = Color.White,
                    fontSize = 11.sp
                )
                Slider(
                    value = progressValue,
                    onValueChange = { v ->
                        isScrubbing = true
                        scrubProgress = v
                        hudInteractionTick++
                    },
                    onValueChangeFinished = {
                        val target = (scrubProgress * totalDurationMs).toLong()
                        videoViewRef?.seekTo(target.toInt())
                        currentPosMs = target
                        isScrubbing = false
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = LocalVideoBlue,
                        inactiveTrackColor = Color(0x66FFFFFF)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 10.dp)
                )
                Text(
                    text = formatDuration(totalDurationMs),
                    color = Color.White,
                    fontSize = 11.sp
                )
            }
        }
    }
}
