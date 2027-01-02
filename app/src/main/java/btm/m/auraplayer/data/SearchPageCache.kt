// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

internal data class SearchCacheKey(
    val query: String,
    val cloud: Boolean,
    val category: SearchCategory,
    val source: String,
    val settingsSignature: Int,
    val cloudGeneration: Int,
)

internal class SearchPageCache(private val maxEntries: Int = 40) {
    private data class Entry(
        val page: CloudPage<MusicSearchHit>,
        val songsRef: List<Song>?,
    )

    private val map = object : LinkedHashMap<SearchCacheKey, Entry>(maxEntries + 1, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<SearchCacheKey, Entry>?): Boolean =
            size > maxEntries
    }

    fun get(key: SearchCacheKey, currentSongs: List<Song>?): CloudPage<MusicSearchHit>? {
        val entry = map[key] ?: return null
        if (!key.cloud && entry.songsRef !== currentSongs) {
            map.remove(key)
            return null
        }
        return entry.page
    }

    fun put(key: SearchCacheKey, page: CloudPage<MusicSearchHit>, currentSongs: List<Song>?) {
        map[key] = Entry(page, if (key.cloud) null else currentSongs)
    }

    fun clear() = map.clear()
}
