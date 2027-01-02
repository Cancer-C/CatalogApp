package com.example.avcatalog.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.math.BigInteger
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

enum class ShortScaleMode(val id: String, val label: String) {
    ADAPTIVE("adaptive", "自適應"),
    ZOOM("zoom", "鋪滿"),
    FILL("fill", "拉伸"),
    FIT("fit", "原始");

    companion object {
        fun fromId(id: String?): ShortScaleMode =
            entries.firstOrNull { it.id == id } ?: ADAPTIVE
    }
}

object ShortVideoPrefs {
    private const val PREFS = "short_video_prefs"
    private const val KEY_SCALE_MODE = "scale_mode"
    private const val KEY_DOWNLOAD_TREE_URI = "download_tree_uri"
    private const val KEY_DOWNLOAD_DIR_LABEL = "download_dir_label"

    fun loadScaleMode(context: Context): ShortScaleMode {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCALE_MODE, ShortScaleMode.ADAPTIVE.id)
        return ShortScaleMode.fromId(raw)
    }

    fun saveScaleMode(context: Context, mode: ShortScaleMode) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_SCALE_MODE, mode.id)
            .apply()
    }

    fun loadDownloadTreeUri(context: Context): Uri? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DOWNLOAD_TREE_URI, null)
            ?.takeIf { it.isNotBlank() } ?: return null
        return runCatching { Uri.parse(raw) }.getOrNull()
    }

    fun loadDownloadDirLabel(context: Context): String {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_DOWNLOAD_DIR_LABEL, null)
            ?.takeIf { it.isNotBlank() }
        return saved ?: "默認：Movies/CatalogApp"
    }

    fun saveDownloadTreeUri(context: Context, uri: Uri?) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (uri == null) {
            prefs.edit()
                .remove(KEY_DOWNLOAD_TREE_URI)
                .remove(KEY_DOWNLOAD_DIR_LABEL)
                .apply()
            return
        }
        val label = extractFriendlyDirLabel(uri)
        prefs.edit()
            .putString(KEY_DOWNLOAD_TREE_URI, uri.toString())
            .putString(KEY_DOWNLOAD_DIR_LABEL, label)
            .apply()
    }

    private fun extractFriendlyDirLabel(treeUri: Uri): String {
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull().orEmpty()
        if (docId.contains(":")) {
            val tail = docId.substringAfter(":").trim('/')
            if (tail.isNotBlank()) return tail
        }
        return treeUri.lastPathSegment?.substringAfter(":")?.ifBlank { "自選目錄" } ?: "自選目錄"
    }
}

object ShortVideoDownloader {
    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"

    data class DownloadResult(
        val success: Boolean,
        val message: String
    )

    suspend fun downloadVideo(
        context: Context,
        item: ShortVideoItem,
        streamUrl: String,
        onProgress: (Int) -> Unit
    ): DownloadResult = withContext(Dispatchers.IO) {
        runCatching {
            val isHls = streamUrl.contains(".m3u8", ignoreCase = true)
            val ext = if (isHls) "ts" else "mp4"
            val mimeType = if (isHls) "video/mp2t" else "video/mp4"
            val safeTitle = item.title
                .replace(Regex("""[\\/:*?"<>|\r\n]+"""), "_")
                .trim()
                .take(36)
                .ifBlank { item.id }
            val fileName = "${safeTitle}_${System.currentTimeMillis() % 100000}.$ext"

            val dest = openDestination(context, fileName, mimeType)
            try {
                dest.outputStream.use { out ->
                    if (isHls) {
                        downloadHlsToStream(streamUrl, out, onProgress)
                    } else {
                        downloadDirectToStream(streamUrl, out, onProgress)
                    }
                    out.flush()
                }
                dest.onSuccess()
                onProgress(100)
                DownloadResult(true, "已保存：$fileName（${dest.locationLabel}）")
            } catch (t: Throwable) {
                dest.onFailure()
                throw t
            }
        }.getOrElse { err ->
            DownloadResult(false, "下載失敗：${err.message?.take(60) ?: "網絡異常"}")
        }
    }

    private data class OutputTarget(
        val outputStream: OutputStream,
        val locationLabel: String,
        val onSuccess: () -> Unit,
        val onFailure: () -> Unit
    )

    private fun openDestination(
        context: Context,
        fileName: String,
        mimeType: String
    ): OutputTarget {
        val treeUri = ShortVideoPrefs.loadDownloadTreeUri(context)
        if (treeUri != null) {
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(
                treeUri,
                DocumentsContract.getTreeDocumentId(treeUri)
            )
            val createdUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                mimeType,
                fileName
            )
            if (createdUri != null) {
                val os = context.contentResolver.openOutputStream(createdUri)
                    ?: error("無法寫入所選目錄")
                val label = ShortVideoPrefs.loadDownloadDirLabel(context)
                return OutputTarget(
                    outputStream = os,
                    locationLabel = label,
                    onSuccess = {},
                    onFailure = {
                        runCatching { DocumentsContract.deleteDocument(context.contentResolver, createdUri) }
                    }
                )
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, mimeType)
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/CatalogApp")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("無法創建本地視頻文件")
            val os = resolver.openOutputStream(uri) ?: error("無法打開輸出流")
            return OutputTarget(
                outputStream = os,
                locationLabel = "Movies/CatalogApp",
                onSuccess = {
                    val done = ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }
                    runCatching { resolver.update(uri, done, null, null) }
                },
                onFailure = {
                    runCatching { resolver.delete(uri, null, null) }
                }
            )
        }

        val dir = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            "CatalogApp"
        ).apply { mkdirs() }
        val file = File(dir, fileName)
        return OutputTarget(
            outputStream = FileOutputStream(file),
            locationLabel = "Movies/CatalogApp",
            onSuccess = {},
            onFailure = { runCatching { file.delete() } }
        )
    }

    private fun downloadDirectToStream(
        urlStr: String,
        out: OutputStream,
        onProgress: (Int) -> Unit
    ) {
        val conn = openConn(urlStr)
        try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            val total = conn.contentLengthLong
            var copied = 0L
            var lastPct = -1
            val buf = ByteArray(32 * 1024)
            conn.inputStream.use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    copied += read
                    if (total > 0L) {
                        val pct = ((copied * 100L) / total).toInt().coerceIn(0, 99)
                        if (pct != lastPct) {
                            lastPct = pct
                            onProgress(pct)
                        }
                    }
                }
            }
            if (copied <= 0L) error("視頻內容為空")
        } finally {
            conn.disconnect()
        }
    }

    private fun downloadHlsToStream(
        m3u8Url: String,
        out: OutputStream,
        onProgress: (Int) -> Unit
    ) {
        var playlistUrl = m3u8Url
        var playlistText = fetchText(playlistUrl)

        // If master playlist, pick first variant stream
        if (playlistText.contains("#EXT-X-STREAM-INF")) {
            val lines = playlistText.lines().map { it.trim() }.filter { it.isNotEmpty() }
            val variant = lines.firstOrNull { !it.startsWith("#") }
                ?: error("未找到有效視頻流")
            playlistUrl = resolveUrl(playlistUrl, variant)
            playlistText = fetchText(playlistUrl)
        }

        val lines = playlistText.lines().map { it.trim() }.filter { it.isNotEmpty() }
        var mediaSeq = 0L
        var aesKeyBytes: ByteArray? = null
        var explicitIv: ByteArray? = null
        val segments = mutableListOf<String>()

        for (line in lines) {
            when {
                line.startsWith("#EXT-X-MEDIA-SEQUENCE:") -> {
                    mediaSeq = line.substringAfter(":").trim().toLongOrNull() ?: 0L
                }
                line.startsWith("#EXT-X-KEY:") -> {
                    if (line.contains("METHOD=AES-128", ignoreCase = true)) {
                        val uriMatch = Regex("URI=\"([^\"]+)\"").find(line)?.groupValues?.get(1)
                        if (!uriMatch.isNullOrBlank()) {
                            val keyUrl = resolveUrl(playlistUrl, uriMatch)
                            aesKeyBytes = fetchBytes(keyUrl)
                        }
                        val ivMatch = Regex("IV=0x([0-9a-fA-F]+)").find(line)?.groupValues?.get(1)
                        if (!ivMatch.isNullOrBlank()) {
                            explicitIv = hexToBytes16(ivMatch)
                        }
                    }
                }
                !line.startsWith("#") -> {
                    segments.add(resolveUrl(playlistUrl, line))
                }
            }
        }

        if (segments.isEmpty()) error("未解析到視頻分片")

        segments.forEachIndexed { idx, segUrl ->
            val rawSeg = fetchBytes(segUrl)
            val data = if (aesKeyBytes != null && aesKeyBytes.size == 16) {
                val iv = explicitIv ?: sequenceIv(mediaSeq + idx)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKeyBytes, "AES"), IvParameterSpec(iv))
                cipher.doFinal(rawSeg)
            } else {
                rawSeg
            }
            out.write(data)
            val pct = (((idx + 1) * 100) / segments.size).coerceIn(1, 99)
            onProgress(pct)
        }
    }

    private fun resolveUrl(baseUrl: String, ref: String): String =
        runCatching { URL(URL(baseUrl), ref).toString() }.getOrDefault(ref)

    private fun hexToBytes16(hex: String): ByteArray {
        val raw = BigInteger(hex, 16).toByteArray()
        val out = ByteArray(16)
        val copyLen = minOf(raw.size, 16)
        System.arraycopy(raw, raw.size - copyLen, out, 16 - copyLen, copyLen)
        return out
    }

    private fun sequenceIv(seq: Long): ByteArray =
        ByteBuffer.allocate(16).putLong(0L).putLong(seq).array()

    private fun openConn(urlStr: String): HttpURLConnection =
        (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 10000
            readTimeout = 20000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", UA)
        }

    private fun fetchText(urlStr: String): String {
        val conn = openConn(urlStr)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchBytes(urlStr: String): ByteArray {
        val conn = openConn(urlStr)
        return try {
            val code = conn.responseCode
            if (code !in 200..299) error("HTTP $code")
            val out = ByteArrayOutputStream()
            conn.inputStream.use { it.copyTo(out) }
            out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }
}
