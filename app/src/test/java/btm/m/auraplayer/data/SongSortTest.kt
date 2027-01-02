package btm.m.auraplayer.data

import btm.m.auraplayer.lyrics.LyricsMatchSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SongSortTest {

    private fun song(
        id: Long,
        title: String,
        artist: String = "",
        album: String = "",
        year: Int = 0,
        duration: Long = 0L,
    ) = Song(
        id = id,
        title = title,
        artist = artist,
        album = album,
        uri = "content://test/$id",
        year = year,
        duration = duration,
    )

    @Test
    fun cloudPlaylistSortsExcludeLocalOnlyFields() {
        assertEquals(
            listOf(
                SongSort.DEFAULT,
                SongSort.TITLE_ASC,
                SongSort.TITLE_DESC,
                SongSort.ARTIST,
                SongSort.ALBUM,
                SongSort.DURATION,
            ),
            SongSort.CLOUD_PLAYLIST_SORTS,
        )
        assertEquals(SongSort.DEFAULT, SongSort.normalizeForCloud(SongSort.YEAR))
        assertEquals(SongSort.DEFAULT, SongSort.normalizeForCloud(SongSort.DATE_ADDED))
        assertEquals(SongSort.DEFAULT, SongSort.normalizeForCloud(SongSort.DATE_MODIFIED))
        assertEquals(SongSort.DEFAULT, SongSort.normalizeForCloud(SongSort.COMPOSER))
        assertEquals(SongSort.DEFAULT, SongSort.normalizeForCloud(SongSort.ALBUM_ARTIST))
        assertEquals(SongSort.ARTIST, SongSort.normalizeForCloud(SongSort.ARTIST))
    }

    @Test
    fun blankArtistAndZeroDurationSortLast() {
        val list = listOf(
            song(1, "No Artist", artist = "", duration = 0L),
            song(2, "B Song", artist = "Beta", duration = 120_000L),
            song(3, "A Song", artist = "Alpha", duration = 240_000L),
        )
        val byArtist = SongSort.ARTIST.apply(list)
        assertEquals(listOf(3L, 2L, 1L), byArtist.map { it.id })

        val byDuration = SongSort.DURATION.apply(list)
        assertEquals(listOf(3L, 2L, 1L), byDuration.map { it.id })
    }

    @Test
    fun lyricsMatchSourceOrderAndParsing() {
        assertEquals(
            listOf(
                LyricsMatchSource.AUTO,
                LyricsMatchSource.LOCAL,
                LyricsMatchSource.KUGOU,
                LyricsMatchSource.KUWO,
            ),
            LyricsMatchSource.entries,
        )
        assertEquals(LyricsMatchSource.LOCAL, LyricsMatchSource.fromPreference("local"))
        assertEquals(LyricsMatchSource.AUTO, LyricsMatchSource.fromPreference("lrclib"))
        assertEquals(LyricsMatchSource.AUTO, LyricsMatchSource.fromPreference("unknown"))
        assertTrue(LyricsMatchSource.entries.contains(LyricsMatchSource.LOCAL))
        assertFalse(LyricsMatchSource.entries.isEmpty())
    }
}
