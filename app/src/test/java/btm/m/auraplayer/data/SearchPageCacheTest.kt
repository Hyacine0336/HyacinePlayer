// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SearchPageCacheTest {
    private fun hit(id: Long, title: String, cloud: Boolean = false) = MusicSearchHit(
        id = id,
        kind = SearchCategory.SONG,
        title = title,
        subtitle = "Artist",
        cloud = cloud,
    )

    private fun song(id: Long, title: String) = Song(
        id = id,
        title = title,
        artist = "Artist",
        album = "Album",
        uri = "content://media/$id",
    )

    @Test
    fun returnsCachedLocalPageWhileSongsRefMatchesAndInvalidatesOnChange() {
        val cache = SearchPageCache(maxEntries = 10)
        val libraryV1 = listOf(song(1, "Alpha"))
        val libraryV2 = listOf(song(1, "Alpha"), song(2, "Beta"))
        val key = SearchCacheKey("alpha", cloud = false, SearchCategory.ALL, PROVIDER_KUGOU, 1, 0)
        val page = CloudPage(listOf(hit(1, "Alpha")), 1, false)

        assertNull(cache.get(key, libraryV1))
        cache.put(key, page, libraryV1)

        assertEquals(page, cache.get(key, libraryV1))
        assertNull(cache.get(key, libraryV2))
    }

    @Test
    fun returnsCachedCloudPageIgnoringLocalSongsRefAndInvalidatesOnGenerationOrSettings() {
        val cache = SearchPageCache(maxEntries = 10)
        val keyGen1 = SearchCacheKey("sky", cloud = true, SearchCategory.SONG, PROVIDER_KUGOU, 7, cloudGeneration = 1)
        val keyGen2 = keyGen1.copy(cloudGeneration = 2)
        val keyOtherSettings = keyGen1.copy(settingsSignature = 9)
        val page = CloudPage(listOf(hit(10, "Sky", cloud = true)), 30, true)

        cache.put(keyGen1, page, currentSongs = emptyList())

        assertEquals(page, cache.get(keyGen1, currentSongs = listOf(song(1, "Local"))))
        assertNull(cache.get(keyGen2, currentSongs = null))
        assertNull(cache.get(keyOtherSettings, currentSongs = null))
    }

    @Test
    fun evictsLeastRecentlyUsedEntriesPastMaxEntries() {
        val cache = SearchPageCache(maxEntries = 2)
        val k1 = SearchCacheKey("one", cloud = true, SearchCategory.ALL, PROVIDER_KUGOU, 0, 0)
        val k2 = SearchCacheKey("two", cloud = true, SearchCategory.ALL, PROVIDER_KUGOU, 0, 0)
        val k3 = SearchCacheKey("three", cloud = true, SearchCategory.ALL, PROVIDER_KUGOU, 0, 0)

        cache.put(k1, CloudPage(listOf(hit(1, "One", true)), 1, false), null)
        cache.put(k2, CloudPage(listOf(hit(2, "Two", true)), 1, false), null)
        // Touch k1 so k2 becomes least recently used.
        assertNotNull(cache.get(k1, null))

        cache.put(k3, CloudPage(listOf(hit(3, "Three", true)), 1, false), null)

        assertNotNull(cache.get(k1, null))
        assertNull(cache.get(k2, null))
        assertNotNull(cache.get(k3, null))
    }
}
