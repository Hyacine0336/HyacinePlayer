// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import btm.m.auraplayer.data.PROVIDER_KUGOU
import btm.m.auraplayer.data.Song
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QueueSourcePolicyTest {
    private fun localSong(id: Long) = Song(
        id = id,
        title = "Local $id",
        artist = "Artist",
        album = "Album",
        duration = 180_000L,
        uri = "content://media/external/audio/media/$id",
        cloud = false,
        provider = "",
    )

    private fun kugouSong(id: Long) = Song(
        id = id,
        title = "Kugou $id",
        artist = "Artist",
        album = "Album",
        duration = 180_000L,
        uri = "kugou://$id",
        cloud = true,
        provider = PROVIDER_KUGOU,
    )

    private fun legacyEmptyProviderCloudSong(id: Long) = Song(
        id = id,
        title = "Legacy Cloud $id",
        artist = "Artist",
        album = "Album",
        duration = 180_000L,
        uri = "cloud://$id",
        cloud = true,
        provider = "",
    )

    @Test
    fun kugouOnlineFilterStrictlyExcludesLocalAndLegacyCloud() {
        val mixed = listOf(localSong(1), kugouSong(2), legacyEmptyProviderCloudSong(3), kugouSong(4))
        val filtered = filterKugouOnlineOnly(mixed)
        assertEquals(listOf(2L, 4L), filtered.map { it.id })
    }

    @Test
    fun sourceFilterIsolatesLocalTracks() {
        val mixed = listOf(localSong(1), kugouSong(2), localSong(3))
        assertEquals(listOf(1L, 3L), filterSongsForSource(mixed, PlaybackSource.LOCAL).map { it.id })
        assertEquals(listOf(2L), filterSongsForSource(mixed, PlaybackSource.ONLINE_KUGOU).map { it.id })
    }

    @Test
    fun optionBReplacesQueueOnlyOnCrossSourceEnqueue() {
        assertFalse(shouldReplaceQueueForSource(emptyList(), listOf(localSong(1))))
        assertFalse(shouldReplaceQueueForSource(listOf(localSong(1)), listOf(localSong(2))))
        assertFalse(shouldReplaceQueueForSource(listOf(kugouSong(1)), listOf(kugouSong(2))))

        assertTrue(shouldReplaceQueueForSource(listOf(kugouSong(1)), listOf(localSong(2))))
        assertTrue(shouldReplaceQueueForSource(listOf(localSong(1)), listOf(kugouSong(2))))
        assertTrue(shouldReplaceQueueForSource(listOf(kugouSong(1)), listOf(kugouSong(2), localSong(3))))
    }

    @Test
    fun historyFilterKeepsOnlyMatchingSource() {
        val history = listOf(localSong(1), kugouSong(2), localSong(3))
        assertEquals(listOf(1L, 3L), filterHistoryForSource(history, PlaybackSource.LOCAL).map { it.id })
        assertEquals(listOf(2L), filterHistoryForSource(history, PlaybackSource.ONLINE_KUGOU).map { it.id })
    }
}
