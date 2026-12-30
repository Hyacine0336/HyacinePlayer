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

            // Verify KEY_PREFIX is v2 and clearAll also purges legacy v1 snapshots
            assertTrue(CloudPlaylistSnapshotCache.KEY_PREFIX.contains(":v2:"))
            val legacyKey = "kugou:playlist_snapshot:v1:legacy"
            meta.write(legacyKey, CloudPlaylistSnapshotCache.encodeSnapshot(listOf(song), 1, 1, clock))
            assertNotNull(meta.read(legacyKey, stale = true))
            snapshotCache.clearAll()
            assertNull(meta.read(legacyKey, stale = true))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `mergePlaylistPageOrder keeps normal playlists in strict ascending page order with dedup`() {
        fun s(i: Int) = Song(id = i.toLong(), title = "Song $i", artist = "A", album = "B", uri = "kugou://track?hash=H$i", cloud = true)
        val p1 = (1..200).map(::s)
        val p2 = listOf(s(200)) + (201..400).map(::s) // duplicate 200 across boundary
        val p3 = (401..500).map(::s)

        val (raw1, disp1) = mergePlaylistPageOrder(emptyList(), p1, reverseOrder = false)
        val (raw2, disp2) = mergePlaylistPageOrder(raw1, p2, reverseOrder = false)
        val (raw3, disp3) = mergePlaylistPageOrder(raw2, p3, reverseOrder = false)

        assertEquals(200, disp1.size)
        assertEquals(400, disp2.size)
        assertEquals(500, disp3.size)
        assertEquals(raw3, disp3)
        assertEquals((1..500).map { "Song $it" }, disp3.map { it.title })
    }

    @Test
    fun `mergePlaylistPageOrder keeps liked playlist globally newest-first across multiple pages`() {
        fun s(i: Int) = Song(id = i.toLong(), title = "Song $i", artist = "A", album = "B", uri = "kugou://track?hash=H$i", cloud = true)
        val p1 = (1..200).map(::s)
        val p2 = (201..400).map(::s)
        val p3 = (401..500).map(::s)

        val (raw1, disp1) = mergePlaylistPageOrder(emptyList(), p1, reverseOrder = true)
        val (raw2, disp2) = mergePlaylistPageOrder(raw1, p2, reverseOrder = true)
        val (raw3, disp3) = mergePlaylistPageOrder(raw2, p3, reverseOrder = true)

        assertEquals("Song 200", disp1.first().title)
        assertEquals("Song 400", disp2.first().title)
        assertEquals(500, disp3.size)
        // Must be strictly monotonic [500, 499, ..., 401, 400, ..., 1], never [200..1, 400..201]
        assertEquals("Song 500", disp3[0].title)
        assertEquals("Song 401", disp3[99].title)
        assertEquals("Song 400", disp3[100].title)
        assertEquals("Song 201", disp3[299].title)
        assertEquals("Song 200", disp3[300].title)
        assertEquals("Song 1", disp3.last().title)
    }
}
