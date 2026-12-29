package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSearchSettingsTest {
    @Test
    fun lyricSearchPreservesKugouAndLocalCategoriesAndPersistsOptOut() {
        val previous = AuraSettings.decodeSearchSettingsConfig("""{"defaultCategory":"lyrics"}""")
        assertTrue(previous.searchLyrics)
        assertTrue(SearchCategory.LYRICS in previous.categories(SearchContentScope.LOCAL, PROVIDER_KUGOU))
        assertTrue(SearchCategory.LYRICS in previous.categories(SearchContentScope.CLOUD, PROVIDER_KUGOU))

        val disabled = previous.copy(searchLyrics = false)
        val restored = AuraSettings.decodeSearchSettingsConfig(AuraSettings.encodeSearchSettingsConfig(disabled))
        assertEquals(disabled, restored)
        assertEquals(
            setOf(SearchCategory.ALL, SearchCategory.SONG, SearchCategory.ALBUM, SearchCategory.ARTIST),
            restored.categories(SearchContentScope.LOCAL, PROVIDER_KUGOU).toSet(),
        )
        assertEquals(
            restored.categories(SearchContentScope.LOCAL, PROVIDER_KUGOU),
            restored.categories(SearchContentScope.CLOUD, PROVIDER_KUGOU),
        )
    }

    @Test
    fun cloudSearchSourceAlwaysResolvesToKugou() {
        assertEquals(PROVIDER_KUGOU, AuraSettings.normalizeCloudSearchSource(null, "kugou"))
        assertEquals(PROVIDER_KUGOU, AuraSettings.normalizeCloudSearchSource("netease", "qq"))
        assertEquals(PROVIDER_KUGOU, AuraSettings.normalizeCloudSearchSource("unsupported", null))
    }
}
