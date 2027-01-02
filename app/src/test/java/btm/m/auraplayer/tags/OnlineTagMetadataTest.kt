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
    fun parseKuwoOpenApiResultsParsesValidAndIgnoresHtml() {
        val json = """
            {
              "data": {
                "list": [
                  {
                    "rid": 123456,
                    "name": "Blue &amp; White",
                    "artist": "Artist A",
                    "album": "Album X",
                    "albumid": 789,
                    "releaseDate": "2024-05-20 00:00:00",
                    "duration": 215,
                    "albumpic": "http://img1.kuwo.cn/star/albumcover/120/12/34/56.jpg"
                  }
                ]
              }
            }
        """.trimIndent()

        val parsed = OnlineTagMetadataClient.parseKuwoOpenApiResults(json)
        assertEquals(1, parsed.size)
        val item = parsed.single()
        assertEquals(OnlineMetadataSource.KUWO, item.source)
        assertEquals("123456", item.id)
        assertEquals("Blue & White", item.title)
        assertEquals("2024-05-20", item.releaseDate)
        assertEquals("2024", item.year)
        assertEquals(215_000L, item.durationMs)
        assertEquals("https://img1.kuwo.cn/star/albumcover/500/12/34/56.jpg", item.highResCoverUrl)

        assertTrue(OnlineTagMetadataClient.parseKuwoOpenApiResults("<html>WAF blocked</html>").isEmpty())
    }

    @Test
    fun parseKuwoLegacyResultsDecodesEntitiesAndBuildsCoverUrls() {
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

        val parsed = OnlineTagMetadataClient.parseKuwoLegacyResults(json)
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
    }
}
