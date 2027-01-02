package btm.m.auraplayer

import android.Manifest
import android.app.Application
import android.content.ComponentName
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import btm.m.auraplayer.data.*
import btm.m.auraplayer.lyrics.loadOnlineLyricForCredits
import btm.m.auraplayer.playback.PlaybackService
import btm.m.auraplayer.playback.SleepTimerEnd
import btm.m.auraplayer.playback.playbackSource
import btm.m.auraplayer.ui.tr
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

internal const val HEARTBEAT_PLAYBACK_MODE = 3
internal const val ROAMING_PLAYBACK_MODE = 4
private const val KUGOU_OWN_PLAYLIST_PAGE_SIZE = 200
private const val KUGOU_PUBLIC_PLAYLIST_PAGE_SIZE = 100
private const val KUGOU_PLAYLIST_AUTO_PREFETCH_MAX_PAGES = 10

enum class KugouSessionState {
    GUEST,
    STORED_UNVERIFIED,
    AUTHENTICATED,
    OFFLINE,
    EXPIRED,
}

class AuraViewModel(application: Application) : AndroidViewModel(application) {
    private companion object {
        var roamingModeActive: Boolean = false
        /** 当前漫游队列来源：kugou=酷狗概念版私人FM，空=未激活。 */
        var roamingProvider: String = ""
        var lastExitedRoamingAtMs: Long = 0L
        const val ROAMING_PROVIDER_KUGOU = "kugou"
        const val KUGOU_REFRESH_TTL_MS = 5 * 60 * 1000L
        const val VIP_TTL_MS = 15 * 60 * 1000L
        const val KUGOU_GUESS_PAGE = 20
        /** 私人FM 会话内在线推荐去重窗口上限：超过后允许很早以前听过的歌再次出现。 */
        const val ROAMING_SEEN_MAX = 300
        /** 队列剩余不足这么多首时提前续歌，避免播到末尾断粮。 */
        const val ROAMING_LOW_WATER = 4
        /** 队列超过该长度时裁剪当前曲之前的已播历史，避免长时间播放无限膨胀。 */
        const val ROAMING_TRIM_THRESHOLD = 64
        const val ROAMING_TRIM_KEEP_BEHIND = 16
        /** 一批全部没拿到新歌（接口空/全重复）后的冷却时间，避免暂停/回推事件里反复打请求。 */
        const val ROAMING_EMPTY_COOLDOWN_MS = 8_000L
    }

    val app = application as AuraApplication
    val settings get() = app.settings
    val history get() = app.history
    val lyricBookmarks get() = app.lyricBookmarks
    val songSort = SongSortSettings(application)
    val playlistSort = PlaylistSortSettings(application)
    var sortedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    /** 首页「私人FM」卡片跟随状态：null=未在漫游，"kugou"=酷狗概念版私人FM。 */
    var roamingActiveProvider by mutableStateOf<String?>(null); private set
    /** 首页「今日精选」卡片：当前播放队列来自哪张卡（null=不是从今日精选卡片发起的播放）。 */
    internal var spotlightPlayingKey by mutableStateOf<String?>(null); private set
    private var pendingSpotlightKey: String? = null
    private var pendingSpotlightAtMs = 0L
    /** 私人FM 本轮会话已经推荐过的在线曲目（FIFO 去重窗口，允许很久以后再次出现）。 */
    private val roamingSeenOrder = ArrayDeque<String>()
    private val roamingSeenSet = HashSet<String>()
    /** 私人FM 续歌最近一次“整批无新歌”的时间，冷却期内不再打接口。 */
    private var roamingLastEmptyAtMs = 0L
    /** 酷狗私人FM 多源轮换游标。 */
    private var roamingSourceCursor = 0
    /** 酷狗“同歌手灵感台”兜底用的种子曲。 */
    private var roamingLastSeedSong: Song? = null
    private var roamingRefreshJob: Job? = null
    private var roamingLoadMoreJob: Job? = null
    private var sortJob: Job? = null
    fun sortSongs(order: SongSort) { songSort.update(order); updateSortedSongs() }
    fun playlistSortOrder(collectionKey: String): SongSort = playlistSort.orderFor(collectionKey)
    fun setPlaylistSortOrder(collectionKey: String, order: SongSort) { playlistSort.update(collectionKey, order) }
    fun playlistReverseOrder(collectionKey: String): Boolean = playlistSort.reverseFor(collectionKey)
    fun setPlaylistReverseOrder(collectionKey: String, reversed: Boolean) { playlistSort.updateReverse(collectionKey, reversed) }
    private fun updateSortedSongs() {
        sortJob?.cancel()
        val source = songs
        val order = songSort.order
        sortJob = viewModelScope.launch { sortedSongs = withContext(Dispatchers.Default) { order.apply(source) } }
    }
    var songs by mutableStateOf<List<Song>>(emptyList()); private set
    private val blockedSongsStore = BlockedSongsStore(application)
    var blockedSongs by mutableStateOf(blockedSongsStore.load()); private set
    var manualImportCount by mutableIntStateOf(ManualImportStore(application).count()); private set
    var scanning by mutableStateOf(false); private set
    var hasPermission by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    // 兼容空桩：RetroHomePage 仍读取 model.account。
    val account: CloudAccount? get() = null
    // 列表行只依赖派生状态：其它设置项变化时不会让整屏歌曲行重组。
    private val kugouVipBadgeState = derivedStateOf { app.settings.value.kugouShowVipBadge }
    internal fun showVipBadge(song: Song): Boolean =
        song.isKugou && song.vip && kugouVipBadgeState.value
    // 兼容空桩：AuraRoot 仍读取 model.listeningRankWeek。
    val listeningRankWeek: Boolean get() = false
    var cloudCollection by mutableStateOf<CloudPlaylistContent?>(null); private set
    private val cloudContents = linkedMapOf<Long, CloudPlaylistContent>()
    private var cloudQueue: CloudPlaylistContent? = null
    private var shufflePrefetchJob: Job? = null
    var current by mutableStateOf<Song?>(null); private set
    var playing by mutableStateOf(false); private set
    var playbackRequested by mutableStateOf(false); private set
    val playbackPreferences = btm.m.auraplayer.playback.PlaybackPreferences(application)
    var kugouQuality by mutableStateOf(playbackPreferences.kugouQuality); private set
    val quality: btm.m.auraplayer.playback.StreamQuality get() = kugouQuality
    var cellularQuality by mutableStateOf(playbackPreferences.cellularQuality); private set
    var wifiOnlyMotionCover by mutableStateOf(playbackPreferences.wifiOnlyMotionCover); private set
    var audioCacheMaxMb by mutableIntStateOf(playbackPreferences.audioCacheMaxMb); private set
    var autoSkipOnError by mutableStateOf(playbackPreferences.autoSkipOnError); private set
    var autoSkipToast by mutableStateOf(playbackPreferences.autoSkipToast); private set
    var resumeLongTracks by mutableStateOf(playbackPreferences.resumeLongTracks); private set
    var nextTrackPreload by mutableStateOf(playbackPreferences.nextTrackPreload); private set
    var showTranslation by mutableStateOf(playbackPreferences.translation); private set
    var showPronunciation by mutableStateOf(playbackPreferences.pronunciation); private set
    var lyricTranslationSource by mutableStateOf(playbackPreferences.translationSource); private set
    var hasDualTranslationSources by mutableStateOf(false); private set
    private var resolvedLyricsVariant: btm.m.auraplayer.lyrics.ResolvedLyrics? = null
    private val lyricPreferences = btm.m.auraplayer.lyrics.LyricPreferences(application)
    var lyricSize by mutableStateOf(lyricPreferences.size); private set
    fun changeLyricSize(value: btm.m.auraplayer.lyrics.LyricSize) {
        lyricSize = value; lyricPreferences.size = value
    }
    var position by mutableLongStateOf(0L); private set
    /** 当前曲目已缓冲到的毫秒位置，只给进度条缓冲段用；随 100ms 轮询同步，仅在数值变化时写入。 */
    var bufferedPosition by mutableLongStateOf(0L); private set
    var duration by mutableLongStateOf(0L); private set
    /** 播放页是否展开且处于前台；不可见时进度轮询放宽到 1s，避免后台空转。 */
    @Volatile internal var playerPageVisible: Boolean = false
    /** 模拟 AOD 期间页面画面静止，进度轮询同样放宽到 1s。 */
    var queue by mutableStateOf<List<Song>>(emptyList()); private set
    var queueIndex by mutableIntStateOf(-1); private set
    /** 最近实际播放过的歌曲（最新在前，最多 30 首），供队列到头时上一首回退。 */
    var queueHistory by mutableStateOf<List<Song>>(emptyList()); private set
    private fun recordQueueHistory(song: Song?) {
        if (song == null) return
        val next = ArrayList<Song>(minOf(30, queueHistory.size + 1))
        next.add(song)
        for (old in queueHistory) {
            if (next.size >= 30) break
            if (old.key != song.key) next.add(old)
        }
        queueHistory = next
    }
    var playbackMode by mutableIntStateOf(0); private set
    var availableQualities by mutableStateOf<List<btm.m.auraplayer.playback.StreamQuality>>(emptyList()); private set
    var qualityLoading by mutableStateOf(false); private set
    var qualityError by mutableStateOf(false); private set
    var qualityDetails by mutableStateOf<List<btm.m.auraplayer.playback.CloudQuality>>(emptyList()); private set
    var playbackSpeed by mutableFloatStateOf(playbackPreferences.speed); private set
    var sleepRemaining by mutableLongStateOf(0L); private set
    internal var sleepTimerEnd by mutableStateOf<SleepTimerEnd?>(null); private set
    var downloadBusy by mutableStateOf(false); private set
    var downloadedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    private val downloadsPreferences = btm.m.auraplayer.download.MusicDownloads.completedPreferences(application)
    private val downloadsListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> refreshDownloadedSongs() }
    private var downloadedRefreshJob: Job? = null
    var streamInfo by mutableStateOf<btm.m.auraplayer.playback.StreamInfo?>(null); private set
    private var qualityJob: Job? = null
    private var qualitySongKey: String? = null
    var localAudioDetails by mutableStateOf<btm.m.auraplayer.playback.AudioDetails?>(null); private set
    private var localAudioBase: btm.m.auraplayer.playback.AudioDetails? = null
    private var audioJob: Job? = null
    var audioFormat by mutableStateOf<androidx.media3.common.Format?>(null); private set
    var lyrics by mutableStateOf<List<btm.m.auraplayer.lyrics.LyricLine>>(emptyList()); private set
    /** 迷你栏显示的当前歌词原文一行（不含翻译）。 */
    var currentLyricLine by mutableStateOf(""); private set
    data class LyricShareDraft(
        val song: Song,
        val lines: List<btm.m.auraplayer.lyrics.LyricLine>,
        val startInPosterStudio: Boolean = true,
        val note: String = "",
    )
    var lyricShareInitialIndex by mutableIntStateOf(-1); private set
    var lyricShareDraft by mutableStateOf<LyricShareDraft?>(null); private set
    fun prepareLyricShare(index: Int) {
        lyricShareDraft = null
        lyricShareInitialIndex = index
    }
    fun prepareLyricShareFromBookmark(bookmark: LyricBookmark) {
        val resolvedSong = resolveSongForBookmark(bookmark)
        lyricShareInitialIndex = -1
        lyricShareDraft = LyricShareDraft(
            song = resolvedSong,
            lines = bookmark.toLyricLines(),
            startInPosterStudio = true,
            note = bookmark.note.trim(),
        )
    }
    fun clearLyricShareDraft() { lyricShareDraft = null }
    fun resolveSongForBookmark(bookmark: LyricBookmark): Song =
        songs.firstOrNull { it.key == bookmark.songKey }
            ?: knownSongs[bookmark.songKey]
            ?: bookmark.toSong()
    fun playSongAtPosition(song: Song, positionMs: Long): Boolean {
        val player = controller ?: run {
            error = tr("player_connecting", "播放服务正在连接，请稍后重试")
            return false
        }
        val targetPosition = positionMs.coerceAtLeast(0L)
        if (current?.key == song.key) {
            val clamped = if (duration > 0L) targetPosition.coerceIn(0L, duration) else targetPosition
            player.seekTo(clamped)
            position = clamped
            if (!player.isPlaying) {
                player.prepare()
                player.play()
            }
            return true
        }
        shufflePrefetchJob?.cancel()
        shufflePrefetchJob = null
        markRoaming(false, "")
        lastExitedRoamingAtMs = 0L
        roamingRefreshJob?.cancel()
        roamingLoadMoreJob?.cancel()
        if (playbackMode == HEARTBEAT_PLAYBACK_MODE || playbackMode == ROAMING_PLAYBACK_MODE) playbackMode = 0
        cloudQueue = null
        val queueSongs = if (!song.cloud && sortedSongs.any { it.key == song.key }) sortedSongs else listOf(song)
        val startIndex = queueSongs.indexOfFirst { it.key == song.key }.coerceAtLeast(0)
        activeSongKey = queueSongs[startIndex].key
        pendingPlayKey = activeSongKey
        registerSongs(queueSongs)
        val items = queueSongs.map { mediaItem(it, 0L) }
        playbackMode = when {
            player.repeatMode == Player.REPEAT_MODE_ONE -> 2
            player.shuffleModeEnabled -> 1
            else -> 0
        }
        player.setMediaItems(items, startIndex, targetPosition)
        position = targetPosition
        player.prepare()
        player.play()
        return true
    }
    var lyricsLoading by mutableStateOf(false); private set
    var lyricsMatchSource by mutableStateOf(btm.m.auraplayer.lyrics.LyricsMatchSource.AUTO); private set
    private val lyricRepository get() = app.lyricsRepository
    private var lyricJob: Job? = null
    private var lyricKey: String? = null
    var buffering by mutableStateOf(false); private set
    var collection by mutableStateOf<MusicCollection?>(null); private set
    private val collectionDestinations = mutableStateMapOf<Long, CollectionDestination>()
    private var collectionSerial = 0L
    var activeCollectionId by mutableLongStateOf(0L); private set
    // AuraRoot registers a synchronous handler so opening a playlist pushes its route
    // in the same click frame (no LaunchedEffect round-trip or lost tap during close).
    var onCollectionOpened: ((Long) -> Unit)? = null
    private val mainHandler by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }
    val collectionDestinationIds get() = collectionDestinations.keys.toSet()
    fun collectionDestination(id: Long) = collectionDestinations[id]
    var directory by mutableStateOf<MusicDirectory?>(null); private set
    var searchQuery by mutableStateOf(""); private set
    var searchResults by mutableStateOf<List<Song>>(emptyList()); private set
    var searching by mutableStateOf(false); private set
    var searchHasMore by mutableStateOf(false); private set
    private var cloudSearchOffset = 0
    private var searchJob: Job? = null
    private var scanJob: Job? = null
    var searchCloud by mutableStateOf(false); private set
    var searchCategory by mutableStateOf(SearchCategory.ALL); private set
    var searchHits by mutableStateOf<List<MusicSearchHit>>(emptyList()); private set
    var searchHistory by mutableStateOf<List<String>>(emptyList()); private set
    private val queries = MutableStateFlow(MusicSearchRequest())
    private val searchPageCache = SearchPageCache(maxEntries = 40)
    private var searchRevision = 0
    var subscribedAlbumStates by mutableStateOf<Map<String, Boolean>>(emptyMap()); private set
    private val albumTracksCache = object : LinkedHashMap<Pair<String, Long>, List<Song>>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Pair<String, Long>, List<Song>>?) = size > 256
    }
    private val attemptedAlbumTrackIds = mutableSetOf<Pair<String, Long>>()
    private var cloudGeneration = 0
    val cloudEnabled get() = !settings.value.cloudDisabled

    // ---- 酷狗概念版云端 ----
    var kugouAccount by mutableStateOf<CloudAccount?>(null); private set
    var kugouVipInfo by mutableStateOf(CloudVipInfo()); private set
    var kugouPlaylists by mutableStateOf<List<CloudPlaylist>>(emptyList()); private set
    /** Newly created playlists that the server list has not caught up with yet. */
    private var pendingKugouPlaylists: List<CloudPlaylist> = emptyList()
    /** Locally deleted ids; keep them filtered if a stale list response arrives. */
    private val hiddenKugouPlaylistIds = mutableSetOf<String>()
    var kugouSubscribedAlbums by mutableStateOf<List<CatalogAlbum>>(emptyList()); private set
    var kugouPurchasedAlbums by mutableStateOf<List<CloudPurchasedAlbum>>(emptyList()); private set
    var kugouPurchasedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    var kugouRecommended by mutableStateOf<List<CloudPlaylist>>(emptyList()); private set
    var kugouLoading by mutableStateOf(false); private set
    var kugouFailed by mutableStateOf(false); private set
    var kugouMessage by mutableStateOf(""); private set
    /** 最近一次「收藏到歌单」失败的补充原因（上游 error_code/msg），供弹层显示。 */
    var kugouAddError by mutableStateOf(""); private set
    internal var kugouCharts by mutableStateOf<List<KugouChart>>(emptyList()); private set
    var kugouChartsLoading by mutableStateOf(false); private set
    var kugouChartsFailed by mutableStateOf(false); private set
    internal var kugouDailySongs by mutableStateOf<List<Song>>(emptyList()); private set
    internal var kugouNewSongs by mutableStateOf<List<Song>>(emptyList()); private set
    internal var kugouGuessSongs by mutableStateOf<List<Song>>(emptyList()); private set
    internal var kugouGuessLoading by mutableStateOf(false); private set
    internal var kugouGuessFailed by mutableStateOf(false); private set
    private var kugouGuessJob: Job? = null
    /** 酷狗私人FM 玻璃卡的预览曲（首页展示用，不自动播放）。 */
    internal var kugouFmPreviewSong by mutableStateOf<Song?>(null); private set
    private var kugouFmPreviewJob: Job? = null
    // 「换一批」时在本地池里轮换：接口本身不带种子，反复请求只会拿到同一批。
    private var kugouGuessPool: List<Song> = emptyList()
    private var kugouGuessCursor: Int = 0
    var kugouHomeLoading by mutableStateOf(false); private set
    /** 酷狗「我喜欢」的 hash 集合；红心状态以它为准。 */
    var kugouLikedHashes by mutableStateOf<Set<String>>(emptySet()); private set
    var kugouLikedSongs by mutableStateOf<List<Song>>(emptyList()); private set
    var kugouLikedLoading by mutableStateOf(false); private set
    private var kugouLikedJob: Job? = null
    private var kugouLikedListId: String = ""
    /** 本次运行是否已经成功拿到过云端全量：失败后允许下一次调用重试。 */
    private var kugouLikedFresh = false
    /** hash → 「我喜欢」歌单记录 fileid，取消喜欢时必需。 */
    private val kugouLikedFileIds = mutableMapOf<String, Long>()
    private val kugouLiking = mutableSetOf<String>()

    /** 自己的歌单只能走 listid 接口，这里记住数值 id → listid 的映射。 */
    private val kugouOwnListIds = mutableMapOf<Long, String>()
    /** 收藏来的歌单（别人建的）：global_collection_id → 自己的 listid，取消收藏要用。 */
    private val kugouCollectedListIds = mutableStateMapOf<String, String>()
    /** 收藏歌单副本自身的数值 id → 自己的 listid，副本 remoteId 为空或不是原 gcid 时兜底。 */
    private val kugouCollectedListIdsById = mutableStateMapOf<Long, String>()
    /** 被收藏的原歌单 global_collection_id → 收藏副本的 listid。 */
    private val kugouCollectAliases = mutableMapOf<String, String>()
    /** 刚完成收藏、尚待服务端 /user/playlist 确认的映射时间戳。 */
    private val kugouPendingCollects = mutableMapOf<String, Long>()
    /** 最近一次 /user/playlist 返回的 listid 集合。 */
    private var kugouServerListIds: Set<String> = emptySet()
    /** 正在进行的强制刷新：酷狗列表还在加载时避免了刷新被直接丢弃。 */
    private var pendingKugouRefresh = false
    private var kugouJob: Job? = null
    private var kugouChartsJob: Job? = null
    private var kugouHomeJob: Job? = null
    private var kugouHomePlayJob: Job? = null
    private var kugouGeneration = 0
    private var lastKugouRefreshMs = 0L
    private var lastVipRefreshMs = 0L
    private var lastSessionValidateMs = 0L
    private var sessionValidateJob: Job? = null

    private fun kugouPrefs() = app.getSharedPreferences("aura.cloud", android.content.Context.MODE_PRIVATE)
    private fun currentKugouScope(): String = app.kugouAudioCacheScope()

    private fun loadKugouCollectAliases(scope: String = currentKugouScope()) {
        if (scope == "guest") return
        runCatching {
            val raw = kugouPrefs().getString("kugouCollectOrigins_$scope", "").orEmpty()
            if (raw.isBlank()) return
            val obj = org.json.JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val value = obj.optString(key).trim()
                if (key.isNotBlank() && value.isNotBlank()) kugouCollectAliases[key] = value
            }
        }
    }

    private fun persistKugouCollectAliases(scope: String = currentKugouScope()) {
        if (scope == "guest") return
        runCatching {
            val obj = org.json.JSONObject()
            kugouCollectAliases.forEach { (key, value) -> if (key.isNotBlank() && value.isNotBlank()) obj.put(key, value) }
            kugouPrefs().edit().putString("kugouCollectOrigins_$scope", obj.toString()).apply()
        }
    }

    private fun clearKugouCollectAliases(scope: String = currentKugouScope()) {
        kugouCollectAliases.clear()
        kugouPendingCollects.clear()
        if (scope != "guest") {
            runCatching { kugouPrefs().edit().remove("kugouCollectOrigins_$scope").apply() }
        }
    }

    fun refreshKugou(force: Boolean = false) {
        if (!cloudEnabled) return
        if (kugouLoading) { if (force) pendingKugouRefresh = true; return }
        if (!force && System.currentTimeMillis() - lastKugouRefreshMs < KUGOU_REFRESH_TTL_MS) return
        val generation = kugouGeneration
        val loggedIn = app.kugouCookie.isNotBlank()
        kugouLoading = true; kugouFailed = false
        kugouJob = viewModelScope.launch {
            try {
                // 写操作（收藏/取消收藏/新建）后必须绕过本地服务 120s 缓存，否则刷新会拿回旧列表。
                val mine = async { if (loggedIn) runCatching { app.kugou.userPlaylists(1, 60, noCache = force) }.getOrNull() else emptyList() }
                val rec = async { runCatching { app.kugou.recommendedPlaylists(1, 30) }.getOrNull() }
                val vip = async { if (loggedIn) runCatching { app.kugou.vipInfo() }.getOrNull() else CloudVipInfo() }
                val user = async { if (loggedIn) runCatching { app.kugou.account() }.getOrNull() else null }
                val boughtAlbums = async { if (loggedIn) runCatching { app.kugou.purchasedAlbums() }.getOrNull() else emptyList() }
                val boughtSongs = async { if (loggedIn) runCatching { app.kugou.purchasedSongs() }.getOrNull() else emptyList() }
                val mineList = mine.await(); val recList = rec.await()
                val vipInfo = vip.await(); val userInfo = user.await()
                val boughtAlbumList = boughtAlbums.await(); val boughtSongList = boughtSongs.await()
                ensureActive()
                if (generation != kugouGeneration) return@launch
                if (mineList == null && recList == null) {
                    kugouFailed = true
                    kugouMessage = tr("kugou_request_failed", "酷狗请求失败，请检查网络后重试")
                } else {
                    val all = mineList.orEmpty()
                    kugouOwnListIds.clear()
                    kugouCollectedListIdsById.clear()
                    val collectedIds = LinkedHashMap<String, String>()
                    val collectedById = HashMap<Long, String>()
                    val collectedRows = all.filter { it.isCollectedCopy && it.listId.isNotBlank() }
                    collectedRows.forEach { row ->
                        val listId = row.listId
                        if (row.globalCollectionId.isNotBlank()) collectedIds[row.globalCollectionId] = listId
                        if (row.originGlobalCollectionId.isNotBlank()) collectedIds[row.originGlobalCollectionId] = listId
                        collectedById[row.toCloudPlaylist().id] = listId
                    }
                    all.filter { (it.isOwn || it.isLiked) && !it.isCollectedCopy && it.listId.isNotBlank() }
                        .forEach { kugouOwnListIds[it.toCloudPlaylist().id] = it.listId }
                    val serverListIds = all.mapNotNull { it.listId.takeIf(String::isNotBlank) }.toSet()
                    if (serverListIds.isNotEmpty()) kugouServerListIds = serverListIds

                    val now = System.currentTimeMillis()
                    val aliasUpdates = HashMap<String, String>()
                    val aliasRemovals = ArrayList<String>()
                    kugouCollectAliases.entries.toList().forEach { (origin, target) ->
                        val matched = collectedRows.firstOrNull { it.matchesCollectedOrigin(origin) || it.listId == target }
                        if (matched != null) {
                            collectedIds[origin] = matched.listId
                            aliasUpdates[origin] = matched.listId
                            kugouPendingCollects.remove(origin)
                        } else if (all.isEmpty() || target in serverListIds) {
                            collectedIds[origin] = target
                            kugouPendingCollects.remove(origin)
                        } else {
                            val pendingSince = kugouPendingCollects[origin]
                            if (pendingSince != null && now - pendingSince < 60_000L) {
                                collectedIds[origin] = target
                            } else {
                                aliasRemovals += origin
                                kugouPendingCollects.remove(origin)
                            }
                        }
                    }
                    aliasUpdates.forEach { (origin, target) -> kugouCollectAliases[origin] = target }
                    if (aliasRemovals.isNotEmpty()) {
                        aliasRemovals.forEach { origin -> kugouCollectAliases.remove(origin) }
                        persistKugouCollectAliases()
                    }
                    kugouCollectedListIds.clear()
                    kugouCollectedListIds.putAll(collectedIds)
                    kugouCollectedListIdsById.putAll(collectedById)
                    val loaded = all.filterNot { it.isCollectedAlbum }.map { it.toCloudPlaylist() }
                        .filterNot { playlist ->
                            val collectedListId = kugouCollectedListIds[playlist.remoteId].orEmpty()
                                .ifBlank { kugouCollectedListIdsById[playlist.id].orEmpty() }
                            hiddenKugouPlaylistIds.contains(playlist.remoteId) ||
                                hiddenKugouPlaylistIds.contains(kugouOwnListIds[playlist.id].orEmpty()) ||
                                hiddenKugouPlaylistIds.contains(collectedListId)
                        }
                    pendingKugouPlaylists = pendingKugouPlaylists.filter { pending ->
                        // A create response without listid leaves remoteId blank;
                        // match that row by name once the server list arrives.
                        val duplicate = if (pending.remoteId.isBlank()) {
                            loaded.any { it.provider == PROVIDER_KUGOU && it.name == pending.name }
                        } else {
                            loaded.any { it.remoteId == pending.remoteId }
                        }
                        !duplicate && !hiddenKugouPlaylistIds.contains(pending.remoteId)
                    }
                    kugouPlaylists = pendingKugouPlaylists + loaded
                    (all.firstOrNull { it.isDef == 2 } ?: all.firstOrNull { it.isLiked })
                        ?.listId?.takeIf { it.isNotBlank() }?.let { kugouLikedListId = it }
                    kugouSubscribedAlbums = all.mapNotNull { it.toCatalogAlbum() }
                    kugouRecommended = recList.orEmpty().map { it.toCloudPlaylist() }
                    vipInfo?.let { kugouVipInfo = it }
                    userInfo?.let { kugouAccount = it }
                    kugouPurchasedAlbums = boughtAlbumList.orEmpty().map { it.toPurchasedAlbum() }
                    kugouPurchasedSongs = boughtSongList.orEmpty().map { it.toSong() }
                    lastKugouRefreshMs = System.currentTimeMillis()
                    refreshKugouLiked()
                    refreshKugouSign()
                    autoKugouSign()
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { if (generation == kugouGeneration) kugouFailed = true }
            finally {
                if (generation == kugouGeneration) {
                    kugouLoading = false
                    if (pendingKugouRefresh) { pendingKugouRefresh = false; refreshKugou(force = true) }
                }
            }
        }
    }

    /** 只刷会员状态：签到/日卡升级后立刻同步，不用等整页刷新；15 分钟内复用缓存。 */
    fun refreshKugouVip(force: Boolean = false) {
        if (!cloudEnabled || app.kugouCookie.isBlank()) return
        if (!force && System.currentTimeMillis() - lastVipRefreshMs < VIP_TTL_MS) return
        viewModelScope.launch {
            val info = runCatching { app.kugou.vipInfo() }.getOrNull() ?: return@launch
            lastVipRefreshMs = System.currentTimeMillis()
            kugouVipInfo = info
        }
    }

    /** 拉取「我喜欢」全量：红心状态、喜欢列表都以酷狗云端为准。 */
    fun refreshKugouLiked(force: Boolean = false) {
        if (!cloudEnabled || kugouLikedLoading) return
        val loggedIn = app.kugouCookie.isNotBlank()
        if (!loggedIn) {
            kugouLikedHashes = emptySet(); kugouLikedSongs = emptyList(); kugouLikedListId = ""
            kugouLikedFresh = false
            return
        }
        if (!force && kugouLikedFresh && kugouLikedSongs.isNotEmpty()) return
        val prefs = kugouPrefs()
        val scope = currentKugouScope()
        val generation = kugouGeneration
        kugouLikedLoading = true
        kugouLikedJob = viewModelScope.launch {
            try {
                // 有待重试的收藏/取消操作时，这次拉取必须绕过 120s 响应缓存：
                val bypassCache = force || KugouSyncQueue.pending(prefs, scope).isNotEmpty()
                // 已知 listid 就不再去账号歌单里反查，省一个来回（约 150~300ms）；
                // listid 由 refreshKugou / 登录 / 登出维护，换号时会随 clearKugouState 一起清空。
                val listId = kugouLikedListId.takeIf { it.isNotBlank() }
                    ?: app.kugou.likedPlaylist()?.listId?.takeIf { it.isNotBlank() }
                    // 「我喜欢」在部分账号下不回 listid：回落到固定位 listid=2，
                    // 否则这里会直接把喜欢列表清空（表现为「我喜欢的音乐」歌曲全没了）。
                    ?: KUGOU_LIKED_FALLBACK_LIST_ID
                kugouLikedListId = listId
                val songs = ArrayList<Song>()
                val fileIds = HashMap<String, Long>()
                var fetchFailed = false
                for (page in 1..10) {
                    val loaded = app.kugou.ownPlaylistSongsOrNull(listId, page, 200, refresh = bypassCache)
                    if (loaded == null) { fetchFailed = true; break }
                    if (loaded.items.isEmpty()) break
                    songs += loaded.items.map { it.toSong() }
                    loaded.items.forEach { item ->
                        if (item.fileId > 0L) fileIds[item.hash] = item.fileId
                    }
                    if (!loaded.hasMore) break
                }
                ensureActive()
                if (generation != kugouGeneration) return@launch
                // 中途断网 / 本地服务挂了 / 翻页报错时保留旧列表与红心：
                // 否则一次抖动就会把「我喜欢的音乐」清空、红心全灭，且队列比对也会失真。
                if (!fetchFailed) {
                    kugouLikedSongs = songs.reversed()
                    kugouLikedHashes = songs.mapTo(mutableSetOf()) { it.kugouHash }
                    kugouLikedFresh = true
                    notifyNotificationControlsChanged()
                    kugouLikedFileIds.clear()
                    kugouLikedFileIds.putAll(fileIds)
                    flushPendingLikes()
                } else {
                    kugouLikedFresh = false
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* 保持旧状态，避免红心闪断 */ }
            // 只有当前这一个任务才能复位 loading。以前按 generation 判断：
            // 登录/登出触发 clearKugouState() 会 generation++ 并取消旧任务，旧任务
            // finally 不复位 → kugouLikedLoading 永远为 true → 之后所有刷新都被挡在门外，
            // 「我喜欢的音乐」一直是空的。
            finally { if (kugouLikedJob === coroutineContext[Job]) kugouLikedLoading = false }
        }
    }

    // ---- 签到 ----
    var kugouSignedDays by mutableStateOf<Set<Int>>(emptySet()); private set
    var kugouSigning by mutableStateOf(false); private set
    var kugouSignMessage by mutableStateOf(""); private set
    private var kugouSignLoadedMonth: Int = -1

    /** 本月已签到的日（概念版 svip 记录 + 本地兜底）。 */
    fun refreshKugouSign(force: Boolean = false) {
        if (!cloudEnabled || app.kugouCookie.isBlank()) return
        val month = java.time.LocalDate.now().monthValue
        if (!force && kugouSignLoadedMonth == month && kugouSignedDays.isNotEmpty()) return
        viewModelScope.launch {
            val remote = runCatching { app.kugou.signedDaysOfMonth() }.getOrDefault(emptySet())
            ensureActive()
            kugouSignLoadedMonth = month
            kugouSignedDays = remote + localKugouSignedDays()
        }
    }

    private fun localKugouSignedDays(): Set<Int> {
        val scope = currentKugouScope()
        if (scope == "guest") return emptySet()
        val today = java.time.LocalDate.now()
        val raw = kugouPrefs().getString("kugouSignedDays_$scope", "").orEmpty()
        if (raw.isBlank()) return emptySet()
        return raw.split(',').mapNotNull { token ->
            runCatching { java.time.LocalDate.parse(token) }.getOrNull()
                ?.takeIf { it.year == today.year && it.month == today.month }
                ?.dayOfMonth
        }.toSet()
    }

    private fun markLocalKugouSigned(date: java.time.LocalDate) {
        val scope = currentKugouScope()
        if (scope == "guest") return
        val prefs = kugouPrefs()
        val existing = prefs.getString("kugouSignedDays_$scope", "").orEmpty()
            .split(',').filter { it.isNotBlank() }.toMutableSet()
        existing += date.toString()
        prefs.edit().putString("kugouSignedDays_$scope", existing.joinToString(",")).apply()
    }

    /** 自动签到：仅在用户开启自动签到且账号已确认登录后触发。 */
    fun autoKugouSign() {
        if (!cloudEnabled || !settings.value.kugouAutoSign || kugouSessionState != KugouSessionState.AUTHENTICATED) return
        val scope = currentKugouScope()
        if (scope == "guest") return
        val today = java.time.LocalDate.now()
        val prefs = kugouPrefs()
        if (prefs.getString("kugouAutoSignDay_$scope", "") == today.toString()) return
        prefs.edit().putString("kugouAutoSignDay_$scope", today.toString()).apply()
        viewModelScope.launch {
            runCatching {
                app.kugou.claimDayVip(today.toString())
                app.kugou.upgradeDayVip()
            }
            markLocalKugouSigned(today)
            refreshKugouSign(force = true)
        }
    }

    /** 手动签到：两步都走，失败给出提示。 */
    fun kugouSignIn() {
        if (kugouSigning || app.kugouCookie.isBlank()) { error = tr("kugou_login_required", "请先登录酷狗概念版"); return }
        kugouSigning = true
        kugouSignMessage = ""
        val today = java.time.LocalDate.now()
        viewModelScope.launch {
            try {
                val claim = app.kugou.claimDayVip(today.toString())
                val upgrade = app.kugou.upgradeDayVip()
                val verifyCode = claim?.optInt("error_code", 0) ?: 0
                val failed = claim == null && upgrade == null
                if (verifyCode == 20028) {
                    kugouSignMessage = tr("kugou_sign_verify", "签到需要安全验证，请先在酷狗 App 完成一次签到")
                } else if (failed) kugouSignMessage = tr("kugou_sign_failed", "签到失败，请稍后重试")
                else {
                    markLocalKugouSigned(today)
                    kugouSignedDays = kugouSignedDays + today.dayOfMonth
                    kugouSignMessage = tr("kugou_sign_done", "签到成功，已领取今日会员")
                }
                refreshKugouSign(force = true)
                refreshKugou(force = true)
                refreshKugouVip(force = true)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { kugouSignMessage = tr("kugou_sign_failed", "签到失败，请稍后重试") }
            finally { kugouSigning = false }
        }
    }

    // ---- 歌单管理 / 导入 ----
    var kugouPlaylistBusy by mutableStateOf(false); private set
    var kugouImportBusy by mutableStateOf(false); private set

    fun kugouCreatePlaylist(name: String, onResult: (Boolean) -> Unit) {
        kugouCreatePlaylistInternal(name, null, onResult)
    }

    /** Create a playlist and put the current song into it once the server returns the list id. */
    fun kugouCreatePlaylistAndAddSong(name: String, song: Song, onResult: (Boolean) -> Unit) {
        kugouCreatePlaylistInternal(name, song, onResult)
    }

    private fun kugouCreatePlaylistInternal(name: String, songToAdd: Song?, onResult: (Boolean) -> Unit) {
        if (kugouPlaylistBusy) return
        val clean = name.trim()
        if (clean.isBlank()) { onResult(false); return }
        val tempId = -System.currentTimeMillis().coerceAtLeast(1L)
        val placeholder = CloudPlaylist(
            id = tempId,
            name = clean,
            count = 0,
            artwork = "",
            creatorId = kugouAccount?.userId ?: 0L,
            provider = PROVIDER_KUGOU,
            remoteId = "",
        )
        pendingKugouPlaylists = listOf(placeholder) + pendingKugouPlaylists
        kugouPlaylists = listOf(placeholder) + kugouPlaylists
        kugouPlaylistBusy = true
        onResult(true)
        viewModelScope.launch {
            val listId = runCatching { app.kugou.createPlaylist(clean) }.getOrNull()
            if (listId == null) {
                pendingKugouPlaylists = pendingKugouPlaylists.filterNot { it.id == tempId }
                kugouPlaylists = kugouPlaylists.filterNot { it.id == tempId }
                kugouMessage = tr("kugou_playlist_create_failed", "新建歌单失败，请确认登录状态后重试")
                kugouPlaylistBusy = false
                onResult(false)
                return@launch
            }
            if (listId.isBlank()) {
                kugouMessage = tr("kugou_playlist_created", "歌单已创建")
                kugouPlaylistBusy = false
                kotlinx.coroutines.delay(1000)
                refreshKugou(force = true)
                refreshKugouLiked(force = true)
                if (songToAdd != null) {
                    val resolved = runCatching {
                        app.kugou.userPlaylists(1, 60).firstOrNull { it.isOwn && it.name == clean }
                    }.getOrNull()
                    val resolvedListId = resolved?.listId.orEmpty()
                    if (resolvedListId.isNotBlank()) {
                        runCatching { app.kugou.addLikedTrack(resolvedListId, kugouSongWithDetails(songToAdd)) }
                        refreshKugou(force = true)
                    }
                }
                return@launch
            }
            val stableId = listId.toLongOrNull() ?: listId.hashCode().toLong()
            val created = placeholder.copy(
                id = stableId,
                remoteId = listId,
                count = if (songToAdd != null) 1 else placeholder.count,
            )
            kugouOwnListIds[stableId] = listId
            hiddenKugouPlaylistIds.remove(listId)
            pendingKugouPlaylists = pendingKugouPlaylists.map { if (it.id == tempId) created else it }
            kugouPlaylists = kugouPlaylists.map { if (it.id == tempId) created else it }
            kugouMessage = tr("kugou_playlist_created", "歌单已创建")
            kugouPlaylistBusy = false
            if (songToAdd != null) {
                val added = runCatching { app.kugou.addLikedTrack(listId, kugouSongWithDetails(songToAdd)) }.getOrDefault(false)
                if (!added) kugouMessage = tr("kugou_playlist_add_failed", "歌单已创建，但歌曲添加失败")
            }
            kotlinx.coroutines.delay(1200)
            refreshKugou(force = true)
            refreshKugouLiked(force = true)
        }
    }

    /** True for a self-created Kugou playlist, including the optimistic row. */
    fun isKugouOwnPlaylist(playlist: CloudPlaylist): Boolean =
        playlist.provider == PROVIDER_KUGOU && (
            playlist.remoteId.isBlank() || kugouOwnListIds.containsKey(playlist.id)
        )

    /** Add a Kugou song to one of the user's own Kugou playlists. */
    fun kugouAddSongToPlaylist(playlist: CloudPlaylist, song: Song, complete: (Boolean) -> Unit = {}) {
        if (!song.isKugou || playlist.provider != PROVIDER_KUGOU) { complete(false); return }
        kugouAddError = ""
        viewModelScope.launch {
            var listId = resolveKugouListId(playlist)
            if (listId.isBlank()) listId = resolveKugouListIdFromServer(playlist)
            if (listId.isBlank()) {
                kugouAddError = tr("kugou_playlist_not_writable", "该歌单不是自建歌单，无法添加歌曲")
                kugouMessage = tr("kugou_playlist_add_failed", "添加到歌单失败")
                complete(false)
                return@launch
            }
            val payload = kugouSongWithDetails(song)
            val ok = runCatching { app.kugou.addLikedTrack(listId, payload) }.getOrDefault(false)
            if (ok) {
                kugouPlaylists = kugouPlaylists.map { if (it.id == playlist.id) it.copy(count = it.count + 1) else it }
                pendingKugouPlaylists = pendingKugouPlaylists.map { if (it.id == playlist.id) it.copy(count = it.count + 1) else it }
            } else {
                kugouAddError = app.kugou.lastAddError
                kugouMessage = tr("kugou_playlist_add_failed", "添加到歌单失败")
            }
            complete(ok)
        }
    }

    /** 批量把酷狗歌曲加入用户自建的酷狗歌单（多选「收藏到歌单」按当前音源走酷狗接口）。 */
    fun kugouAddSongsToPlaylist(playlist: CloudPlaylist, tracks: List<Song>, complete: (Boolean) -> Unit = {}) {
        val kugouSongs = tracks.filter { it.isKugou }.distinctBy { it.key }
        if (kugouSongs.isEmpty() || playlist.provider != PROVIDER_KUGOU) { complete(false); return }
        kugouAddError = ""
        viewModelScope.launch {
            var listId = resolveKugouListId(playlist)
            if (listId.isBlank()) listId = resolveKugouListIdFromServer(playlist)
            if (listId.isBlank()) {
                kugouAddError = tr("kugou_playlist_not_writable", "该歌单不是自建歌单，无法添加歌曲")
                kugouMessage = tr("kugou_playlist_add_failed", "添加到歌单失败")
                complete(false)
                return@launch
            }
            var added = 0
            var failedDetail = ""
            for (song in kugouSongs) {
                val payload = runCatching { kugouSongWithDetails(song) }.getOrDefault(song)
                val ok = runCatching { app.kugou.addLikedTrack(listId, payload) }.getOrDefault(false)
                if (ok) added++ else {
                    failedDetail = app.kugou.lastAddError
                    break
                }
            }
            if (added > 0) {
                kugouPlaylists = kugouPlaylists.map { if (it.id == playlist.id) it.copy(count = it.count + added) else it }
                pendingKugouPlaylists = pendingKugouPlaylists.map { if (it.id == playlist.id) it.copy(count = it.count + added) else it }
            }
            if (added == kugouSongs.size) {
                complete(true)
            } else {
                kugouAddError = failedDetail
                kugouMessage = tr("kugou_playlist_add_failed", "添加到歌单失败")
                complete(false)
            }
        }
    }

    private fun resolveKugouListId(playlist: CloudPlaylist): String {
        kugouOwnListIds[playlist.id].orEmpty().takeIf { it.isNotBlank() }?.let { return it }
        val remote = playlist.remoteId
        return if (remote.isNotBlank() && remote.all(Char::isDigit)) remote else ""
    }

    private suspend fun resolveKugouListIdFromServer(playlist: CloudPlaylist): String {
        val all = runCatching { app.kugou.userPlaylists(1, 60) }.getOrNull().orEmpty()
        val writable = all.filter { (it.isOwn || it.isLiked) && it.listId.isNotBlank() }
        writable.forEach { kugouOwnListIds[it.toCloudPlaylist().id] = it.listId }
        val match = writable.firstOrNull { it.globalCollectionId == playlist.remoteId }
            ?: writable.firstOrNull { it.toCloudPlaylist().id == playlist.id }
            ?: writable.firstOrNull { it.name == playlist.name }
        return match?.listId.orEmpty()
    }

    /** 部分列表（如「我喜欢的」）只回 hash，缺 album_audio_id 时添歌会被上游拒绝，先补一次详情。 */
    private suspend fun kugouSongWithDetails(song: Song): Song {
        val hash = song.kugouHash
        if (hash.isBlank()) return song
        val audioId = song.kugouAlbumAudioId
        val albumId = song.albumRemoteId
        if (audioId.isNotBlank() && audioId != "0" && albumId.isNotBlank() && albumId != "0") return song
        val detail = runCatching { app.kugou.songsDetails(listOf(hash))[hash] }.getOrNull() ?: return song
        var filled = song.filledFrom(detail.toSong())
        val filledAudioId = audioId.takeIf { it.isNotBlank() && it != "0" } ?: detail.albumAudioId
        if (filledAudioId.isNotBlank() && filledAudioId != audioId) {
            val ref = runCatching { android.net.Uri.parse(song.uri).getQueryParameter("lyricRef") }.getOrNull()
                .orEmpty().ifBlank { detail.lyricRef }
            filled = filled.copy(uri = buildString {
                append("aura://kugou/").append(hash)
                append("?albumAudioId=").append(java.net.URLEncoder.encode(filledAudioId, "UTF-8"))
                if (ref.isNotEmpty()) append("&lyricRef=").append(java.net.URLEncoder.encode(ref, "UTF-8"))
            })
        }
        val filledAlbumId = if (albumId.isBlank() || albumId == "0") detail.albumId else albumId
        if (filledAlbumId.isNotBlank() && filledAlbumId != filled.albumRemoteId) {
            filled = filled.copy(albumRemoteId = filledAlbumId)
        }
        return filled
    }

    /** 管理接口（改名/删除/取消收藏）只认 listid，不是 global_collection_id。 */
    fun kugouManageListId(playlist: CloudPlaylist): String =
        kugouOwnListIds[playlist.id]
            ?: kugouCollectedListIds[playlist.remoteId].orEmpty().ifBlank { null }
            ?: kugouCollectedListIdsById[playlist.id]
            ?: playlist.remoteId

    fun kugouRenamePlaylist(remoteId: String, name: String, onResult: (Boolean) -> Unit) {
        if (kugouPlaylistBusy || remoteId.isBlank() || name.isBlank()) return
        kugouPlaylistBusy = true
        viewModelScope.launch {
            val ok = runCatching { app.kugou.renamePlaylist(remoteId, name) }.getOrDefault(false)
            if (ok) refreshKugou(force = true) else kugouMessage = tr("kugou_playlist_rename_failed", "重命名失败")
            kugouPlaylistBusy = false
            onResult(ok)
        }
    }

    fun kugouDeletePlaylist(remoteId: String, collected: Boolean = false, onResult: (Boolean) -> Unit) {
        if (kugouPlaylistBusy || remoteId.isBlank()) return
        val before = kugouPlaylists
        val matches = before.filter {
            it.remoteId == remoteId || kugouManageListId(it) == remoteId
        }
        hiddenKugouPlaylistIds.add(remoteId)
        matches.forEach { playlist ->
            hiddenKugouPlaylistIds.add(playlist.remoteId)
            kugouOwnListIds[playlist.id]?.let(hiddenKugouPlaylistIds::add)
        }
        kugouPlaylists = before.filterNot { it in matches }
        kugouPlaylistBusy = true
        onResult(true)
        viewModelScope.launch {
            val ok = runCatching { app.kugou.deletePlaylist(remoteId, collected) }.getOrDefault(false)
            if (ok) {
                kugouMessage = if (collected) tr("kugou_uncollect_done", "已取消收藏")
                    else tr("kugou_playlist_deleted", "歌单已删除")
                kugouPlaylistBusy = false
                kotlinx.coroutines.delay(900)
                refreshKugou(force = true)
            } else {
                hiddenKugouPlaylistIds.remove(remoteId)
                matches.forEach { playlist ->
                    hiddenKugouPlaylistIds.remove(playlist.remoteId)
                    kugouOwnListIds[playlist.id]?.let(hiddenKugouPlaylistIds::remove)
                }
                kugouPlaylists = (before + kugouPlaylists).distinctBy { it.id }
                kugouMessage = if (collected) tr("kugou_uncollect_failed", "取消收藏失败")
                    else tr("kugou_playlist_delete_failed", "删除歌单失败")
                kugouPlaylistBusy = false
                onResult(false)
            }
        }
    }

    // ---- 收藏别人的歌单 ----

    /** 这个歌单是否已经在我账号里（收藏过）。读 [kugouPlaylists] 保证 UI 能重组。 */
    fun isKugouCollected(globalCollectionId: String): Boolean {
        if (globalCollectionId.isBlank()) return false
        if (globalCollectionId in kugouCollectedListIds) return true
        if (globalCollectionId in kugouCollectAliases) return true
        return kugouPlaylists.any { it.remoteId == globalCollectionId && !isKugouOwned(it) }
    }

    fun isKugouOwned(playlist: CloudPlaylist): Boolean {
        if (playlist.specialType == 5) return true
        if (playlist.provider != PROVIDER_KUGOU) return false
        if (kugouOwnListIds.containsKey(playlist.id)) return true
        if (playlist.remoteId.isBlank()) return true
        if (playlist.remoteId in kugouCollectedListIds) return false
        if (kugouCollectedListIdsById.containsKey(playlist.id)) return false
        val owner = kugouAccount?.userId ?: 0L
        return owner > 0L && playlist.creatorId == owner
    }

    /** 收藏 / 取消收藏别人的歌单，成功后刷新我的歌单。 */
    fun toggleKugouCollect(playlist: CloudPlaylist, onResult: (Boolean) -> Unit = {}) {
        if (kugouPlaylistBusy) return
        if (app.kugouCookie.isBlank()) { error = tr("kugou_login_required", "请先登录酷狗概念版"); onResult(false); return }
        val gcid = playlist.remoteId
        if (gcid.isBlank()) { onResult(false); return }
        kugouPlaylistBusy = true
        viewModelScope.launch {
            val collected = isKugouCollected(gcid)
            val targetListId = kugouCollectedListIds[gcid].orEmpty()
                .ifBlank { kugouCollectedListIdsById[playlist.id].orEmpty() }
            if (collected && targetListId.isBlank()) {
                kugouPlaylistBusy = false
                refreshKugou(force = true)
                error = tr("kugou_uncollect_failed", "取消收藏失败，请稍后重试")
                onResult(false)
                return@launch
            }
            var newListId: String? = null
            val ok = runCatching {
                if (collected) {
                    if (targetListId.isBlank()) false else app.kugou.deletePlaylist(targetListId, collected = true)
                } else {
                    val rawListId = app.kugou.collectPlaylist(playlist.name, gcid)
                    if (rawListId == null) {
                        false
                    } else {
                        var listId = rawListId
                        if (listId.isBlank()) listId = resolveNewCollectedListId(gcid, playlist.name)
                        if (listId.isBlank()) {
                            false
                        } else {
                            val copied = app.kugou.copyPlaylistSongsToMyList(gcid, listId, playlist.count)
                            if (!copied) {
                                runCatching { app.kugou.deletePlaylist(listId, collected = true) }
                                hiddenKugouPlaylistIds.add(listId)
                                false
                            } else {
                                newListId = listId
                                true
                            }
                        }
                    }
                }
            }.getOrDefault(false)
            if (ok) {
                if (collected) {
                    val matches = kugouPlaylists.filter {
                        it.provider == PROVIDER_KUGOU && (it.remoteId == gcid || kugouManageListId(it) == targetListId)
                    }
                    hiddenKugouPlaylistIds.add(gcid)
                    hiddenKugouPlaylistIds.add(targetListId)
                    matches.forEach { p ->
                        hiddenKugouPlaylistIds.add(p.remoteId)
                        kugouCollectedListIds[p.remoteId]?.let(hiddenKugouPlaylistIds::add)
                    }
                    val removedOrigins = kugouCollectAliases.filterValues { it == targetListId }.keys.toList() + gcid
                    removedOrigins.forEach { origin ->
                        kugouCollectAliases.remove(origin)
                        kugouPendingCollects.remove(origin)
                    }
                    kugouCollectedListIds.entries.removeAll { it.key == gcid || it.value == targetListId }
                    kugouCollectedListIdsById.entries.removeAll { it.value == targetListId }
                    kugouPlaylists = kugouPlaylists.filterNot { it in matches }
                    persistKugouCollectAliases()
                } else {
                    val listId = newListId.orEmpty()
                    hiddenKugouPlaylistIds.removeAll(setOf(gcid, playlist.id.toString()))
                    kugouCollectAliases[gcid] = listId
                    kugouPendingCollects[gcid] = System.currentTimeMillis()
                    if (listId.isNotBlank()) {
                        kugouCollectedListIds[gcid] = listId
                        kugouCollectedListIdsById[playlist.id] = listId
                    }
                    persistKugouCollectAliases()
                }
                kugouMessage = if (collected) tr("kugou_uncollected", "已取消收藏") else tr("kugou_collected", "已收藏到我的歌单")
                if (!collected) delay(500)
                refreshKugou(force = true)
            } else {
                val failed = if (collected) tr("kugou_uncollect_failed", "取消收藏失败")
                else tr("kugou_collect_failed", "收藏失败，请稍后重试")
                kugouMessage = failed
                error = failed
            }
            kugouPlaylistBusy = false
            onResult(ok)
        }
    }

    /** 收藏接口没回 listid 时，从最新 /user/playlist 里按来源字段或新出现的同名副本找回新 listid。 */
    private suspend fun resolveNewCollectedListId(originGcid: String, name: String): String {
        repeat(3) { attempt ->
            if (attempt > 0) delay(450)
            val rows = runCatching { app.kugou.userPlaylists(1, 60, noCache = true) }
                .getOrDefault(emptyList())
                .filter { it.isCollectedCopy && it.listId.isNotBlank() }
            rows.firstOrNull { it.matchesCollectedOrigin(originGcid) }?.let { return it.listId }
            val unknown = rows.filter { it.listId !in kugouServerListIds }
            unknown.firstOrNull { it.name.trim() == name.trim() }?.let { return it.listId }
            if (unknown.size == 1) return unknown.first().listId
        }
        return ""
    }

    fun importKugouPlaylist(url: String, onResult: (Boolean) -> Unit) {
        if (kugouImportBusy) return
        val link = url.trim()
        if (link.isBlank()) { onResult(false); return }
        kugouImportBusy = true
        kugouMessage = ""
        viewModelScope.launch {
            var ok = false
            try {
                val taskId = app.kugou.importPlaylist(link)
                if (taskId.isNullOrBlank()) {
                    kugouMessage = tr("kugou_import_failed", "导入失败，请检查歌单链接是否有效")
                    return@launch
                }
                kugouMessage = tr("kugou_import_processing", "正在导入歌单…")
                repeat(50) {
                    delay(1200)
                    val entry = runCatching { app.kugou.importTaskEntry(taskId) }.getOrNull()
                    val status = entry?.optInt("status", entry.optInt("task_status", -1)) ?: -1
                    if (status == 3) {
                        ok = true
                        kugouMessage = tr("kugou_import_success", "导入成功，歌单已加入酷狗")
                        refreshKugou(force = true)
                        refreshKugouLiked(force = true)
                        return@launch
                    }
                    if (status >= 10) {
                        kugouMessage = tr("kugou_import_failed_status", "导入失败（状态码 %s），请确认链接公开可访问").format(status)
                        return@launch
                    }
                }
                kugouMessage = tr("kugou_import_timeout", "导入仍在处理中，请稍后下拉刷新歌单")
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                kugouMessage = tr("kugou_import_failed", "导入失败，请检查歌单链接是否有效")
            } finally {
                kugouImportBusy = false
                onResult(ok)
            }
        }
    }

    // ---- 搜索联想 ----
    var kugouSuggestions by mutableStateOf<List<String>>(emptyList()); private set
    private var kugouSuggestJob: Job? = null

    fun updateKugouSuggestions(query: String) {
        kugouSuggestJob?.cancel()
        val keyword = query.trim()
        kugouSuggestions = emptyList()
        if (keyword.length < 1) return
        kugouSuggestJob = viewModelScope.launch {
            delay(220)
            val list = runCatching { app.kugou.searchSuggest(keyword) }.getOrDefault(emptyList())
            ensureActive()
            kugouSuggestions = list
        }
    }

    private fun syncKugouLikedContent(song: Song, hash: String, liked: Boolean) {
        val delta = if (liked) 1 else -1
        kugouPlaylists = kugouPlaylists.map {
            if (it.provider == PROVIDER_KUGOU && it.specialType == 5) {
                it.copy(count = (it.count + delta).coerceAtLeast(0))
            } else it
        }
        val contents = LinkedHashSet<CloudPlaylistContent>()
        contents.addAll(cloudContents.values)
        collectionDestinations.values.mapNotNullTo(contents) { it.cloud }
        contents
            .filter { it.playlist.provider == PROVIDER_KUGOU && it.playlist.specialType == 5 }
            .forEach { content ->
                val rawFiltered = content.rawSongs.filterNot { it.kugouHash == hash }
                content.rawSongs = if (liked) rawFiltered + song else rawFiltered
                content.songs = if (liked) listOf(song) + content.songs.filterNot { it.kugouHash == hash }
                else content.songs.filterNot { it.kugouHash == hash }
                content.total = (content.total + delta).coerceAtLeast(0)
                content.playlist = content.playlist.copy(count = (content.playlist.count + delta).coerceAtLeast(0))
                val snapshotKey = collectionKeyOf(content.playlist)
                if (content.songs.isEmpty()) {
                    playlistSnapshotCache.remove(snapshotKey)
                } else if (!content.hasMore) {
                    persistPlaylistSnapshot(snapshotKey, content.songs, content.total, content.playlist.count)
                }
            }
    }

    private fun setKugouLiked(song: Song, liked: Boolean) {
        val hash = song.kugouHash
        if (hash.isBlank()) { kugouMessage = tr("kugou_like_failed", "同步到酷狗失败，请稍后重试"); return }
        if (app.kugouCookie.isBlank()) { error = tr("kugou_login_required", "请先登录酷狗概念版"); return }
        if (!kugouLiking.add(hash)) return
        kugouLikedHashes = if (liked) kugouLikedHashes + hash else kugouLikedHashes - hash
        notifyNotificationControlsChanged()
        kugouLikedSongs = if (liked) listOf(song) + kugouLikedSongs.filterNot { it.kugouHash == hash }
        else kugouLikedSongs.filterNot { it.kugouHash == hash }
        syncKugouLikedContent(song, hash, liked)
        val knownFileId = if (liked) 0L else kugouLikedFileIds[hash] ?: 0L
        kugouLikedFileIds.remove(hash)
        val prefs = kugouPrefs()
        val scope = currentKugouScope()
        val generation = kugouGeneration
        viewModelScope.launch {
            try {
                val listId = kugouLikedListId.ifBlank { app.kugou.likedPlaylist()?.listId.orEmpty() }
                    .ifBlank { KUGOU_LIKED_FALLBACK_LIST_ID }
                val ok = if (liked) app.kugou.addLikedTrack(listId, kugouSongWithDetails(song))
                else app.kugou.removeLikedTrack(listId, hash, knownFileId)
                if (generation != kugouGeneration || scope != currentKugouScope()) return@launch
                kugouLikedListId = listId
                if (!ok) {
                    KugouSyncQueue.enqueue(prefs, scope, hash, liked, song)
                    kugouMessage = tr("kugou_like_failed", "同步到酷狗失败，请稍后重试")
                    return@launch
                }
                KugouSyncQueue.markSynced(prefs, scope, hash)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (generation == kugouGeneration && scope == currentKugouScope()) {
                    KugouSyncQueue.enqueue(prefs, scope, hash, liked, song)
                    kugouMessage = tr("kugou_like_failed", "同步到酷狗失败，请稍后重试")
                }
            } finally { kugouLiking.remove(hash) }
        }
    }

    /** 重试本地未同步成功的喜欢/取消喜欢；远程已一致的操作直接清队列。 */
    private fun flushPendingLikes() {
        val prefs = kugouPrefs()
        val scope = currentKugouScope()
        if (scope == "guest" || kugouSessionState != KugouSessionState.AUTHENTICATED) return
        val pending = KugouSyncQueue.pending(prefs, scope)
        if (pending.isEmpty()) return
        val generation = kugouGeneration
        viewModelScope.launch {
            val listId = kugouLikedListId.ifBlank {
                app.kugou.likedPlaylist()?.listId.orEmpty().ifBlank { KUGOU_LIKED_FALLBACK_LIST_ID }
            }
            pending.forEach { op ->
                ensureActive()
                if (generation != kugouGeneration || scope != currentKugouScope() ||
                    kugouSessionState != KugouSessionState.AUTHENTICATED
                ) return@launch
                val alreadyLiked = op.hash in kugouLikedHashes
                val success = runCatching {
                    when {
                        op.liked && !alreadyLiked && op.song != null -> app.kugou.addLikedTrack(listId, op.song)
                        !op.liked && alreadyLiked -> app.kugou.removeLikedTrack(listId, op.hash, kugouLikedFileIds[op.hash] ?: 0L)
                        else -> true
                    }
                }.getOrDefault(false)
                if (success) KugouSyncQueue.markSynced(prefs, scope, op.hash)
            }
        }
    }

    fun refreshKugouCharts(force: Boolean = false) {
        if (!cloudEnabled || kugouChartsLoading || (!force && kugouCharts.isNotEmpty())) return
        kugouChartsLoading = true
        kugouChartsFailed = false
        kugouChartsJob = viewModelScope.launch {
            try {
                val charts = app.kugou.charts()
                val filled = charts.map { chart ->
                    if (chart.tracks.isNotEmpty() || chart.id.isBlank()) chart
                    else {
                        val preview = runCatching {
                            app.kugou.chartSongs(chart.id, 1, 3).items.map {
                                NeteaseChartTrackPreview(it.title, it.artist)
                            }
                        }.getOrDefault(emptyList())
                        if (preview.isEmpty()) chart else chart.copy(tracks = preview)
                    }
                }
                kugouCharts = filled
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { kugouChartsFailed = true }
            finally { if (isActive) kugouChartsLoading = false }
        }
    }

    /** 心动：个性化推荐歌曲，失败时保留旧列表并置失败标记。 */
    fun refreshKugouGuess(force: Boolean = false) {
        if (!cloudEnabled) return
        if (!force && kugouGuessSongs.isNotEmpty()) return
        if (kugouGuessLoading) return
        kugouGuessLoading = true
        kugouGuessFailed = false
        kugouGuessJob = viewModelScope.launch {
            try {
                val fresh = runCatching { app.kugou.guessSongs().map { it.toSong() } }.getOrNull()
                if (!fresh.isNullOrEmpty()) {
                    registerSongs(fresh)
                    kugouGuessPool = (kugouGuessPool + fresh).distinctBy { it.key }
                }
                if (kugouGuessPool.size < KUGOU_GUESS_PAGE * 2) {
                    val extra = runCatching { app.kugou.newSongs(1, 30).items.map { it.toSong() } }.getOrNull()
                    if (!extra.isNullOrEmpty()) {
                        registerSongs(extra)
                        kugouGuessPool = (kugouGuessPool + extra).distinctBy { it.key }
                    }
                }
                val likedPool = kugouLikedPool()
                if (likedPool.isNotEmpty()) {
                    kugouGuessPool = interleaveLiked(kugouGuessPool, likedPool, every = 3)
                    registerSongs(kugouGuessPool)
                }
                if (kugouGuessPool.isEmpty()) {
                    kugouGuessFailed = true
                } else {
                    kugouGuessCursor = (kugouGuessCursor + KUGOU_GUESS_PAGE) % kugouGuessPool.size
                    val window = (0 until minOf(KUGOU_GUESS_PAGE, kugouGuessPool.size))
                        .map { kugouGuessPool[(kugouGuessCursor + it) % kugouGuessPool.size] }
                    kugouGuessSongs = window
                    kugouGuessFailed = false
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { kugouGuessFailed = kugouGuessPool.isEmpty() }
            finally { if (isActive) kugouGuessLoading = false }
        }
    }

    /** 每日推荐（需登录）与新歌速递。 */
    fun refreshKugouHome(force: Boolean = false) {
        if (!cloudEnabled || kugouHomeLoading) return
        val hidden = settings.value.homeLayout(btm.m.auraplayer.data.HomeSectionTarget.KUGOU).hidden
        val needDaily = "daily_radar" !in hidden
        val needFresh = "singles" !in hidden
        if (!needDaily && !needFresh) return
        val loggedIn = app.kugouCookie.isNotBlank()
        val dailyLoaded = !needDaily || !loggedIn || kugouDailySongs.isNotEmpty()
        val freshLoaded = !needFresh || kugouNewSongs.isNotEmpty()
        if (!force && dailyLoaded && freshLoaded) return
        kugouHomeLoading = true
        kugouHomeJob = viewModelScope.launch {
            try {
                val daily = async { if (loggedIn && needDaily) runCatching { app.kugou.dailySongs().map { it.toSong() } }.getOrNull() else null }
                val fresh = async { if (needFresh) runCatching { app.kugou.newSongs(1, 30).items.map { it.toSong() } }.getOrNull() else null }
                val dailyList = daily.await(); val freshList = fresh.await()
                ensureActive()
                if (dailyList != null) kugouDailySongs = dailyList
                if (freshList != null) kugouNewSongs = freshList
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { }
            finally { if (isActive) kugouHomeLoading = false }
        }
    }

    private fun kugouChartContent(chart: KugouChart) = CloudPlaylistContent(
        CloudPlaylist(KugouIds.numeric(chart.id), chart.name, chart.count, chart.artwork,
            provider = PROVIDER_KUGOU, remoteId = chart.id),
        "kugou_chart", chart.id,
    )

    private fun kugouHomeContent(source: String, title: String, artwork: String) = CloudPlaylistContent(
        CloudPlaylist(KugouIds.numeric(source), title, 0, artwork, provider = PROVIDER_KUGOU, remoteId = source),
        source, source,
    )

    internal fun openKugouChart(chart: KugouChart) {
        if (!cloudEnabled) return
        val content = kugouChartContent(chart)
        pushCollection(MusicCollection("cloud:kugou:chart:${chart.id}", chart.name, "", emptyList(), chart.artwork), content)
        loadCloudSongs(content)
    }

    internal fun playKugouChart(chart: KugouChart) = playKugouHomeCollection(kugouChartContent(chart))

    internal fun playKugouHomePlaylist(playlist: CloudPlaylist) = playKugouHomeCollection(CloudPlaylistContent(playlist))

    internal fun openKugouDaily() {
        if (!cloudEnabled) return
        val title = tr("daily_recommend", "每日推荐")
        val content = kugouHomeContent("kugou_daily", title, kugouDailySongs.firstOrNull()?.artwork.orEmpty())
        pushCollection(MusicCollection("cloud:kugou:daily", title, "", emptyList(), content.playlist.artwork), content)
        loadCloudSongs(content)
    }

    internal fun playKugouDaily() = playKugouHomeCollection(
        kugouHomeContent("kugou_daily", tr("daily_recommend", "每日推荐"), kugouDailySongs.firstOrNull()?.artwork.orEmpty()),
    )

    internal fun openKugouNew() {
        if (!cloudEnabled) return
        val title = tr("new_songs", "新歌速递")
        val content = kugouHomeContent("kugou_new", title, kugouNewSongs.firstOrNull()?.artwork.orEmpty())
        pushCollection(MusicCollection("cloud:kugou:new", title, "", emptyList(), content.playlist.artwork), content)
        loadCloudSongs(content)
    }

    internal fun playKugouNew() = playKugouHomeCollection(
        kugouHomeContent("kugou_new", tr("new_songs", "新歌速递"), kugouNewSongs.firstOrNull()?.artwork.orEmpty()),
    )

    private fun playKugouHomeCollection(content: CloudPlaylistContent) {
        if (!cloudEnabled) return
        kugouHomePlayJob?.cancel()
        loadCloudSongs(content, onLoaded = { tracks -> playCollection(tracks, 0, content) })
        kugouHomePlayJob = content.job
    }

    private fun clearKugouState(departingScope: String = currentKugouScope()) {
        kugouJob?.cancel(); kugouLikedJob?.cancel(); kugouChartsJob?.cancel(); kugouHomeJob?.cancel(); kugouHomePlayJob?.cancel()
        kugouGuessJob?.cancel(); kugouFmPreviewJob?.cancel(); kugouFmPreviewJob = null
        kugouSuggestJob?.cancel()
        kugouGeneration++
        kugouLoading = false; kugouFailed = false; kugouMessage = ""; pendingKugouRefresh = false
        kugouAccount = null; kugouVipInfo = CloudVipInfo()
        kugouPlaylists = emptyList(); pendingKugouPlaylists = emptyList(); kugouPlaylistBusy = false
        kugouSubscribedAlbums = emptyList()
        kugouPurchasedAlbums = emptyList(); kugouPurchasedSongs = emptyList()
        kugouRecommended = emptyList(); kugouDailySongs = emptyList(); kugouNewSongs = emptyList()
        kugouCharts = emptyList(); kugouChartsLoading = false; kugouChartsFailed = false
        kugouGuessSongs = emptyList(); kugouGuessPool = emptyList(); kugouGuessCursor = 0
        kugouGuessLoading = false; kugouGuessFailed = false; kugouFmPreviewSong = null
        kugouSuggestions = emptyList()
        kugouOwnListIds.clear()
        kugouLikedLoading = false
        kugouLikedFresh = false
        kugouLikedSongs = emptyList(); kugouLikedHashes = emptySet(); kugouLikedListId = ""
        kugouLikedFileIds.clear(); kugouCollectedListIds.clear()
        kugouCollectedListIdsById.clear()
        kugouServerListIds = emptySet()
        clearKugouCollectAliases(departingScope)
        val prefs = kugouPrefs()
        KugouSyncQueue.purgeLegacyUnscoped(prefs)
        KugouSyncQueue.clearAccount(prefs, departingScope)
    }

    /** Pure local mode: stop every cloud job, drop cloud queue entries and forget in-memory cloud state. */
    private fun shutdownCloud() {
        cloudGeneration++
        clearKugouState()
        queries.value.takeIf { it.cloud }?.let { searchCloud = false; submitSearch() }
        controller?.let { player ->
            val keep = (0 until player.mediaItemCount).filter { !songFor(player.getMediaItemAt(it)).cloud }
            if (keep.size != player.mediaItemCount) {
                if (current?.cloud == true) player.stop()
                for (index in (0 until player.mediaItemCount).reversed()) if (index !in keep) player.removeMediaItem(index)
            }
        }
        resetCloudState()
    }

    private var controller: MediaController? = null
    private var pendingSeekTarget: Long? = null
    private var pendingSeekAtMs: Long = 0L

    private fun shouldHoldOptimisticSeek(player: Player): Boolean {
        val target = pendingSeekTarget ?: return false
        val now = android.os.SystemClock.elapsedRealtime()
        val elapsed = now - pendingSeekAtMs
        val pos = runCatching { player.currentPosition }.getOrDefault(target)
        val nearTarget = kotlin.math.abs(pos - target) <= 900L
        val buffering = runCatching { player.playbackState == Player.STATE_BUFFERING }.getOrDefault(false)
        if (nearTarget || elapsed > 6_000L || (!buffering && elapsed > 1_500L)) {
            pendingSeekTarget = null
            return false
        }
        return true
    }
    private val knownSongs = object : LinkedHashMap<String, Song>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>): Boolean = size > 1200
    }

    /** 云端列表常常只带半套字段；用已有记录补齐，避免把正在播放的歌刷成「未知歌曲」。 */
    private fun Song.filledFrom(previous: Song): Song = copy(
        title = title.ifBlank { previous.title },
        artist = artist.ifBlank { previous.artist },
        album = album.ifBlank { previous.album },
        artwork = artwork.ifBlank { previous.artwork },
        duration = duration.takeIf { it > 0 } ?: previous.duration,
        albumId = albumId.takeIf { it > 0 } ?: previous.albumId,
        artistId = artistId.takeIf { it > 0 } ?: previous.artistId,
        albumRemoteId = albumRemoteId.ifBlank { previous.albumRemoteId },
        artists = artists.ifEmpty { previous.artists },
        provider = provider.ifBlank { previous.provider },
    )

    private fun registerSongs(list: Iterable<Song>) {
        list.forEach { song ->
            val previous = knownSongs[song.key]
            knownSongs[song.key] = if (previous == null) song else song.filledFrom(previous)
        }
    }
    private val cloudCreditsSongSeeds = object : LinkedHashMap<String, Song>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Song>): Boolean = size > 256
    }
    private val songCreditsCache = object : LinkedHashMap<String, SongCreditsData>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SongCreditsData>): Boolean = size > 128
    }
    private var lastCurrentKey: String? = null
    private var activeSongKey: String? = null
    private var pendingPlayKey: String? = null
    private var pendingPlayNextId: String? = null
    private var pendingPlayNextIndex: Int = -1
    private var pendingRestoreShuffle: Boolean = false
    private var pendingRestoreRepeatOne: Boolean = false
    private var future = buildControllerFuture()
    private var reconnectJob: kotlinx.coroutines.Job? = null

    private fun buildControllerFuture(): com.google.common.util.concurrent.ListenableFuture<MediaController> =
        MediaController.Builder(app, SessionToken(app, ComponentName(app, PlaybackService::class.java)))
            .setListener(object : MediaController.Listener {
                override fun onDisconnected(controller: MediaController) {
                    if (controller !== this@AuraViewModel.controller) return
                    this@AuraViewModel.controller = null
                    btm.m.auraplayer.playback.PlaybackDiag.log("VM", "MediaController disconnected, reconnecting")
                    scheduleControllerReconnect()
                }
            })
            .buildAsync()

    private fun attachControllerFuture(target: com.google.common.util.concurrent.ListenableFuture<MediaController>) {
        target.addListener({
            runCatching { target.get() }.onSuccess { mc ->
                if (controller != null && controller !== mc) {
                    runCatching { mc.release() }
                    return@onSuccess
                }
                controller = mc
                mc.addListener(listener)
                restoreRoamingSessionIfNeeded(mc)
                listener.onEvents(mc, Player.Events(androidx.media3.common.FlagSet.Builder().build()))
            }.onFailure {
                if (controller == null) error = tr("player_connect_error", "无法连接播放服务")
            }
        }, ContextCompat.getMainExecutor(app))
    }

    private fun scheduleControllerReconnect() {
        if (reconnectJob?.isActive == true) return
        reconnectJob = viewModelScope.launch {
            var attempts = 0
            while (isActive && controller == null && attempts < 12) {
                attempts++
                delay(if (attempts == 1) 300L else 1_000L)
                val next = buildControllerFuture()
                future = next
                attachControllerFuture(next)
                delay(150L)
                if (controller != null) break
                if (attempts < 12) runCatching { MediaController.releaseFuture(next) }
            }
        }
    }

    private fun restoreRoamingSessionIfNeeded(player: Player) {
        if (roamingModeActive || roamingActiveProvider != null) return
        if (player.mediaItemCount <= 0 || player.currentMediaItem == null) return
        val provider = btm.m.auraplayer.playback.PlaybackService.activeInstance?.roamingSessionProvider
            ?: btm.m.auraplayer.playback.PlaybackService.savedRoamingProvider(app)
            ?: return
        if (provider != ROAMING_PROVIDER_KUGOU) return
        markRoaming(true, provider)
        lastExitedRoamingAtMs = 0L
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            current = player.currentMediaItem?.let(::songFor)
            if (current?.key != lastCurrentKey) {
                lastCurrentKey = current?.key
                if (pendingPlayKey == current?.key) pendingPlayKey = null
                if (pendingPlayKey == null) activeSongKey = current?.key
                pendingSeekTarget = null
                qualityJob?.cancel()
                qualitySongKey = null
                qualityLoading = false
                qualityError = false
                availableQualities = emptyList()
                qualityDetails = emptyList()
                streamInfo = current?.let(btm.m.auraplayer.playback.PlaybackStreams::forSong)
            }
            val timelineChanged = events.containsAny(
                Player.EVENT_TIMELINE_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
            ) || queue.size != player.mediaItemCount
            if (timelineChanged) {
                queue = (0 until player.mediaItemCount).map { songFor(player.getMediaItemAt(it)) }
            }
            queueIndex = player.currentMediaItemIndex
            val previousPlaybackMode = playbackMode
            playbackMode = when {
                roamingModeActive -> ROAMING_PLAYBACK_MODE
                player.repeatMode == Player.REPEAT_MODE_ONE -> 2
                player.shuffleModeEnabled -> 1
                else -> 0
            }
            if (playbackMode != previousPlaybackMode) notifyNotificationControlsChanged()
            duration = player.duration.takeIf { it > 0 } ?: current?.duration ?: 0
            if (!shouldHoldOptimisticSeek(player)) {
                position = player.currentPosition.coerceAtLeast(0)
            }
            runCatching { player.bufferedPosition }.getOrNull()?.coerceAtLeast(0L)?.let { if (it != bufferedPosition) bufferedPosition = it }
            if (events.containsAny(
                    Player.EVENT_TRACKS_CHANGED,
                    Player.EVENT_TIMELINE_CHANGED,
                    Player.EVENT_MEDIA_ITEM_TRANSITION,
                ) || audioFormat == null
            ) {
                audioFormat = player.currentTracks.groups.firstOrNull { it.type == androidx.media3.common.C.TRACK_TYPE_AUDIO && it.isSelected }
                    ?.let { group -> (0 until group.length).firstOrNull(group::isTrackSelected)?.let(group::getTrackFormat) }
                if (current?.cloud == false) localAudioDetails = (localAudioBase ?: btm.m.auraplayer.playback.AudioDetails()).withFormat(audioFormat)
            }
            loadLyrics(current)
            playing = player.playWhenReady &&
                player.playbackState != Player.STATE_ENDED &&
                player.playbackState != Player.STATE_IDLE
            playbackRequested = player.playWhenReady && player.playbackState != Player.STATE_ENDED
            buffering = player.playbackState == Player.STATE_BUFFERING
            playbackSpeed = player.playbackParameters.speed
            cloudQueue?.takeIf { !roamingModeActive && !it.failed && player.currentMediaItemIndex >= player.mediaItemCount - 5 }
                ?.let { loadCloudSongs(it) }
            if (roamingModeActive && player.mediaItemCount > 0 &&
                player.currentMediaItemIndex >= player.mediaItemCount - ROAMING_LOW_WATER
            ) {
                loadMoreRoamingSongs(player)
            }
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            knownSongs[mediaItem?.mediaId]?.let { history.record(it); recordQueueHistory(it) }
            if (bufferedPosition != 0L) bufferedPosition = 0L
            if ((pendingRestoreShuffle || pendingRestoreRepeatOne) && controller != null) {
                val reachedPending = mediaItem?.mediaId == pendingPlayNextId ||
                    (pendingPlayNextIndex >= 0 && controller!!.currentMediaItemIndex >= pendingPlayNextIndex) ||
                    reason != Player.MEDIA_ITEM_TRANSITION_REASON_AUTO
                if (reachedPending) {
                    if (pendingRestoreShuffle) controller?.shuffleModeEnabled = true
                    if (pendingRestoreRepeatOne) controller?.repeatMode = Player.REPEAT_MODE_ONE
                    pendingRestoreShuffle = false
                    pendingRestoreRepeatOne = false
                    pendingPlayNextId = null
                    pendingPlayNextIndex = -1
                }
            }
        }
        override fun onPlayerError(e: PlaybackException) {
            // PlaybackService 统一负责重试、自动跳过与严重错误提示，避免界面先弹一次错误。
        }
    }
    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) { refreshLibrary(debounce = true) }
    }
    private val notificationControlsBridge = object : NotificationControlsBridge {
        override fun isFavorite(song: Song): Boolean = this@AuraViewModel.isFavorite(song)
        override fun toggleFavorite(song: Song) = this@AuraViewModel.toggleFavorite(song)
        override fun playbackMode(): Int = this@AuraViewModel.playbackMode
        override fun cyclePlaybackMode() = this@AuraViewModel.cyclePlaybackMode()
    }
    private fun notifyNotificationControlsChanged() {
        btm.m.auraplayer.playback.PlaybackService.activeInstance?.syncMediaButtonPreferences()
    }
    private var contentObserverRegistered = false
    private var downloadsListenerRegistered = false
    private var colorOsLyricsGeneration = 0
    private var lastColorOsLyricsEnabled: Boolean? = null
    var kugouSessionState by mutableStateOf(
        if (app.kugouCookie.isNotBlank()) KugouSessionState.STORED_UNVERIFIED else KugouSessionState.GUEST,
    ); private set
    var kugouSessionNotice by mutableStateOf(
        when (app.kugouSessionLoadResult) {
            is btm.m.auraplayer.data.KugouSessionLoadResult.Corrupted -> "本地登录凭据已损坏，请重新登录"
            is btm.m.auraplayer.data.KugouSessionLoadResult.KeyUnavailable -> "安全密钥暂不可用，请重新登录"
            else -> ""
        },
    ); private set
    var kugouLoggedIn by mutableStateOf(app.kugouCookie.isNotBlank()); private set
    var kugouNickname by mutableStateOf(app.kugouNickname); private set
    var kugouQrImage by mutableStateOf(""); private set
    var kugouQrUrl by mutableStateOf(""); private set
    var kugouLoginMode by mutableStateOf("kugou"); private set
    var kugouLoginMessage by mutableStateOf(""); private set
    var kugouCaptchaSending by mutableStateOf(false); private set
    var kugouPhoneLogging by mutableStateOf(false); private set
    var kugouPhoneCountdown by mutableIntStateOf(0); private set
    var kugouPendingAccounts by mutableStateOf<List<btm.m.auraplayer.data.KugouLoginAccount>>(emptyList()); private set
    private var kugouPhoneMobile = ""
    private var kugouPhoneCode = ""
    private var kugouPhoneCountdownJob: kotlinx.coroutines.Job? = null
    private var kugouLoginJob: kotlinx.coroutines.Job? = null
    private var kugouThirdPartySession: org.json.JSONObject? = null
    private var kugouQrPrefetch: btm.m.auraplayer.data.KugouQrSession? = null
    private var kugouQrPrefetchJob: Job? = null
    private val playlistSnapshotCache by lazy { CloudPlaylistSnapshotCache(app) }
    init {
        app.notificationControlsBridge = notificationControlsBridge
        attachControllerFuture(future)
        viewModelScope.launch {
            delay(150L)
            app.contentResolver.registerContentObserver(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, observer)
            contentObserverRegistered = true
            downloadsPreferences.registerOnSharedPreferenceChangeListener(downloadsListener)
            downloadsListenerRegistered = true
        }
        viewModelScope.launch(Dispatchers.Main) {
            app.kugouSessionReady.collect { ready ->
                if (!ready) return@collect
                if (kugouSessionState == KugouSessionState.AUTHENTICATED) return@collect
                val hasCookie = app.kugouCookie.isNotBlank()
                kugouSessionState = if (hasCookie) KugouSessionState.STORED_UNVERIFIED else KugouSessionState.GUEST
                kugouLoggedIn = hasCookie
                if (hasCookie) {
                    kugouNickname = app.kugouNickname
                    kugouSessionNotice = ""
                    validateSessions()
                } else {
                    kugouSessionNotice = when (app.kugouSessionLoadResult) {
                        is btm.m.auraplayer.data.KugouSessionLoadResult.Corrupted -> "本地登录凭据已损坏，请重新登录"
                        is btm.m.auraplayer.data.KugouSessionLoadResult.KeyUnavailable -> "安全密钥暂不可用，请重新登录"
                        else -> ""
                    }
                }
            }
        }
        viewModelScope.launch {
            btm.m.auraplayer.playback.PlaybackFailureNotifier.events.collect { event ->
                if (event.fatal) {
                    error = event.message
                } else {
                    Toast.makeText(app, event.message, Toast.LENGTH_SHORT).show()
                }
            }
        }
        viewModelScope.launch {
            while (isActive) {
                val player = controller
                if (player != null) {
                    val colorOsLyricsEnabled = app.nowPlaying.state.value.colorOsLyrics
                    if (colorOsLyricsEnabled != lastColorOsLyricsEnabled) {
                        lastColorOsLyricsEnabled = colorOsLyricsEnabled
                        current?.let { publishColorOsLyrics(it) }
                    }
                    streamInfo = current?.let(btm.m.auraplayer.playback.PlaybackStreams::forSong)
                    if (!shouldHoldOptimisticSeek(player)) {
                        position = player.currentPosition.coerceAtLeast(0)
                    }
                    runCatching { player.bufferedPosition }.getOrNull()?.coerceAtLeast(0L)?.let { if (it != bufferedPosition) bufferedPosition = it }
                    duration = player.duration.takeIf { it > 0 } ?: current?.duration ?: 0
                    var lo = 0
                    var hi = lyrics.size - 1
                    var lyricIndex = -1
                    while (lo <= hi) {
                        val mid = (lo + hi) ushr 1
                        if (lyrics[mid].start <= position) {
                            lyricIndex = mid
                            lo = mid + 1
                        } else {
                            hi = mid - 1
                        }
                    }
                    currentLyricLine = if (lyricIndex >= 0) lyrics[lyricIndex].text.trim() else ""
                    val previousSleepRemaining = sleepRemaining
                    val previousSleepEnd = sleepTimerEnd
                    sleepRemaining = (playbackPreferences.sleepDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                    sleepTimerEnd = PlaybackService.activeInstance?.sleepTimerEnd
                    if ((sleepRemaining > 0L) != (previousSleepRemaining > 0L) || sleepTimerEnd != previousSleepEnd) {
                        notifyNotificationControlsChanged()
                    }
                    val playbackActive = player.isPlaying ||
                        player.playbackState == androidx.media3.common.Player.STATE_BUFFERING
                    val quietPolling = !playerPageVisible
                    delay(
                        when {
                            quietPolling && playbackActive -> 1_000L
                            quietPolling -> 3_000L
                            playbackActive -> 100L
                            else -> 500L
                        },
                    )
                } else {
                    delay(1_000L)
                }
            }
        }
        viewModelScope.launch {
            delay(260L)
            refreshLibrary()
            refreshDownloadedSongs()
        }
        viewModelScope.launch(Dispatchers.IO) {
            val loadedHistory = history.searchHistory().take(settings.value.search.historyLimit)
            withContext(Dispatchers.Main) {
                if (searchHistory.isEmpty()) {
                    searchHistory = loadedHistory
                }
            }
        }
        syncSearchStateToSettings(forceDefaults = true)
        viewModelScope.launch {
            @OptIn(FlowPreview::class)
            queries.debounce { req -> if (req.immediate || req.query.isBlank()) 0L else settings.value.search.debounceMs.toLong() }.collectLatest { request ->
                searchJob?.cancel()
                var indicatorJob: Job? = null
                try {
                    if (request.query.isBlank()) {
                        searching = false
                        searchHits = emptyList(); searchResults = emptyList(); searchHasMore = false
                    } else {
                        val cacheKey = searchCacheKey(request.query, request.cloud, request.category, request.source)
                        searchPageCache.get(cacheKey, songs)?.let { cached ->
                            applySearchPage(cached)
                            searching = false
                            return@collectLatest
                        }
                        indicatorJob = launch {
                            delay(if (searchHits.isNotEmpty()) 260L else if (request.cloud) 180L else 120L)
                            if (queries.value == request) searching = true
                        }
                        val page = if (request.cloud) cloudSearch(request.query, request.category, 0) else localSearch(request)
                        ensureActive()
                        if (request != queries.value) return@collectLatest
                        searchPageCache.put(cacheKey, page, songs)
                        applySearchPage(page)
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { error = tr("cloud_search_failed", "云端搜索失败，请重试") }
                finally {
                    indicatorJob?.cancel()
                    if (queries.value == request) searching = false
                }
            }
        }
    }
    fun dismissError() { error = null }
    fun localSong(uri: String): Song = songs.firstOrNull { it.uri == uri }
        ?: queue.firstOrNull { !it.cloud && it.uri == uri }
        ?: current?.takeIf { !it.cloud && it.uri == uri }
        ?: Song(0, "", "", "", uri = uri)

    fun localTagsSaved(song: Song, tags: btm.m.auraplayer.tags.AudioTagDocument) {
        val freshVersion = System.currentTimeMillis()
        val updatedArtwork = if (!song.cloud) {
            LocalAudioArtwork.bumpVersion(song.artwork, song.uri, freshVersion)
        } else {
            song.artwork
        }
        val updated = song.copy(title = tags[btm.m.auraplayer.tags.AudioTagField.TITLE],
            artist = tags[btm.m.auraplayer.tags.AudioTagField.ARTIST], album = tags[btm.m.auraplayer.tags.AudioTagField.ALBUM],
            composer = tags[btm.m.auraplayer.tags.AudioTagField.COMPOSER], albumArtist = tags[btm.m.auraplayer.tags.AudioTagField.ALBUM_ARTIST],
            year = tags[btm.m.auraplayer.tags.AudioTagField.YEAR].take(4).toIntOrNull() ?: 0,
            track = tags[btm.m.auraplayer.tags.AudioTagField.TRACK].toIntOrNull() ?: 0,
            artwork = updatedArtwork,
            modified = freshVersion / 1000L,
            artists = emptyList())
        knownSongs[song.key] = updated
        songs = songs.map { if (it.key == song.key) updated else it }
        queue = queue.map { if (it.key == song.key) updated else it }
        searchResults = searchResults.map { if (it.key == song.key) updated else it }
        lyricRepository.invalidate(song.key)
        if (current?.key == song.key) { current = updated; lyricKey = null; loadLyrics(updated) }
        controller?.let { player ->
            val playingNow = player.isPlaying
            val positionNow = player.currentPosition.coerceAtLeast(0)
            val currentWasEdited = player.currentMediaItem?.mediaId == song.key
            val currentIndex = player.currentMediaItemIndex
            if (currentWasEdited) player.stop()
            for (index in 0 until player.mediaItemCount) if (player.getMediaItemAt(index).mediaId == song.key) {
                player.replaceMediaItem(index, mediaItem(updated))
            }
            if (currentWasEdited) {
                player.prepare()
                player.seekTo(currentIndex, positionNow)
                if (playingNow) player.play()
            }
        }
        updateSortedSongs()
        refreshLibrary()
    }
    fun updateSettings(transform: (Appearance) -> Appearance) {
        val before = settings.value
        settings.update(transform)
        val after = settings.value
        if (before.notificationLeftButton != after.notificationLeftButton ||
            before.notificationRightButton != after.notificationRightButton) {
            btm.m.auraplayer.playback.PlaybackService.activeInstance?.syncMediaButtonPreferences()
        }
        if (!before.cloudDisabled && after.cloudDisabled) shutdownCloud()
        val providerChanged = searchCloud && before.cloudSearchSource != after.cloudSearchSource
        if (before.search != after.search || before.cloudDisabled != after.cloudDisabled || providerChanged) {
            if (searchHistory.size > after.search.historyLimit) {
                val trimmed = searchHistory.take(after.search.historyLimit)
                searchHistory = trimmed
                history.saveSearchHistory(trimmed)
            }
            val defaultsChanged = before.search.defaultScope != after.search.defaultScope ||
                before.search.defaultCategory != after.search.defaultCategory
            val scopeOrCategoryChanged = syncSearchStateToSettings(
                forceDefaults = defaultsChanged && !after.search.rememberFilters,
            )
            val localMatchChanged = !searchCloud && (
                before.search.localFields != after.search.localFields ||
                    before.search.multiKeyword != after.search.multiKeyword ||
                    before.search.ignoreCase != after.search.ignoreCase ||
                    before.search.prioritizeTitleMatch != after.search.prioritizeTitleMatch
                )
            val lyricSearchChanged = before.search.searchLyrics != after.search.searchLyrics
            if ((scopeOrCategoryChanged || localMatchChanged || providerChanged || lyricSearchChanged) &&
                searchQuery.isNotBlank()
            ) submitSearch()
        }
        if (before.whitelist != after.whitelist || before.blacklist != after.blacklist || before.filenameBlockRules != after.filenameBlockRules ||
            before.durationFilter != after.durationFilter || before.minimumSeconds != after.minimumSeconds) refreshLibrary(debounce = true)
    }

    /** Single entry point for switching the active cloud provider (Kugou Concept Edition only). */
    fun selectMusicSource(source: String) {
        if (source != PROVIDER_KUGOU) return
        updateSettings { current ->
            current.copy(
                cloudSource = PROVIDER_KUGOU,
                cloudSearchSource = PROVIDER_KUGOU,
                homeContent = PROVIDER_KUGOU,
                kugouOnly = true,
                cloudDisabled = false,
                homeSidebar = current.homeSidebar.copy(sources = setOf(ListeningSource.KUGOU)),
            )
        }
        refreshKugou()
        refreshKugouLiked()
    }

    fun refreshLibrary(debounce: Boolean = false, onComplete: ((Int) -> Unit)? = null) {
        hasPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            if (debounce) delay(300)
            scanning = true
            try {
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val scanned = if (hasPermission) MediaLibrary(app).scan(settings.value, blockedUris) else emptyList()
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }
                manualImportCount = manual.size
                val merged = mergeSongLists(scanned, manual).filterNot { it.uri in blockedUris }
                songs = merged
                updateSortedSongs()
                if (error == tr("scan_error", "读取音乐失败，请重新扫描")) error = null
                registerSongs(merged)
                onComplete?.invoke(merged.size)
            } catch (e: CancellationException) { throw e }
            catch (_: SecurityException) {
                hasPermission = false
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }.filterNot { it.uri in blockedUris }
                manualImportCount = manual.size
                songs = manual
                updateSortedSongs()
                registerSongs(manual)
                onComplete?.invoke(manual.size)
            }
            catch (e: Exception) { android.util.Log.e("AuraMediaLibrary", "MediaStore scan failed", e); error = tr("scan_error", "读取音乐失败，请重新扫描") }
            finally { scanning = false }
        }
    }

    fun importManualSongs(drafts: List<ManualAudioDraft>, onComplete: (Int) -> Unit = {}) {
        if (drafts.isEmpty()) {
            onComplete(0)
            return
        }
        viewModelScope.launch {
            val (addedCount, manualSongs, blockedUris) = withContext(Dispatchers.IO) {
                val store = ManualImportStore(app)
                val count = store.addAll(drafts)
                Triple(count, store.load(), blockedSongsStore.blockedUris())
            }
            manualImportCount = manualSongs.size
            val merged = mergeSongLists(songs, manualSongs).filterNot { it.uri in blockedUris }
            songs = merged
            updateSortedSongs()
            registerSongs(merged)
            onComplete(addedCount)
        }
    }

    fun scanFolder(treeUri: android.net.Uri, onComplete: (Int) -> Unit = {}) {
        hasPermission = ContextCompat.checkSelfPermission(app, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            scanning = true
            try {
                val blockedUris = withContext(Dispatchers.IO) { blockedSongsStore.blockedUris() }
                val result = MediaLibrary(app).scanTree(treeUri, settings.value, blockedUris)
                val manual = withContext(Dispatchers.IO) { ManualImportStore(app).load() }
                manualImportCount = manual.size
                val folderUris = result.folderSongs.mapTo(hashSetOf()) { it.uri }
                val retained = songs.filterNot { existing ->
                    if (existing.cloud || existing.uri in folderUris || existing.uri in blockedUris) return@filterNot true
                    if (result.volume.isNotBlank() && result.relativePrefix.isNotBlank()) {
                        val sameVolume = existing.volume.equals(result.volume, ignoreCase = true)
                        val normPath = LibraryFilter.normalize(existing.relativePath)
                        sameVolume && normPath.startsWith(result.relativePrefix, ignoreCase = true)
                    } else if (result.volume.isNotBlank() && result.relativePrefix.isEmpty()) {
                        existing.volume.equals(result.volume, ignoreCase = true)
                    } else {
                        false
                    }
                }
                val merged = mergeSongLists(retained + result.folderSongs, manual).filterNot { it.uri in blockedUris }
                songs = merged
                updateSortedSongs()
                if (error == tr("scan_error", "读取音乐失败，请重新扫描")) error = null
                registerSongs(merged)
                onComplete(result.folderSongs.size)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.e("AuraMediaLibrary", "Partial folder scan failed", e)
                error = tr("scan_error", "读取音乐失败，请重新扫描")
            } finally {
                scanning = false
            }
        }
    }

    fun blockSong(song: Song) {
        blockSongs(listOf(song))
    }

    fun blockSongs(tracks: List<Song>) {
        val targets = tracks.filter { !it.cloud && it.uri.isNotBlank() }.distinctBy { it.uri }
        if (targets.isEmpty()) return
        val targetUris = targets.mapTo(hashSetOf()) { it.uri }
        val targetKeys = targets.mapTo(hashSetOf()) { it.key }
        songs = songs.filterNot { it.uri in targetUris }
        updateSortedSongs()
        searchResults = searchResults.filterNot { !it.cloud && it.uri in targetUris }
        searchHits = searchHits.filterNot { !it.cloud && it.song?.uri in targetUris }
        controller?.let { player ->
            if (player.currentMediaItem?.mediaId in targetKeys) player.pause()
            for (index in player.mediaItemCount - 1 downTo 0) {
                if (player.getMediaItemAt(index).mediaId in targetKeys) player.removeMediaItem(index)
            }
        }
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                var latest: List<BlockedSong>? = null
                for (song in targets) {
                    val fileName = blockedSongsStore.resolveFileName(song)
                    latest = blockedSongsStore.add(song, fileName)
                }
                latest
            }
            if (updated != null) blockedSongs = updated
        }
    }

    fun unblockSong(uri: String) {
        if (uri.isBlank()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                blockedSongsStore.remove(uri)
            }
            blockedSongs = updated
            refreshLibrary(debounce = false)
        }
    }

    fun resolveBlockedSongFileName(uri: String) {
        if (uri.isBlank()) return
        viewModelScope.launch {
            val updated = withContext(Dispatchers.IO) {
                val resolved = blockedSongsStore.resolveFileNameFromUri(uri)
                if (resolved.isNotBlank()) blockedSongsStore.updateFileName(uri, resolved) else null
            }
            if (updated != null) blockedSongs = updated
        }
    }

    private fun mergeSongLists(primary: List<Song>, secondary: List<Song>): List<Song> {
        val byUri = linkedMapOf<String, Song>()
        for (song in primary) byUri[song.uri] = song
        for (song in secondary) byUri.putIfAbsent(song.uri, song)
        val collator = java.text.Collator.getInstance()
        return byUri.values.sortedWith { first, second -> collator.compare(first.title, second.title) }
    }

    /** 列表单击：按设置决定是只播这首，还是把整张列表入队。 */
    fun playFromListTap(tracks: List<Song>, index: Int) {
        if (tracks.isEmpty()) return
        val onlyOne = app.nowPlaying.state.value.singleTapPlaysOnlySong
        if (onlyOne) play(listOf(tracks[index.coerceIn(0, tracks.lastIndex)]), 0) else play(tracks, index)
    }

    /** 歌单/专辑详情页的歌曲行单击：同样走「只播这一首」设置，但保留整单的云续载上下文。 */
    fun playCollectionFromTap(
        tracks: List<Song>,
        index: Int,
        content: CloudPlaylistContent? = cloudCollection,
    ) {
        if (tracks.isEmpty()) return
        if (app.nowPlaying.state.value.singleTapPlaysOnlySong) {
            play(listOf(tracks[index.coerceIn(0, tracks.lastIndex)]), 0)
        } else {
            playCollection(tracks, index, content)
        }
    }

    fun play(queue: List<Song>, start: Int = 0, shuffle: Boolean = false, sourceId: Long = 0L) {
        if (queue.isEmpty()) return
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        val safeRequestedStart = start.coerceIn(0, queue.lastIndex)
        val requestedSource = queue[safeRequestedStart].playbackSource()
        val requestedSongKey = queue[safeRequestedStart].key
        val isolatedQueue = btm.m.auraplayer.playback.filterSongsForSource(queue, requestedSource)
            .ifEmpty { listOf(queue[safeRequestedStart]) }
        val isolatedStart = isolatedQueue.indexOfFirst { it.key == requestedSongKey }.coerceAtLeast(0)
        spotlightPlayingKey = consumeSpotlightKey()
        markRoaming(false, "")
        lastExitedRoamingAtMs = 0L
        roamingRefreshJob?.cancel()
        roamingLoadMoreJob?.cancel()
        if (playbackMode == HEARTBEAT_PLAYBACK_MODE || playbackMode == ROAMING_PLAYBACK_MODE) playbackMode = 0
        cloudQueue = null
        shufflePrefetchJob?.cancel()
        shufflePrefetchJob = null
        registerSongs(isolatedQueue)
        val items = isolatedQueue.map { mediaItem(it, sourceId) }
        val startIndex = if (shuffle) items.indices.random() else isolatedStart.coerceIn(0, items.lastIndex)
        activeSongKey = isolatedQueue[startIndex].key
        recordQueueHistory(isolatedQueue[startIndex])
        pendingPlayKey = activeSongKey
        if (shuffle) {
            player.repeatMode = Player.REPEAT_MODE_ALL
            player.shuffleModeEnabled = true
            playbackMode = 1
        } else {
            playbackMode = when {
                player.repeatMode == Player.REPEAT_MODE_ONE -> 2
                player.shuffleModeEnabled -> 1
                else -> 0
            }
        }
        player.setMediaItems(items, startIndex, 0)
        player.prepare()
        player.play()
    }
    private fun mediaItem(song: Song): MediaItem = mediaItem(song, 0L, false, null)
    private fun mediaItem(
        song: Song,
        sourceId: Long = 0L,
        manualQuality: Boolean = false,
        qualityOverride: btm.m.auraplayer.playback.StreamQuality? = null,
    ): MediaItem {
        val targetQuality = qualityOverride ?: kugouQuality
        val uri = if (song.cloud) {
            val base = android.net.Uri.parse(song.uri)
            base.buildUpon().clearQuery().apply {
                for (name in base.queryParameterNames) {
                    if (name != "quality" && name != "manual") {
                        base.getQueryParameters(name).forEach { value -> appendQueryParameter(name, value) }
                    }
                }
                appendQueryParameter("quality", targetQuality.level)
                if (manualQuality) appendQueryParameter("manual", "1")
            }.build().toString()
        } else song.uri
        return MediaItem.Builder().setMediaId(song.key).setUri(uri)
            .setMediaMetadata(MediaMetadata.Builder().setTitle(song.title).setArtist(song.artist).setAlbumTitle(song.album)
                .setExtras(android.os.Bundle().apply {
                    putLong("albumId", song.albumId); putLong("artistId", song.artistId)
                    putLong("sourceId", if (sourceId > 0L) sourceId else song.albumId)
                    putString("artists", encodeSongArtists(song.artists))
                    putString("artwork", song.artwork)
                    if (song.albumRemoteId.isNotEmpty()) putString("albumRemoteId", song.albumRemoteId)
                    if (song.isKugou) {
                        runCatching { android.net.Uri.parse(song.uri).getQueryParameter("albumAudioId") }
                            .getOrNull()?.takeIf { it.isNotBlank() }
                            ?.let { putString("kugouAlbumAudioId", it) }
                    }
                })
                .setDurationMs(song.duration).setArtworkUri(song.artwork.takeIf { it.isNotBlank() }?.let(android.net.Uri::parse)).build()).build()
    }

    /** Retro home suggestions queue immediately after the current song. */
    fun playNext(tracks: List<Song>) {
        if (tracks.isEmpty()) return
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        registerSongs(tracks)
        if (player.mediaItemCount == 0) { play(tracks); return }
        val next = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        player.addMediaItems(next, tracks.map(::mediaItem))
        if (!player.isPlaying) {
            player.seekToDefaultPosition(next)
            player.prepare()
            player.play()
        }
    }
    private fun songFor(item: MediaItem): Song {
        val cached = knownSongs[item.mediaId]
        if (cached != null && cached.title.isNotBlank()) return cached
        knownSongs.remove(item.mediaId)
        val built = buildSongFor(item)
        val merged = if (cached != null) built.filledFrom(cached) else built
        knownSongs[item.mediaId] = merged
        return merged
    }

    private fun buildSongFor(item: MediaItem): Song = run {
        val md = item.mediaMetadata
        val cloud = item.mediaId.startsWith("cloud:")
        val isKugou = item.mediaId.startsWith("cloud:kugou:")
        val itemUri = item.localConfiguration?.uri
        val cleanUri = when {
            !cloud -> item.mediaId.removePrefix("local:")
            itemUri != null && itemUri.scheme == "aura" && itemUri.host == "kugou" ->
                itemUri.buildUpon().clearQuery().apply {
                    itemUri.getQueryParameter("albumAudioId")?.takeIf { it.isNotBlank() }
                        ?.let { appendQueryParameter("albumAudioId", it) }
                }.build().toString()
            itemUri != null && itemUri.scheme == "aura" -> itemUri.buildUpon().clearQuery().build().toString()
            isKugou -> buildString {
                append("aura://kugou/").append(item.mediaId.removePrefix("cloud:kugou:"))
                md.extras?.getString("kugouAlbumAudioId")?.takeIf { it.isNotBlank() }?.let {
                    append("?albumAudioId=").append(android.net.Uri.encode(it))
                }
            }
            else -> itemUri?.toString().orEmpty()
        }
        val numericId = item.mediaId.removePrefix("cloud:kugou:").removePrefix("cloud:").toLongOrNull()
            ?: item.mediaId.hashCode().toLong()
        Song(
            numericId,
            md.title?.toString().orEmpty(), md.artist?.toString().orEmpty(), md.albumTitle?.toString().orEmpty(),
            albumId = md.extras?.getLong("albumId") ?: 0L, artistId = md.extras?.getLong("artistId") ?: 0L,
            duration = item.mediaMetadata.durationMs ?: 0,
            uri = cleanUri,
            artwork = md.artworkUri?.toString().orEmpty(), cloud = cloud,
            artists = decodeSongArtists(md.extras?.getString("artists")),
            provider = if (isKugou) PROVIDER_KUGOU else "",
            albumRemoteId = md.extras?.getString("albumRemoteId").orEmpty(),
        )
    }
    private fun loadLyrics(song: Song?) {
        if (lyricKey == song?.key) return
        audioJob?.cancel(); localAudioBase = null; localAudioDetails = null
        if (song != null && !song.cloud) audioJob = viewModelScope.launch {
            val detail = withContext(Dispatchers.IO) { btm.m.auraplayer.playback.AudioDetails.inspect(app, song) }
            if (current?.key == song.key) { localAudioBase = detail; localAudioDetails = detail.withFormat(audioFormat) }
        }
        lyricKey = song?.key; lyricJob?.cancel(); lyrics = emptyList(); currentLyricLine = ""; resolvedLyricsVariant = null; hasDualTranslationSources = false; lyricsLoading = song != null
        lyricsMatchSource = lyricRepository.manualSource(song?.key)
        btm.m.auraplayer.playback.BluetoothLyricsBridge.clear()
        PlaybackService.activeInstance?.updateColorOsLyrics(null, "")
        if (song == null) return
        lyricJob = viewModelScope.launch {
            try {
                lyricRepository.resolveLyrics(song).collect { resolved ->
                    resolvedLyricsVariant = resolved
                    hasDualTranslationSources = false
                    lyrics = resolved.select(lyricTranslationSource)
                    publishBluetoothLyrics(song.key)
                    publishColorOsLyrics(song)
                    if (lyrics.isNotEmpty()) lyricsLoading = false
                }
            } catch (e: CancellationException) { throw e }
            catch (e: Exception) { android.util.Log.w("AuraLyrics", "Lyrics lookup failed", e) }
            finally { if (lyricKey == song.key) lyricsLoading = false }
        }
    }
    // colorOsLyricsGeneration / lastColorOsLyricsEnabled moved above init {}

    private fun publishColorOsLyrics(song: Song) {
        val service = PlaybackService.activeInstance
        if (!app.nowPlaying.state.value.colorOsLyrics || lyrics.isEmpty()) {
            service?.updateColorOsLyrics(null, "")
            return
        }
        val json = runCatching {
            btm.m.auraplayer.lyrics.ColorOsLyricPayload.build(
                lyrics, song.title, song.artist, song.key, song.album, ++colorOsLyricsGeneration,
            )
        }.getOrNull()
        if (json == null) service?.updateColorOsLyrics(null, "")
        else service?.updateColorOsLyrics(json, "${song.title}|${song.artist}")
    }

    private fun publishBluetoothLyrics(songKey: String) {
        btm.m.auraplayer.playback.BluetoothLyricsBridge.setLines(
            songKey,
            lyrics.mapNotNull { line ->
                val text = line.text.trim()
                if (text.isEmpty()) null else line.start.toLong() to text
            },
        )
    }
    fun changeLyricsMatchSource(source: btm.m.auraplayer.lyrics.LyricsMatchSource) {
        val song = current ?: return
        lyricRepository.setManualSource(song.key, source)
        lyricsMatchSource = source
        lyricKey = null
        loadLyrics(song)
    }

    fun lyricsOptions(translation: Boolean, pronunciation: Boolean) {
        showTranslation = translation; showPronunciation = pronunciation
        playbackPreferences.translation = translation; playbackPreferences.pronunciation = pronunciation
    }
    fun changeLyricTranslationSource(source: btm.m.auraplayer.playback.LyricTranslationSource) {
        lyricTranslationSource = source
        playbackPreferences.translationSource = source
        resolvedLyricsVariant?.let { lyrics = it.select(source) }
        publishBluetoothLyrics(lyricKey.orEmpty())
        current?.let { publishColorOsLyrics(it) }
        app.lyriconProviderController.notifyTranslationSourceChanged()
        app.superLyricController.notifyPlaybackChanged()
    }
    fun seekTo(value: Long) {
        val player = controller ?: return
        val safeDuration = duration.takeIf { it > 0L }
        val target = if (safeDuration != null) value.coerceIn(0L, safeDuration) else value.coerceAtLeast(0L)
        pendingSeekTarget = target
        pendingSeekAtMs = android.os.SystemClock.elapsedRealtime()
        player.seekTo(target)
        position = target
    }
    fun queueTo(index: Int) { controller?.let { pendingSeekTarget = null; if (index in 0 until it.mediaItemCount) { it.seekToDefaultPosition(index); it.play() } } }
    fun removeQueue(index: Int) { controller?.let { if (index in 0 until it.mediaItemCount) it.removeMediaItem(index) } }
    fun moveQueue(from: Int, to: Int) { controller?.let {
        if (from in 0 until it.mediaItemCount && to in 0 until it.mediaItemCount && from != to) it.moveMediaItem(from, to)
    } }
    fun cyclePlaybackMode() {
        val player = controller ?: return
        when {
            roamingModeActive -> {
                markRoaming(false)
                lastExitedRoamingAtMs = android.os.SystemClock.elapsedRealtime()
                playbackMode = 0
                setListRepeat(player)
            }
            playbackMode == 0 -> { player.repeatMode = Player.REPEAT_MODE_ALL; player.shuffleModeEnabled = true }
            playbackMode == 1 -> { player.shuffleModeEnabled = false; player.repeatMode = Player.REPEAT_MODE_ONE }
            lastExitedRoamingAtMs > 0L && android.os.SystemClock.elapsedRealtime() - lastExitedRoamingAtMs <= 10_000L -> {
                lastExitedRoamingAtMs = 0L
                markRoaming(true, ROAMING_PROVIDER_KUGOU)
                playbackMode = ROAMING_PLAYBACK_MODE
                setListRepeat(player)
            }
            else -> {
                lastExitedRoamingAtMs = 0L
                setListRepeat(player)
            }
        }
        notifyNotificationControlsChanged()
    }

    private fun setListRepeat(player: Player) {
        player.shuffleModeEnabled = false
        player.repeatMode = Player.REPEAT_MODE_ALL
    }
    fun refreshQualities() {
        val song = current?.takeIf { it.isKugou } ?: return
        qualityJob?.cancel()
        val sameSong = qualitySongKey == song.key
        qualityJob = viewModelScope.launch {
            qualityLoading = true; qualityError = false
            if (!sameSong) {
                availableQualities = emptyList()
                qualityDetails = emptyList()
            }
            qualitySongKey = song.key
            val streamFallback = streamInfo?.let { stream ->
                btm.m.auraplayer.playback.StreamQuality.entries.firstOrNull { it.level == stream.level }?.let {
                    listOf(btm.m.auraplayer.playback.CloudQuality(it, btm.m.auraplayer.playback.AudioDetails(
                        codec = stream.codec, sampleRate = stream.sampleRate, bits = stream.bits, bitrate = stream.bitrate)))
                }
            }.orEmpty()
            try {
                val uri = android.net.Uri.parse(song.uri)
                val hash = uri.lastPathSegment.orEmpty()
                val aid = uri.getQueryParameter("albumAudioId").orEmpty()
                val fetched = if (hash.isBlank()) emptyList() else app.kugou.qualityDetails(hash, aid)
                val levels = if (fetched.isNotEmpty()) fetched else streamFallback
                if (current?.key == song.key) { qualityDetails = levels; availableQualities = levels.map { it.quality } }
            }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (current?.key == song.key) {
                    qualityError = true
                    if (qualityDetails.isEmpty() && streamFallback.isNotEmpty()) {
                        qualityDetails = streamFallback
                        availableQualities = streamFallback.map { it.quality }
                    }
                }
            }
            finally { if (current?.key == song.key) qualityLoading = false }
        }
    }
    fun selectQuality(value: btm.m.auraplayer.playback.StreamQuality) {
        val player = controller
        val activeSong = current
        val currentUriQuality = player?.currentMediaItem?.localConfiguration?.uri?.getQueryParameter("quality")
        val actualLevel = streamInfo?.level
        val metered = btm.m.auraplayer.data.NetworkTrafficPolicy.isMetered(app)
        val cappedByCellular = metered && cellularQuality != null && value.ordinal > cellularQuality!!.ordinal
        val needsReload = kugouQuality != value ||
            (activeSong?.cloud == true && (currentUriQuality != value.level || (actualLevel != null && actualLevel != value.level))) ||
            cappedByCellular
        if (!needsReload) return
        kugouQuality = value
        playbackPreferences.kugouQuality = value
        if (player == null) return
        streamInfo = null
        val index = player.currentMediaItemIndex
        val pos = player.currentPosition
        val resume = player.playWhenReady
        val items = (0 until player.mediaItemCount).map { i ->
            val itemSong = songFor(player.getMediaItemAt(i))
            mediaItem(
                itemSong,
                manualQuality = itemSong.isKugou,
                qualityOverride = if (itemSong.isKugou) value else null,
            )
        }
        if (items.isNotEmpty()) { player.setMediaItems(items, index.coerceIn(items.indices), pos); player.prepare(); player.playWhenReady = resume }
    }

    // ---------------------------------------------------------------
    // 酷狗概念版账号 (state fields declared above init {})
    // ---------------------------------------------------------------

    /** Fetch the next QR before the user taps login, so the sheet opens on a ready code. */
    fun prewarmKugouQr() {
        if (kugouLoggedIn || kugouQrPrefetch != null || kugouLoginJob?.isActive == true) return
        if (kugouQrPrefetchJob?.isActive == true) return
        kugouQrPrefetchJob = viewModelScope.launch {
            val session = runCatching { app.kugou.qrCreate() }.getOrNull() ?: return@launch
            if (kugouLoginJob?.isActive != true) kugouQrPrefetch = session
        }
    }

    fun startKugouLogin(mode: String = "kugou") {
        if (kugouLoginJob?.isActive == true) return
        kugouLoginMode = mode
        kugouQrImage = ""
        kugouQrUrl = ""
        kugouThirdPartySession = null
        kugouPendingAccounts = emptyList()
        if (mode == "phone") {
            kugouLoginMessage = "请输入手机号并获取验证码"
            return
        }
        kugouLoginMessage = "正在获取二维码…"
        kugouLoginJob = viewModelScope.launch {
            when (mode) {
                "qq" -> {
                    val session = runCatching { app.kugou.qqQrCreate() }.getOrNull()
                    if (session == null) { kugouLoginMessage = "QQ 二维码获取失败，请稍后重试"; return@launch }
                    kugouQrImage = session.imageBase64
                    kugouQrUrl = session.imageUrl
                    kugouThirdPartySession = session.raw
                    kugouLoginMessage = "请使用手机 QQ 扫码登录"
                    var scanned = false
                    repeat(90) { attempt ->
                        kotlinx.coroutines.delay(if (attempt == 0) 250L else if (scanned) 500L else 1000L)
                        val result = runCatching { app.kugou.qqQrCheck(session.raw) }.getOrNull()
                            ?: btm.m.auraplayer.data.KugouLoginResult(false, "网络错误")
                        if (result.ok) { finishKugouLogin(result); return@launch }
                        scanned = scanned || result.message.contains("已扫码") || result.message.contains("确认")
                        kugouLoginMessage = result.message
                    }
                    kugouQrImage = ""; kugouQrUrl = ""
                    kugouLoginMessage = "二维码已过期，请重新获取"
                }
                "wx" -> {
                    val session = runCatching { app.kugou.wxQrCreate() }.getOrNull()
                    if (session == null) { kugouLoginMessage = "微信二维码获取失败，请稍后重试"; return@launch }
                    kugouQrImage = session.imageBase64
                    kugouQrUrl = session.imageUrl
                    val uuid = session.raw.optString("uuid")
                    kugouLoginMessage = "请使用微信扫码登录"
                    var scanned = false
                    repeat(90) { attempt ->
                        kotlinx.coroutines.delay(if (attempt == 0) 250L else if (scanned) 500L else 1000L)
                        val result = runCatching { app.kugou.wxQrCheck(uuid) }.getOrNull()
                            ?: btm.m.auraplayer.data.KugouLoginResult(false, "网络错误")
                        if (result.ok) { finishKugouLogin(result); return@launch }
                        scanned = scanned || result.message.contains("已扫码") || result.message.contains("确认")
                        kugouLoginMessage = result.message
                    }
                    kugouQrImage = ""; kugouQrUrl = ""
                    kugouLoginMessage = "二维码已过期，请重新获取"
                }
                else -> {
                    val session = kugouQrPrefetch.also { kugouQrPrefetch = null } ?: app.kugou.qrCreate()
                    if (session == null) {
                        kugouLoginMessage = "二维码获取失败，请稍后重试"
                        return@launch
                    }
                    kugouQrImage = session.imageBase64
                    kugouQrUrl = session.url
                    kugouLoginMessage = "请使用酷狗概念版 App 扫码登录"
                    var scanned = false
                    var netFailures = 0
                    repeat(90) { attempt ->
                        kotlinx.coroutines.delay(if (attempt == 0) 250L else if (scanned) 500L else 1000L)
                        val result = app.kugou.qrCheck(session.key)
                        if (result.ok) { finishKugouLogin(result); return@launch }
                        when (result.state) {
                            btm.m.auraplayer.data.KugouQrPollState.EXPIRED,
                            btm.m.auraplayer.data.KugouQrPollState.REJECTED,
                            btm.m.auraplayer.data.KugouQrPollState.RATE_LIMITED,
                            btm.m.auraplayer.data.KugouQrPollState.UNKNOWN_ERROR,
                            -> {
                                kugouQrImage = ""
                                kugouQrUrl = ""
                                kugouLoginMessage = result.message
                                return@launch
                            }
                            btm.m.auraplayer.data.KugouQrPollState.NETWORK_ERROR -> {
                                netFailures++
                                kugouLoginMessage = result.message
                                if (netFailures >= 3) return@launch
                            }
                            else -> {
                                netFailures = 0
                                scanned = scanned || result.state == btm.m.auraplayer.data.KugouQrPollState.SCANNED
                                kugouLoginMessage = result.message
                            }
                        }
                    }
                    kugouQrImage = ""
                    kugouLoginMessage = "二维码已过期，请重新获取"
                }
            }
        }
    }

    // ---- 酷狗手机号验证码登录 ----

    fun sendKugouLoginCaptcha(mobile: String) {
        if (kugouCaptchaSending || kugouPhoneCountdown > 0) return
        val phone = mobile.trim()
        if (phone.length != 11) { kugouLoginMessage = "请输入11位手机号"; return }
        kugouCaptchaSending = true
        kugouLoginMessage = "正在发送验证码…"
        viewModelScope.launch {
            val pair = runCatching { app.kugou.sendLoginCaptcha(phone) }
                .getOrDefault(false to "发送失败，请检查网络后重试")
            kugouCaptchaSending = false
            kugouLoginMessage = pair.second
            if (pair.first) startKugouCaptchaCountdown()
        }
    }

    private fun startKugouCaptchaCountdown() {
        kugouPhoneCountdownJob?.cancel()
        kugouPhoneCountdown = 60
        kugouPhoneCountdownJob = viewModelScope.launch {
            while (kugouPhoneCountdown > 0) {
                kotlinx.coroutines.delay(1000)
                kugouPhoneCountdown--
            }
        }
    }

    fun loginKugouByPhone(mobile: String, code: String) {
        loginKugouByPhoneInternal(mobile.trim(), code.trim(), "")
    }

    private fun loginKugouByPhoneInternal(mobile: String, code: String, userid: String) {
        if (kugouPhoneLogging) return
        if (mobile.length != 11) { kugouLoginMessage = "请输入11位手机号"; return }
        if (code.isBlank()) { kugouLoginMessage = "请输入验证码"; return }
        kugouPhoneLogging = true
        kugouLoginMessage = "正在登录…"
        viewModelScope.launch {
            val res = runCatching { app.kugou.loginByCellphone(mobile, code, userid) }.getOrNull()
            kugouPhoneLogging = false
            when (res?.status) {
                btm.m.auraplayer.data.KugouPhoneLoginStatus.SUCCESS -> {
                    kugouPendingAccounts = emptyList()
                    res.login?.let { finishKugouLogin(it) }
                }
                btm.m.auraplayer.data.KugouPhoneLoginStatus.NEED_ACCOUNT -> {
                    kugouPhoneMobile = mobile
                    kugouPhoneCode = code
                    kugouPendingAccounts = res.accounts
                    kugouLoginMessage = res.message.ifBlank { "该手机号绑定了多个账号，请选择要登录的账号" }
                }
                else -> kugouLoginMessage = res?.message?.ifBlank { "登录失败，请稍后重试" } ?: "登录失败，请检查网络后重试"
            }
        }
    }

    fun chooseKugouPhoneAccount(account: btm.m.auraplayer.data.KugouLoginAccount) {
        if (kugouPhoneLogging || kugouPhoneMobile.isBlank()) return
        kugouPhoneLogging = true
        kugouLoginMessage = "正在登录…"
        viewModelScope.launch {
            val res = runCatching { app.kugou.loginByCellphone(kugouPhoneMobile, kugouPhoneCode, account.userid) }.getOrNull()
            kugouPhoneLogging = false
            if (res?.status == btm.m.auraplayer.data.KugouPhoneLoginStatus.SUCCESS && res.login != null) {
                kugouPendingAccounts = emptyList()
                finishKugouLogin(res.login)
            } else {
                kugouLoginMessage = res?.message?.ifBlank { "登录失败，请稍后重试" } ?: "登录失败，请检查网络后重试"
            }
        }
    }

    private fun finishKugouLogin(result: btm.m.auraplayer.data.KugouLoginResult) {
        val departingScope = currentKugouScope()
        app.saveKugouSession(result.cookie, result.userId, result.nickname, result.avatar)
        kugouSessionState = KugouSessionState.AUTHENTICATED
        kugouSessionNotice = ""
        kugouLoggedIn = true
        kugouNickname = result.nickname
        kugouQrImage = ""; kugouQrUrl = ""
        kugouLoginMessage = ""
        kugouQrPrefetch = null
        kugouPendingAccounts = emptyList()
        kugouPhoneCountdownJob?.cancel(); kugouPhoneCountdown = 0
        kugouPhoneMobile = ""; kugouPhoneCode = ""
        clearKugouState(departingScope)
        loadKugouCollectAliases(currentKugouScope())
        if (result.userId > 0L || result.nickname.isNotBlank()) {
            kugouAccount = btm.m.auraplayer.data.CloudAccount(result.userId, result.nickname, result.avatar)
        }
        if (settings.value.cloudDisabled || settings.value.homeContent == "local") {
            updateSettings { it.copy(cloudDisabled = false, homeContent = "kugou", cloudSource = "kugou", kugouOnly = true) }
        }
        refreshKugou(force = true)
        refreshKugouLiked(force = true)
    }

    fun cancelKugouLogin() {
        kugouLoginJob?.cancel()
        kugouLoginJob = null
        kugouQrImage = ""
        kugouQrUrl = ""
        kugouLoginMessage = ""
        kugouPendingAccounts = emptyList()
        kugouPhoneCountdownJob?.cancel()
        kugouPhoneCountdown = 0
        kugouPhoneMobile = ""; kugouPhoneCode = ""
    }

    fun logoutKugou() {
        val departingScope = currentKugouScope()
        kugouLoginJob?.cancel()
        kugouLoginJob = null
        kugouPhoneCountdownJob?.cancel()
        kugouPhoneCountdown = 0
        kugouPendingAccounts = emptyList()
        kugouQrPrefetchJob?.cancel()
        kugouQrPrefetchJob = null
        kugouQrPrefetch = null
        app.clearKugouSession()
        kugouSessionState = KugouSessionState.GUEST
        kugouSessionNotice = ""
        kugouLoggedIn = false
        kugouNickname = ""
        kugouQrImage = ""
        kugouLoginMessage = ""
        kugouLikedHashes = emptySet(); kugouLikedSongs = emptyList(); kugouLikedListId = ""; kugouLikedFileIds.clear()
        clearKugouState(departingScope)
    }

    fun changeKugouQuality(value: btm.m.auraplayer.playback.StreamQuality) {
        if (kugouQuality == value) return
        kugouQuality = value
        playbackPreferences.kugouQuality = value
    }
    fun changeCellularQuality(value: btm.m.auraplayer.playback.StreamQuality?) {
        cellularQuality = value
        playbackPreferences.cellularQuality = value
    }
    fun changeWifiOnlyMotionCover(enabled: Boolean) {
        wifiOnlyMotionCover = enabled
        playbackPreferences.wifiOnlyMotionCover = enabled
    }
    fun changeAudioCacheMaxMb(mb: Int) {
        val clamped = mb.coerceIn(512, 8192)
        audioCacheMaxMb = clamped
        playbackPreferences.audioCacheMaxMb = clamped
        viewModelScope.launch(Dispatchers.IO) {
            btm.m.auraplayer.playback.PlaybackAudioCache.trimToLimit(app, clamped * 1024L * 1024L)
        }
    }
    fun changeAutoSkipOnError(enabled: Boolean) {
        autoSkipOnError = enabled
        playbackPreferences.autoSkipOnError = enabled
    }
    fun changeAutoSkipToast(enabled: Boolean) {
        autoSkipToast = enabled
        playbackPreferences.autoSkipToast = enabled
    }
    fun changeResumeLongTracks(enabled: Boolean) {
        resumeLongTracks = enabled
        playbackPreferences.resumeLongTracks = enabled
    }
    fun changeNextTrackPreload(policy: btm.m.auraplayer.playback.NextTrackPreloadPolicy) {
        nextTrackPreload = policy
        playbackPreferences.nextTrackPreload = policy
    }
    fun togglePlayback() {
        val player = controller ?: return
        if (player.playWhenReady) {
            playing = false
            playbackRequested = false
            player.pause()
        } else {
            playing = true
            playbackRequested = true
            if (roamingModeActive && player.playbackState == Player.STATE_ENDED) {
                resumeRoamingAfterEnded(player)
            } else {
                if (player.playbackState == Player.STATE_IDLE) player.prepare()
                player.play()
            }
        }
    }

    fun pausePlayback() {
        val player = controller ?: return
        if (player.playWhenReady || player.isPlaying) {
            playing = false
            playbackRequested = false
            player.pause()
        }
    }
    fun next() { pendingSeekTarget = null; controller?.seekToNextMediaItem() }
    fun previous() {
        pendingSeekTarget = null
        val player = controller ?: return
        val currentSource = current?.playbackSource()
        val candidate = btm.m.auraplayer.playback.pickHistoryCandidate(
            history = btm.m.auraplayer.playback.filterHistoryForSource(queueHistory, currentSource),
            queueKeys = queue.mapTo(HashSet(queue.size.coerceAtLeast(1))) { it.key },
            currentKey = current?.key,
        )
        when (btm.m.auraplayer.playback.previousTrackAction(
            positionMs = player.currentPosition,
            hasPreviousQueueItem = player.hasPreviousMediaItem(),
            hasHistoryCandidate = candidate != null,
            restartCurrentOnPrevious = playbackPreferences.previousRestartsCurrent,
        )) {
            btm.m.auraplayer.playback.PreviousTrackAction.RESTART_CURRENT -> player.seekTo(0)
            btm.m.auraplayer.playback.PreviousTrackAction.PREVIOUS_ITEM -> player.seekToPreviousMediaItem()
            btm.m.auraplayer.playback.PreviousTrackAction.HISTORY -> {
                val song = candidate ?: return
                knownSongs[song.key] = song
                player.addMediaItem(0, mediaItem(song))
                player.seekTo(0, 0)
            }
        }
    }
    fun enqueueNext(song: Song) {
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        if (player.mediaItemCount == 0 || btm.m.auraplayer.playback.shouldReplaceQueueForSource(queue, listOf(song))) {
            play(listOf(song))
            return
        }
        knownSongs[song.key] = song
        val insertIndex = (player.currentMediaItemIndex + 1).coerceIn(0, player.mediaItemCount)
        val shuffleWasEnabled = player.shuffleModeEnabled
        val repeatOneWasEnabled = player.repeatMode == Player.REPEAT_MODE_ONE
        if (shuffleWasEnabled) player.shuffleModeEnabled = false
        if (repeatOneWasEnabled) player.repeatMode = Player.REPEAT_MODE_ALL
        if (shuffleWasEnabled || repeatOneWasEnabled) {
            pendingPlayNextId = song.key
            pendingPlayNextIndex = insertIndex
            pendingRestoreShuffle = shuffleWasEnabled
            pendingRestoreRepeatOne = repeatOneWasEnabled
        }
        player.addMediaItem(insertIndex, mediaItem(song))
    }
    fun enqueue(song: Song) {
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        if (btm.m.auraplayer.playback.shouldReplaceQueueForSource(queue, listOf(song))) {
            play(listOf(song))
            return
        }
        knownSongs[song.key] = song
        player.addMediaItem(mediaItem(song))
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }
    fun enqueueAll(tracks: List<Song>): Boolean {
        if (tracks.isEmpty()) return false
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return false }
        if (btm.m.auraplayer.playback.shouldReplaceQueueForSource(queue, tracks)) {
            play(tracks, 0)
            return true
        }
        registerSongs(tracks)
        player.addMediaItems(tracks.map(::mediaItem))
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        return true
    }
    fun refreshDownloadedSongs() {
        downloadedRefreshJob?.cancel()
        downloadedRefreshJob = viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                btm.m.auraplayer.download.MusicDownloads.downloadedSongs(app)
            }
            downloadedSongs = list
        }
    }
    fun changePlaybackSpeed(value: Float) {
        if (value !in listOf(.5f, .75f, 1f, 1.5f, 2f, 3f)) return
        controller?.setPlaybackSpeed(value)
        playbackPreferences.speed = value; playbackSpeed = value
    }
    fun setSleepTimer(minutes: Int) {
        PlaybackService.activeInstance?.setSleepTimerEnd(null)
        sleepTimerEnd = null
        playbackPreferences.sleepMinutes = minutes
        playbackPreferences.sleepDeadline = if (minutes > 0) android.os.SystemClock.elapsedRealtime() + minutes * 60_000L else 0L
        sleepRemaining = if (minutes > 0) minutes * 60_000L else 0L
        notifyNotificationControlsChanged()
    }
    internal fun setSleepTimerEnd(target: SleepTimerEnd) {
        val service = PlaybackService.activeInstance ?: return
        service.setSleepTimerEnd(target)
        sleepTimerEnd = service.sleepTimerEnd
        sleepRemaining = (playbackPreferences.sleepDeadline - android.os.SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        notifyNotificationControlsChanged()
    }

    fun openSongAlbum(song: Song) {
        if (!song.cloud || albumInfoTrusted(song)) { openSongCatalog(song, false); return }
        viewModelScope.launch {
            val repaired = repairSongAlbum(song)
            if (repaired != null) openSongCatalog(repaired, false)
            else error = tr("album_unavailable", "专辑信息暂不可用，请稍后重试")
        }
    }

    fun openSongArtist(song: Song) {
        if (!song.cloud) { openSongCatalog(song, true); return }
        val credit = song.artists.firstOrNull { it.id == song.artistId } ?: song.artists.firstOrNull()
        openCloudArtist(song, credit)
    }

    fun openSongArtist(song: Song, artist: SongArtist) {
        if (!song.cloud) {
            openSongCatalog(song.copy(artist = artist.name, artistId = artist.id, artists = listOf(artist)), true)
            return
        }
        openCloudArtist(song, artist)
    }

    private fun albumInfoTrusted(song: Song): Boolean =
        song.isKugou && song.albumId > 0L && song.albumRemoteId.isNotBlank()

    private fun openCloudArtist(song: Song, credit: SongArtist?) {
        if (!song.isKugou) {
            error = tr("artist_unavailable", "歌手信息暂不可用，请稍后重试")
            return
        }
        val chosen = credit ?: song.artists.firstOrNull { it.id == song.artistId } ?: song.artists.firstOrNull()
        if (chosen != null && chosen.fitsCloudProvider(PROVIDER_KUGOU)) {
            openSongCatalog(song.copy(artist = chosen.name, artistId = chosen.id, artists = listOf(chosen)), true)
            return
        }
        viewModelScope.launch {
            val targetName = chosen?.name?.trim().orEmpty().ifBlank { song.artist.trim() }
            val resolvedList = resolveCloudArtists(song, targetName)
            val resolved = resolvedList.firstOrNull { it.fitsCloudProvider(PROVIDER_KUGOU) }
            if (resolved != null) {
                cacheRepairedArtists(song, resolvedList)
                openSongCatalog(song.copy(artist = resolved.name, artistId = resolved.id, artists = listOf(resolved)), true)
            } else {
                error = tr("artist_unavailable", "歌手信息暂不可用，请稍后重试")
            }
        }
    }

    private suspend fun resolveCloudArtists(song: Song, preferredName: String = ""): List<SongArtist> {
        if (!song.isKugou) return emptyList()
        val target = preferredName.trim()
        return withContext(Dispatchers.IO) {
            val hash = song.uri.substringAfterLast('/').substringBefore('?')
            val detailArtists = if (hash.isBlank()) emptyList() else runCatching {
                app.kugou.songsDetails(listOf(hash))[hash]?.artists.orEmpty().filter { it.remoteId.isNotBlank() }
            }.getOrDefault(emptyList())
            if (detailArtists.isNotEmpty() && (target.isBlank() || detailArtists.any { it.name.trim().equals(target, true) })) {
                return@withContext detailArtists
            }
            val keyword = target.ifBlank { song.artist.substringBefore(" / ").substringBefore("、").trim() }
            if (keyword.isBlank() || keyword == "未知歌手") emptyList() else runCatching {
                app.kugou.searchArtists(keyword, 1, 5).items
                    .firstOrNull { it.name.trim().equals(keyword, ignoreCase = true) && it.id.isNotBlank() }
                    ?.let { listOf(SongArtist(kugouArtistNumericId(it.id), it.name.trim(), it.avatar, it.id)) }
            }.getOrNull().orEmpty()
        }
    }

    private fun cacheRepairedArtists(song: Song, artists: List<SongArtist>) {
        val valid = artists.filter { it.id > 0L }
        if (valid.isEmpty()) return
        knownSongs[song.key] = song.copy(artistId = valid.first().id, artists = valid)
    }

    private suspend fun repairSongAlbum(song: Song): Song? = withContext(Dispatchers.IO) {
        if (!song.isKugou) return@withContext null
        val hash = song.uri.substringAfterLast('/').substringBefore('?')
        val fresh = (if (hash.isBlank()) null else runCatching { app.kugou.songsDetails(listOf(hash))[hash]?.toSong() }.getOrNull())
            ?: return@withContext null
        val albumId = fresh.albumId
        val albumRemote = fresh.albumRemoteId
        if (albumId <= 0L || albumRemote.isBlank()) null else song.copy(
            album = fresh.album.ifBlank { song.album },
            albumId = albumId,
            albumRemoteId = albumRemote,
            artwork = song.artwork.ifBlank { fresh.artwork },
        )
    }

    fun rememberSongForCredits(song: Song) {
        if (song.isKugou) cloudCreditsSongSeeds[song.key] = song
    }

    fun findCloudSongForCredits(songKey: String): Song? {
        if (songKey.isBlank()) return null
        cloudCreditsSongSeeds[songKey]?.let { return it }
        fun List<Song>.match(): Song? = firstOrNull { song -> song.isKugou && song.key == songKey }
        return current?.takeIf { it.isKugou && it.key == songKey }
            ?: knownSongs[songKey]?.takeIf { it.isKugou }
            ?: queue.match()
            ?: collection?.songs?.match()
            ?: cloudCollection?.songs?.match()
            ?: songs.match()
    }

    suspend fun loadSongCredits(songKey: String, forceRefresh: Boolean = false): SongCreditsData {
        if (!forceRefresh) songCreditsCache[songKey]?.let { return it }
        val seed = findCloudSongForCredits(songKey)
        val data = if (seed?.isKugou == true) {
            fun hasCredits(value: SongCreditsData) = value.songwriting.isNotEmpty() || value.production.isNotEmpty()
            val primary = try {
                withTimeoutOrNull(4500L) { app.kugou.lyricText(seed)?.takeIf { it.isNotBlank() } }.orEmpty()
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { "" }
            val parsed = parseLyricCredits(seed, primary)
            if (hasCredits(parsed)) parsed else {
                val alternate = try {
                    withTimeoutOrNull(4500L) { loadOnlineLyricForCredits(seed)?.takeIf { it.isNotBlank() } }.orEmpty()
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { "" }
                parseLyricCredits(seed, alternate).takeIf(::hasCredits) ?: parsed
            }
        } else {
            val fallback = seed ?: Song(id = 0L, title = "", artist = "", album = "", uri = "", cloud = true, provider = PROVIDER_KUGOU)
            parseLyricCredits(fallback, "")
        }
        songCreditsCache[songKey] = data
        return data
    }

    private fun parseLyricCredits(song: Song, lyric: String): SongCreditsData {
        val lyricJson = org.json.JSONObject().put("lrc", org.json.JSONObject().put("lyric", lyric))
        return SongCreditsParser.parse(song.id, lyricJson, null, song)
    }

    suspend fun resolveSongArtists(song: Song): List<SongArtist> = coroutineScope {
        if (song.isKugou) {
            val credited = song.creditedArtists()
            if (credited.isNotEmpty() && credited.all { it.fitsCloudProvider(PROVIDER_KUGOU) }) return@coroutineScope credited
            val repaired = resolveCloudArtists(song, credited.firstOrNull()?.name.orEmpty())
            if (repaired.isNotEmpty()) cacheRepairedArtists(song, repaired)
            return@coroutineScope repaired.ifEmpty { credited }
        }
        if (!song.cloud) {
            return@coroutineScope song.creditedArtists().map { artist ->
                val local = songs.firstOrNull { it.artist.equals(artist.name, ignoreCase = true) }
                artist.copy(id = local?.artistId ?: artist.id, artwork = local?.artwork.orEmpty())
            }
        }
        song.creditedArtists()
    }

    private fun openSongCatalog(song: Song, artist: Boolean) {
        val id = if (artist) song.artistId else song.albumId
        val credit = if (artist && song.isKugou) song.artists.firstOrNull { it.id == id } else null
        val title = if (artist) credit?.name ?: song.artist else song.album
        val source = if (artist) "artist" else "album"
        val providerTag = if (song.isKugou) "kugou:" else ""
        val nextKey = "${if (song.cloud) "cloud:" else ""}$source:$providerTag$id"
        if (collection?.key == nextKey || song.cloud && (!cloudEnabled || id <= 0)) return
        if (!song.cloud) {
            val tracks = songs.filter {
                if (artist) if (id > 0) it.artistId == id else it.creditedArtists().any { c -> c.name.equals(title, true) }
                else if (id > 0) it.albumId == id else it.album == title
            }
            pushCollection(MusicCollection(nextKey, title, song.artist, tracks, song.artwork), null)
        } else if (song.isKugou && id > 0) {
            val artwork = if (!artist) song.artwork else credit?.artwork.orEmpty()
            val remoteId = if (!artist) song.albumRemoteId
            else credit?.remoteId?.takeIf(String::isNotBlank) ?: song.artistId.toString()
            val content = CloudPlaylistContent(
                CloudPlaylist(id, title, 0, artwork, provider = PROVIDER_KUGOU, remoteId = remoteId), source, remoteId,
            )
            pushCollection(MusicCollection(nextKey, title, song.artist, emptyList(), artwork), content)
            loadCloudSongs(content)
        }
    }

    private fun pushCollection(value: MusicCollection, content: CloudPlaylistContent?) {
        val id = ++collectionSerial
        collectionDestinations[id] = CollectionDestination(id, value, content)
        collection = value; cloudCollection = content; activeCollectionId = id
        val opened = onCollectionOpened ?: return
        if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) opened(id)
        else mainHandler.post { onCollectionOpened?.invoke(id) }
    }
    fun openCollection(value: MusicCollection) { pushCollection(value, null) }
    fun closeCollection(id: Long) {
        val removed = collectionDestinations.remove(id)
        val cloud = removed?.cloud
        if (cloud != null && collectionDestinations.values.none { it.cloud === cloud }) {
            cloud.albumsJob?.cancel()
            cloud.albumTracksJob?.cancel()
            if (cloud !== cloudQueue && cloud.source != "playlist") cloud.job?.cancel()
        }
        val previous = collectionDestinations.maxByOrNull { it.key }?.value
        collection = previous?.collection; cloudCollection = previous?.cloud; activeCollectionId = previous?.id ?: 0L
    }
    fun openDirectory(value: MusicDirectory) { directory = value }
    fun closeDirectory() { directory = null }

    private fun contentKey(playlist: CloudPlaylist): Long =
        if (playlist.provider == PROVIDER_KUGOU) {
            4_000_000_000_000_000L + ("kugou:" + playlist.remoteId.ifBlank { playlist.id.toString() }).hashCode().toLong().and(0xFFFFFFFFL)
        } else {
            playlist.id
        }

    private fun collectionKeyOf(playlist: CloudPlaylist): String =
        if (playlist.provider == PROVIDER_KUGOU) {
            "cloud:kugou:${playlist.remoteId.ifBlank { playlist.id }}"
        } else {
            "cloud:${playlist.id}"
        }

    fun openCloudPlaylist(playlist: CloudPlaylist) {
        if (!cloudEnabled || playlist.provider != PROVIDER_KUGOU) return
        val contentKey = contentKey(playlist)
        val snapshotKey = collectionKeyOf(playlist)
        cloudContents[contentKey]?.let { old ->
            if (!old.loading && !old.revalidating && (old.playlist.count != playlist.count ||
                    old.loadedAt > 0 && System.currentTimeMillis() - old.loadedAt > CloudMetadataCache.FRESH_MS)) {
                old.prefetchJob?.cancel()
                old.enrichJob?.cancel()
                cloudContents.remove(contentKey)
            }
        }
        val content = cloudContents.getOrPut(contentKey) { CloudPlaylistContent(playlist) }
        while (cloudContents.size > 8) {
            val old = cloudContents.entries.firstOrNull { it.value !== content && it.value !== cloudQueue } ?: break
            old.value.job?.cancel()
            old.value.prefetchJob?.cancel()
            old.value.enrichJob?.cancel()
            cloudContents.remove(old.key)
        }
        pushCollection(MusicCollection(collectionKeyOf(playlist), playlist.name, "", content.songs, playlist.artwork), content)
        if (content.songs.isEmpty() && !content.loading) {
            if (content.failed || !content.hasMore) {
                content.failed = false; content.hasMore = true; content.offset = 0
                content.nextPage = 1; content.rawSongs = emptyList(); content.resolvedPageSize = 0
            }
            if (playlist.specialType == 5 && kugouLikedFresh && kugouLikedSongs.isNotEmpty() &&
                (playlist.count <= 0 || kugouLikedSongs.size >= playlist.count)
            ) {
                val liked = kugouLikedSongs.toList()
                content.rawSongs = liked.reversed()
                content.songs = liked
                content.total = maxOf(playlist.count, liked.size)
                content.loadedAt = System.currentTimeMillis()
                content.hasMore = false
                content.fromDiskSnapshot = false
                registerSongs(liked)
                persistPlaylistSnapshot(snapshotKey, liked, content.total, playlist.count)
                return
            }
            val generation = cloudGeneration
            viewModelScope.launch {
                val snapshot = withContext(Dispatchers.IO) {
                    playlistSnapshotCache.read(snapshotKey, playlist.count)
                }
                if (generation != cloudGeneration) return@launch
                if (snapshot != null && snapshot.songs.isNotEmpty() && content.songs.isEmpty() && !content.loading) {
                    content.rawSongs = if (playlist.specialType == 5) snapshot.songs.reversed() else snapshot.songs
                    content.songs = snapshot.songs
                    content.total = maxOf(snapshot.total, snapshot.songs.size)
                    content.loadedAt = snapshot.savedAtMs
                    content.fromDiskSnapshot = true
                    content.hasMore = false
                    registerSongs(snapshot.songs)
                    if (!snapshot.isFresh) {
                        revalidatePlaylistFromNetwork(content, generation)
                    }
                } else if (content.songs.isEmpty() && !content.loading) {
                    loadCloudSongs(content)
                }
            }
        }
    }

    private suspend fun fetchAllRemainingLikedPages(
        content: CloudPlaylistContent,
        remoteId: String,
        firstPage: CloudPage<Song>,
        refresh: Boolean,
        generation: Int,
    ): Triple<List<Song>, Int, Boolean> {
        val accumulated = firstPage.items.distinctBy { it.key }.toMutableList()
        val existingKeys = accumulated.mapTo(HashSet(accumulated.size)) { it.key }
        val pageSize = content.resolvedPageSize.takeIf { it > 0 } ?: KUGOU_OWN_PLAYLIST_PAGE_SIZE
        var total = firstPage.total ?: content.playlist.count
        var nextPage = 2
        var hasMore = firstPage.hasMore
        var lastOffset = firstPage.nextOffset
        while (hasMore && nextPage <= KUGOU_PLAYLIST_AUTO_PREFETCH_MAX_PAGES && generation == cloudGeneration) {
            val pagesToFetch = if (total > nextPage * pageSize) {
                listOf(nextPage, nextPage + 1).filter { it <= KUGOU_PLAYLIST_AUTO_PREFETCH_MAX_PAGES }
            } else {
                listOf(nextPage)
            }
            val fetched = withContext(Dispatchers.IO) {
                pagesToFetch.map { p ->
                    async {
                        runCatching {
                            kugouPlaylistPage(
                                content,
                                remoteId,
                                refresh = refresh,
                                pageOverride = p,
                                pageSizeOverride = pageSize,
                            )
                        }.getOrNull()
                    }
                }.awaitAll()
            }
            if (generation != cloudGeneration) break
            var reachedEnd = false
            var failedTransient = false
            for ((idx, result) in fetched.withIndex()) {
                val p = pagesToFetch[idx]
                if (result == null) {
                    failedTransient = true
                    break
                }
                result.items.distinctBy { it.key }.forEach { song ->
                    if (existingKeys.add(song.key)) accumulated.add(song)
                }
                result.total?.let { total = it }
                lastOffset = maxOf(lastOffset, result.nextOffset)
                nextPage = p + 1
                if (!result.hasMore || result.items.isEmpty()) {
                    hasMore = false
                    reachedEnd = true
                    break
                }
            }
            if (failedTransient || reachedEnd) break
        }
        content.offset = lastOffset
        if (total > 0) content.total = maxOf(total, accumulated.size)
        else content.total = maxOf(content.total, accumulated.size)
        return Triple(accumulated, nextPage, hasMore)
    }

    private fun revalidatePlaylistFromNetwork(content: CloudPlaylistContent, generation: Int) {
        if (content.revalidating || content.source != "playlist") return
        val remoteId = content.remoteId.ifBlank { content.playlist.remoteId }.ifBlank { content.playlist.id.toString() }
        val key = collectionKeyOf(content.playlist)
        content.prefetchJob?.cancel()
        content.revalidating = true
        viewModelScope.launch {
            try {
                val firstPage = kugouPlaylistPage(content, remoteId, refresh = true, pageOverride = 1)
                ensureActive()
                if (generation != cloudGeneration) return@launch
                if (firstPage.items.isNotEmpty()) {
                    val isLiked = content.playlist.specialType == 5
                    if (isLiked && firstPage.hasMore) {
                        val (allRaw, finalNextPage, finalHasMore) = fetchAllRemainingLikedPages(
                            content = content,
                            remoteId = remoteId,
                            firstPage = firstPage,
                            refresh = true,
                            generation = generation,
                        )
                        ensureActive()
                        if (generation != cloudGeneration) return@launch
                        val ordered = allRaw.reversed()
                        content.rawSongs = allRaw
                        content.songs = ordered
                        content.nextPage = finalNextPage
                        content.loadedAt = System.currentTimeMillis()
                        content.hasMore = finalHasMore
                        content.fromDiskSnapshot = false
                        registerSongs(ordered)
                        if (!finalHasMore) {
                            persistPlaylistSnapshot(key, ordered, content.total, content.playlist.count)
                        }
                        schedulePlaylistEnrich(content, ordered, key, generation)
                    } else {
                        val (updatedRaw, ordered) = mergePlaylistPageOrder(emptyList(), firstPage.items, reverseOrder = isLiked)
                        content.rawSongs = updatedRaw
                        content.songs = ordered
                        content.offset = firstPage.nextOffset
                        content.nextPage = 2
                        content.loadedAt = System.currentTimeMillis()
                        content.hasMore = firstPage.hasMore
                        content.fromDiskSnapshot = false
                        firstPage.total?.let { content.total = it }
                        if (firstPage.total == null) content.total = maxOf(content.total, ordered.size)
                        registerSongs(ordered)
                        if (!firstPage.hasMore) {
                            persistPlaylistSnapshot(key, ordered, content.total, content.playlist.count)
                        } else {
                            prefetchRemainingPlaylistPages(content, generation)
                        }
                        schedulePlaylistEnrich(content, ordered, key, generation)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // 静默校验失败时保留已秒开的磁盘快照，不影响用户浏览与播放。
            } finally {
                content.revalidating = false
            }
        }
    }

    private fun persistPlaylistSnapshot(key: String, songs: List<Song>, total: Int, expectedCount: Int) {
        if (songs.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            playlistSnapshotCache.write(key, songs, total, expectedCount)
        }
    }

    private fun schedulePlaylistEnrich(
        content: CloudPlaylistContent,
        candidates: List<Song>,
        snapshotKey: String,
        generation: Int,
    ) {
        if (content.source != "playlist" || candidates.isEmpty()) return
        content.enrichJob?.cancel()
        content.enrichJob = viewModelScope.launch {
            val patches = withContext(Dispatchers.IO) {
                runCatching { app.kugou.enrichSongsFast(candidates) }.getOrDefault(emptyMap())
            }
            if (generation != cloudGeneration || patches.isEmpty()) return@launch
            val updated = content.songs.map { patches[it.key] ?: it }
            content.songs = updated
            registerSongs(patches.values.toList())
            if (!content.hasMore) {
                persistPlaylistSnapshot(snapshotKey, updated, content.total, content.playlist.count)
            }
        }
    }

    private fun prefetchRemainingPlaylistPages(content: CloudPlaylistContent, generation: Int) {
        if (content.source != "playlist" || !content.hasMore || content.prefetching || content.prefetchJob?.isActive == true) return
        val remoteId = content.remoteId.ifBlank { content.playlist.remoteId }.ifBlank { content.playlist.id.toString() }
        val key = collectionKeyOf(content.playlist)
        val pageSize = content.resolvedPageSize.takeIf { it > 0 } ?: KUGOU_OWN_PLAYLIST_PAGE_SIZE
        val reverseOrder = content.playlist.specialType == 5
        content.prefetching = true
        content.prefetchJob = viewModelScope.launch {
            try {
                var nextPage = content.nextPage.coerceAtLeast(2)
                val maxPages = KUGOU_PLAYLIST_AUTO_PREFETCH_MAX_PAGES
                val newlyAdded = ArrayList<Song>()
                var failedTransient = false
                while (isActive && generation == cloudGeneration && content.hasMore && nextPage <= maxPages) {
                    val pagesToFetch = if (content.total > nextPage * pageSize) {
                        listOf(nextPage, nextPage + 1).filter { it <= maxPages }
                    } else {
                        listOf(nextPage)
                    }
                    val fetched = withContext(Dispatchers.IO) {
                        pagesToFetch.map { p ->
                            async {
                                runCatching {
                                    kugouPlaylistPage(
                                        content,
                                        remoteId,
                                        refresh = false,
                                        pageOverride = p,
                                        pageSizeOverride = pageSize,
                                    )
                                }.getOrNull()
                            }
                        }.awaitAll()
                    }
                    if (generation != cloudGeneration) return@launch
                    var anyPage = false
                    var reachedEnd = false
                    for ((idx, result) in fetched.withIndex()) {
                        val p = pagesToFetch[idx]
                        if (result == null) {
                            failedTransient = true
                            break
                        }
                        anyPage = true
                        val prevRawSize = content.rawSongs.size
                        val (updatedRaw, displayed) = mergePlaylistPageOrder(content.rawSongs, result.items, reverseOrder = reverseOrder)
                        val addedRaw = if (updatedRaw.size > prevRawSize) updatedRaw.subList(prevRawSize, updatedRaw.size) else emptyList()
                        if (addedRaw.isNotEmpty()) {
                            content.rawSongs = updatedRaw
                            content.songs = displayed
                            newlyAdded.addAll(addedRaw)
                            registerSongs(addedRaw)
                            if (cloudQueue === content && !reverseOrder) {
                                val srcId = content.playlist.id.takeIf { content.source in setOf("playlist", "album") } ?: 0L
                                controller?.addMediaItems(addedRaw.map { mediaItem(it, srcId) })
                            }
                        }
                        result.total?.let { content.total = it }
                        content.offset = maxOf(content.offset, result.nextOffset)
                        content.nextPage = p + 1
                        if (!result.hasMore || result.items.isEmpty()) {
                            reachedEnd = true
                            content.hasMore = false
                            break
                        }
                    }
                    if (!anyPage || failedTransient || reachedEnd) {
                        break
                    }
                    nextPage = content.nextPage
                }
                if (generation == cloudGeneration && !failedTransient && !content.hasMore && content.songs.isNotEmpty()) {
                    persistPlaylistSnapshot(key, content.songs, content.total, content.playlist.count)
                }
                if (generation == cloudGeneration && newlyAdded.isNotEmpty()) {
                    schedulePlaylistEnrich(content, newlyAdded, key, generation)
                }
            } finally {
                content.prefetching = false
            }
        }
    }

    fun loadMoreCloudSongs() { cloudCollection?.let { loadCloudSongs(it) } }
    fun loadMoreCloudSongsFor(content: CloudPlaylistContent) { loadCloudSongs(content) }

    fun ensureCloudPlaylistLoaded(content: CloudPlaylistContent) {
        if (!cloudEnabled || content.loading || content.failed || !content.hasMore || content.songs.isNotEmpty()) return
        loadCloudSongs(content)
    }

    fun refreshCloudSongs() {
        val destination = collectionDestinations[activeCollectionId] ?: return
        refreshCloudSongs(destination)
    }

    fun refreshCloudContent(content: CloudPlaylistContent) {
        val destination = collectionDestinations.values.firstOrNull { it.cloud === content } ?: return
        refreshCloudSongs(destination, force = true)
    }

    private fun refreshCloudSongs(destination: CollectionDestination, force: Boolean = false) {
        val old = destination.cloud ?: return
        if (!force && old.loading) return
        val content = CloudPlaylistContent(old.playlist, old.source, old.remoteId)
        if (old.source == "playlist") {
            val key = contentKey(old.playlist)
            cloudContents[key] = content
            playlistSnapshotCache.remove(collectionKeyOf(old.playlist))
        }
        old.prefetchJob?.cancel()
        old.enrichJob?.cancel()
        if (old !== cloudQueue) old.job?.cancel()
        destination.cloud = content
        if (destination.id == activeCollectionId) cloudCollection = content
        loadCloudSongs(content, refresh = true)
    }

    private fun CloudPage<KugouSong>.toSongPage(): CloudPage<Song> =
        CloudPage(items.map { it.toSong() }, nextOffset, hasMore, total)

    private suspend fun kugouPlaylistPage(
        content: CloudPlaylistContent,
        remoteId: String,
        refresh: Boolean = false,
        pageOverride: Int? = null,
        pageSizeOverride: Int? = null,
    ): CloudPage<Song> {
        val page = pageOverride ?: content.nextPage.coerceAtLeast(1)
        content.resolvedListSource?.let { (isOwnList, cachedId) ->
            val pageSize = pageSizeOverride ?: if (isOwnList) KUGOU_OWN_PLAYLIST_PAGE_SIZE else KUGOU_PUBLIC_PLAYLIST_PAGE_SIZE
            content.resolvedPageSize = pageSize
            val direct = if (isOwnList) app.kugou.ownPlaylistSongs(cachedId, page, pageSize, refresh = refresh, enrich = false)
            else app.kugou.playlistSongs(cachedId, page, pageSize, refresh = refresh, enrich = false)
            if (direct.items.isNotEmpty() || !refresh) return direct.toSongPage()
        }
        val likedListId = if (content.playlist.provider == PROVIDER_KUGOU && content.playlist.specialType == 5) {
            kugouLikedListId.takeIf { it.isNotBlank() } ?: KUGOU_LIKED_FALLBACK_LIST_ID
        } else null
        val ownListId = kugouOwnListIds[content.playlist.id]?.takeIf { it.isNotBlank() } ?: likedListId
        val collectedListId = kugouCollectedListIds[content.playlist.remoteId].orEmpty()
            .ifBlank { kugouCollectedListIds[remoteId].orEmpty() }
            .ifBlank { kugouCollectedListIdsById[content.playlist.id].orEmpty() }
            .ifBlank { kugouCollectAliases[remoteId].orEmpty() }
        val originId = if (collectedListId.isNotBlank()) {
            kugouCollectAliases.entries.firstOrNull { it.value == collectedListId }?.key.orEmpty()
        } else ""
        val candidates = LinkedHashSet<Pair<Boolean, String>>()
        ownListId?.takeIf { it.isNotBlank() }?.let { candidates += true to it }
        collectedListId.takeIf { it.isNotBlank() }?.let { candidates += true to it }
        listOf(remoteId, content.playlist.remoteId, originId, content.playlist.id.toString())
            .filter { it.isNotBlank() }
            .forEach { candidates += false to it }
        var last: CloudPage<Song>? = null
        for ((isOwnList, id) in candidates) {
            val candidatePageSize = pageSizeOverride ?: if (isOwnList) KUGOU_OWN_PLAYLIST_PAGE_SIZE else KUGOU_PUBLIC_PLAYLIST_PAGE_SIZE
            val result = if (isOwnList) app.kugou.ownPlaylistSongs(id, page, candidatePageSize, refresh = refresh, enrich = false)
            else app.kugou.playlistSongs(id, page, candidatePageSize, refresh = refresh, enrich = false)
            if (result.items.isNotEmpty()) {
                content.resolvedListSource = isOwnList to id
                content.resolvedPageSize = candidatePageSize
                return result.toSongPage()
            }
            if (last == null) last = result.toSongPage()
        }
        return last ?: CloudPage(emptyList(), 0, false, 0)
    }

    private fun loadCloudSongs(
        content: CloudPlaylistContent,
        refresh: Boolean = false,
        onLoaded: ((List<Song>) -> Unit)? = null,
        allowFreshRetry: Boolean = true,
    ) {
        if (!cloudEnabled || content.loading || content.prefetching || content.prefetchJob?.isActive == true || !content.hasMore) return
        if (content.playlist.provider != PROVIDER_KUGOU && content.source !in setOf("kugou_chart", "kugou_daily", "kugou_new")) return
        val generation = cloudGeneration
        val remoteId = content.remoteId.ifBlank { content.playlist.remoteId }.ifBlank { content.playlist.id.toString() }
        content.loading = true; content.failed = false
        content.job = viewModelScope.launch {
            try {
                val catalog = when (content.source) {
                    "album" -> app.kugou.albumPage(remoteId, content.offset)
                    "artist" -> app.kugou.artistPage(remoteId, content.offset)
                    else -> null
                }
                val page = catalog?.page ?: when (content.source) {
                    "kugou_chart" -> app.kugou.chartSongs(remoteId, content.offset / 50 + 1, 50).toSongPage()
                    "kugou_daily" -> app.kugou.dailySongs().let { list ->
                        CloudPage(list.map { it.toSong() }, list.size, false, list.size)
                    }
                    "kugou_new" -> app.kugou.newSongs(content.offset / 30 + 1, 30).toSongPage()
                    else -> kugouPlaylistPage(content, remoteId, refresh)
                }
                ensureActive()
                if (generation != cloudGeneration) return@launch
                val emptyFirstPage = page.items.isEmpty() && content.songs.isEmpty() && content.offset == 0 &&
                    !refresh && allowFreshRetry && (content.playlist.count > 0 || (page.total ?: 0) > 0 || content.total > 0)
                if (emptyFirstPage) {
                    content.loading = false
                    viewModelScope.launch {
                        kotlinx.coroutines.yield()
                        loadCloudSongs(content, refresh = true, allowFreshRetry = false, onLoaded = onLoaded)
                    }
                    return@launch
                }
                if (catalog != null) {
                    val coverFallback = catalog.artwork.takeIf { it.isNotBlank() }
                        ?: page.items.firstNotNullOfOrNull { it.artwork.takeIf(String::isNotBlank) }
                        ?: ""
                    collectionDestinations.values.filter { it.cloud === content }.forEach { destination ->
                        destination.collection = destination.collection.copy(
                            title = catalog.title.ifBlank { destination.collection.title },
                            artwork = coverFallback.ifBlank { destination.collection.artwork },
                        )
                        if (destination.id == activeCollectionId) collection = destination.collection
                    }
                }
                catalog?.info?.let { content.catalog = it }
                val isLikedPlaylist = content.source == "playlist" && content.playlist.specialType == 5
                val (newSongs, mergedSongs) = if (isLikedPlaylist && content.rawSongs.isEmpty() && page.hasMore) {
                    val (allRaw, finalNextPage, finalHasMore) = fetchAllRemainingLikedPages(
                        content = content,
                        remoteId = remoteId,
                        firstPage = page,
                        refresh = refresh,
                        generation = generation,
                    )
                    ensureActive()
                    if (generation != cloudGeneration) return@launch
                    val reversed = allRaw.reversed()
                    content.rawSongs = allRaw
                    content.nextPage = finalNextPage
                    content.hasMore = finalHasMore
                    reversed to reversed
                } else {
                    val prevRawSize = content.rawSongs.size
                    val (updatedRaw, merged) = withContext(Dispatchers.Default) {
                        mergePlaylistPageOrder(content.rawSongs, page.items, reverseOrder = isLikedPlaylist)
                    }
                    val added = if (updatedRaw.size > prevRawSize) updatedRaw.subList(prevRawSize, updatedRaw.size) else emptyList()
                    content.rawSongs = updatedRaw
                    content.offset = page.nextOffset
                    if (content.source == "playlist") content.nextPage = content.nextPage.coerceAtLeast(1) + 1
                    content.hasMore = page.hasMore
                    page.total?.let { content.total = it }
                    if (page.total == null) content.total = maxOf(content.total, merged.size)
                    added to merged
                }
                content.songs = mergedSongs
                content.loadedAt = System.currentTimeMillis()
                content.fromDiskSnapshot = false
                registerSongs(newSongs)
                if (content.source == "playlist") {
                    val snapshotKey = collectionKeyOf(content.playlist)
                    if (!content.hasMore && content.songs.isNotEmpty()) {
                        persistPlaylistSnapshot(snapshotKey, content.songs, content.total, content.playlist.count)
                    } else if (content.hasMore && content.prefetchJob?.isActive != true) {
                        prefetchRemainingPlaylistPages(content, generation)
                    }
                    if (newSongs.isNotEmpty()) {
                        schedulePlaylistEnrich(content, newSongs, snapshotKey, generation)
                    }
                }
                if (content.source == "album" && !page.hasMore && content.songs.isNotEmpty()) {
                    albumTracksCache[content.playlist.provider to content.playlist.id] = content.songs
                    val update = mapOf(content.playlist.id to content.songs)
                    collectionDestinations.values.mapNotNull { it.cloud }
                        .filter { it.source == "artist" && it.playlist.provider == content.playlist.provider }
                        .distinct()
                        .forEach { applyAlbumTracksBatch(it, update) }
                } else if (content.source == "artist" && catalog?.info != null) {
                    hydrateArtistAlbumTracks(content)
                }
                if (cloudQueue === content && newSongs.isNotEmpty()) {
                    val srcId = content.playlist.id.takeIf { content.source in setOf("playlist", "album") } ?: 0L
                    controller?.addMediaItems(newSongs.map { mediaItem(it, srcId) })
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                if (generation == cloudGeneration) {
                    content.failed = true
                    error = tr("kugou_request_failed", "酷狗请求失败，请检查网络后重试")
                }
            }
            finally { content.loading = false }
            if (!content.failed && content.songs.isNotEmpty()) onLoaded?.invoke(content.songs)
            if (!content.failed && content.hasMore && (content.songs.isEmpty() ||
                    cloudQueue === content && queueIndex >= queue.size - 5)) {
                loadCloudSongs(content, onLoaded = onLoaded.takeIf { content.songs.isEmpty() })
            }
        }
    }

    fun playCollection(
        tracks: List<Song>,
        index: Int = 0,
        content: CloudPlaylistContent? = cloudCollection,
        shuffle: Boolean = false,
    ) {
        val sourceId = content?.playlist?.id?.takeIf { content.source in setOf("playlist", "album") } ?: 0L
        play(tracks, index, shuffle = shuffle, sourceId = sourceId)
        if (controller != null && tracks.isNotEmpty() && content != null) {
            cloudQueue = content
            val activeIndex = controller?.currentMediaItemIndex ?: index
            if (shuffle && content.hasMore) {
                loadAllCloudSongsForShuffle(content)
            } else if (shuffle || activeIndex >= tracks.size - 5) {
                loadCloudSongs(content)
            }
        }
    }

    private fun currentlyPlayingInContent(content: CloudPlaylistContent): Boolean {
        val key = activeSongKey ?: current?.key ?: return false
        if (content.songs.any { it.key == key }) return true
        return cloudQueue === content && queue.any { it.key == key }
    }

    private fun loadAllCloudSongsForShuffle(content: CloudPlaylistContent) {
        shufflePrefetchJob?.cancel()
        val generation = cloudGeneration
        shufflePrefetchJob = viewModelScope.launch {
            if (!currentlyPlayingInContent(content)) return@launch
            var guard = 0
            while (isActive && cloudGeneration == generation && cloudQueue === content &&
                content.hasMore && !content.failed && guard++ < 80) {
                if (!currentlyPlayingInContent(content)) return@launch
                if (content.loading) {
                    content.job?.join()
                    kotlinx.coroutines.yield()
                    continue
                }
                if (content.prefetching || content.prefetchJob?.isActive == true) {
                    content.prefetchJob?.join()
                    kotlinx.coroutines.yield()
                    continue
                }
                loadCloudSongs(content)
                content.job?.join()
                if (!currentlyPlayingInContent(content)) return@launch
                kotlinx.coroutines.delay(28)
            }
            val player = controller ?: return@launch
            if (cloudQueue === content && !content.failed && generation == cloudGeneration && currentlyPlayingInContent(content)) {
                if (player.shuffleModeEnabled) {
                    player.shuffleModeEnabled = false
                    player.shuffleModeEnabled = true
                }
                if (playbackMode == 1) playbackMode = 1
            }
        }
    }

    private suspend fun cloudSearch(query: String, category: SearchCategory, offset: Int): CloudPage<MusicSearchHit> {
        if (!cloudEnabled) return CloudPage(emptyList(), 0, false)
        return kugouSearch(query, category, offset)
    }

    private suspend fun kugouSearch(query: String, category: SearchCategory, offset: Int): CloudPage<MusicSearchHit> {
        val pageSize = 30
        val page = offset / pageSize + 1
        val searchLyrics = settings.value.search.searchLyrics
        return when (category) {
            SearchCategory.ALL -> {
                val pages = coroutineScope {
                    val types = listOf(SearchCategory.SONG, SearchCategory.ALBUM, SearchCategory.ARTIST)
                    (if (searchLyrics) types + SearchCategory.LYRICS else types).map { type ->
                        async { runCatching { kugouSearch(query, type, 0) }.getOrNull() }
                    }.awaitAll()
                }
                if (pages.all { it == null }) return CloudPage(emptyList(), offset, false)
                searchPreviews(pages.filterNotNull())
            }
            SearchCategory.SONG -> app.kugou.searchSongs(query, page, pageSize).toHits(SearchCategory.SONG, offset, pageSize)
            SearchCategory.LYRICS -> {
                if (!searchLyrics) return CloudPage(emptyList(), offset, false)
                app.kugou.searchLyricSongs(query, page, pageSize).toHits(SearchCategory.LYRICS, offset, pageSize)
            }
            SearchCategory.ALBUM -> {
                val result = app.kugou.searchAlbums(query, page, pageSize)
                val hits = result.items.map { album ->
                    val seed = Song(0, "", album.artist, album.name, KugouIds.numeric(album.id),
                        album.artistId.toLongOrNull() ?: 0L, uri = "", artwork = album.artwork, cloud = true,
                        provider = PROVIDER_KUGOU, albumRemoteId = album.id)
                    MusicSearchHit(KugouIds.numeric(album.id), category, album.name, album.artist, album.artwork, seed)
                }
                CloudPage(hits, result.nextOffset, result.hasMore, result.total)
            }
            SearchCategory.ARTIST -> {
                val result = app.kugou.searchArtists(query, page, pageSize)
                val hits = result.items.map { artist ->
                    val credit = SongArtist(artist.id.toLongOrNull() ?: KugouIds.numeric(artist.id), artist.name, artist.avatar, artist.id)
                    val seed = Song(0, "", artist.name, "", artistId = credit.id, uri = "", artwork = artist.avatar,
                        cloud = true, artists = listOf(credit), provider = PROVIDER_KUGOU)
                    MusicSearchHit(credit.id, category, artist.name, "", artist.avatar, seed, artistId = credit.id)
                }
                CloudPage(hits, result.nextOffset, result.hasMore, result.total)
            }
            else -> CloudPage(emptyList(), offset, false)
        }
    }

    private fun List<KugouSong>.toHits(category: SearchCategory, offset: Int, pageSize: Int): CloudPage<MusicSearchHit> {
        val hits = map { song ->
            MusicSearchHit(
                id = KugouSong.stableId(song.hash),
                kind = category,
                title = song.title,
                subtitle = song.artist,
                artwork = song.artwork,
                song = song.toSong(),
                artistId = song.artistId.toLongOrNull() ?: 0L,
                cloud = true,
            )
        }
        return CloudPage(hits, offset + hits.size, hits.size >= pageSize)
    }

    private suspend fun localSearch(request: MusicSearchRequest): CloudPage<MusicSearchHit> {
        val library = songs
        val config = settings.value.search
        return withContext(Dispatchers.IO) {
            localMusicSearch(library, request, config) { song, matches ->
                ensureActive()
                lyricRepository.matchLocalLyrics(song, matches)
            }
        }
    }

    fun search(query: String, immediate: Boolean = false) {
        if (query != searchQuery) {
            searchQuery = query
            submitSearch(immediate = immediate)
        } else if (immediate && query.isNotBlank()) {
            submitSearch(immediate = true)
        }
    }
    fun submitCurrentSearch() {
        if (searchQuery.isNotBlank()) submitSearch(immediate = true)
    }
    fun onSearchOpened(initialCloud: Boolean? = null) {
        val cfg = settings.value.search
        val queryCleared = !cfg.rememberQuery && searchQuery.isNotEmpty()
        if (queryCleared) searchQuery = ""
        val allowed = cfg.effectiveSources(settings.value.cloudDisabled)
        val requestedScope = if (initialCloud == true) SearchContentScope.CLOUD else SearchContentScope.LOCAL
        val canApplyInitial = initialCloud != null && requestedScope in allowed && (!initialCloud || cloudEnabled)
        val changed = if (canApplyInitial) {
            val wantedCloud = initialCloud
            val baseCategory = if (!cfg.rememberFilters) cfg.defaultCategory else searchCategory
            val wantedCategory = availableSearchCategory(baseCategory, wantedCloud)
            val diff = wantedCloud != searchCloud || wantedCategory != searchCategory
            searchCloud = wantedCloud
            searchCategory = wantedCategory
            diff
        } else {
            syncSearchStateToSettings(forceDefaults = !cfg.rememberFilters)
        }
        if (queryCleared || (changed && searchQuery.isNotBlank())) {
            submitSearch(immediate = true, clearImmediately = true)
        }
    }
    private fun syncSearchStateToSettings(forceDefaults: Boolean): Boolean {
        val cfg = settings.value.search
        val allowed = cfg.effectiveSources(settings.value.cloudDisabled)
        val wantedCloud = when {
            allowed.size == 1 -> SearchContentScope.CLOUD in allowed
            forceDefaults -> cfg.effectiveDefaultScope(settings.value.cloudDisabled) == SearchContentScope.CLOUD
            else -> searchCloud && cloudEnabled && SearchContentScope.CLOUD in allowed
        }
        val category = if (forceDefaults) cfg.defaultCategory else searchCategory
        val wantedCategory = availableSearchCategory(category, wantedCloud)
        val changed = wantedCloud != searchCloud || wantedCategory != searchCategory
        searchCloud = wantedCloud
        searchCategory = wantedCategory
        return changed
    }
    fun recordSearchHistory(query: String = searchQuery) {
        val trimmed = query.trim()
        val cfg = settings.value.search
        if (!cfg.historyEnabled || trimmed.isEmpty()) return
        val updated = (listOf(trimmed) + searchHistory.filterNot { it.equals(trimmed, ignoreCase = true) })
            .take(cfg.historyLimit)
        if (updated != searchHistory) {
            searchHistory = updated
            history.saveSearchHistory(updated)
        }
    }
    fun removeSearchHistoryItem(query: String) {
        val updated = searchHistory.filterNot { it == query }
        if (updated != searchHistory) {
            searchHistory = updated
            history.saveSearchHistory(updated)
        }
    }
    fun clearSearchHistory() {
        if (searchHistory.isNotEmpty()) {
            searchHistory = emptyList()
            history.saveSearchHistory(emptyList())
        }
    }
    fun changeSearchScope(cloud: Boolean) {
        val allowed = settings.value.search.effectiveSources(settings.value.cloudDisabled)
        val nextCloud = if (SearchContentScope.LOCAL !in allowed && cloudEnabled) {
            true
        } else {
            cloud && cloudEnabled && SearchContentScope.CLOUD in allowed
        }
        val nextCategory = availableSearchCategory(searchCategory, nextCloud)
        if (nextCloud == searchCloud && nextCategory == searchCategory) return
        searchCloud = nextCloud
        searchCategory = nextCategory
        submitSearch(immediate = true, clearImmediately = false)
    }
    private fun availableSearchCategory(category: SearchCategory, cloud: Boolean): SearchCategory {
        val appearance = settings.value
        val scope = if (cloud) SearchContentScope.CLOUD else SearchContentScope.LOCAL
        return category.takeIf { it in appearance.search.categories(scope, appearance.cloudSearchSource) } ?: SearchCategory.ALL
    }
    fun changeSearchCategory(category: SearchCategory) {
        val nextCategory = availableSearchCategory(category, searchCloud)
        if (nextCategory == searchCategory) return
        searchCategory = nextCategory
        submitSearch(immediate = true, clearImmediately = false)
    }
    private fun searchCacheKey(query: String, cloud: Boolean, category: SearchCategory, source: String): SearchCacheKey {
        val cfg = settings.value.search
        val sig = listOf(cfg.localFields, cfg.multiKeyword, cfg.ignoreCase, cfg.prioritizeTitleMatch, cfg.searchLyrics).hashCode()
        return SearchCacheKey(query.trim(), cloud, category, source, sig, if (cloud) cloudGeneration else 0)
    }

    private fun applySearchPage(page: CloudPage<MusicSearchHit>) {
        searchHits = page.items
        searchHasMore = page.hasMore
        cloudSearchOffset = page.nextOffset
        searchResults = page.items.filter { it.kind == SearchCategory.SONG || it.kind == SearchCategory.LYRICS }.mapNotNull { it.song }
        registerSongs(searchResults)
    }

    private fun submitSearch(immediate: Boolean = false, clearImmediately: Boolean = false) {
        searchJob?.cancel()
        if (searchQuery.isBlank() || clearImmediately) {
            searchHits = emptyList(); searchResults = emptyList(); searchHasMore = false
            if (searchQuery.isBlank()) searching = false
            queries.value = MusicSearchRequest(searchQuery, searchCloud, searchCategory, PROVIDER_KUGOU, ++searchRevision, immediate = immediate)
            return
        }
        val key = searchCacheKey(searchQuery, searchCloud, searchCategory, PROVIDER_KUGOU)
        val cached = searchPageCache.get(key, songs)
        if (cached != null) {
            applySearchPage(cached)
            searching = false
            queries.value = MusicSearchRequest(searchQuery, searchCloud, searchCategory, PROVIDER_KUGOU, ++searchRevision, immediate = true)
            return
        }
        queries.value = MusicSearchRequest(searchQuery, searchCloud, searchCategory, PROVIDER_KUGOU, ++searchRevision, immediate = immediate)
    }
    fun loadMoreSearch() {
        if (searching || !searchHasMore || !searchCloud) return
        val request = queries.value
        searchJob = viewModelScope.launch {
            searching = true
            try {
                val page = cloudSearch(request.query, request.category, cloudSearchOffset)
                if (request == queries.value) {
                    val merged = (searchHits + page.items).distinctBy { it.key }
                    val mergedPage = CloudPage(merged, page.nextOffset, page.hasMore, page.total)
                    searchPageCache.put(searchCacheKey(request.query, request.cloud, request.category, request.source), mergedPage, songs)
                    applySearchPage(mergedPage)
                }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { error = tr("cloud_search_failed", "云端搜索失败，请重试") }
            finally { if (queries.value == request) searching = false }
        }
    }
    fun openSearchHit(hit: MusicSearchHit) {
        recordSearchHistory(searchQuery)
        when (hit.kind) {
            SearchCategory.SONG, SearchCategory.LYRICS -> hit.song?.let { song -> play(searchResults, searchResults.indexOf(song)) }
            SearchCategory.ALBUM -> openSongAlbum(hit.song ?: Song(0, "", hit.subtitle, hit.title, hit.id, hit.artistId, uri = "", artwork = hit.artwork, cloud = hit.cloud, provider = if (hit.cloud) PROVIDER_KUGOU else ""))
            SearchCategory.ARTIST -> openSongArtist(hit.song ?: Song(0, "", hit.title, "", artistId = hit.id, uri = "", artwork = hit.artwork, cloud = hit.cloud, provider = if (hit.cloud) PROVIDER_KUGOU else ""))
            else -> Unit
        }
    }

    fun isFavorite(song: Song): Boolean = when {
        song.isKugou -> song.kugouHash in kugouLikedHashes
        !song.cloud -> song.key in history.favorites()
        else -> false
    }

    fun toggleFavorite(song: Song) {
        if (song.isKugou) { setKugouLiked(song, song.kugouHash !in kugouLikedHashes); return }
        if (!song.cloud) { history.toggle(song); notifyNotificationControlsChanged() }
    }

    fun addSongsToLocalPlaylist(playlistId: String, tracks: List<Song>) {
        val keys = tracks.filter { !it.cloud }.map { it.key }.distinct()
        if (keys.isEmpty()) return
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) playlist.copy(songKeys = (playlist.songKeys + keys).distinct()) else playlist
        })
    }

    fun createLocalPlaylistWithSongs(name: String, tracks: List<Song>) {
        val trimmed = name.trim()
        val keys = tracks.filter { !it.cloud }.map { it.key }.distinct()
        if (trimmed.isEmpty()) return
        history.savePlaylists(history.playlists() + LocalPlaylist(java.util.UUID.randomUUID().toString(), trimmed, keys))
    }

    fun removeSongsFromLocalPlaylist(playlistId: String, songKeys: Set<String>) {
        if (songKeys.isEmpty()) return
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) playlist.copy(songKeys = playlist.songKeys.filterNot { it in songKeys }) else playlist
        })
    }

    fun reorderLocalPlaylist(playlistId: String, orderedSongKeys: List<String>) {
        val orderedSet = orderedSongKeys.toSet()
        history.savePlaylists(history.playlists().map { playlist ->
            if (playlist.id == playlistId) {
                val hiddenKeys = playlist.songKeys.filterNot { it in orderedSet }
                playlist.copy(songKeys = orderedSongKeys + hiddenKeys)
            } else playlist
        })
    }

    /** Device-wide recent playback (local and Kugou). */
    fun openRecentPlayed() {
        val localRecent = songs
            .filter { history.recent(it) > 0L }
            .sortedByDescending { history.recent(it) }
        val recent = (app.listeningProfileStore.recentSongs(120) + localRecent)
            .distinctBy { it.key }
            .take(120)
        if (recent.isEmpty()) {
            error = tr("history_empty", "暂无播放记录")
            return
        }
        val artwork = recent.firstOrNull()?.artwork.orEmpty()
        pushCollection(MusicCollection("history:recent", tr("history", "历史播放"), "", recent, artwork), null)
    }

    fun playCloudPlaylist(playlist: CloudPlaylist) {
        if (!cloudEnabled || playlist.provider != PROVIDER_KUGOU) return
        val key = contentKey(playlist)
        val cached = cloudContents[key]?.takeIf {
            it.songs.isNotEmpty() && !(it.loadedAt > 0 && System.currentTimeMillis() - it.loadedAt > CloudMetadataCache.FRESH_MS)
        }
        if (cached != null) {
            playCollection(cached.songs, 0, cached)
            return
        }
        val content = CloudPlaylistContent(playlist)
        cloudContents[key] = content
        val generation = cloudGeneration
        kugouHomePlayJob?.cancel()
        kugouHomePlayJob = viewModelScope.launch {
            try {
                val page = kugouPlaylistPage(content, playlist.remoteId.ifBlank { playlist.id.toString() })
                ensureActive()
                if (generation != cloudGeneration) return@launch
                content.songs = page.items
                content.offset = page.nextOffset
                content.loadedAt = System.currentTimeMillis()
                content.hasMore = page.hasMore
                page.total?.let { content.total = it }
                if (page.items.isNotEmpty()) playCollection(page.items, 0, content)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                if (generation == cloudGeneration) error = tr("cloud_play_failed", "播放失败，请稍后重试")
            }
        }
    }

    private fun markRoaming(active: Boolean, provider: String = roamingProvider) {
        roamingModeActive = active
        roamingProvider = if (active) provider else ""
        roamingActiveProvider = if (active) provider else null
        if (active) spotlightPlayingKey = null
        runCatching {
            btm.m.auraplayer.playback.PlaybackService.activeInstance
                ?.setRoamingSession(if (active) provider else null)
        }
    }

    private fun resetRoamingSession() {
        roamingSeenOrder.clear()
        roamingSeenSet.clear()
        roamingLastEmptyAtMs = 0L
        roamingSourceCursor = 0
        roamingLastSeedSong = null
    }

    private fun rememberRoamingSeen(tracks: List<Song>) {
        tracks.forEach { song ->
            val key = song.key
            if (key.isBlank() || !roamingSeenSet.add(key)) return@forEach
            roamingSeenOrder.addLast(key)
            while (roamingSeenOrder.size > ROAMING_SEEN_MAX) {
                roamingSeenSet.remove(roamingSeenOrder.removeFirst())
            }
        }
    }

    private fun currentQueueKeys(player: Player?): Set<String> {
        val p = player ?: return emptySet()
        return (0 until p.mediaItemCount).mapTo(HashSet(p.mediaItemCount)) { p.getMediaItemAt(it).mediaId }
    }

    internal fun playFromSpotlight(key: String, action: () -> Unit) {
        pendingSpotlightKey = key
        pendingSpotlightAtMs = android.os.SystemClock.elapsedRealtime()
        action()
    }

    private fun consumeSpotlightKey(): String? {
        val key = pendingSpotlightKey ?: return null
        val fresh = android.os.SystemClock.elapsedRealtime() - pendingSpotlightAtMs <= 15_000L
        pendingSpotlightKey = null
        return if (fresh) key else null
    }

    private fun resumeRoamingPlayback(player: Player, provider: String) {
        markRoaming(true, provider)
        playbackMode = ROAMING_PLAYBACK_MODE
        lastExitedRoamingAtMs = 0L
        setListRepeat(player)
        if (player.playbackState == Player.STATE_ENDED) {
            resumeRoamingAfterEnded(player)
        } else {
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            player.play()
        }
        notifyNotificationControlsChanged()
    }

    private fun resumeRoamingAfterEnded(player: Player) {
        if (roamingLoadMoreJob?.isActive == true) return
        if (!cloudEnabled) {
            if (player.mediaItemCount > 0) { player.seekToDefaultPosition(0); player.play() }
            return
        }
        val generation = kugouGeneration
        val oldCount = player.mediaItemCount
        roamingLoadMoreJob = viewModelScope.launch {
            try {
                val fresh = btm.m.auraplayer.playback.filterKugouOnlineOnly(
                    fetchFreshRoamingTracks(currentQueueKeys(player), targetOnline = 12),
                )
                if (generation != kugouGeneration || !roamingModeActive) return@launch
                if (fresh.isNotEmpty()) {
                    registerSongs(fresh)
                    rememberRoamingSeen(fresh)
                    player.addMediaItems(fresh.map(::mediaItem))
                    trimRoamingQueue(player)
                    val targetIndex = oldCount.coerceIn(0, (player.mediaItemCount - 1).coerceAtLeast(0))
                    if (player.playbackState == Player.STATE_ENDED) player.seekToDefaultPosition(targetIndex)
                    player.prepare()
                    player.play()
                } else if (player.mediaItemCount > 0) {
                    player.seekToDefaultPosition(0)
                    player.play()
                }
            } finally {
                if (generation == kugouGeneration && roamingLoadMoreJob === coroutineContext[Job]) roamingLoadMoreJob = null
            }
        }
    }

    private fun loadMoreRoamingSongs(player: Player) {
        if (roamingLoadMoreJob?.isActive == true || !roamingModeActive || !cloudEnabled) return
        val now = android.os.SystemClock.elapsedRealtime()
        if (roamingLastEmptyAtMs > 0L && now - roamingLastEmptyAtMs < ROAMING_EMPTY_COOLDOWN_MS) return
        val generation = kugouGeneration
        roamingLoadMoreJob = viewModelScope.launch {
            try {
                val fresh = btm.m.auraplayer.playback.filterKugouOnlineOnly(
                    fetchFreshRoamingTracks(currentQueueKeys(player), targetOnline = 12),
                )
                if (generation != kugouGeneration || !roamingModeActive) return@launch
                if (fresh.isEmpty()) {
                    roamingLastEmptyAtMs = android.os.SystemClock.elapsedRealtime()
                    return@launch
                }
                roamingLastEmptyAtMs = 0L
                registerSongs(fresh)
                rememberRoamingSeen(fresh)
                player.addMediaItems(fresh.map(::mediaItem))
                trimRoamingQueue(player)
            } finally {
                if (generation == kugouGeneration && roamingLoadMoreJob === coroutineContext[Job]) roamingLoadMoreJob = null
            }
        }
    }

    private fun trimRoamingQueue(player: Player) {
        val count = player.mediaItemCount
        if (count <= ROAMING_TRIM_THRESHOLD) return
        val current = player.currentMediaItemIndex
        val removeCount = (current - ROAMING_TRIM_KEEP_BEHIND).coerceAtMost(count - 40)
        if (removeCount > 0) player.removeMediaItems(0, removeCount)
    }

    private suspend fun fetchFreshRoamingTracks(
        existing: Set<String>,
        targetOnline: Int,
        seed: List<Song> = emptyList(),
    ): List<Song> {
        val online = btm.m.auraplayer.playback.filterKugouOnlineOnly(
            collectRoamingOnline(existing, targetOnline, seed),
        )
        val liked = kugouLikedPool()
        val merged = btm.m.auraplayer.playback.filterKugouOnlineOnly(
            interleaveRoaming(online, liked, existing),
        )
        if (merged.isNotEmpty()) return merged
        val fallback = liked.shuffled().filter { it.key !in existing }.distinctBy { it.key }.take(8)
        return btm.m.auraplayer.playback.filterKugouOnlineOnly(fallback)
    }

    private suspend fun collectRoamingOnline(
        existing: Set<String>,
        target: Int,
        seed: List<Song> = emptyList(),
    ): List<Song> {
        val result = LinkedHashMap<String, Song>()
        fun accept(songs: List<Song>): Int {
            var added = 0
            for (song in songs) {
                val key = song.key
                if (key.isBlank() || key in existing || key in roamingSeenSet || result.containsKey(key)) continue
                result[key] = song
                added++
            }
            return added
        }
        accept(seed)
        val triedSources = HashSet<Int>()
        var attempts = 0
        while (result.size < target && attempts < 5) {
            val source = nextKugouRoamingSource(triedSources)
            triedSources.add(source)
            attempts++
            val batch = try {
                fetchKugouRoamingSource(source)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptyList()
            }
            if (batch.isNotEmpty() && accept(batch) > 0) {
                roamingLastSeedSong = batch.lastOrNull { it.cloud } ?: batch.lastOrNull()
            }
        }
        if (result.isEmpty()) {
            val raw = runCatching {
                app.kugou.newSongs(kotlin.random.Random.nextInt(1, 11), 30, noCache = true).items.map { it.toSong() }
            }.getOrNull().orEmpty().filter { it.key !in existing }.distinctBy { it.key }
            raw.forEach { result[it.key] = it }
            if (raw.isNotEmpty()) roamingLastSeedSong = raw.last()
        }
        return result.values.toList()
    }

    private fun nextKugouRoamingSource(tried: Set<Int>): Int {
        val total = 5
        repeat(total) {
            val candidate = (roamingSourceCursor++) % total
            if (candidate !in tried) return candidate
        }
        return (roamingSourceCursor++) % total
    }

    private suspend fun fetchKugouRoamingSource(source: Int): List<Song> {
        return when (source) {
            0 -> app.kugou.guessSongs(noCache = true).map { it.toSong() }
            1 -> app.kugou.dailySongs(noCache = true).map { it.toSong() }
            2 -> app.kugou.newSongs(kotlin.random.Random.nextInt(1, 11), 30, noCache = true).items.map { it.toSong() }
            3 -> {
                val charts = kugouCharts.ifEmpty {
                    runCatching { app.kugou.charts(noCache = true) }.getOrNull().orEmpty()
                }.filter { it.id.isNotBlank() }
                val chart = charts.randomOrNull() ?: return emptyList()
                app.kugou.chartSongs(chart.id, kotlin.random.Random.nextInt(1, 4), 30, noCache = true).items.map { it.toSong() }
            }
            else -> {
                val seedArtist = (roamingLastSeedSong ?: current)?.artist
                    ?.substringBefore('/')?.substringBefore('&')?.trim().orEmpty()
                if (seedArtist.isBlank()) return emptyList()
                app.kugou.searchSongs(seedArtist, kotlin.random.Random.nextInt(1, 4), 15, noCache = true).map { it.toSong() }
            }
        }
    }

    private fun interleaveRoaming(online: List<Song>, liked: List<Song>, existing: Set<String>, every: Int = 3): List<Song> {
        val seen = HashSet<String>(existing)
        val base = ArrayList<Song>(online.size)
        online.forEach { song ->
            val key = song.key
            if (key.isNotBlank() && seen.add(key)) base.add(song)
        }
        val pool = ArrayList<Song>()
        liked.forEach { song ->
            val key = song.key
            if (key.isNotBlank() && key !in seen) pool.add(song)
        }
        pool.shuffle()
        if (base.isEmpty()) return emptyList()
        if (pool.isEmpty() || every <= 0) return base
        val merged = ArrayList<Song>(base.size + (base.size + every - 1) / every)
        var nextLiked = 0
        base.forEachIndexed { index, song ->
            merged.add(song)
            if ((index + 1) % every == 0 && nextLiked < pool.size) merged.add(pool[nextLiked++])
        }
        return merged
    }

    private fun interleaveLiked(online: List<Song>, liked: List<Song>, every: Int = 3): List<Song> {
        val base = ArrayList<Song>(online.size)
        val seen = HashSet<String>(online.size + liked.size)
        online.forEach { if (seen.add(it.key)) base.add(it) }
        if (base.isEmpty() || liked.isEmpty() || every <= 0) return base
        val pool = ArrayList<Song>()
        liked.forEach { if (it.key !in seen) pool.add(it) }
        if (pool.isEmpty()) return base
        pool.shuffle()
        val merged = ArrayList<Song>(base.size + (base.size + every - 1) / every)
        var nextLiked = 0
        base.forEachIndexed { index, song ->
            merged.add(song)
            if ((index + 1) % every == 0 && nextLiked < pool.size) merged.add(pool[nextLiked++])
        }
        return merged
    }

    /** 酷狗侧「我喜欢的音乐」池：仅返回酷狗云端喜欢列表，绝不回退本地红心（严防跨源混播）。 */
    private suspend fun kugouLikedPool(): List<Song> {
        if (kugouLikedSongs.isEmpty() && cloudEnabled && app.kugouCookie.isNotBlank() && !kugouLikedLoading) {
            refreshKugouLiked()
            withTimeoutOrNull(3_000L) { kugouLikedJob?.join() }
        }
        return btm.m.auraplayer.playback.filterKugouOnlineOnly(kugouLikedSongs)
    }

    /** 首页「私人FM」提取色玻璃卡的预览曲：先复用已有心动列表，没有就请求一次。 */
    fun refreshKugouFmPreview() {
        if (!cloudEnabled || roamingModeActive || kugouFmPreviewJob?.isActive == true) return
        if (kugouFmPreviewSong != null) return
        val generation = kugouGeneration
        kugouFmPreviewJob = viewModelScope.launch {
            try {
                val pool = kugouGuessSongs.ifEmpty {
                    runCatching { app.kugou.guessSongs().map { it.toSong() } }.getOrNull().orEmpty()
                }
                if (generation != kugouGeneration) return@launch
                val pick = pool.randomOrNull() ?: kugouNewSongs.randomOrNull() ?: kugouDailySongs.randomOrNull()
                if (pick != null) {
                    registerSongs(listOf(pick))
                    kugouFmPreviewSong = pick
                }
            } finally {
                if (generation == kugouGeneration && kugouFmPreviewJob === coroutineContext[Job]) kugouFmPreviewJob = null
            }
        }
    }

    /** 进入酷狗概念版漫游（私人FM）：多源持续取流，播到末尾自动续歌，可无限播放。 */
    fun startKugouRoamingMode() {
        val player = controller ?: run { error = tr("player_connecting", "播放服务正在连接，请稍后重试"); return }
        if (roamingModeActive && roamingProvider == ROAMING_PROVIDER_KUGOU && player.mediaItemCount > 0) {
            resumeRoamingPlayback(player, ROAMING_PROVIDER_KUGOU)
            return
        }
        if (!cloudEnabled) return
        val generation = kugouGeneration
        roamingRefreshJob?.cancel()
        roamingLoadMoreJob?.cancel()
        viewModelScope.launch {
            resetRoamingSession()
            val tracks = fetchFreshRoamingTracks(emptySet(), targetOnline = 12)
            if (generation != kugouGeneration) return@launch
            if (tracks.isEmpty()) {
                error = tr("roaming_empty", "暂时没有漫游推荐")
                return@launch
            }
            cloudQueue = null
            shufflePrefetchJob?.cancel()
            shufflePrefetchJob = null
            markRoaming(true, ROAMING_PROVIDER_KUGOU)
            lastExitedRoamingAtMs = 0L
            playbackMode = ROAMING_PLAYBACK_MODE
            setListRepeat(player)
            registerSongs(tracks)
            rememberRoamingSeen(tracks)
            roamingLastSeedSong = tracks.lastOrNull { it.cloud }
            player.setMediaItems(tracks.map(::mediaItem), 0, 0L)
            player.prepare()
            player.play()
            notifyNotificationControlsChanged()
        }
    }

    fun openCatalogAlbum(album: CatalogAlbum, cloud: Boolean = true) = openSongAlbum(
        Song(0, "", album.artist, album.title, album.id, album.artistId, uri = "", artwork = album.artwork, cloud = cloud,
            provider = album.provider, albumRemoteId = album.remoteId),
    )

    val localFavoriteAlbums: List<CatalogAlbum> get() {
        val rev = app.history.revision
        return if (rev >= 0) app.history.favoriteAlbumRecords() else emptyList()
    }

    fun isAlbumFavorite(collectionKey: String, albumId: Long, isQq: Boolean = false, isKugou: Boolean = false): Boolean {
        val rev = app.history.revision
        subscribedAlbumStates[collectionKey]?.let { return it }
        return rev >= 0 && collectionKey in app.history.favoriteAlbums()
    }

    fun toggleAlbumFavorite(
        collection: MusicCollection,
        albumId: Long,
        isQq: Boolean = false,
        tracks: List<Song> = emptyList(),
        isKugou: Boolean = false,
        onResult: (Boolean) -> Unit = {},
    ) {
        val key = collection.key
        val target = !isAlbumFavorite(key, albumId, isQq, isKugou)
        val localAlbum = CatalogAlbum(
            id = albumId,
            title = collection.title,
            artwork = collection.artwork,
            artistId = tracks.firstOrNull()?.artistId ?: 0L,
            artist = collection.subtitle.ifBlank { tracks.firstOrNull()?.artist.orEmpty() },
            count = tracks.size,
            provider = if (isKugou) PROVIDER_KUGOU else "",
            remoteId = collection.key.substringAfterLast(':'),
        )
        app.history.setFavoriteAlbum(key, target, localAlbum.takeIf { target })
        subscribedAlbumStates = subscribedAlbumStates + (key to target)
        onResult(true)
    }

    fun loadMoreArtistAlbums(content: CloudPlaylistContent) {
        if (!cloudEnabled || content.albumsLoading || !content.albumsHasMore || content.playlist.provider != PROVIDER_KUGOU) return
        val remoteId = content.remoteId.ifBlank { content.playlist.remoteId }.ifBlank { content.playlist.id.toString() }
        content.albumsLoading = true; content.albumsFailed = false
        content.albumsJob = viewModelScope.launch {
            try {
                val pageNo = content.albumsOffset / 30 + 1
                val raw = app.kugou.artistAlbums(remoteId, pageNo, 30)
                val next = pageNo * 30
                val hasMore = raw.hasMore && (raw.total?.let { next < it } ?: raw.items.isNotEmpty())
                val page = CloudPage(raw.items.map { it.toCatalogAlbum() }, next, hasMore, raw.total)
                content.albums = applyCachedTracksToAlbums((content.albums + page.items).distinctBy { it.id })
                content.albumsOffset = page.nextOffset; content.albumsHasMore = page.hasMore
                hydrateArtistAlbumTracks(content)
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) {
                content.albumsFailed = true
                error = tr("kugou_request_failed", "酷狗请求失败，请检查网络后重试")
            }
            finally { content.albumsLoading = false }
        }
    }

    private fun applyCachedTracksToAlbums(albums: List<CatalogAlbum>): List<CatalogAlbum> = albums.map { album ->
        if (album.tracks.isEmpty()) {
            albumTracksCache[album.provider to album.id]?.let { tracks ->
                album.copy(tracks = tracks, count = album.count.takeIf { it > 0 } ?: tracks.size)
            } ?: album
        } else {
            album
        }
    }

    private fun applyAlbumTracksBatch(content: CloudPlaylistContent, batch: Map<Long, List<Song>>) {
        if (batch.isEmpty()) return
        fun enrich(albums: List<CatalogAlbum>): List<CatalogAlbum>? {
            var changed = false
            val updated = albums.map { album ->
                val tracks = batch[album.id]
                if (tracks != null && tracks.isNotEmpty() && album.tracks != tracks) {
                    changed = true
                    album.copy(tracks = tracks, count = album.count.takeIf { it > 0 } ?: tracks.size)
                } else {
                    album
                }
            }
            return if (changed) updated else null
        }
        content.catalog?.let { info -> enrich(info.albums)?.let { content.catalog = info.copy(albums = it) } }
        if (content.albums.isNotEmpty()) enrich(content.albums)?.let { content.albums = it }
    }

    private fun hydrateArtistAlbumTracks(content: CloudPlaylistContent) {
        if (!cloudEnabled || content.source != "artist" || content.playlist.provider != PROVIDER_KUGOU) return
        content.catalog?.let { info ->
            val enriched = applyCachedTracksToAlbums(info.albums)
            if (enriched != info.albums) content.catalog = info.copy(albums = enriched)
        }
        if (content.albums.isNotEmpty()) {
            val enriched = applyCachedTracksToAlbums(content.albums)
            if (enriched != content.albums) content.albums = enriched
        }
        val combined = (content.albums + content.catalog?.albums.orEmpty()).distinctBy { it.id }
        val indexById = combined.withIndex().associate { it.value.id to it.index }
        val pending = combined.filter {
            val key = it.provider to it.id
            it.id > 0L &&
                it.tracks.isEmpty() &&
                !albumTracksCache.containsKey(key) &&
                key !in attemptedAlbumTrackIds
        }
        if (pending.isEmpty()) return
        val prioritized = pending.sortedWith(
            compareBy<CatalogAlbum>(
                { it.count != 0 && it.count !in 1..12 },
                { indexById[it.id] ?: Int.MAX_VALUE },
            )
        ).take(12)
        content.albumTracksJob?.cancel()
        val generation = cloudGeneration
        content.albumTracksJob = viewModelScope.launch {
            for (chunk in prioritized.chunked(4)) {
                ensureActive()
                if (generation != cloudGeneration) return@launch
                val results = chunk.map { album ->
                    async(Dispatchers.IO) {
                        val fetched = try {
                            if (album.provider == PROVIDER_KUGOU) {
                                app.kugou.albumSongs(album.remoteId.ifBlank { album.id.toString() }, 1, 50)
                                    .items.map { it.toSong() }
                            } else emptyList()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            emptyList()
                        }
                        album.id to fetched
                    }
                }.awaitAll()
                ensureActive()
                if (generation != cloudGeneration) return@launch
                val batch = mutableMapOf<Long, List<Song>>()
                for ((albumId, tracks) in results) {
                    val key = content.playlist.provider to albumId
                    attemptedAlbumTrackIds.add(key)
                    if (tracks.isNotEmpty()) {
                        albumTracksCache[key] = tracks
                        batch[albumId] = tracks
                    }
                }
                if (batch.isNotEmpty()) {
                    applyAlbumTracksBatch(content, batch)
                }
            }
        }
    }

    private fun resetCloudState() {
        roamingRefreshJob?.cancel()
        roamingLoadMoreJob?.cancel()
        roamingActiveProvider = if (roamingModeActive) roamingProvider else null
        spotlightPlayingKey = null
        pendingSpotlightKey = null
        if (!roamingModeActive) roamingProvider = ""
        collectionDestinations.values.forEach {
            it.cloud?.albumsJob?.cancel()
            it.cloud?.albumTracksJob?.cancel()
        }
        albumTracksCache.clear()
        attemptedAlbumTrackIds.clear()
        cloudContents.values.forEach { it.job?.cancel() }
        val cloudIds = collectionDestinations.filterValues { it.cloud != null }.keys.toList()
        cloudIds.forEach { collectionDestinations[it]?.cloud?.job?.cancel(); collectionDestinations.remove(it) }
        cloudCollection?.job?.cancel()
        cloudQueue?.job?.cancel()
        shufflePrefetchJob?.cancel()
        shufflePrefetchJob = null
        cloudQueue = null; cloudCollection = null; cloudContents.clear()
        val previous = collectionDestinations.maxByOrNull { it.key }?.value
        collection = previous?.collection; cloudCollection = previous?.cloud; activeCollectionId = previous?.id ?: 0L
    }

    fun forgetCloudMetadataCache(categories: Set<CloudCacheCategory>) {
        if (CloudCacheCategory.METADATA in categories) {
            cloudContents.clear()
            playlistSnapshotCache.clearAll()
            lyricRepository.clear()
        }
    }

    // ---- 保留 UI 兼容空桩（待对应 UI 页面清理后一并移除） ----
    fun validateSessions(force: Boolean = false) {
        if (!cloudEnabled) return
        if (app.kugouCookie.isBlank()) {
            kugouSessionState = KugouSessionState.GUEST
            kugouLoggedIn = false
            return
        }
        if (sessionValidateJob?.isActive == true) return
        val now = System.currentTimeMillis()
        if (!force && kugouSessionState == KugouSessionState.AUTHENTICATED && now - lastSessionValidateMs < 5 * 60_000L) return
        if (!force && kugouSessionState == KugouSessionState.EXPIRED) return
        val generation = kugouGeneration
        sessionValidateJob = viewModelScope.launch {
            when (val res = app.kugou.checkAccount()) {
                is btm.m.auraplayer.data.KugouAccountCheckResult.Authenticated -> {
                    if (generation != kugouGeneration) return@launch
                    lastSessionValidateMs = System.currentTimeMillis()
                    kugouSessionState = KugouSessionState.AUTHENTICATED
                    kugouSessionNotice = ""
                    kugouLoggedIn = true
                    kugouAccount = res.account
                    kugouNickname = res.account.nickname
                    app.saveKugouProfile(res.account.nickname, res.account.avatar)
                    refreshKugou()
                }
                is btm.m.auraplayer.data.KugouAccountCheckResult.Expired -> {
                    if (generation != kugouGeneration) return@launch
                    kugouSessionState = KugouSessionState.EXPIRED
                    kugouLoggedIn = false
                    kugouSessionNotice = tr("kugou_session_expired", "酷狗登录已过期，请重新登录")
                }
                is btm.m.auraplayer.data.KugouAccountCheckResult.RateLimited -> {
                    if (generation != kugouGeneration) return@launch
                    kugouSessionState = KugouSessionState.OFFLINE
                    kugouSessionNotice = tr("kugou_rate_limited", "请求过于频繁，请稍后重试")
                }
                is btm.m.auraplayer.data.KugouAccountCheckResult.Offline -> {
                    if (generation != kugouGeneration) return@launch
                    kugouSessionState = KugouSessionState.OFFLINE
                }
            }
        }
    }
    fun changeListeningRankPeriod(week: Boolean) {}
    fun refreshCloudDailyCollection() {}
    fun toggleArtistFollow(artistId: Long, targetFollow: Boolean, onResult: (Boolean) -> Unit = {}) { onResult(false) }
    fun removeSongsFromCloudPlaylist(playlist: CloudPlaylist, tracks: List<Song>, complete: (Boolean) -> Unit = {}) { complete(false) }
    fun reorderCloudPlaylist(content: CloudPlaylistContent, orderedSongs: List<Song>) {}
    fun download(song: Song, quality: btm.m.auraplayer.playback.StreamQuality, complete: (Boolean) -> Unit) { complete(false) }

    override fun onCleared() {
        reconnectJob?.cancel()
        if (app.notificationControlsBridge === notificationControlsBridge) app.notificationControlsBridge = null
        if (downloadsListenerRegistered) {
            downloadsPreferences.unregisterOnSharedPreferenceChangeListener(downloadsListener)
            downloadsListenerRegistered = false
        }
        if (contentObserverRegistered) {
            app.contentResolver.unregisterContentObserver(observer)
            contentObserverRegistered = false
        }
        controller?.removeListener(listener)
        MediaController.releaseFuture(future)
        super.onCleared()
    }
}
