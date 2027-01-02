package btm.m.auraplayer.tags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineTagMetadataTest {

    @Test
    fun onlineMetadataSourcesOnlyIncludeEnglishThree() {
        assertEquals(
            listOf(
                OnlineMetadataSource.APPLE_MUSIC,
                OnlineMetadataSource.KUGOU,
                OnlineMetadataSource.KUWO,
            ),
            OnlineMetadataSource.entries,
        )
        assertEquals("Apple Music", OnlineMetadataSource.APPLE_MUSIC.fallbackLabel)
        assertEquals("KuGou Music", OnlineMetadataSource.KUGOU.fallbackLabel)
        assertEquals("KuWo Music", OnlineMetadataSource.KUWO.fallbackLabel)
    }

    @Test
    fun parseKuwoSearchResultsDecodesEntitiesAndBuildsCoverUrls() {
        val json = """
            {
              "abslist": [
                {
                  "MUSICRID": "MUSIC_654321",
                  "SONGNAME": "Don&apos;t Stop",
                  "ARTIST": "Band &amp; Co",
                  "ALBUM": "&quot;Live&quot;",
                  "ALBUMID": "42",
                  "DURATION": "180",
                  "RELEASEDATE": "2023-11-01",
                  "web_albumpic_short": "120/aa/bb/cc.jpg"
                },
                {
                  "MUSICRID": "",
                  "SONGNAME": "Invalid"
                }
              ]
            }
        """.trimIndent()

        val parsed = OnlineTagMetadataClient.parseKuwoSearchResults(json)
        assertEquals(1, parsed.size)
        val item = parsed.single()
        assertEquals("654321", item.id)
        assertEquals("Don't Stop", item.title)
        assertEquals("Band & Co", item.artist)
        assertEquals("\"Live\"", item.album)
        assertEquals("2023-11-01", item.releaseDate)
        assertEquals("2023", item.year)
        assertEquals(180_000L, item.durationMs)
        assertEquals("https://img1.kuwo.cn/star/albumcover/240/aa/bb/cc.jpg", item.coverUrl)
        assertEquals("https://img1.kuwo.cn/star/albumcover/500/aa/bb/cc.jpg", item.highResCoverUrl)
        assertTrue(OnlineTagMetadataClient.parseKuwoSearchResults("<html>WAF blocked</html>").isEmpty())
    }

    @Test
    fun mergeKuwoAlbumInfoAndBuildCoverUrlsRewriteTlsFailingHosts() {
        val base = OnlineTagCandidate(
            source = OnlineMetadataSource.KUWO,
            id = "228908",
            title = "晴天",
            artist = "周杰伦",
            album = "叶惠美",
            extraId = "1293",
        )
        val albumJson = """
            {
              "pub": "2003-07-31",
              "artist": "周杰伦",
              "img": "http://img4.sycdn.kuwo.cn/star/albumcover/240/s3s94/93/211513640.jpg",
              "musiclist": [
                {"id": "238210", "name": "以父之名"},
                {"id": "79476", "name": "懦夫"},
                {"id": "228908", "name": "晴天"}
              ]
            }
        """.trimIndent()

        val enriched = OnlineTagMetadataClient.mergeKuwoAlbumInfo(base, albumJson)
        assertEquals("2003-07-31", enriched.releaseDate)
        assertEquals("2003", enriched.year)
        assertEquals("周杰伦", enriched.albumArtist)
        assertEquals("3", enriched.trackNumber)
        assertEquals("https://img1.kuwo.cn/star/albumcover/500/s3s94/93/211513640.jpg", enriched.highResCoverUrl)

        val (thumb, highRes) = OnlineTagMetadataClient.buildKuwoCoverUrls(
            "http://img1.kwcdn.kuwo.cn/star/albumcover/120/aa/bb/cc.jpg",
        )
        assertEquals("https://img1.kuwo.cn/star/albumcover/240/aa/bb/cc.jpg", thumb)
        assertEquals("https://img1.kuwo.cn/star/albumcover/500/aa/bb/cc.jpg", highRes)
    }
}
