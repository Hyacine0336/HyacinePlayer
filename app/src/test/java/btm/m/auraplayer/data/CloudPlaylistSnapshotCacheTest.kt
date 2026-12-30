package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CloudPlaylistSnapshotCacheTest {

    @Test
    fun `encode and decode snapshot preserves song fields and freshness`() {
        val nowMs = 1_000_000L
        val song = Song(
            id = 123L,
            title = "风吹麦浪",
            artist = "李健",
            album = "想念你",
            albumId = 20L,
            artistId = 10L,
            duration = 245_000L,
            uri = "kugou://track?hash=HASH123456&album_audio_id=998877",
            artwork = "https://imge.kugou.com/stdmusic/400/test.jpg",
            cloud = true,
            provider = PROVIDER_KUGOU,
            vip = true,
            albumRemoteId = "a1",
        )
        val encoded = CloudPlaylistSnapshotCache.encodeSnapshot(
            songs = listOf(song),
            total = 120,
            expectedCount = 120,
            savedAtMs = nowMs - 60_000L,
        )
        val fresh = CloudPlaylistSnapshotCache.decodeSnapshot(encoded, expectedCount = 120, nowMs = nowMs)
        assertNotNull(fresh)
        assertTrue(fresh!!.isFresh)
        assertEquals(120, fresh.total)
        assertEquals(1, fresh.songs.size)
        assertEquals(song.uri, fresh.songs[0].uri)
        assertEquals(song.vip, fresh.songs[0].vip)
        assertEquals(song.artwork, fresh.songs[0].artwork)
        assertEquals(song.duration, fresh.songs[0].duration)
        assertEquals(song.albumRemoteId, fresh.songs[0].albumRemoteId)

        val countMismatch = CloudPlaylistSnapshotCache.decodeSnapshot(encoded, expectedCount = 121, nowMs = nowMs)
        assertNotNull(countMismatch)
        assertFalse(countMismatch!!.isFresh)

        val stale = CloudPlaylistSnapshotCache.decodeSnapshot(
            encoded,
            expectedCount = 120,
            nowMs = nowMs + CloudMetadataCache.FRESH_MS + 1_000L,
        )
        assertNotNull(stale)
        assertFalse(stale!!.isFresh)
    }

    @Test
    fun `cache write read remove and clearAll work cleanly`() {
        val dir = Files.createTempDirectory("playlist-snapshot-test").toFile()
        try {
            val clock = 5_000_000L
            val meta = CloudMetadataCache(dir, now = { clock })
            val snapshotCache = CloudPlaylistSnapshotCache(meta, now = { clock })
            val song = Song(
                id = 1L,
                title = "Song A",
                artist = "Artist",
                album = "Album",
                uri = "kugou://track?hash=H1",
                cloud = true,
            )

            snapshotCache.write("p1", listOf(song), total = 1, expectedCount = 1)
            val loaded = snapshotCache.read("p1", expectedCount = 1)
            assertNotNull(loaded)
            assertTrue(loaded!!.isFresh)
            assertEquals("Song A", loaded.songs[0].title)

            snapshotCache.remove("p1")
            assertNull(snapshotCache.read("p1", expectedCount = 1))

            snapshotCache.write("p2", listOf(song), total = 1, expectedCount = 1)
            snapshotCache.clearAll()
            assertNull(snapshotCache.read("p2", expectedCount = 1))
        } finally {
            dir.deleteRecursively()
        }
    }
}
