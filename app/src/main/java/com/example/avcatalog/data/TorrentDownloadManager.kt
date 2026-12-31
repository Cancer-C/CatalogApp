package com.example.avcatalog.data

import android.content.Context
import android.os.Environment
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentStatus
import com.frostwire.jlibtorrent.alerts.AddTorrentAlert
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.TorrentFinishedAlert
import com.frostwire.jlibtorrent.swig.torrent_flags_t
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

data class TorrentDownloadTask(
    val infoHash: String,
    val title: String,
    val magnetUrl: String,
    val savePath: String,
    val progress: Float = 0f,
    val downloadRate: Int = 0,
    val uploadRate: Int = 0,
    val numPeers: Int = 0,
    val totalDone: Long = 0L,
    val totalWanted: Long = 0L,
    val stateText: String = "等待連接節點...",
    val isPaused: Boolean = false,
    val isFinished: Boolean = false,
    val errorMessage: String = ""
)

object TorrentDownloadManager {
    private const val PREFS_NAME = "torrent_downloads_prefs"
    private const val KEY_TASKS = "saved_tasks_json"
    private val btihRegex = Regex("""btih:([A-Fa-f0-9]{32,40})""")

    private val publicTrackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://tracker.bittor.pw:1337/announce",
        "udp://public.popcorn-tracker.org:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "udp://exodus.desync.com:6969/announce",
        "http://nyaa.tracker.wf:7777/announce"
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionLock = Any()
    private var session: SessionManager? = null
    private var pollingStarted = false
    private var restored = false

    private val handles = ConcurrentHashMap<String, TorrentHandle>()
    private val taskMeta = ConcurrentHashMap<String, TorrentDownloadTask>()

    private val _tasks = MutableStateFlow<List<TorrentDownloadTask>>(emptyList())
    val tasks: StateFlow<List<TorrentDownloadTask>> = _tasks.asStateFlow()

    fun getDownloadDirectory(context: Context): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
        return File(base, "CatalogTorrents").apply { mkdirs() }
    }

    fun initIfNeeded(context: Context) {
        if (restored) return
        restored = true
        val appCtx = context.applicationContext
        val raw = appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_TASKS, "").orEmpty()
        if (raw.isBlank()) return
        runCatching {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val hash = obj.optString("infoHash").trim().lowercase()
                val magnet = obj.optString("magnetUrl").trim()
                val title = obj.optString("title").trim()
                val savePath = obj.optString("savePath").trim()
                val isFinished = obj.optBoolean("isFinished", false)
                if (hash.isEmpty() || magnet.isEmpty()) continue
                taskMeta[hash] = TorrentDownloadTask(
                    infoHash = hash,
                    title = title.ifBlank { hash },
                    magnetUrl = magnet,
                    savePath = savePath.ifBlank { getDownloadDirectory(appCtx).absolutePath },
                    progress = if (isFinished) 1f else obj.optDouble("progress", 0.0).toFloat(),
                    totalDone = obj.optLong("totalDone", 0L),
                    totalWanted = obj.optLong("totalWanted", 0L),
                    stateText = if (isFinished) "已完成" else "已暫停（點擊繼續）",
                    isPaused = !isFinished,
                    isFinished = isFinished
                )
            }
            emitSnapshot()
        }
    }

    fun startDownload(context: Context, magnetUrl: String, title: String): Result<String> {
        val appCtx = context.applicationContext
        initIfNeeded(appCtx)
        val cleanMagnet = magnetUrl.trim()
        if (!cleanMagnet.startsWith("magnet:", ignoreCase = true)) {
            return Result.failure(IllegalArgumentException("無效的磁力連結"))
        }
        val hash = extractInfoHash(cleanMagnet)
        val saveDir = getDownloadDirectory(appCtx)
        val enrichedMagnet = appendTrackers(cleanMagnet)

        val initial = TorrentDownloadTask(
            infoHash = hash,
            title = title.trim().ifBlank { hash },
            magnetUrl = cleanMagnet,
            savePath = saveDir.absolutePath,
            stateText = "正在啟動引擎並獲取種子元數據...",
            isPaused = false,
            isFinished = false
        )
        taskMeta[hash] = initial
        emitSnapshot()
        persistTasks(appCtx)

        return runCatching {
            val sm = ensureSession(appCtx)
            val existingHandle = handles[hash]
            if (existingHandle != null && existingHandle.isValid) {
                existingHandle.resume()
            } else {
                sm.download(enrichedMagnet, saveDir, torrent_flags_t())
            }
            "已加入內置下載佇列"
        }.onFailure { err ->
            taskMeta[hash] = initial.copy(
                stateText = "下載啟動失敗",
                isPaused = true,
                errorMessage = err.message.orEmpty()
            )
            emitSnapshot()
        }
    }

    fun pauseTask(context: Context, infoHash: String) {
        val key = infoHash.lowercase()
        runCatching { handles[key]?.pause() }
        taskMeta[key]?.let { prev ->
            taskMeta[key] = prev.copy(isPaused = true, downloadRate = 0, stateText = "已暫停")
        }
        emitSnapshot()
        persistTasks(context.applicationContext)
    }

    fun resumeTask(context: Context, infoHash: String) {
        val appCtx = context.applicationContext
        val key = infoHash.lowercase()
        val prev = taskMeta[key] ?: return
        val handle = handles[key]
        if (handle != null && handle.isValid) {
            runCatching { handle.resume() }
            taskMeta[key] = prev.copy(isPaused = false, stateText = "正在恢復下載...", errorMessage = "")
            emitSnapshot()
            persistTasks(appCtx)
        } else {
            startDownload(appCtx, prev.magnetUrl, prev.title)
        }
    }

    fun removeTask(context: Context, infoHash: String, deleteFiles: Boolean) {
        val key = infoHash.lowercase()
        val handle = handles.remove(key)
        if (handle != null) {
            runCatching {
                if (deleteFiles) {
                    session?.remove(handle, SessionHandle.DELETE_FILES)
                } else {
                    session?.remove(handle)
                }
            }
        }
        taskMeta.remove(key)
        emitSnapshot()
        persistTasks(context.applicationContext)
    }

    fun findPlayableVideoFile(task: TorrentDownloadTask): File? {
        val dir = File(task.savePath)
        if (!dir.exists()) return null
        val videoExts = setOf("mp4", "mkv", "avi", "mov", "wmv", "ts", "m4v", "webm")
        return dir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in videoExts && it.length() > 1024 * 1024 }
            .maxByOrNull { it.length() }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(java.util.Locale.US, "%.2f GB", gb)
    }

    fun formatSpeed(bytesPerSec: Int): String {
        if (bytesPerSec <= 0) return "0 KB/s"
        val kb = bytesPerSec / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.0f KB/s", kb)
        return String.format(java.util.Locale.US, "%.2f MB/s", kb / 1024.0)
    }

    private fun ensureSession(appCtx: Context): SessionManager {
        synchronized(sessionLock) {
            val existing = session
            if (existing != null && existing.isRunning) {
                return existing
            }
            val sm = SessionManager()
            sm.addListener(object : AlertListener {
                override fun types(): IntArray = intArrayOf(
                    AlertType.ADD_TORRENT.swig(),
                    AlertType.TORRENT_FINISHED.swig()
                )

                override fun alert(alert: Alert<*>) {
                    when (alert.type()) {
                        AlertType.ADD_TORRENT -> {
                            val handle = (alert as AddTorrentAlert).handle()
                            val hex = runCatching { handle.infoHash().toHex().lowercase() }.getOrDefault("")
                            if (hex.isNotBlank()) {
                                handles[hex] = handle
                            }
                            runCatching { handle.resume() }
                        }
                        AlertType.TORRENT_FINISHED -> {
                            val handle = (alert as TorrentFinishedAlert).handle()
                            val hex = runCatching { handle.infoHash().toHex().lowercase() }.getOrDefault("")
                            if (hex.isNotBlank()) {
                                taskMeta[hex]?.let { prev ->
                                    taskMeta[hex] = prev.copy(
                                        progress = 1f,
                                        isFinished = true,
                                        isPaused = false,
                                        downloadRate = 0,
                                        stateText = "下載完成"
                                    )
                                }
                                emitSnapshot()
                                persistTasks(appCtx)
                            }
                        }
                        else -> Unit
                    }
                }
            })
            sm.start()
            session = sm
            startPollingLoop(appCtx)
            return sm
        }
    }

    private fun startPollingLoop(appCtx: Context) {
        if (pollingStarted) return
        pollingStarted = true
        scope.launch {
            var tick = 0
            while (isActive) {
                delay(1_000L)
                if (handles.isEmpty()) continue
                var changed = false
                for ((hash, handle) in handles) {
                    if (!handle.isValid) continue
                    runCatching {
                        val st = handle.status()
                        val prev = taskMeta[hash] ?: return@runCatching
                        val resolvedName = st.name().orEmpty().trim().takeIf {
                            it.isNotBlank() && !it.equals(hash, ignoreCase = true)
                        } ?: prev.title
                        val finished = st.isFinished || st.isSeeding || st.progress() >= 0.9999f
                        val stateLabel = when {
                            prev.isPaused -> "已暫停"
                            finished -> "下載完成"
                            st.state() == TorrentStatus.State.DOWNLOADING_METADATA -> "正在獲取種子資訊（DHT ${session?.dhtNodes() ?: 0} 節點）..."
                            st.state() == TorrentStatus.State.CHECKING_FILES -> "校驗檔案中..."
                            st.state() == TorrentStatus.State.DOWNLOADING -> "下載中"
                            else -> "連接節點中（DHT ${session?.dhtNodes() ?: 0}）..."
                        }
                        taskMeta[hash] = prev.copy(
                            title = resolvedName,
                            progress = if (finished) 1f else st.progress().coerceIn(0f, 1f),
                            downloadRate = if (prev.isPaused) 0 else st.downloadRate(),
                            uploadRate = if (prev.isPaused) 0 else st.uploadRate(),
                            numPeers = st.numPeers(),
                            totalDone = st.totalDone(),
                            totalWanted = st.totalWanted(),
                            stateText = stateLabel,
                            isFinished = finished
                        )
                        changed = true
                    }
                }
                if (changed) {
                    emitSnapshot()
                    tick++
                    if (tick % 8 == 0) persistTasks(appCtx)
                }
            }
        }
    }

    private fun extractInfoHash(magnet: String): String {
        return btihRegex.find(magnet)?.groupValues?.getOrNull(1)?.lowercase()
            ?: magnet.hashCode().toUInt().toString(16)
    }

    private fun appendTrackers(magnet: String): String {
        val sb = StringBuilder(magnet)
        for (tr in publicTrackers) {
            if (!magnet.contains(tr, ignoreCase = true)) {
                sb.append("&tr=").append(URLEncoder.encode(tr, "UTF-8"))
            }
        }
        return sb.toString()
    }

    private fun emitSnapshot() {
        _tasks.value = taskMeta.values.sortedByDescending { !it.isFinished }
    }

    private fun persistTasks(appCtx: Context) {
        runCatching {
            val arr = JSONArray()
            taskMeta.values.forEach { t ->
                arr.put(
                    JSONObject().apply {
                        put("infoHash", t.infoHash)
                        put("title", t.title)
                        put("magnetUrl", t.magnetUrl)
                        put("savePath", t.savePath)
                        put("progress", t.progress.toDouble())
                        put("totalDone", t.totalDone)
                        put("totalWanted", t.totalWanted)
                        put("isFinished", t.isFinished)
                    }
                )
            }
            appCtx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_TASKS, arr.toString())
                .apply()
        }
    }
}
