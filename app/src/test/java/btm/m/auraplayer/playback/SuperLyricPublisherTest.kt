package btm.m.auraplayer.playback

import btm.m.auraplayer.data.Song
import btm.m.auraplayer.lyrics.LyricLine
import btm.m.auraplayer.lyrics.ResolvedLyrics
import btm.m.auraplayer.ui.FloatingLyricsPlaybackSnapshot
import com.hchen.superlyricapi.Publisher
import com.hchen.superlyricapi.model.Lyric
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SuperLyricPublisherTest {
    private class FakeTransport(
        var available: Boolean = true,
        var apiVersion: Int = 4,
        private val results: ArrayDeque<Publisher.PublishResult> = ArrayDeque(),
    ) : SuperLyricTransport {
        val published = mutableListOf<Lyric>()
        var clears = 0

        override fun isAvailable(): Boolean = available
        override fun serverApiVersion(): Int = apiVersion
        override fun publish(doc: Lyric): Publisher.PublishResult {
            published += doc
            return results.removeFirstOrNull() ?: Publisher.PublishResult.OK
        }
        override fun clear() { clears++ }
    }

    private fun sampleSong(key: String = "s1", title: String = "Song A") = Song(
        id = key.hashCode().toLong(),
        title = title,
        artist = "Artist",
        album = "Album",
        albumId = 1L,
        artistId = 2L,
        duration = 180_000L,
        uri = "aura://kugou/$key",
        artwork = "",
        cloud = true,
    )

    private fun realWordLine(): LyricLine = LyricLine(
        "你好世界",
        "Hello World",
        "Ni Hao Shi Jie",
        0,
        1000,
        false,
        intArrayOf(0, 500),
        intArrayOf(500, 1000),
        intArrayOf(2, 4),
        true,
    )

    private fun plainLineTimedLine(): LyricLine = LyricLine(
        "普通歌词",
        null,
        null,
        1000,
        3000,
        false,
        null,
        null,
        null,
    )

    private fun waitUntil(predicate: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 2000L
        while (!predicate() && System.currentTimeMillis() < deadline) {
            Thread.sleep(10L)
        }
    }

    @Test
    fun lineTimedLyricsOmitSynthesizedWords() {
        val plain = plainLineTimedLine()
        assertTrue(plain.hasWordTiming())
        assertTrue(!plain.hasRealWordTiming())

        val doc = SuperLyricDocumentBuilder.build(sampleSong(), listOf(plain))
        assertNotNull(doc)
        assertEquals(1, doc!!.lines.size)
        assertNull(doc.lines[0].words)
    }

    @Test
    fun wordTimedLyricsPreserveRealSyllableWordsAndMetadata() {
        val doc = SuperLyricDocumentBuilder.build(sampleSong(), listOf(realWordLine()))
        assertNotNull(doc)
        val line = doc!!.lines[0]
        assertEquals("你好世界", line.text)
        assertEquals("Hello World", line.translation)
        assertEquals("Ni Hao Shi Jie", line.phonetic)
        assertEquals(2, line.words?.size)
        assertEquals("你好", line.words!![0].text)
        assertEquals(0L, line.words!![0].start)
        assertEquals(500L, line.words!![0].end)
        assertEquals("世界", line.words!![1].text)
    }

    @Test
    fun blankTitleOrEmptyLyricsReturnNull() {
        assertNull(SuperLyricDocumentBuilder.build(sampleSong(title = "  "), listOf(realWordLine())))
        assertNull(SuperLyricDocumentBuilder.build(sampleSong(), emptyList()))
    }

    @Test
    fun deduplicatesIdenticalPublishesAndPublishesOnTrackChange() = runBlocking {
        val enabled = MutableStateFlow(true)
        var snapshot: FloatingLyricsPlaybackSnapshot? = FloatingLyricsPlaybackSnapshot(
            song = sampleSong("s1", "First"),
            positionMs = 0L,
            durationMs = 180_000L,
            isPlaying = true,
            playbackSpeed = 1f,
        )
        val transport = FakeTransport()
        val controller = SuperLyricPublisherController(
            enabledFlow = enabled,
            playbackSnapshotProvider = { snapshot },
            lyricsResolver = { flowOf(ResolvedLyrics(listOf(realWordLine()))) },
            transport = transport,
            dispatcher = Dispatchers.Default,
        )

        controller.notifyPlaybackChanged()
        waitUntil { transport.published.size == 1 }
        controller.notifyPlaybackChanged()
        Thread.sleep(60L)
        assertEquals(1, transport.published.size)

        snapshot = FloatingLyricsPlaybackSnapshot(
            song = sampleSong("s2", "Second"),
            positionMs = 0L,
            durationMs = 200_000L,
            isPlaying = true,
            playbackSpeed = 1f,
        )
        controller.notifyPlaybackChanged()
        waitUntil { transport.published.size == 2 }
        assertEquals("Second", transport.published[1].title)
    }

    @Test
    fun payloadTooLargeFallsBackToLineOnlyPublish() = runBlocking {
        val transport = FakeTransport(
            results = ArrayDeque(listOf(Publisher.PublishResult.PAYLOAD_TOO_LARGE, Publisher.PublishResult.OK)),
        )
        val controller = SuperLyricPublisherController(
            enabledFlow = MutableStateFlow(true),
            playbackSnapshotProvider = {
                FloatingLyricsPlaybackSnapshot(sampleSong("s1", "Big"), 0L, 180_000L, true, 1f)
            },
            lyricsResolver = { flowOf(ResolvedLyrics(listOf(realWordLine()))) },
            transport = transport,
            dispatcher = Dispatchers.Default,
        )

        controller.notifyPlaybackChanged()
        waitUntil { transport.published.size == 2 }
        assertNotNull(transport.published[0].lines[0].words)
        assertNull(transport.published[1].lines[0].words)
        assertEquals(SuperLyricPublishState.PUBLISHED, controller.status.value.state)
    }

    @Test
    fun trackMismatchRetriesOnceAndServiceDestroyClears() = runBlocking {
        val transport = FakeTransport(
            results = ArrayDeque(listOf(Publisher.PublishResult.REJECTED_TRACK_MISMATCH, Publisher.PublishResult.OK)),
        )
        val controller = SuperLyricPublisherController(
            enabledFlow = MutableStateFlow(true),
            playbackSnapshotProvider = {
                FloatingLyricsPlaybackSnapshot(sampleSong("s1", "Retry"), 0L, 180_000L, true, 1f)
            },
            lyricsResolver = { flowOf(ResolvedLyrics(listOf(realWordLine()))) },
            transport = transport,
            dispatcher = Dispatchers.Default,
            trackMismatchRetryDelayMs = 20L,
        )

        controller.notifyPlaybackChanged()
        waitUntil { transport.published.size == 2 && controller.status.value.state == SuperLyricPublishState.PUBLISHED }
        assertEquals(2, transport.published.size)

        controller.onServiceDestroyed()
        waitUntil { transport.clears == 1 }
        assertEquals(1, transport.clears)
    }

    @Test
    fun disablingClearsAndSuppressesFuturePublishes() = runBlocking {
        val enabled = MutableStateFlow(true)
        val transport = FakeTransport()
        val controller = SuperLyricPublisherController(
            enabledFlow = enabled,
            playbackSnapshotProvider = {
                FloatingLyricsPlaybackSnapshot(sampleSong("s1", "Toggle"), 0L, 180_000L, true, 1f)
            },
            lyricsResolver = { flowOf(ResolvedLyrics(listOf(realWordLine()))) },
            transport = transport,
            dispatcher = Dispatchers.Default,
        )

        controller.notifyPlaybackChanged()
        waitUntil { transport.published.size == 1 }

        enabled.value = false
        waitUntil { transport.clears == 1 && controller.status.value.state == SuperLyricPublishState.DISABLED }

        controller.notifyPlaybackChanged()
        Thread.sleep(60L)
        assertEquals(1, transport.published.size)
    }
}
