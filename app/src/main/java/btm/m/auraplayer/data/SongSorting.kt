package btm.m.auraplayer.data

import java.text.Collator
import java.util.Locale

enum class SongSort(val key: String) {
    DEFAULT("default"), TITLE_ASC("title_asc"), TITLE_DESC("title_desc"), ARTIST("artist"), ALBUM("album"),
    YEAR("year"), DATE_ADDED("date_added"), DATE_MODIFIED("date_modified"), COMPOSER("composer"), ALBUM_ARTIST("album_artist"), DURATION("duration");

    fun apply(songs: List<Song>): List<Song> {
        val collator = Collator.getInstance(Locale.CHINA).apply { strength = Collator.PRIMARY }
        fun compareTextBlankLast(a: String, b: String): Int {
            val ta = a.trim()
            val tb = b.trim()
            if (ta.isEmpty() && tb.isEmpty()) return 0
            if (ta.isEmpty()) return 1
            if (tb.isEmpty()) return -1
            return collator.compare(ta, tb)
        }
        fun compareLongZeroLastDesc(a: Long, b: Long): Int {
            if (a <= 0L && b <= 0L) return 0
            if (a <= 0L) return 1
            if (b <= 0L) return -1
            return b.compareTo(a)
        }
        val titles = Comparator<Song> { a, b -> compareTextBlankLast(a.title, b.title) }
        val order = when (this) {
            DEFAULT, TITLE_ASC -> titles
            TITLE_DESC -> Comparator { a, b ->
                val ta = a.title.trim()
                val tb = b.title.trim()
                when {
                    ta.isEmpty() && tb.isEmpty() -> 0
                    ta.isEmpty() -> 1
                    tb.isEmpty() -> -1
                    else -> collator.compare(tb, ta)
                }
            }
            ARTIST -> Comparator { a, b -> compareTextBlankLast(a.artist, b.artist) }
            ALBUM -> Comparator { a, b -> compareTextBlankLast(a.album, b.album) }
            COMPOSER -> Comparator { a, b -> compareTextBlankLast(a.composer, b.composer) }
            ALBUM_ARTIST -> Comparator { a, b -> compareTextBlankLast(a.albumArtist, b.albumArtist) }
            YEAR -> Comparator { a, b -> compareLongZeroLastDesc(a.year.toLong(), b.year.toLong()) }
            DATE_ADDED -> Comparator { a, b -> compareLongZeroLastDesc(a.added, b.added) }
            DATE_MODIFIED -> Comparator { a, b -> compareLongZeroLastDesc(a.modified, b.modified) }
            DURATION -> Comparator { a, b -> compareLongZeroLastDesc(a.duration, b.duration) }
        }
        return songs.sortedWith(order.then(titles).thenBy { it.key })
    }
    private fun isBlankOrZero(song: Song): Boolean = when (this) {
        DEFAULT, TITLE_ASC, TITLE_DESC -> song.title.trim().isEmpty()
        ARTIST -> song.artist.trim().isEmpty()
        ALBUM -> song.album.trim().isEmpty()
        COMPOSER -> song.composer.trim().isEmpty()
        ALBUM_ARTIST -> song.albumArtist.trim().isEmpty()
        YEAR -> song.year <= 0
        DATE_ADDED -> song.added <= 0L
        DATE_MODIFIED -> song.modified <= 0L
        DURATION -> song.duration <= 0L
    }

    fun applyToPlaylist(songs: List<Song>, reversed: Boolean = false): List<Song> {
        if (this == DEFAULT) return if (reversed) songs.reversed() else songs
        val sorted = apply(songs)
        if (!reversed) return sorted
        val (trailing, valid) = sorted.partition { isBlankOrZero(it) }
        return valid.reversed() + trailing
    }

    companion object {
        val CLOUD_PLAYLIST_SORTS: List<SongSort> = listOf(
            DEFAULT, TITLE_ASC, TITLE_DESC, ARTIST, ALBUM, DURATION,
        )

        fun normalizeForCloud(sort: SongSort): SongSort =
            if (sort in CLOUD_PLAYLIST_SORTS) sort else DEFAULT

        fun fromKey(key: String) = entries.firstOrNull { it.key == key } ?: DEFAULT
    }
}
