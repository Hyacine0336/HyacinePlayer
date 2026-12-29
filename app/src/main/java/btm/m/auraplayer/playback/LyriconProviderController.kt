// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import android.content.Context
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.R
import btm.m.auraplayer.data.Song as AuraSong
import btm.m.auraplayer.lyrics.LyricLine
import btm.m.auraplayer.lyrics.ResolvedLyrics
import io.github.proify.lyricon.lyric.model.LyricWord
import io.github.proify.lyricon.lyric.model.RichLyricLine
import io.github.proify.lyricon.lyric.model.Song as LyriconSong
import io.github.proify.lyricon.provider.ConnectionListener
import io.github.proify.lyricon.provider.ConnectionStatus
import io.github.proify.lyricon.provider.LyriconFactory
import io.github.proify.lyricon.provider.LyriconProvider
import io.github.proify.lyricon.provider.ProviderLogo
import io.github.proify.lyricon.provider.ProviderMetadata
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class LyriconProviderConnection {
    DISABLED,
    CONNECTING,
    CONNECTED,
    DISCONNECTED,
}

/**
 * 独立的 Lyricon Provider 控制器：
 * 在后台工作线程由 PlaybackService 事件与设置状态驱动，安全读取 PlaybackSnapshot 与歌词库，
 * 不在非主线程访问 ExoPlayer。
 */
class LyriconProviderController internal constructor(
    context: Context,
    private val enabledFlow: StateFlow<Boolean>,
    private val showTranslationFlow: StateFlow<Boolean>,
    private val playbackSnapshotProvider: () -> PlaybackSnapshot?,
    private val lyricsResolver: (AuraSong) -> Flow<ResolvedLyrics>,
    private val translationSourceProvider: () -> LyricTranslationSource,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) {
    constructor(app: AuraApplication) : this(
        context = app.applicationContext,
        enabledFlow = app.nowPlaying.state
            .map { it.lyriconEnabled }
            .distinctUntilChanged()
            .stateIn(
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                SharingStarted.Eagerly,
                app.nowPlaying.state.value.lyriconEnabled,
            ),
        showTranslationFlow = app.nowPlaying.state
            .map { it.lyriconShowTranslation }
            .distinctUntilChanged()
            .stateIn(
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                SharingStarted.Eagerly,
                app.nowPlaying.state.value.lyriconShowTranslation,
            ),
        playbackSnapshotProvider = { PlaybackService.activeInstance?.latestPlaybackSnapshotThreadSafe() },
        lyricsResolver = { song -> app.lyricsRepository.resolveLyrics(song) },
        translationSourceProvider = { PlaybackPreferences(app.applicationContext).translationSource },
    )

    private val appContext = context.applicationContext
    private val provider: LyriconProvider = LyriconFactory.createProvider(
        context = appContext,
        providerPackageName = appContext.packageName,
        playerPackageName = appContext.packageName,
        logo = ProviderLogo.fromDrawable(appContext, R.drawable.ic_aura),
        metadata = ProviderMetadata.of(
            "name" to "HyacinePlayer",
            "description" to "HyacinePlayer Lyricon Provider",
        ),
    )
    private val workerScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val publishMutex = Mutex()
    private val mutableConnection = MutableStateFlow(LyriconProviderConnection.DISABLED)
    val connection: StateFlow<LyriconProviderConnection> = mutableConnection.asStateFlow()

    @Volatile private var enabled: Boolean = enabledFlow.value
    @Volatile private var showTranslation: Boolean = showTranslationFlow.value
    @Volatile private var activeSongKey: String? = null
    @Volatile private var activeSnapshot: PlaybackSnapshot? = null
    @Volatile private var currentResolvedLyrics: ResolvedLyrics? = null
    @Volatile private var currentLyrics: List<LyricLine> = emptyList()
    private var resolveJob: Job? = null
    private var lastSentSongKey: String? = null
    private var lastSentSong: LyriconSong? = null
    private var lastSentDisplayTranslation: Boolean? = null

    private val connectionListener = object : ConnectionListener {
        override fun onConnected(provider: LyriconProvider) = refreshConnectionState()
        override fun onReconnected(provider: LyriconProvider) = refreshConnectionState()
        override fun onDisconnected(provider: LyriconProvider) = refreshConnectionState()
        override fun onConnectTimeout(provider: LyriconProvider) = refreshConnectionState()
    }

    init {
        provider.autoSync = true
        provider.service.addConnectionListener(connectionListener)
        workerScope.launch {
            enabledFlow.collect { isEnabled ->
                val wasEnabled = enabled
                enabled = isEnabled
                if (isEnabled) {
                    if (!wasEnabled || mutableConnection.value == LyriconProviderConnection.DISABLED) {
                        mutableConnection.value = LyriconProviderConnection.CONNECTING
                        runCatching { provider.register() }
                        refreshConnectionState()
                    }
                    handlePlaybackChanged(snapshotOverride = null, useOverride = false)
                } else {
                    resolveJob?.cancel()
                    resolveJob = null
                    activeSongKey = null
                    activeSnapshot = null
                    currentResolvedLyrics = null
                    currentLyrics = emptyList()
                    publishMutex.withLock {
                        runCatching { provider.unregister() }
                        lastSentSongKey = null
                        lastSentSong = null
                        lastSentDisplayTranslation = null
                    }
                    mutableConnection.value = LyriconProviderConnection.DISABLED
                }
            }
        }
        workerScope.launch {
            showTranslationFlow.collect { nextShowTranslation ->
                showTranslation = nextShowTranslation
                if (!enabled) return@collect
                publishMutex.withLock {
                    if (!enabled) return@withLock
                    runCatching { provider.player.setDisplayTranslation(nextShowTranslation) }
                    lastSentDisplayTranslation = nextShowTranslation
                }
            }
        }
    }

    fun retryRegistration() {
        if (!enabled) return
        workerScope.launch {
            if (!enabled) return@launch
            mutableConnection.value = LyriconProviderConnection.CONNECTING
            runCatching { provider.register() }
            refreshConnectionState()
            val snapshot = activeSnapshot ?: playbackSnapshotProvider()
            if (snapshot != null) {
                publishMutex.withLock {
                    if (!enabled) return@withLock
                    lastSentSongKey = null
                    lastSentSong = null
                    lastSentDisplayTranslation = null
                    publishLocked(snapshot, currentLyrics)
                }
            } else {
                handlePlaybackChanged(snapshotOverride = null, useOverride = false)
            }
        }
    }

    fun notifyPlaybackChanged() {
        workerScope.launch { handlePlaybackChanged(snapshotOverride = null, useOverride = false) }
    }

    fun notifyPlaybackChanged(snapshot: PlaybackSnapshot?) {
        workerScope.launch { handlePlaybackChanged(snapshotOverride = snapshot, useOverride = true) }
    }

    fun notifyTranslationSourceChanged() {
        workerScope.launch {
            if (!enabled) return@launch
            val resolved = currentResolvedLyrics ?: return@launch
            val lines = resolved.select(translationSourceProvider())
            currentLyrics = lines
            val snapshot = playbackSnapshotProvider() ?: activeSnapshot ?: return@launch
            activeSnapshot = snapshot
            publishMutex.withLock {
                if (!enabled) return@withLock
                publishLocked(snapshot, lines)
            }
        }
    }

    fun onServiceDestroyed() {
        workerScope.launch {
            resolveJob?.cancel()
            resolveJob = null
            activeSongKey = null
            activeSnapshot = null
            currentResolvedLyrics = null
            currentLyrics = emptyList()
            publishMutex.withLock {
                if (enabled) {
                    runCatching {
                        provider.player.setPlaybackState(false)
                        provider.player.setSong(null)
                    }
                }
                lastSentSongKey = null
                lastSentSong = null
                lastSentDisplayTranslation = null
            }
        }
    }

    private suspend fun handlePlaybackChanged(
        snapshotOverride: PlaybackSnapshot?,
        useOverride: Boolean,
    ) {
        if (!enabled) return
        val snapshot = if (useOverride) snapshotOverride else playbackSnapshotProvider()
        val song = snapshot?.song
        if (snapshot == null || song == null) {
            resolveJob?.cancel()
            resolveJob = null
            activeSongKey = null
            activeSnapshot = null
            currentResolvedLyrics = null
            currentLyrics = emptyList()
            publishMutex.withLock {
                if (!enabled) return@withLock
                if (lastSentSongKey != null || lastSentSong != null) {
                    runCatching {
                        provider.player.setSong(null)
                        provider.player.setPlaybackState(false)
                    }
                    lastSentSongKey = null
                    lastSentSong = null
                }
                refreshConnectionState()
            }
            return
        }

        activeSnapshot = snapshot
        val songKey = song.key
        if (songKey == activeSongKey && (resolveJob?.isActive == true || currentResolvedLyrics != null)) {
            publishMutex.withLock {
                if (!enabled || activeSongKey != songKey) return@withLock
                publishLocked(snapshot, currentLyrics)
            }
            return
        }

        activeSongKey = songKey
        currentResolvedLyrics = null
        currentLyrics = emptyList()
        publishMutex.withLock {
            if (!enabled || activeSongKey != songKey) return@withLock
            publishLocked(snapshot, emptyList())
        }

        resolveJob?.cancel()
        resolveJob = workerScope.launch {
            lyricsResolver(song).collect { resolved ->
                if (!enabled || activeSongKey != songKey) return@collect
                currentResolvedLyrics = resolved
                val lines = resolved.select(translationSourceProvider())
                currentLyrics = lines
                val latest = playbackSnapshotProvider()?.takeIf { it.song?.key == songKey }
                    ?: activeSnapshot?.takeIf { it.song?.key == songKey }
                    ?: snapshot
                activeSnapshot = latest
                publishMutex.withLock {
                    if (!enabled || activeSongKey != songKey) return@withLock
                    publishLocked(latest, lines)
                }
            }
        }
    }

    private fun publishLocked(snapshot: PlaybackSnapshot, lines: List<LyricLine>) {
        val remotePlayer = provider.player
        val auraSong = snapshot.song
        val songKey = auraSong?.key
        val lyriconSong = auraSong?.toLyriconSong(lines, snapshot.durationMs)
        val desiredTranslation = showTranslation
        if (songKey != lastSentSongKey || lyriconSong != lastSentSong) {
            runCatching {
                remotePlayer.setSong(lyriconSong)
                remotePlayer.setDisplayRoma(true)
                remotePlayer.setDisplayTranslation(desiredTranslation)
            }
            lastSentSongKey = songKey
            lastSentSong = lyriconSong
            lastSentDisplayTranslation = desiredTranslation
        } else if (lastSentDisplayTranslation != desiredTranslation) {
            runCatching { remotePlayer.setDisplayTranslation(desiredTranslation) }
            lastSentDisplayTranslation = desiredTranslation
        }
        runCatching {
            remotePlayer.setPlaybackState(snapshot.isPlaying)
            remotePlayer.setPosition(snapshot.positionMs.coerceAtLeast(0L))
        }
        refreshConnectionState()
    }

    private fun refreshConnectionState() {
        mutableConnection.value = when (provider.service.connectionStatus) {
            ConnectionStatus.CONNECTED -> LyriconProviderConnection.CONNECTED
            ConnectionStatus.CONNECTING -> LyriconProviderConnection.CONNECTING
            else -> if (enabled) LyriconProviderConnection.DISCONNECTED else LyriconProviderConnection.DISABLED
        }
    }
}

private fun AuraSong.toLyriconSong(lines: List<LyricLine>, fallbackDurationMs: Long): LyriconSong = LyriconSong(
    id = key,
    name = title,
    artist = artist,
    duration = maxOf(duration, fallbackDurationMs, 0L),
    lyrics = lines.mapNotNull(LyricLine::toLyriconLine),
).normalize()

private fun LyricLine.toLyriconLine(): RichLyricLine? {
    if (text.isBlank() || end <= start) return null
    val primaryWords = timedWords(text, syllableStarts, syllableEnds, characterEnds)
    val secondaryLine = backgroundLine
    val secondaryWords = secondaryLine?.let {
        timedWords(it.text, it.syllableStarts, it.syllableEnds, it.characterEnds)
    }
    return RichLyricLine(
        begin = start.toLong(),
        end = end.toLong(),
        isAlignedRight = isOpposite,
        text = text,
        words = primaryWords,
        secondary = secondaryLine?.text?.takeIf(String::isNotBlank),
        secondaryWords = secondaryWords,
        translation = translation,
        roma = roma,
    )
}

private fun timedWords(
    text: String,
    starts: IntArray?,
    ends: IntArray?,
    characterEnds: IntArray?,
): List<LyricWord>? {
    if (starts == null || ends == null || characterEnds == null) return null
    if (starts.isEmpty() || starts.size != ends.size || starts.size != characterEnds.size) return null
    val words = ArrayList<LyricWord>(starts.size)
    var previousEnd = 0
    for (index in starts.indices) {
        val characterEnd = characterEnds[index].coerceIn(previousEnd, text.length)
        val wordText = text.substring(previousEnd, characterEnd)
        if (wordText.isNotEmpty() && ends[index] > starts[index]) {
            words += LyricWord(
                begin = starts[index].toLong(),
                end = ends[index].toLong(),
                text = wordText,
            )
        }
        previousEnd = characterEnd
    }
    if (previousEnd < text.length && words.isNotEmpty()) {
        words[words.lastIndex] = words.last().copy(text = words.last().text.orEmpty() + text.substring(previousEnd))
    }
    return words.takeIf(List<LyricWord>::isNotEmpty)
}