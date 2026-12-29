// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.lyrics.LyricLine
import btm.m.auraplayer.lyrics.ResolvedLyrics
import btm.m.auraplayer.playback.LyricTranslationSource
import com.hchen.superlyricapi.Publisher
import com.hchen.superlyricapi.SuperLyric
import com.hchen.superlyricapi.model.Line as SuperLyricLineModel
import com.hchen.superlyricapi.model.Lyric as SuperLyricDoc
import com.hchen.superlyricapi.model.Word as SuperLyricWord
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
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

enum class SuperLyricPublishState {
    DISABLED,
    UNAVAILABLE,
    READY,
    PUBLISHED,
    REJECTED,
}

data class SuperLyricStatus(
    val state: SuperLyricPublishState = SuperLyricPublishState.READY,
    val available: Boolean = false,
    val serverApiVersion: Int = 0,
    val lastResult: Publisher.PublishResult? = null,
    val lastTrackTitle: String = "",
)

internal interface SuperLyricTransport {
    fun isAvailable(): Boolean
    fun serverApiVersion(): Int
    fun publish(doc: SuperLyricDoc): Publisher.PublishResult
    fun clear()
}

private object RealSuperLyricTransport : SuperLyricTransport {
    override fun isAvailable(): Boolean = runCatching { SuperLyric.isAvailable() }.getOrDefault(false)
    override fun serverApiVersion(): Int = runCatching { SuperLyric.serverApiVersion() }.getOrDefault(0)
    override fun publish(doc: SuperLyricDoc): Publisher.PublishResult =
        runCatching { SuperLyric.publisher().publish(doc) }
            .getOrDefault(Publisher.PublishResult.SERVICE_UNAVAILABLE)

    override fun clear() {
        runCatching { SuperLyric.publisher().clear() }
    }
}

internal object SuperLyricDocumentBuilder {
    fun build(
        song: Song,
        lines: List<LyricLine>,
        durationMs: Long = song.duration,
        includeWords: Boolean = true,
    ): SuperLyricDoc? {
        val title = song.title.trim()
        if (title.isEmpty()) return null
        val artist = song.artist.trim()
        val album = song.album.trim()
        val lyricId = song.key.trim().ifBlank { "$title|$artist" }
        val safeDuration = maxOf(durationMs, song.duration, 0L)
        val mapped = ArrayList<SuperLyricLineModel>(lines.size)
        for (line in lines) {
            val text = line.text.trim()
            if (text.isEmpty()) continue
            val start = line.start.toLong().coerceAtLeast(0L)
            val end = line.end.toLong().coerceAtLeast(start)
            val words = if (includeWords && line.hasRealWordTiming()) {
                extractRealWords(line, start, end)
            } else {
                null
            }
            val translation = line.translation?.trim()?.takeIf { it.isNotEmpty() }
            val phonetic = line.roma?.trim()?.takeIf { it.isNotEmpty() }
            mapped += SuperLyricLineModel(text, start, end, words, translation, phonetic)
        }
        if (mapped.isEmpty()) return null
        return SuperLyricDoc(lyricId, title, artist, album, safeDuration, mapped)
    }

    fun contentSignature(doc: SuperLyricDoc): Int {
        var result = doc.id.hashCode()
        result = 31 * result + doc.title.hashCode()
        result = 31 * result + doc.artist.hashCode()
        result = 31 * result + doc.album.hashCode()
        result = 31 * result + doc.duration.hashCode()
        for (line in doc.lines) {
            result = 31 * result + line.text.hashCode()
            result = 31 * result + line.start.hashCode()
            result = 31 * result + line.end.hashCode()
            result = 31 * result + (line.translation?.hashCode() ?: 0)
            result = 31 * result + (line.phonetic?.hashCode() ?: 0)
            result = 31 * result + (line.words?.hashCode() ?: 0)
        }
        return result
    }

    private fun extractRealWords(
        line: LyricLine,
        lineStart: Long,
        lineEnd: Long,
    ): List<SuperLyricWord>? {
        val text = line.text
        val starts = line.syllableStarts ?: return null
        val ends = line.syllableEnds ?: return null
        val charEnds = line.characterEnds ?: return null
        if (starts.isEmpty() || starts.size != ends.size || starts.size != charEnds.size) return null
        val out = ArrayList<SuperLyricWord>(starts.size)
        var prevEnd = 0
        for (i in starts.indices) {
            val cEnd = charEnds[i].coerceIn(prevEnd, text.length)
            val wordText = text.substring(prevEnd, cEnd)
            val wStart = starts[i].toLong().coerceIn(lineStart, lineEnd)
            val wEnd = ends[i].toLong().coerceIn(wStart, lineEnd)
            if (wordText.isNotEmpty() && wEnd > wStart) {
                out += SuperLyricWord(wordText, wStart, wEnd)
            }
            prevEnd = cEnd
        }
        if (prevEnd < text.length && out.isNotEmpty()) {
            val last = out.last()
            out[out.lastIndex] = SuperLyricWord(last.text + text.substring(prevEnd), last.start, last.end)
        }
        return out.takeIf { it.isNotEmpty() }
    }
}

/**
 * 独立的 SuperLyric 4.0 发布控制器：
 * 在后台工作线程由 PlaybackService 事件驱动，按整首歌文档发布，不依赖超级岛、Lyricon 或 UI。
 */
class SuperLyricPublisherController internal constructor(
    private val enabledFlow: StateFlow<Boolean>,
    private val playbackSnapshotProvider: () -> PlaybackSnapshot?,
    private val lyricsResolver: (Song) -> Flow<ResolvedLyrics>,
    private val transport: SuperLyricTransport,
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val trackMismatchRetryDelayMs: Long = 350L,
) {
    constructor(app: AuraApplication) : this(
        enabledFlow = app.nowPlaying.state
            .map { it.superLyricEnabled }
            .distinctUntilChanged()
            .stateIn(
                CoroutineScope(SupervisorJob() + Dispatchers.IO),
                SharingStarted.Eagerly,
                app.nowPlaying.state.value.superLyricEnabled,
            ),
        playbackSnapshotProvider = { PlaybackService.activeInstance?.latestPlaybackSnapshotThreadSafe() },
        lyricsResolver = { song -> app.lyricsRepository.resolveLyrics(song) },
        transport = RealSuperLyricTransport,
    )

    private val workerScope = CoroutineScope(SupervisorJob() + dispatcher)
    private val publishMutex = Mutex()
    private val mutableStatus = MutableStateFlow(
        SuperLyricStatus(
            state = if (enabledFlow.value) SuperLyricPublishState.READY else SuperLyricPublishState.DISABLED,
        ),
    )
    val status: StateFlow<SuperLyricStatus> = mutableStatus.asStateFlow()

    @Volatile private var enabled: Boolean = enabledFlow.value
    @Volatile private var activeSongKey: String? = null
    @Volatile private var activeSnapshot: PlaybackSnapshot? = null
    @Volatile private var lastPublishedSongKey: String? = null
    @Volatile private var lastPublishedSignature: Int? = null
    @Volatile private var hasPublished: Boolean = false
    private var resolveJob: Job? = null

    init {
        workerScope.launch {
            enabledFlow.collect { isEnabled ->
                enabled = isEnabled
                if (!isEnabled) {
                    resolveJob?.cancel()
                    resolveJob = null
                    activeSongKey = null
                    activeSnapshot = null
                    clearIfPublished()
                    mutableStatus.value = mutableStatus.value.copy(
                        state = SuperLyricPublishState.DISABLED,
                        lastResult = null,
                    )
                } else {
                    refreshAvailabilityInternal()
                    handlePlaybackChanged()
                }
            }
        }
    }

    fun refreshAvailability() {
        workerScope.launch { refreshAvailabilityInternal() }
    }

    fun notifyPlaybackChanged() {
        workerScope.launch { handlePlaybackChanged(snapshotOverride = null, useOverride = false) }
    }

    fun notifyPlaybackChanged(snapshot: PlaybackSnapshot?) {
        workerScope.launch { handlePlaybackChanged(snapshotOverride = snapshot, useOverride = true) }
    }

    fun updateResolvedLyrics(songKey: String, resolved: ResolvedLyrics) {
        workerScope.launch {
            if (!enabled) return@launch
            val snapshot = activeSnapshot?.takeIf { it.song?.key == songKey }
                ?: playbackSnapshotProvider()?.takeIf { it.song?.key == songKey }
                ?: return@launch
            val song = snapshot.song ?: return@launch
            val lines = resolved.select(LyricTranslationSource.LLM)
            publishLines(song, lines, snapshot.durationMs)
        }
    }

    fun onServiceDestroyed() {
        workerScope.launch {
            resolveJob?.cancel()
            resolveJob = null
            activeSongKey = null
            activeSnapshot = null
            clearIfPublished()
        }
    }

    private fun refreshAvailabilityInternal() {
        val available = transport.isAvailable()
        val version = if (available) transport.serverApiVersion() else 0
        val current = mutableStatus.value
        val nextState = when {
            !enabled -> SuperLyricPublishState.DISABLED
            !available -> SuperLyricPublishState.UNAVAILABLE
            current.state == SuperLyricPublishState.PUBLISHED -> SuperLyricPublishState.PUBLISHED
            else -> SuperLyricPublishState.READY
        }
        mutableStatus.value = current.copy(
            state = nextState,
            available = available,
            serverApiVersion = version,
        )
    }

    private suspend fun handlePlaybackChanged(
        snapshotOverride: PlaybackSnapshot? = null,
        useOverride: Boolean = false,
    ) {
        if (!enabled) return
        val snapshot = if (useOverride) snapshotOverride else playbackSnapshotProvider()
        val song = snapshot?.song
        if (snapshot == null || song == null) {
            resolveJob?.cancel()
            resolveJob = null
            activeSongKey = null
            activeSnapshot = null
            clearIfPublished()
            return
        }
        activeSnapshot = snapshot
        val songKey = song.key
        if (songKey == activeSongKey && (resolveJob?.isActive == true || lastPublishedSongKey == songKey)) {
            return
        }
        activeSongKey = songKey
        resolveJob?.cancel()
        resolveJob = workerScope.launch {
            lyricsResolver(song).collect { resolved ->
                if (!enabled || activeSongKey != songKey) return@collect
                val lines = resolved.select(LyricTranslationSource.LLM)
                publishLines(song, lines, snapshot.durationMs)
            }
        }
    }

    private suspend fun publishLines(song: Song, lines: List<LyricLine>, durationMs: Long) {
        publishMutex.withLock {
            if (!enabled) return
            val doc = SuperLyricDocumentBuilder.build(song, lines, durationMs, includeWords = true)
            if (doc == null) {
                if (hasPublished && lastPublishedSongKey != song.key) {
                    clearLocked()
                }
                return
            }
            val sig = SuperLyricDocumentBuilder.contentSignature(doc)
            if (lastPublishedSongKey == song.key && lastPublishedSignature == sig) {
                return
            }
            var result = transport.publish(doc)
            if (result == Publisher.PublishResult.PAYLOAD_TOO_LARGE) {
                val lineOnly = SuperLyricDocumentBuilder.build(song, lines, durationMs, includeWords = false)
                if (lineOnly != null) {
                    result = transport.publish(lineOnly)
                }
            }
            if (result == Publisher.PublishResult.REJECTED_TRACK_MISMATCH) {
                delay(trackMismatchRetryDelayMs)
                if (!enabled || activeSongKey != song.key) return
                result = transport.publish(doc)
            }
            when (result) {
                Publisher.PublishResult.OK -> {
                    hasPublished = true
                    lastPublishedSongKey = song.key
                    lastPublishedSignature = sig
                    val available = transport.isAvailable()
                    val version = if (available) transport.serverApiVersion() else mutableStatus.value.serverApiVersion
                    mutableStatus.value = SuperLyricStatus(
                        state = SuperLyricPublishState.PUBLISHED,
                        available = available,
                        serverApiVersion = version,
                        lastResult = result,
                        lastTrackTitle = song.title,
                    )
                }
                Publisher.PublishResult.SERVICE_UNAVAILABLE -> {
                    mutableStatus.value = mutableStatus.value.copy(
                        state = SuperLyricPublishState.UNAVAILABLE,
                        available = false,
                        lastResult = result,
                    )
                }
                else -> {
                    mutableStatus.value = mutableStatus.value.copy(
                        state = SuperLyricPublishState.REJECTED,
                        lastResult = result,
                    )
                }
            }
        }
    }

    private suspend fun clearIfPublished() {
        publishMutex.withLock { clearLocked() }
    }

    private fun clearLocked() {
        if (hasPublished) {
            transport.clear()
        }
        hasPublished = false
        lastPublishedSongKey = null
        lastPublishedSignature = null
    }
}
