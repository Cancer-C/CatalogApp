package com.example.avcatalog.data

import android.content.Context
import android.os.Environment
import com.frostwire.jlibtorrent.AlertListener
import com.frostwire.jlibtorrent.SessionManager
import com.frostwire.jlibtorrent.SessionParams
import com.frostwire.jlibtorrent.SettingsPack
import com.frostwire.jlibtorrent.SessionHandle
import com.frostwire.jlibtorrent.TorrentHandle
import com.frostwire.jlibtorrent.TorrentStatus
import com.frostwire.jlibtorrent.alerts.AddTorrentAlert
import com.frostwire.jlibtorrent.alerts.Alert
import com.frostwire.jlibtorrent.alerts.AlertType
import com.frostwire.jlibtorrent.alerts.TorrentFinishedAlert
import com.frostwire.jlibtorrent.swig.settings_pack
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

data class StorageDirOption(
    val label: String,
    val path: String,
    val description: String
)

object TorrentDownloadManager {
    private const val PREFS_NAME = "torrent_downloads_prefs"
    private const val KEY_TASKS = "saved_tasks_json"
    private const val KEY_CUSTOM_DIR = "custom_download_dir"
    private val btihRegex = Regex("""btih:([A-Fa-f0-9]{32,40})""")

    private val publicTrackers = listOf(
        "udp://tracker.opentrackr.org:1337/announce",
        "http://tracker.opentrackr.org:1337/announce",
        "udp://open.stealth.si:80/announce",
        "udp://tracker.torrent.eu.org:451/announce",
        "udp://tracker.bittor.pw:1337/announce",
        "udp://public.popcorn-tracker.org:6969/announce",
        "udp://tracker.dler.org:6969/announce",
        "http://tracker.dler.org:6969/announce",
        "udp://exodus.desync.com:6969/announce",
        "udp://open.demonii.com:1337/announce",
        "udp://tracker.openbittorrent.com:6969/announce",
        "http://tracker.openbittorrent.com:80/announce",
        "udp://explodie.org:6969/announce",
        "udp://tracker.tiny-vps.com:6969/announce",
        "udp://movies.zsw.ca:6969/announce",
        "udp://tracker.moeking.me:6969/announce",
        "http://nyaa.tracker.wf:7777/announce",
        "udp://tracker.cyberia.is:6969/announce"
    )

    private val dhtBootstrapRouters = listOf(
        "router.bittorrent.com:6881",
        "router.utorrent.com:6881",
        "dht.transmissionbt.com:6881",
        "dht.aelitis.com:6881"
    ).joinToString(",")

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessionLock = Any()
    private var session: SessionManager? = null
    private var pollingStarted = false
    private var restored = false

    private val handles = ConcurrentHashMap<String, TorrentHandle>()
    private val taskMeta = ConcurrentHashMap<String, TorrentDownloadTask>()

    private val _tasks = MutableStateFlow<List<TorrentDownloadTask>>(emptyList())
    val tasks: StateFlow<List<TorrentDownloadTask>> = _tasks.asStateFlow()

    fun getPresetDirectories(context: Context): List<StorageDirOption> {
        val appExternal = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir,
            "CatalogTorrents"
        )
        val appMovies = File(
            context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir,
            "CatalogVideos"
        )
        val appInternal = File(context.filesDir, "torrents")
        return listOf(
            StorageDirOption(
                label = "外部下載目錄（推薦）",
                path = appExternal.absolutePath,
                description = "免額外權限，卸載 App 前可隨時讀取"
            ),
            StorageDirOption(
                label = "外部影片目錄",
                path = appMovies.absolutePath,
                description = "存於應用 Movies 資料夾，方便分類管理"
            ),
            StorageDirOption(
                label = "應用內部存儲",
                path = appInternal.absolutePath,
                description = "私密空間保存，其他相冊不會掃描到"
            )
        )
    }

    fun getDownloadDirectory(context: Context): File {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val custom = prefs.getString(KEY_CUSTOM_DIR, "").orEmpty().trim()
        val chosen = if (custom.isNotEmpty()) {
            File(custom)
        } else {
            File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "CatalogTorrents")
        }
        return runCatching {
            if (!chosen.exists()) chosen.mkdirs()
            if (chosen.exists() && chosen.canWrite()) chosen else {
                File(context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir, "CatalogTorrents")
                    .apply { mkdirs() }
            }
        }.getOrElse {
            File(context.filesDir, "torrents").apply { mkdirs() }
        }
    }

    fun setDownloadDirectory(context: Context, path: String): Result<String> {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) return Result.failure(IllegalArgumentException("路徑不能為空"))
        return runCatching {
            val dir = File(trimmed)
            if (!dir.exists()) dir.mkdirs()
            require(dir.exists() && dir.isDirectory && dir.canWrite()) {
                "該目錄不可寫入，請選擇應用外部目錄或內部目錄"
            }
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CUSTOM_DIR, dir.absolutePath)
                .apply()
            dir.absolutePath
        }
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

    /**
     * Always launches native libtorrent initialization & magnet add on Dispatchers.IO so the UI thread
     * never blocks or ANR/crashes.
     */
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
            stateText = "正在啟動內置 BT 引擎（背景連線中）...",
            isPaused = false,
            isFinished = false,
            errorMessage = ""
        )
        taskMeta[hash] = initial
        emitSnapshot()
        persistTasks(appCtx)

        scope.launch {
            try {
                val sm = ensureSession(appCtx)
                val existingHandle = handles[hash]
                if (existingHandle != null && existingHandle.isValid) {
                    runCatching {
                        existingHandle.resume()
                        existingHandle.forceReannounce()
                        existingHandle.forceDhtAnnounce()
                    }
                    taskMeta[hash]?.let { prev ->
                        taskMeta[hash] = prev.copy(
                            isPaused = false,
                            stateText = "已恢復連線，正在搜尋節點...",
                            errorMessage = ""
                        )
                    }
                } else {
                    if (!saveDir.exists()) saveDir.mkdirs()
                    synchronized(sessionLock) {
                        if (!handles.containsKey(hash)) {
                            sm.download(enrichedMagnet, saveDir, torrent_flags_t())
                        }
                    }
                    taskMeta[hash]?.let { prev ->
                        taskMeta[hash] = prev.copy(
                            isPaused = false,
                            stateText = "正在連接 DHT / 18 個 Tracker 獲取種子資訊...",
                            errorMessage = ""
                        )
                    }
                }
                emitSnapshot()
            } catch (t: Throwable) {
                taskMeta[hash] = initial.copy(
                    stateText = "引擎啟動失敗",
                    isPaused = true,
                    errorMessage = t.message?.take(120) ?: t.javaClass.simpleName
                )
                emitSnapshot()
            }
        }
        return Result.success("已加入內置下載佇列")
    }

    fun pauseTask(context: Context, infoHash: String) {
        val key = infoHash.lowercase()
        taskMeta[key]?.let { prev ->
            taskMeta[key] = prev.copy(isPaused = true, downloadRate = 0, stateText = "已暫停")
        }
        emitSnapshot()
        persistTasks(context.applicationContext)
        scope.launch {
            runCatching { handles[key]?.pause() }
        }
    }

    fun resumeTask(context: Context, infoHash: String) {
        val appCtx = context.applicationContext
        val key = infoHash.lowercase()
        val prev = taskMeta[key] ?: return
        val handle = handles[key]
        if (handle != null && handle.isValid) {
            taskMeta[key] = prev.copy(isPaused = false, stateText = "正在恢復下載...", errorMessage = "")
            emitSnapshot()
            persistTasks(appCtx)
            scope.launch {
                runCatching { handle.resume() }
            }
        } else {
            startDownload(appCtx, prev.magnetUrl, prev.title)
        }
    }

    fun removeTask(context: Context, infoHash: String, deleteFiles: Boolean) {
        val key = infoHash.lowercase()
        val handle = handles.remove(key)
        taskMeta.remove(key)
        emitSnapshot()
        persistTasks(context.applicationContext)
        scope.launch {
            if (handle != null) {
                runCatching {
                    if (deleteFiles) {
                        session?.remove(handle, SessionHandle.DELETE_FILES)
                    } else {
                        session?.remove(handle)
                    }
                }
            }
        }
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
            val sp = SettingsPack().apply {
                setBoolean(settings_pack.bool_types.enable_dht.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_lsd.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_upnp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_natpmp.swigValue(), true)
                setBoolean(settings_pack.bool_types.enable_ip_notifier.swigValue(), false)
                setBoolean(settings_pack.bool_types.announce_to_all_trackers.swigValue(), true)
                setBoolean(settings_pack.bool_types.announce_to_all_tiers.swigValue(), true)
                setString(settings_pack.string_types.dht_bootstrap_nodes.swigValue(), dhtBootstrapRouters)
                setInteger(settings_pack.int_types.connections_limit.swigValue(), 200)
                setInteger(settings_pack.int_types.active_downloads.swigValue(), 4)
                setInteger(settings_pack.int_types.peer_connect_timeout.swigValue(), 7)
                setInteger(settings_pack.int_types.request_timeout.swigValue(), 10)
                setInteger(settings_pack.int_types.download_rate_limit.swigValue(), 0)
                setInteger(settings_pack.int_types.upload_rate_limit.swigValue(), 0)
            }
            val sm = SessionManager()
            sm.addListener(object : AlertListener {
                override fun types(): IntArray = intArrayOf(
                    AlertType.ADD_TORRENT.swig(),
                    AlertType.TORRENT_FINISHED.swig()
                )

                override fun alert(alert: Alert<*>) {
                    try {
                        when (alert.type()) {
                            AlertType.ADD_TORRENT -> {
                                val handle = (alert as AddTorrentAlert).handle()
                                val hex = runCatching { handle.infoHash().toHex().lowercase() }.getOrDefault("")
                                if (hex.isNotBlank()) {
                                    handles[hex] = handle
                                }
                                runCatching {
                                    handle.resume()
                                    handle.forceReannounce()
                                    handle.forceDhtAnnounce()
                                }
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
                    } catch (_: Throwable) {
                        // Guard alert loop against native exceptions
                    }
                }
            })
            sm.start(SessionParams(sp))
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
                delay(1_200L)
                if (handles.isEmpty()) continue
                var changed = false
                for ((hash, handle) in handles) {
                    if (!handle.isValid) continue
                    try {
                        val st = handle.status()
                        val prev = taskMeta[hash] ?: continue
                        val resolvedName = st.name().orEmpty().trim().takeIf {
                            it.isNotBlank() && !it.equals(hash, ignoreCase = true)
                        } ?: prev.title
                        val finished = st.isFinished || st.isSeeding || st.progress() >= 0.9999f
                        val dhtNodes = runCatching { session?.dhtNodes() ?: 0L }.getOrDefault(0L)
                        val stateLabel = when {
                            prev.isPaused -> "已暫停"
                            finished -> "下載完成"
                            st.state() == TorrentStatus.State.DOWNLOADING_METADATA -> "正在獲取種子資訊（DHT $dhtNodes 節點）"
                            st.state() == TorrentStatus.State.CHECKING_FILES -> "校驗檔案中..."
                            st.state() == TorrentStatus.State.DOWNLOADING -> "下載中"
                            else -> "連接節點中（DHT $dhtNodes 節點）"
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
                    } catch (_: Throwable) {
                        // Ignore transient handle disposal errors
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
