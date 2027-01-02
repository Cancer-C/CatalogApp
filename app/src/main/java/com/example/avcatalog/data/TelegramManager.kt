package com.example.avcatalog.data

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.util.concurrent.ConcurrentHashMap

enum class TgAuthStage {
    NOT_CONFIGURED,
    CONNECTING,
    WAIT_PHONE,
    WAIT_CODE,
    WAIT_QR,
    WAIT_PASSWORD,
    READY,
    CLOSED,
    ERROR
}

data class TgChannelInfo(
    val id: Long,
    val title: String,
    val isSavedMessages: Boolean,
    val hasProtectedContent: Boolean
)

data class TgVideoItem(
    val id: String,
    val chatId: Long,
    val chatTitle: String,
    val messageId: Long,
    val fileId: Int,
    val title: String,
    val caption: String,
    val durationSec: Int,
    val sizeBytes: Long,
    val mimeType: String,
    val localPath: String,
    val downloadedBytes: Long,
    val isProtected: Boolean,
    val thumbFileId: Int = 0,
    val thumbLocalPath: String = "",
    val isCached: Boolean = false
)

data class TgUiState(
    val stage: TgAuthStage = TgAuthStage.NOT_CONFIGURED,
    val statusText: String = "",
    val qrLoginLink: String = "",
    val accountLabel: String = "",
    val channels: List<TgChannelInfo> = emptyList(),
    val selectedChatIds: Set<Long> = emptySet(),
    val videos: List<TgVideoItem> = emptyList(),
    val isLoadingChats: Boolean = false,
    val isSearching: Boolean = false,
    val cacheSizeBytes: Long = 0L,
    val activeDownloadFileId: Int = 0,
    val activeDownloadBytes: Long = 0L,
    val activeDownloadTotal: Long = 0L
)

object TelegramManager {
    private const val PREFS_NAME = "telegram_prefs"
    private const val KEY_API_ID = "api_id"
    private const val KEY_API_HASH = "api_hash"
    private const val KEY_SELECTED_CHATS = "selected_chats"

    @Volatile
    private var client: Client? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var myUserId: Long = 0L

    private val chatCache = ConcurrentHashMap<Long, TgChannelInfo>()
    private val fileProgressListeners = ConcurrentHashMap<Int, (TdApi.File) -> Unit>()

    private val _state = MutableStateFlow(TgUiState())
    val state: StateFlow<TgUiState> = _state.asStateFlow()

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getSavedApiId(context: Context): String {
        val v = prefs(context).getInt(KEY_API_ID, 0)
        return if (v > 0) v.toString() else ""
    }

    fun getSavedApiHash(context: Context): String =
        prefs(context).getString(KEY_API_HASH, "").orEmpty()

    private fun loadSelectedChats(context: Context): Set<Long> {
        val raw = prefs(context).getStringSet(KEY_SELECTED_CHATS, emptySet()).orEmpty()
        return raw.mapNotNull { it.toLongOrNull() }.toSet()
    }

    private fun saveSelectedChats(context: Context, ids: Set<Long>) {
        prefs(context).edit()
            .putStringSet(KEY_SELECTED_CHATS, ids.map { it.toString() }.toSet())
            .apply()
    }

    private fun tdlibBaseDir(context: Context): File =
        File(context.filesDir, "tdlib")

    fun refreshCacheSize(context: Context) {
        val filesDir = File(tdlibBaseDir(context), "files")
        val bytes = if (filesDir.exists()) {
            filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        } else 0L
        _state.value = _state.value.copy(cacheSizeBytes = bytes)
    }

    fun initializeIfSaved(context: Context) {
        appContext = context.applicationContext
        refreshCacheSize(context)
        val savedIds = loadSelectedChats(context)
        _state.value = _state.value.copy(selectedChatIds = savedIds)

        val apiId = prefs(context).getInt(KEY_API_ID, 0)
        val apiHash = prefs(context).getString(KEY_API_HASH, "").orEmpty()
        if (apiId > 0 && apiHash.isNotBlank()) {
            if (client == null) {
                startClient(context.applicationContext)
            } else if (_state.value.stage == TgAuthStage.READY && _state.value.channels.isEmpty()) {
                loadChannels()
            }
        } else {
            _state.value = _state.value.copy(stage = TgAuthStage.NOT_CONFIGURED)
        }
    }

    fun configureAndStart(context: Context, apiId: Int, apiHash: String) {
        val app = context.applicationContext
        appContext = app
        val cleanHash = apiHash.trim()
        if (apiId <= 0 || cleanHash.length < 16) {
            _state.value = _state.value.copy(
                stage = TgAuthStage.ERROR,
                statusText = "請填寫有效的 API ID 與 API Hash"
            )
            return
        }
        prefs(app).edit()
            .putInt(KEY_API_ID, apiId)
            .putString(KEY_API_HASH, cleanHash)
            .apply()
        _state.value = _state.value.copy(
            stage = TgAuthStage.CONNECTING,
            statusText = "正在連接 Telegram..."
        )
        if (client == null) {
            startClient(app)
        } else {
            sendTdlibParameters(app, apiId, cleanHash)
        }
    }

    private fun startClient(app: Context) {
        runCatching {
            Client.setLogMessageHandler(0) { _, _ -> }
            client = Client.create(
                { obj -> handleUpdate(app, obj) },
                null,
                null
            )
        }.onFailure { err ->
            _state.value = _state.value.copy(
                stage = TgAuthStage.ERROR,
                statusText = "初始化失敗：${err.message}"
            )
        }
    }

    private fun sendTdlibParameters(app: Context, apiId: Int, apiHash: String) {
        val base = tdlibBaseDir(app)
        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = File(base, "db").apply { mkdirs() }.absolutePath
            filesDirectory = File(base, "files").apply { mkdirs() }.absolutePath
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            this.apiId = apiId
            this.apiHash = apiHash
            systemLanguageCode = "zh"
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
            systemVersion = "Android ${Build.VERSION.RELEASE}"
            applicationVersion = "1.0.0"
        }
        client?.send(params) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(
                    stage = TgAuthStage.ERROR,
                    statusText = "參數錯誤：${result.message}"
                )
            }
        }
    }

    private fun handleUpdate(app: Context, obj: TdApi.Object) {
        when (obj) {
            is TdApi.UpdateAuthorizationState -> handleAuthState(app, obj.authorizationState)
            is TdApi.UpdateFile -> {
                val file = obj.file
                if (file.id == _state.value.activeDownloadFileId) {
                    _state.value = _state.value.copy(
                        activeDownloadBytes = file.local?.downloadedPrefixSize ?: file.local?.downloadedSize ?: 0L,
                        activeDownloadTotal = file.expectedSize.takeIf { it > 0L } ?: file.size
                    )
                }
                fileProgressListeners[file.id]?.invoke(file)
                if (file.local?.isDownloadingCompleted == true) {
                    refreshCacheSize(app)
                }
            }
        }
    }

    private fun handleAuthState(app: Context, authState: TdApi.AuthorizationState) {
        when (authState) {
            is TdApi.AuthorizationStateWaitTdlibParameters -> {
                val apiId = prefs(app).getInt(KEY_API_ID, 0)
                val apiHash = prefs(app).getString(KEY_API_HASH, "").orEmpty()
                if (apiId > 0 && apiHash.isNotBlank()) {
                    sendTdlibParameters(app, apiId, apiHash)
                } else {
                    _state.value = _state.value.copy(stage = TgAuthStage.NOT_CONFIGURED)
                }
            }
            is TdApi.AuthorizationStateWaitPhoneNumber -> {
                _state.value = _state.value.copy(
                    stage = TgAuthStage.WAIT_PHONE,
                    statusText = "請輸入手機號碼（含國際區號，如 +86... / +886...）"
                )
            }
            is TdApi.AuthorizationStateWaitCode -> {
                val phone = authState.codeInfo?.phoneNumber.orEmpty()
                val channelHint = when (authState.codeInfo?.type) {
                    is TdApi.AuthenticationCodeTypeTelegramMessage ->
                        "驗證碼已發送到你官方 Telegram 內的「Telegram」系統訊息（非手機短信）${if (phone.isNotBlank()) " [$phone]" else ""}"
                    is TdApi.AuthenticationCodeTypeSms ->
                        "驗證碼已透過手機短信發送至 ${phone.ifBlank { "你的手機" }}"
                    is TdApi.AuthenticationCodeTypeCall, is TdApi.AuthenticationCodeTypeFlashCall, is TdApi.AuthenticationCodeTypeMissedCall ->
                        "驗證碼已透過語音/來電發送至 ${phone.ifBlank { "你的手機" }}"
                    else ->
                        "驗證碼已發送（請查看官方 Telegram 應用內訊息或手機短信）"
                }
                _state.value = _state.value.copy(
                    stage = TgAuthStage.WAIT_CODE,
                    qrLoginLink = "",
                    statusText = channelHint
                )
            }
            is TdApi.AuthorizationStateWaitOtherDeviceConfirmation -> {
                _state.value = _state.value.copy(
                    stage = TgAuthStage.WAIT_QR,
                    qrLoginLink = authState.link.orEmpty(),
                    statusText = "點擊下方按鈕跳轉官方 Telegram 一鍵確認登入（免收驗證碼）"
                )
            }
            is TdApi.AuthorizationStateWaitPassword -> {
                _state.value = _state.value.copy(
                    stage = TgAuthStage.WAIT_PASSWORD,
                    qrLoginLink = "",
                    statusText = "請輸入兩步驗證密碼"
                )
            }
            is TdApi.AuthorizationStateReady -> {
                _state.value = _state.value.copy(
                    stage = TgAuthStage.READY,
                    qrLoginLink = "",
                    statusText = "已連接"
                )
                fetchMe()
                loadChannels()
            }
            is TdApi.AuthorizationStateClosed -> {
                client = null
                _state.value = _state.value.copy(
                    stage = TgAuthStage.CLOSED,
                    qrLoginLink = "",
                    statusText = "會話已關閉"
                )
            }
            else -> Unit
        }
    }

    fun sendPhone(phone: String) {
        val clean = phone.trim()
        if (clean.isEmpty()) return
        _state.value = _state.value.copy(statusText = "正在發送驗證碼...")
        client?.send(TdApi.SetAuthenticationPhoneNumber(clean, null)) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(statusText = "發送失敗：${result.message}")
            }
        }
    }

    fun resendCode() {
        _state.value = _state.value.copy(statusText = "正在請求重新發送驗證碼（嘗試短信/備用通道）...")
        client?.send(TdApi.ResendAuthenticationCode()) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(statusText = "重發失敗：${result.message}（建議改用下方免驗證碼一鍵授權）")
            }
        }
    }

    fun requestQrLogin() {
        _state.value = _state.value.copy(statusText = "正在生成官方 Telegram 一鍵授權連結...")
        val req = TdApi.RequestQrCodeAuthentication().apply {
            otherUserIds = longArrayOf()
        }
        client?.send(req) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(statusText = "授權連結生成失敗：${result.message}")
            }
        }
    }

    fun resetAuth(context: Context) {
        val app = context.applicationContext
        appContext = app
        _state.value = _state.value.copy(
            stage = TgAuthStage.CONNECTING,
            qrLoginLink = "",
            statusText = "正在重置登入狀態..."
        )
        val cur = client
        client = null
        if (cur != null) {
            runCatching { cur.send(TdApi.Close()) { } }
        }
        runCatching { File(tdlibBaseDir(app), "db").deleteRecursively() }
        startClient(app)
    }

    fun sendCode(code: String) {
        val clean = code.trim()
        if (clean.isEmpty()) return
        _state.value = _state.value.copy(statusText = "正在驗證...")
        client?.send(TdApi.CheckAuthenticationCode(clean)) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(statusText = "驗證碼錯誤：${result.message}")
            }
        }
    }

    fun sendPassword(password: String) {
        if (password.isEmpty()) return
        _state.value = _state.value.copy(statusText = "正在驗證密碼...")
        client?.send(TdApi.CheckAuthenticationPassword(password)) { result ->
            if (result is TdApi.Error) {
                _state.value = _state.value.copy(statusText = "密碼錯誤：${result.message}")
            }
        }
    }

    fun logout(context: Context) {
        client?.send(TdApi.LogOut()) {
            chatCache.clear()
            _state.value = TgUiState(
                stage = TgAuthStage.NOT_CONFIGURED,
                statusText = "已登出"
            )
            refreshCacheSize(context)
        }
    }

    private fun fetchMe() {
        client?.send(TdApi.GetMe()) { result ->
            if (result is TdApi.User) {
                myUserId = result.id
                val username = result.usernames?.activeUsernames?.firstOrNull()
                val label = if (!username.isNullOrBlank()) "@$username" else result.firstName.ifBlank { "Telegram" }
                _state.value = _state.value.copy(accountLabel = label)
            }
        }
    }

    fun toggleChannelSelection(context: Context, chatId: Long) {
        val current = _state.value.selectedChatIds.toMutableSet()
        if (!current.add(chatId)) current.remove(chatId)
        saveSelectedChats(context, current)
        _state.value = _state.value.copy(selectedChatIds = current)
    }

    fun importChannelsBatch(context: Context, rawText: String, onDone: (Int, Int) -> Unit = { _, _ -> }) {
        val c = client ?: run {
            _state.value = _state.value.copy(statusText = "請先登入連接 Telegram")
            onDone(0, 0)
            return
        }
        val entries = rawText.split(Regex("[\\r\\n,;\\s]+"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        if (entries.isEmpty()) {
            _state.value = _state.value.copy(statusText = "未識別到有效頻道 ID 或連結")
            onDone(0, 0)
            return
        }

        _state.value = _state.value.copy(statusText = "正在批量導入 ${entries.size} 項...")
        val remaining = java.util.concurrent.atomic.AtomicInteger(entries.size)
        val okCount = java.util.concurrent.atomic.AtomicInteger(0)
        val failCount = java.util.concurrent.atomic.AtomicInteger(0)
        val updatedIds = java.util.Collections.synchronizedSet(_state.value.selectedChatIds.toMutableSet())

        fun finishOne() {
            if (remaining.decrementAndGet() == 0) {
                val finalIds = updatedIds.toSet()
                saveSelectedChats(context, finalIds)
                val mergedChannels = chatCache.values.sortedWith(
                    compareByDescending<TgChannelInfo> { it.isSavedMessages }
                        .thenBy { it.title.lowercase() }
                )
                val ok = okCount.get()
                val fail = failCount.get()
                _state.value = _state.value.copy(
                    selectedChatIds = finalIds,
                    channels = mergedChannels,
                    statusText = if (fail > 0) "已導入 $ok 個頻道（失敗 $fail 個）" else "已成功導入 $ok 個頻道"
                )
                onDone(ok, fail)
            }
        }

        for (entry in entries) {
            val numericId = entry.toLongOrNull()
            if (numericId != null) {
                c.send(TdApi.GetChat(numericId)) { res ->
                    if (res is TdApi.Chat) {
                        val isSaved = myUserId != 0L && res.id == myUserId
                        val info = TgChannelInfo(
                            id = res.id,
                            title = if (isSaved) "收藏夾" else res.title.ifBlank { "頻道" },
                            isSavedMessages = isSaved,
                            hasProtectedContent = res.hasProtectedContent
                        )
                        chatCache[res.id] = info
                        updatedIds.add(res.id)
                        okCount.incrementAndGet()
                    } else {
                        // Still save numeric ID in case chat metadata isn't cached yet
                        updatedIds.add(numericId)
                        failCount.incrementAndGet()
                    }
                    finishOne()
                }
            } else {
                val username = entry
                    .removePrefix("https://t.me/")
                    .removePrefix("http://t.me/")
                    .removePrefix("t.me/")
                    .removePrefix("@")
                    .substringBefore("/")
                    .substringBefore("?")
                    .trim()
                if (username.isEmpty()) {
                    failCount.incrementAndGet()
                    finishOne()
                } else {
                    c.send(TdApi.SearchPublicChat(username)) { res ->
                        if (res is TdApi.Chat) {
                            val info = TgChannelInfo(
                                id = res.id,
                                title = res.title.ifBlank { "@$username" },
                                isSavedMessages = false,
                                hasProtectedContent = res.hasProtectedContent
                            )
                            chatCache[res.id] = info
                            updatedIds.add(res.id)
                            okCount.incrementAndGet()
                        } else {
                            failCount.incrementAndGet()
                        }
                        finishOne()
                    }
                }
            }
        }
    }

    fun loadChannels() {
        val c = client ?: return
        _state.value = _state.value.copy(isLoadingChats = true)

        val collectedIds = java.util.Collections.synchronizedSet(linkedSetOf<Long>())
        val listsDone = java.util.concurrent.atomic.AtomicInteger(2)

        fun finalizeChatIds() {
            val ids = collectedIds.toList()
            if (ids.isEmpty()) {
                _state.value = _state.value.copy(isLoadingChats = false, channels = emptyList())
                return
            }
            val remaining = java.util.concurrent.atomic.AtomicInteger(ids.size)
            val found = java.util.Collections.synchronizedList(mutableListOf<TgChannelInfo>())
            for (chatId in ids) {
                c.send(TdApi.GetChat(chatId)) { chatRes ->
                    if (chatRes is TdApi.Chat) {
                        val isSaved = myUserId != 0L && chatRes.id == myUserId
                        val isGroupOrChannel = chatRes.type is TdApi.ChatTypeSupergroup ||
                            chatRes.type is TdApi.ChatTypeBasicGroup
                        if (isSaved || isGroupOrChannel) {
                            val info = TgChannelInfo(
                                id = chatRes.id,
                                title = if (isSaved) "收藏夾" else chatRes.title.ifBlank { "頻道" },
                                isSavedMessages = isSaved,
                                hasProtectedContent = chatRes.hasProtectedContent
                            )
                            chatCache[chatRes.id] = info
                            found.add(info)
                        }
                    }
                    if (remaining.decrementAndGet() == 0) {
                        val sorted = found.sortedWith(
                            compareByDescending<TgChannelInfo> { it.isSavedMessages }
                                .thenBy { it.title.lowercase() }
                        )
                        _state.value = _state.value.copy(
                            channels = sorted,
                            isLoadingChats = false
                        )
                    }
                }
            }
        }

        fun fetchList(chatList: TdApi.ChatList) {
            c.send(TdApi.LoadChats(chatList, 200)) {
                c.send(TdApi.GetChats(chatList, 200)) { chatsRes ->
                    if (chatsRes is TdApi.Chats) {
                        chatsRes.chatIds?.forEach { collectedIds.add(it) }
                    }
                    if (listsDone.decrementAndGet() == 0) {
                        finalizeChatIds()
                    }
                }
            }
        }

        fetchList(TdApi.ChatListMain())
        fetchList(TdApi.ChatListArchive())
    }

    private fun messageToTgVideo(msg: TdApi.Message): TgVideoItem? {
        val content = msg.content
        if (content !is TdApi.MessageVideo || content.video?.video == null) return null
        val v = content.video
        val f = v.video
        val chatInfo = chatCache[msg.chatId]
        val chatTitle = chatInfo?.title ?: "群組/頻道"
        val isProtected = chatInfo?.hasProtectedContent == true
        val caption = content.caption?.text.orEmpty().trim()
        val displayTitle = v.fileName?.substringBeforeLast('.')
            ?.takeIf { it.isNotBlank() }
            ?: caption.lineSequence().firstOrNull()?.take(48)
            ?: "Video_${msg.id}"
        val thumbFile = v.thumbnail?.file
        val localPathStr = f.local?.path.orEmpty()
        val cached = localPathStr.isNotBlank() && File(localPathStr).let { it.exists() && it.length() > 128 * 1024 }
        return TgVideoItem(
            id = "${msg.chatId}_${msg.id}",
            chatId = msg.chatId,
            chatTitle = chatTitle,
            messageId = msg.id,
            fileId = f.id,
            title = displayTitle,
            caption = caption,
            durationSec = v.duration,
            sizeBytes = f.expectedSize.takeIf { it > 0L } ?: f.size,
            mimeType = v.mimeType.orEmpty().ifBlank { "video/mp4" },
            localPath = localPathStr,
            downloadedBytes = f.local?.downloadedPrefixSize ?: f.local?.downloadedSize ?: 0L,
            isProtected = isProtected,
            thumbFileId = thumbFile?.id ?: 0,
            thumbLocalPath = thumbFile?.local?.path.orEmpty(),
            isCached = cached
        )
    }

    fun downloadThumbnail(fileId: Int, onReady: (String) -> Unit) {
        if (fileId <= 0) return
        val c = client ?: return
        val listener: (TdApi.File) -> Unit = { file ->
            val p = file.local?.path.orEmpty()
            if (file.local?.isDownloadingCompleted == true && p.isNotBlank() && File(p).exists()) {
                fileProgressListeners.remove(fileId)
                onReady(p)
            }
        }
        fileProgressListeners[fileId] = listener
        c.send(TdApi.DownloadFile(fileId, 8, 0L, 0L, false)) { res ->
            if (res is TdApi.File) {
                listener(res)
            } else if (res is TdApi.Error) {
                fileProgressListeners.remove(fileId)
            }
        }
    }

    fun searchVideos(query: String, chatIdFilter: Long? = null) {
        val c = client ?: return
        val cleanQuery = query.trim()

        // Default mode (no manual filter/selection): single official global search across ALL joined
        // groups, channels, archived chats, and Saved Messages — fast and avoids FloodWait!
        if (chatIdFilter == null && _state.value.selectedChatIds.isEmpty()) {
            _state.value = _state.value.copy(isSearching = true, statusText = "")
            val req = TdApi.SearchMessages(
                null,
                cleanQuery,
                "",
                60,
                TdApi.SearchMessagesFilterVideo(),
                null,
                0,
                0
            )
            c.send(req) { res ->
                if (res is TdApi.FoundMessages) {
                    val items = res.messages.orEmpty()
                        .mapNotNull { messageToTgVideo(it) }
                        .sortedByDescending { it.messageId }
                    _state.value = _state.value.copy(
                        videos = items,
                        isSearching = false,
                        statusText = if (items.isEmpty()) "未在已加入的群組/頻道中找到相關視頻" else ""
                    )
                } else if (res is TdApi.Error) {
                    _state.value = _state.value.copy(
                        videos = emptyList(),
                        isSearching = false,
                        statusText = "搜索失敗：${res.message}"
                    )
                } else {
                    _state.value = _state.value.copy(videos = emptyList(), isSearching = false)
                }
            }
            return
        }

        val targets = if (chatIdFilter != null) {
            listOf(chatIdFilter)
        } else {
            _state.value.selectedChatIds.toList()
        }
        if (targets.isEmpty()) {
            _state.value = _state.value.copy(videos = emptyList(), isSearching = false)
            return
        }

        _state.value = _state.value.copy(isSearching = true, statusText = "")
        val remaining = java.util.concurrent.atomic.AtomicInteger(targets.size)
        val results = java.util.Collections.synchronizedList(mutableListOf<TgVideoItem>())

        for (cid in targets) {
            val req = TdApi.SearchChatMessages(
                cid,
                null,
                cleanQuery,
                null,
                0L,
                0,
                25,
                TdApi.SearchMessagesFilterVideo()
            )
            c.send(req) { res ->
                if (res is TdApi.FoundChatMessages) {
                    for (msg in res.messages.orEmpty()) {
                        messageToTgVideo(msg)?.let { results.add(it) }
                    }
                }
                if (remaining.decrementAndGet() == 0) {
                    val sorted = results.sortedByDescending { it.messageId }
                    _state.value = _state.value.copy(
                        videos = sorted,
                        isSearching = false,
                        statusText = if (sorted.isEmpty()) "未找到相關視頻" else ""
                    )
                }
            }
        }
    }

    fun startStreamingDownload(
        item: TgVideoItem,
        onReadyToPlay: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        if (item.isProtected) {
            onError("該頻道已開啟內容保護，無法調取播放")
            return
        }
        val c = client ?: run {
            onError("Telegram 尚未連接")
            return
        }

        // If already cached locally, play immediately!
        if (item.localPath.isNotBlank() && File(item.localPath).let { it.exists() && it.length() > 128 * 1024 }) {
            onReadyToPlay(item.localPath)
            return
        }

        _state.value = _state.value.copy(
            activeDownloadFileId = item.fileId,
            activeDownloadBytes = 0L,
            activeDownloadTotal = item.sizeBytes,
            statusText = "正在緩衝「${item.title}」..."
        )

        var launched = false
        val listener: (TdApi.File) -> Unit = { file ->
            val path = file.local?.path.orEmpty()
            val prefix = file.local?.downloadedPrefixSize ?: file.local?.downloadedSize ?: 0L
            val completed = file.local?.isDownloadingCompleted == true
            val minReadyBytes = (2L * 1024L * 1024L).coerceAtMost((item.sizeBytes / 4L).coerceAtLeast(256L * 1024L))
            if (!launched && path.isNotBlank() && (completed || prefix >= minReadyBytes)) {
                launched = true
                _state.value = _state.value.copy(statusText = "")
                onReadyToPlay(path)
            }
            if (completed) {
                fileProgressListeners.remove(item.fileId)
            }
        }
        fileProgressListeners[item.fileId] = listener

        c.send(TdApi.DownloadFile(item.fileId, 32, 0L, 0L, false)) { res ->
            if (res is TdApi.File) {
                listener(res)
            } else if (res is TdApi.Error) {
                fileProgressListeners.remove(item.fileId)
                _state.value = _state.value.copy(
                    activeDownloadFileId = 0,
                    statusText = "緩衝失敗：${res.message}"
                )
                onError(res.message)
            }
        }
    }

    fun clearCache(context: Context) {
        val filesDir = File(tdlibBaseDir(context), "files")
        if (filesDir.exists()) {
            filesDir.walkBottomUp().filter { it.isFile }.forEach { runCatching { it.delete() } }
        }
        refreshCacheSize(context)
        _state.value = _state.value.copy(statusText = "緩存已清理")
    }
}
