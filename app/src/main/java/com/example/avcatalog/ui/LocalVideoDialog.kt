package com.example.avcatalog.ui

import android.Manifest
import android.app.Activity
import android.app.PictureInPictureParams
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Rational
import android.util.Size
import android.view.LayoutInflater
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Forward30
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material.icons.filled.FullscreenExit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Replay30
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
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
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val LocalVideoBlue = Color(0xFF2196F3)
private val LocalVideoBg = Color(0xFFFFFFFF)
private val LocalVideoSurface = Color(0xFFF5F6F8)
private val LocalVideoBorder = Color(0xFFE5E7EB)
private val LocalVideoTextPrimary = Color(0xFF1F2329)
private val LocalVideoTextSecondary = Color(0xFF6B7280)

private val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "ts", "flv", "wmv", "3gp")
private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

private const val HISTORY_PREFS = "local_player_history"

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

private data class PlaybackHistoryEntry(
    val positionMs: Long,
    val durationMs: Long,
    val lastPlayedMs: Long
)

private object LocalPlaybackHistoryStore {
    private fun prefs(context: Context) =
        context.getSharedPreferences(HISTORY_PREFS, Context.MODE_PRIVATE)

    fun save(context: Context, key: String, positionMs: Long, durationMs: Long) {
        if (key.isBlank() || positionMs < 1_000L) return
        val safePos = if (durationMs > 5_000L && positionMs >= durationMs - 3_000L) 0L else positionMs
        prefs(context).edit()
            .putString(key, "$safePos|$durationMs|${System.currentTimeMillis()}")
            .apply()
    }

    fun get(context: Context, key: String): PlaybackHistoryEntry? {
        val raw = prefs(context).getString(key, null) ?: return null
        val parts = raw.split("|")
        if (parts.size < 3) return null
        val pos = parts[0].toLongOrNull() ?: 0L
        val dur = parts[1].toLongOrNull() ?: 0L
        val ts = parts[2].toLongOrNull() ?: 0L
        return PlaybackHistoryEntry(pos, dur, ts)
    }

    fun getAll(context: Context): Map<String, PlaybackHistoryEntry> {
        val out = mutableMapOf<String, PlaybackHistoryEntry>()
        for ((k, v) in prefs(context).all) {
            val raw = v as? String ?: continue
            val parts = raw.split("|")
            if (parts.size < 3) continue
            val pos = parts[0].toLongOrNull() ?: 0L
            val dur = parts[1].toLongOrNull() ?: 0L
            val ts = parts[2].toLongOrNull() ?: 0L
            out[k] = PlaybackHistoryEntry(pos, dur, ts)
        }
        return out
    }
}

private enum class ResizeOption(val label: String, val mode: Int) {
    FIT("适应", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    ZOOM("填充", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    FILL("拉伸", AspectRatioFrameLayout.RESIZE_MODE_FILL)
}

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

private fun buildColorFilterMatrix(
    brightness: Float, // -0.5 .. +0.5
    contrast: Float,   // 0.5 .. 1.8
    saturation: Float  // 0.0 .. 2.0
): ColorMatrix {
    val satMatrix = ColorMatrix().apply { setSaturation(saturation) }
    val scale = contrast
    val translate = (brightness * 255f) + (1f - contrast) * 128f
    val bcMatrix = ColorMatrix(
        floatArrayOf(
            scale, 0f, 0f, 0f, translate,
            0f, scale, 0f, 0f, translate,
            0f, 0f, scale, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.postConcat(bcMatrix)
    return satMatrix
}

private suspend fun scanLocalVideos(
    context: Context,
    includeDeviceMedia: Boolean
): List<LocalVideoItem> = withContext(Dispatchers.IO) {
    val result = linkedMapOf<String, LocalVideoItem>()

    // 1. App-specific offline download directories (no storage permission required)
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

    // 2. Device MediaStore videos (requires READ_MEDIA_VIDEO / READ_EXTERNAL_STORAGE)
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
                        relPath.contains("catalog", ignoreCase = true)
                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                        mediaId
                    )
                    result.putIfAbsent(
                        contentUri.toString(),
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
    var historyMap by remember { mutableStateOf<Map<String, PlaybackHistoryEntry>>(emptyMap()) }
    var isLoading by remember { mutableStateOf(true) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf("全部") }
    var activeQueue by remember { mutableStateOf<List<LocalVideoItem>>(emptyList()) }
    var activeIndex by remember { mutableIntStateOf(-1) }

    val reloadVideos: (Boolean) -> Unit = { granted ->
        scope.launch {
            isLoading = true
            historyMap = LocalPlaybackHistoryStore.getAll(context)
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
            }.getOrNull().orEmpty().substringBeforeLast('.').ifBlank { uri.lastPathSegment ?: "Video" }

            val picked = LocalVideoItem(
                id = "picked_$uri",
                title = displayTitle,
                uri = uri,
                durationMs = 0L,
                sizeBytes = 0L,
                modifiedMs = System.currentTimeMillis(),
                folderName = "已選文件",
                isOfflineDownload = false
            )
            activeQueue = listOf(picked)
            activeIndex = 0
        }
    }

    LaunchedEffect(Unit) {
        val granted = hasVideoPermission(context)
        permissionGranted = granted
        reloadVideos(granted)
    }

    val folderNames = remember(videos) {
        videos.map { it.folderName }.filter { it.isNotBlank() }.distinct().take(12)
    }

    val filteredVideos = remember(videos, historyMap, selectedFilter, searchQuery) {
        val q = searchQuery.trim().lowercase(Locale.US)
        val base = when (selectedFilter) {
            "離線下載" -> videos.filter { it.isOfflineDownload }
            "歷史" -> videos
                .filter { (historyMap[it.id]?.lastPlayedMs ?: 0L) > 0L }
                .sortedByDescending { historyMap[it.id]?.lastPlayedMs ?: 0L }
            "全部" -> videos
            else -> videos.filter { it.folderName == selectedFilter }
        }
        if (q.isEmpty()) base else base.filter {
            it.title.lowercase(Locale.US).contains(q) ||
                it.folderName.lowercase(Locale.US).contains(q)
        }
    }

    if (activeIndex in activeQueue.indices) {
        LocalVideoPlayerDialog(
            queue = activeQueue,
            initialIndex = activeIndex,
            onDismiss = {
                historyMap = LocalPlaybackHistoryStore.getAll(context)
                activeIndex = -1
                activeQueue = emptyList()
            }
        )
        return
    }

    BackHandler(onBack = onDismiss)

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
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = LocalVideoTextPrimary)
                    }
                    Text(
                        text = "本地視頻",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = LocalVideoTextPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { pickVideoLauncher.launch(arrayOf("video/*")) }) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Pick", tint = LocalVideoBlue)
                    }
                    IconButton(onClick = {
                        val granted = hasVideoPermission(context)
                        permissionGranted = granted
                        reloadVideos(granted)
                    }) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh", tint = LocalVideoTextSecondary)
                    }
                }
                HorizontalDivider(color = LocalVideoBorder, thickness = 0.5.dp)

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
                                text = "授權後自動掃描本地視頻、文件夾與離線下載；也可點右上角文件夾直接選取播放。",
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
                                        Text("系統設置", fontSize = 13.sp, color = LocalVideoBlue)
                                    }
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("搜索視頻或文件夾...", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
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

                // Folder & category filter chips
                val fixedChips = listOf(
                    "全部" to videos.size,
                    "離線下載" to videos.count { it.isOfflineDownload },
                    "歷史" to videos.count { (historyMap[it.id]?.lastPlayedMs ?: 0L) > 0L }
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    fixedChips.forEach { (label, count) ->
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
                    folderNames.forEach { folder ->
                        FilterChip(
                            selected = selectedFilter == folder,
                            onClick = { selectedFilter = folder },
                            label = { Text(folder, fontSize = 12.sp) },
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
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = LocalVideoBlue, modifier = Modifier.size(30.dp))
                        }
                    }

                    filteredVideos.isEmpty() -> {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(32.dp),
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
                                    text = if (!permissionGranted) "授權後查看本地視頻" else "暫無匹配視頻",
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
                            itemsIndexed(filteredVideos, key = { _, it -> it.id }) { idx, item ->
                                LocalVideoRow(
                                    item = item,
                                    history = historyMap[item.id],
                                    onClick = {
                                        activeQueue = filteredVideos
                                        activeIndex = idx
                                    }
                                )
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
    history: PlaybackHistoryEntry?,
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
                .width(124.dp)
                .height(76.dp)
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

            // Resume progress bar
            if (history != null && history.positionMs > 0L && history.durationMs > 0L) {
                val frac = (history.positionMs.toFloat() / history.durationMs.toFloat()).coerceIn(0f, 1f)
                LinearProgressIndicator(
                    progress = { frac },
                    color = LocalVideoBlue,
                    trackColor = Color(0x55FFFFFF),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(3.dp)
                )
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

private enum class PanelType { NONE, SPEED, FILTER, QUEUE, TRACKS }

@OptIn(UnstableApi::class)
@Composable
fun LocalVideoPlayerDialog(
    queue: List<LocalVideoItem>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val activity = remember(context) { context as? Activity }
    val audioManager = remember(context) {
        context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    }

    var currentIndex by remember { mutableIntStateOf(initialIndex.coerceIn(0, (queue.size - 1).coerceAtLeast(0))) }
    val currentVideo = queue[currentIndex]

    var isFullscreen by remember { mutableStateOf(false) }
    var isLocked by remember { mutableStateOf(false) }
    var isPlaying by remember { mutableStateOf(true) }
    var isBuffering by remember { mutableStateOf(false) }
    var currentPosMs by remember { mutableLongStateOf(0L) }
    var totalDurationMs by remember { mutableLongStateOf(currentVideo.durationMs.coerceAtLeast(0L)) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubProgress by remember { mutableFloatStateOf(0f) }

    var showControls by remember { mutableStateOf(true) }
    var interactionTick by remember { mutableIntStateOf(0) }
    var activePanel by remember { mutableStateOf(PanelType.NONE) }

    // Playback options (restored from last used preferences)
    var resizeOption by remember {
        val savedName = com.example.avcatalog.data.PlayerGesturePrefs.loadLastResizeMode(context)
        mutableStateOf(ResizeOption.entries.firstOrNull { it.name == savedName } ?: ResizeOption.FIT)
    }
    var speed by remember {
        mutableFloatStateOf(com.example.avcatalog.data.PlayerGesturePrefs.loadLastSpeed(context))
    }
    var isTempBoost by remember { mutableStateOf(false) }
    var isMirrored by remember { mutableStateOf(false) }
    var filterBrightness by remember { mutableFloatStateOf(0f) }   // -0.4 .. +0.4
    var filterContrast by remember { mutableFloatStateOf(1f) }     // 0.6 .. 1.8
    var filterSaturation by remember { mutableFloatStateOf(1f) }   // 0.0 .. 2.0
    var subtitleUri by remember { mutableStateOf<Uri?>(null) }

    // Tracks
    var availableTracks by remember { mutableStateOf<Tracks?>(null) }

    // Minimal non-text feedback indicators (NO Chinese text!)
    var gestureMode by remember { mutableStateOf("") } // "brightness" | "volume" | "seek" | ""
    var gestureFraction by remember { mutableFloatStateOf(0f) }
    var gestureSeekMs by remember { mutableLongStateOf(0L) }
    var doubleTapSide by remember { mutableIntStateOf(0) } // -1 left, 1 right, 0 none
    var doubleTapTick by remember { mutableIntStateOf(0) }
    var errorMessage by remember { mutableStateOf("") }

    var currentBrightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
        )
    }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }

    var playerViewRef by remember { mutableStateOf<PlayerView?>(null) }

    val subtitlePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            subtitleUri = uri
        }
    }

    val setSystemBarsHidden: (Boolean) -> Unit = { hide ->
        val targetWindow = (view.parent as? androidx.compose.ui.window.DialogWindowProvider)?.window
            ?: activity?.window
        targetWindow?.let { window ->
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

    // Load video + resume position + optional external subtitle
    LaunchedEffect(currentVideo.id, subtitleUri) {
        errorMessage = ""
        val builder = MediaItem.Builder().setUri(currentVideo.uri)
        subtitleUri?.let { sub ->
            val mime = if (sub.toString().lowercase(Locale.US).endsWith(".vtt")) {
                MimeTypes.TEXT_VTT
            } else {
                MimeTypes.APPLICATION_SUBRIP
            }
            builder.setSubtitleConfigurations(
                listOf(
                    MediaItem.SubtitleConfiguration.Builder(sub)
                        .setMimeType(mime)
                        .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                        .build()
                )
            )
        }
        val prevPos = player.currentPosition
        player.setMediaItem(builder.build())
        val saved = LocalPlaybackHistoryStore.get(context, currentVideo.id)
        val startPos = when {
            subtitleUri != null && prevPos > 0L -> prevPos
            saved != null && saved.positionMs > 1_000L -> saved.positionMs
            else -> 0L
        }
        if (startPos > 0L) player.seekTo(startPos)
        player.playbackParameters = PlaybackParameters(speed)
        player.prepare()
        player.play()
    }

    LaunchedEffect(speed, isTempBoost) {
        val effective = if (isTempBoost) 2.0f else speed
        player.playbackParameters = PlaybackParameters(effective)
        if (!isTempBoost) {
            com.example.avcatalog.data.PlayerGesturePrefs.saveLastSpeed(context, speed)
        }
    }

    LaunchedEffect(resizeOption) {
        com.example.avcatalog.data.PlayerGesturePrefs.saveLastResizeMode(context, resizeOption.name)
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

    // Apply color filter matrix to PlayerView (API 31+ RenderEffect on TextureView)
    LaunchedEffect(playerViewRef, filterBrightness, filterContrast, filterSaturation) {
        val pv = playerViewRef ?: return@LaunchedEffect
        val isNeutral = abs(filterBrightness) < 0.01f &&
            abs(filterContrast - 1f) < 0.01f &&
            abs(filterSaturation - 1f) < 0.01f
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            pv.videoSurfaceView?.setRenderEffect(
                if (isNeutral) null
                else RenderEffect.createColorFilterEffect(
                    ColorMatrixColorFilter(
                        buildColorFilterMatrix(filterBrightness, filterContrast, filterSaturation)
                    )
                )
            )
        }
    }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(state: Int) {
                isBuffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    val dur = player.duration
                    if (dur > 0L) totalDurationMs = dur
                }
                if (state == Player.STATE_ENDED) {
                    LocalPlaybackHistoryStore.save(context, currentVideo.id, 0L, totalDurationMs)
                    if (currentIndex < queue.lastIndex) {
                        subtitleUri = null
                        currentIndex++
                    } else {
                        showControls = true
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                availableTracks = tracks
            }

            override fun onPlayerError(error: PlaybackException) {
                errorMessage = "Playback error (${error.errorCodeName})"
            }
        }
        player.addListener(listener)
        onDispose {
            LocalPlaybackHistoryStore.save(context, currentVideo.id, player.currentPosition, totalDurationMs)
            player.removeListener(listener)
            player.release()
            setSystemBarsHidden(false)
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }

    // Periodic progress polling + checkpoint save
    LaunchedEffect(player, currentVideo.id) {
        var ticks = 0
        while (true) {
            if (!isScrubbing) {
                val dur = player.duration
                if (dur > 0L) totalDurationMs = dur
                val pos = player.currentPosition
                if (pos >= 0L) currentPosMs = pos
            }
            ticks++
            if (ticks % 10 == 0 && player.isPlaying) {
                LocalPlaybackHistoryStore.save(context, currentVideo.id, player.currentPosition, totalDurationMs)
            }
            delay(400L)
        }
    }

    // Auto-hide controls
    LaunchedEffect(showControls, isPlaying, activePanel, isLocked, interactionTick) {
        if (showControls && isPlaying && activePanel == PanelType.NONE && !isLocked) {
            delay(3800L)
            showControls = false
        }
    }

    // Auto-hide double-tap icon badge
    LaunchedEffect(doubleTapTick) {
        if (doubleTapSide != 0) {
            delay(550L)
            doubleTapSide = 0
        }
    }

    val togglePlayPause: () -> Unit = {
        if (player.isPlaying) player.pause() else player.play()
        showControls = true
        interactionTick++
    }

    val seekRelative: (Long) -> Unit = { deltaMs ->
        val dur = (if (totalDurationMs > 0L) totalDurationMs else player.duration).coerceAtLeast(0L)
        val target = (player.currentPosition + deltaMs).coerceIn(0L, if (dur > 0L) dur else Long.MAX_VALUE)
        player.seekTo(target)
        currentPosMs = target
        doubleTapSide = if (deltaMs < 0L) -1 else 1
        doubleTapTick++
    }

    val playItemAt: (Int) -> Unit = { idx ->
        if (idx in queue.indices && idx != currentIndex) {
            LocalPlaybackHistoryStore.save(context, currentVideo.id, player.currentPosition, totalDurationMs)
            subtitleUri = null
            currentIndex = idx
            activePanel = PanelType.NONE
        }
    }

    val enterPip: () -> Unit = {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            runCatching {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                activity.enterPictureInPictureMode(params)
            }
        }
    }

    BackHandler {
        when {
            activePanel != PanelType.NONE -> activePanel = PanelType.NONE
            isLocked -> Unit
            isFullscreen -> isFullscreen = false
            else -> onDismiss()
        }
    }

    Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .then(if (isFullscreen) Modifier else Modifier.statusBarsPadding().navigationBarsPadding())
        ) {
            // Media3 PlayerView with TextureView (enables smooth mirroring + API 31+ color filter)
            AndroidView(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = if (isMirrored) -1f else 1f
                    },
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        resizeMode = resizeOption.mode
                        this.player = player
                        playerViewRef = this
                    }
                },
                update = { pv ->
                    pv.resizeMode = resizeOption.mode
                }
            )

            // Gesture Layer: Tap / Double-tap / Vertical Brightness & Volume / Horizontal Seek
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(isLocked, activePanel) {
                        detectTapGestures(
                            onTap = { offset ->
                                if (isLocked) {
                                    showControls = !showControls
                                    return@detectTapGestures
                                }
                                if (activePanel != PanelType.NONE) {
                                    activePanel = PanelType.NONE
                                    return@detectTapGestures
                                }
                                val cfg = com.example.avcatalog.data.PlayerGesturePrefs.load(context)
                                val third = size.width / 3f
                                if (offset.x in third..(third * 2f) && !cfg.pauseOnDoubleTap) {
                                    togglePlayPause()
                                } else {
                                    showControls = !showControls
                                    if (showControls) interactionTick++
                                }
                            },
                            onLongPress = {
                                if (!isLocked && activePanel == PanelType.NONE) {
                                    isTempBoost = true
                                }
                            },
                            onPress = {
                                tryAwaitRelease()
                                if (isTempBoost) {
                                    isTempBoost = false
                                }
                            },
                            onDoubleTap = { offset ->
                                if (isLocked) return@detectTapGestures
                                val cfg = com.example.avcatalog.data.PlayerGesturePrefs.load(context)
                                val third = size.width / 3f
                                when {
                                    offset.x < third -> seekRelative(-cfg.rewindSeconds * 1000L)
                                    offset.x > third * 2f -> seekRelative(cfg.forwardSeconds * 1000L)
                                    else -> togglePlayPause()
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked) {
                        if (isLocked) return@pointerInput
                        var dragStartX = 0f
                        var isLeftSide = true
                        var startVolume = 0
                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                        var startBright = currentBrightness
                        detectVerticalDragGestures(
                            onDragStart = { offset ->
                                dragStartX = offset.x
                                isLeftSide = dragStartX < size.width / 2f
                                startVolume = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
                                startBright = currentBrightness
                                gestureMode = if (isLeftSide) "brightness" else "volume"
                                gestureFraction = if (isLeftSide) startBright else startVolume.toFloat() / maxVol
                            },
                            onDragEnd = { gestureMode = "" },
                            onDragCancel = { gestureMode = "" },
                            onVerticalDrag = { _, dragAmount ->
                                val delta = -dragAmount / (size.height * 0.7f)
                                if (isLeftSide) {
                                    val next = (startBright + delta).coerceIn(0.02f, 1f)
                                    startBright = next
                                    currentBrightness = next
                                    gestureFraction = next
                                    activity?.window?.let { w ->
                                        val lp = w.attributes
                                        lp.screenBrightness = next
                                        w.attributes = lp
                                    }
                                } else {
                                    val nextFrac = ((startVolume.toFloat() / maxVol) + delta).coerceIn(0f, 1f)
                                    val targetVol = (nextFrac * maxVol).toInt().coerceIn(0, maxVol)
                                    audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
                                    startVolume = targetVol
                                    gestureFraction = targetVol.toFloat() / maxVol
                                }
                            }
                        )
                    }
                    .pointerInput(isLocked, totalDurationMs) {
                        if (isLocked) return@pointerInput
                        var startPos = 0L
                        var accumX = 0f
                        detectHorizontalDragGestures(
                            onDragStart = {
                                startPos = player.currentPosition.coerceAtLeast(0L)
                                accumX = 0f
                                gestureMode = "seek"
                                gestureSeekMs = startPos
                            },
                            onDragEnd = {
                                if (gestureMode == "seek" && totalDurationMs > 0L) {
                                    player.seekTo(gestureSeekMs)
                                    currentPosMs = gestureSeekMs
                                }
                                gestureMode = ""
                            },
                            onDragCancel = { gestureMode = "" },
                            onHorizontalDrag = { _, dragAmount ->
                                if (totalDurationMs <= 0L) return@detectHorizontalDragGestures
                                accumX += dragAmount
                                val ratio = accumX / size.width.toFloat().coerceAtLeast(1f)
                                val deltaMs = (ratio * 180_000L).toLong() // full width = 3 min scrub
                                gestureSeekMs = (startPos + deltaMs).coerceIn(0L, totalDurationMs)
                            }
                        )
                    }
            )

            AnimatedVisibility(
                visible = isTempBoost,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xBB000000))
                        .padding(horizontal = 14.dp, vertical = 6.dp)
                ) {
                    Text("2.0x", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            // Minimal icon-only double-tap feedback (NO Chinese text!)
            AnimatedVisibility(
                visible = doubleTapSide != 0,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(if (doubleTapSide < 0) Alignment.CenterStart else Alignment.CenterEnd)
                    .padding(horizontal = 48.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(62.dp)
                        .clip(CircleShape)
                        .background(Color(0x99000000)),
                    contentAlignment = Alignment.Center
                ) {
                    val cfg = com.example.avcatalog.data.PlayerGesturePrefs.load(context)
                    val label = if (doubleTapSide < 0) "-${cfg.rewindSeconds}s" else "+${cfg.forwardSeconds}s"
                    Text(
                        text = label,
                        color = Color.White,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Minimal gesture indicator (icon + bar or numeric time only, NO Chinese text!)
            if (gestureMode.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xAA000000))
                        .padding(horizontal = 18.dp, vertical = 12.dp)
                ) {
                    when (gestureMode) {
                        "brightness", "volume" -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    if (gestureMode == "brightness") Icons.Default.Brightness6 else Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                                LinearProgressIndicator(
                                    progress = { gestureFraction.coerceIn(0f, 1f) },
                                    color = LocalVideoBlue,
                                    trackColor = Color(0x55FFFFFF),
                                    modifier = Modifier.width(110.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
                                )
                                Text(
                                    text = "${(gestureFraction * 100).toInt()}%",
                                    color = Color.White,
                                    fontSize = 12.sp
                                )
                            }
                        }

                        "seek" -> {
                            Text(
                                text = "${formatDuration(gestureSeekMs)} / ${formatDuration(totalDurationMs)}",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            if (isBuffering) {
                CircularProgressIndicator(
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).size(36.dp),
                    strokeWidth = 3.dp
                )
            }

            if (errorMessage.isNotBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xCC000000))
                        .padding(16.dp)
                ) {
                    Text(errorMessage, color = Color.White, fontSize = 13.sp)
                }
            }

            // Lock button when locked
            if (isLocked && showControls) {
                IconButton(
                    onClick = {
                        isLocked = false
                        showControls = true
                        interactionTick++
                    },
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .displayCutoutPadding()
                        .padding(start = 18.dp)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Color(0x88000000))
                ) {
                    Icon(Icons.Default.Lock, contentDescription = "Unlock", tint = Color.White)
                }
            }

            // Top gradient control bar
            AnimatedVisibility(
                visible = !isLocked && showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xCC000000), Color.Transparent)
                            )
                        )
                        .then(if (isFullscreen) Modifier.displayCutoutPadding() else Modifier)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { if (isFullscreen) isFullscreen = false else onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Back", tint = Color.White)
                    }
                    Text(
                        text = currentVideo.title,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = enterPip) {
                        Icon(Icons.Default.PictureInPictureAlt, contentDescription = "PiP", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        activePanel = if (activePanel == PanelType.FILTER) PanelType.NONE else PanelType.FILTER
                        interactionTick++
                    }) {
                        Icon(Icons.Default.Tune, contentDescription = "Filter", tint = if (activePanel == PanelType.FILTER || isMirrored) LocalVideoBlue else Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        activePanel = if (activePanel == PanelType.TRACKS) PanelType.NONE else PanelType.TRACKS
                        interactionTick++
                    }) {
                        Icon(Icons.Default.Subtitles, contentDescription = "Subtitles", tint = if (subtitleUri != null || activePanel == PanelType.TRACKS) LocalVideoBlue else Color.White, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = {
                        isLocked = true
                        activePanel = PanelType.NONE
                        showControls = true
                    }) {
                        Icon(Icons.Default.LockOpen, contentDescription = "Lock", tint = Color.White, modifier = Modifier.size(20.dp))
                    }
                }
            }

            // Bottom gradient control bar
            AnimatedVisibility(
                visible = !isLocked && showControls,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter)
            ) {
                val progressValue = if (isScrubbing) {
                    scrubProgress
                } else if (totalDurationMs > 0L) {
                    (currentPosMs.toFloat() / totalDurationMs.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, Color(0xDD000000))
                            )
                        )
                        .displayCutoutPadding()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    // Progress slider row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                                interactionTick++
                            },
                            onValueChangeFinished = {
                                val target = (scrubProgress * totalDurationMs).toLong()
                                player.seekTo(target)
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
                                .height(28.dp)
                                .padding(horizontal = 8.dp)
                        )
                        Text(
                            text = formatDuration(totalDurationMs),
                            color = Color.White,
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    // Action row: Prev / Play-Pause / Next | (scrollable) Resize / Speed / Queue | (pinned) Fullscreen
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { playItemAt(currentIndex - 1) },
                                enabled = currentIndex > 0,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.SkipPrevious,
                                    contentDescription = "Prev",
                                    tint = if (currentIndex > 0) Color.White else Color(0x55FFFFFF),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            IconButton(
                                onClick = togglePlayPause,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Icon(
                                    if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = "PlayPause",
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            IconButton(
                                onClick = { playItemAt(currentIndex + 1) },
                                enabled = currentIndex < queue.lastIndex,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Default.SkipNext,
                                    contentDescription = "Next",
                                    tint = if (currentIndex < queue.lastIndex) Color.White else Color(0x55FFFFFF),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .horizontalScroll(rememberScrollState()),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.End
                        ) {
                            // Aspect Ratio cycle
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val list = ResizeOption.entries
                                        resizeOption = list[(list.indexOf(resizeOption) + 1) % list.size]
                                        interactionTick++
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.AspectRatio, contentDescription = "Aspect", tint = Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(resizeOption.label, color = Color.White, fontSize = 11.sp, maxLines = 1)
                            }

                            // Speed selector
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        activePanel = if (activePanel == PanelType.SPEED) PanelType.NONE else PanelType.SPEED
                                        interactionTick++
                                    }
                                    .padding(horizontal = 6.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Speed, contentDescription = "Speed", tint = if (speed != 1.0f) LocalVideoBlue else Color.White, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(3.dp))
                                Text("${speed}x", color = if (speed != 1.0f) LocalVideoBlue else Color.White, fontSize = 11.sp, maxLines = 1)
                            }

                            // Playlist queue
                            if (queue.size > 1) {
                                IconButton(
                                    onClick = {
                                        activePanel = if (activePanel == PanelType.QUEUE) PanelType.NONE else PanelType.QUEUE
                                        interactionTick++
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Default.PlaylistPlay, contentDescription = "Queue", tint = if (activePanel == PanelType.QUEUE) LocalVideoBlue else Color.White, modifier = Modifier.size(22.dp))
                                }
                            }
                        }

                        // Fullscreen toggle (always pinned visible at far right!)
                        IconButton(
                            onClick = {
                                isFullscreen = !isFullscreen
                                interactionTick++
                            },
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                if (isFullscreen) Icons.Default.FullscreenExit else Icons.Default.Fullscreen,
                                contentDescription = "Fullscreen",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }
            }

            // Side / Floating Overlay Panels (Speed, Filter/Mirror, Tracks/Subtitles, Queue)
            AnimatedVisibility(
                visible = !isLocked && activePanel != PanelType.NONE,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .width(if (isFullscreen) 300.dp else 270.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0xE6141416))
                        .displayCutoutPadding()
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = when (activePanel) {
                                PanelType.SPEED -> "倍速"
                                PanelType.FILTER -> "畫面濾鏡"
                                PanelType.TRACKS -> "音軌與字幕"
                                PanelType.QUEUE -> "播放隊列 (${currentIndex + 1}/${queue.size})"
                                PanelType.NONE -> ""
                            },
                            color = Color.White,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                        IconButton(onClick = { activePanel = PanelType.NONE }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))

                    when (activePanel) {
                        PanelType.SPEED -> {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                SPEED_OPTIONS.forEach { option ->
                                    val selected = abs(speed - option) < 0.01f
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) LocalVideoBlue else Color(0x33FFFFFF))
                                            .clickable {
                                                speed = option
                                                activePanel = PanelType.NONE
                                            }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text("${option}x", color = Color.White, fontSize = 14.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }

                        PanelType.FILTER -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Flip, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("水平鏡像", color = Color.White, fontSize = 13.sp)
                                }
                                Switch(checked = isMirrored, onCheckedChange = { isMirrored = it })
                            }
                            Spacer(modifier = Modifier.height(12.dp))

                            Text("亮度 (${(filterBrightness * 100).toInt()})", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = filterBrightness,
                                onValueChange = { filterBrightness = it },
                                valueRange = -0.4f..0.4f,
                                colors = SliderDefaults.colors(activeTrackColor = LocalVideoBlue, thumbColor = Color.White)
                            )

                            Text("對比度 (${String.format(Locale.US, "%.1f", filterContrast)})", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = filterContrast,
                                onValueChange = { filterContrast = it },
                                valueRange = 0.6f..1.8f,
                                colors = SliderDefaults.colors(activeTrackColor = LocalVideoBlue, thumbColor = Color.White)
                            )

                            Text("飽和度 (${String.format(Locale.US, "%.1f", filterSaturation)})", color = Color.White, fontSize = 12.sp)
                            Slider(
                                value = filterSaturation,
                                onValueChange = { filterSaturation = it },
                                valueRange = 0.0f..2.0f,
                                colors = SliderDefaults.colors(activeTrackColor = LocalVideoBlue, thumbColor = Color.White)
                            )

                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    isMirrored = false
                                    filterBrightness = 0f
                                    filterContrast = 1f
                                    filterSaturation = 1f
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("重置", color = Color.White, fontSize = 13.sp)
                            }
                        }

                        PanelType.TRACKS -> {
                            Button(
                                onClick = { subtitlePicker.launch(arrayOf("*/*")) },
                                colors = ButtonDefaults.buttonColors(containerColor = LocalVideoBlue),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Subtitles, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("加載外掛字幕 (SRT/VTT)", fontSize = 12.sp)
                            }
                            if (subtitleUri != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                OutlinedButton(
                                    onClick = { subtitleUri = null },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("移除外掛字幕", color = Color.White, fontSize = 12.sp)
                                }
                            }
                            Spacer(modifier = Modifier.height(14.dp))

                            val groups = availableTracks?.groups.orEmpty()
                            val audioGroups = groups.filter { it.type == C.TRACK_TYPE_AUDIO }
                            if (audioGroups.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Audiotrack, contentDescription = null, tint = Color.White, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("音軌", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                audioGroups.forEachIndexed { idx, group ->
                                    val fmt = group.getTrackFormat(0)
                                    val label = fmt.language ?: fmt.label ?: "Track ${idx + 1}"
                                    val selected = group.isSelected
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (selected) LocalVideoBlue else Color(0x28FFFFFF))
                                            .clickable {
                                                player.trackSelectionParameters = player.trackSelectionParameters
                                                    .buildUpon()
                                                    .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, 0))
                                                    .build()
                                            }
                                            .padding(horizontal = 12.dp, vertical = 8.dp)
                                    ) {
                                        Text(label, color = Color.White, fontSize = 12.sp)
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                }
                            }
                        }

                        PanelType.QUEUE -> {
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                itemsIndexed(queue, key = { _, it -> it.id }) { idx, item ->
                                    val active = idx == currentIndex
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(if (active) LocalVideoBlue else Color(0x22FFFFFF))
                                            .clickable { playItemAt(idx) }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${item.title}",
                                            color = Color.White,
                                            fontSize = 12.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (item.durationMs > 0L) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(formatDuration(item.durationMs), color = Color(0xCCFFFFFF), fontSize = 10.sp)
                                        }
                                    }
                                }
                            }
                        }

                        PanelType.NONE -> Unit
                    }
                }
            }
        }
}
