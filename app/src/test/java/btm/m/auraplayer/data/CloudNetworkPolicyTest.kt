package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudNetworkPolicyTest {

    @Test
    fun `resizeForTarget replaces size placeholders across target tiers`() {
        val raw = "https://imge.kugou.com/stdmusic/{size}/20240101/cover.jpg?v=1#top"
        assertEquals(
            "https://imge.kugou.com/stdmusic/240/20240101/cover.jpg?v=1#top",
            CloudImageUrl.resizeForTarget(raw, 240),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/400/20240101/cover.jpg?v=1#top",
            CloudImageUrl.resizeForTarget(raw, 480),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/400/20240101/cover.jpg?v=1#top",
            CloudImageUrl.resizeForTarget(raw, 0),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/1024/20240101/cover.jpg?v=1#top",
            CloudImageUrl.resizeForTarget(raw, 1600),
        )

        val encodedUpper = "https://imgessl.kugou.com/stdmusic/%7Bsize%7D/20240101/cover.jpg"
        assertEquals(
            "https://imgessl.kugou.com/stdmusic/240/20240101/cover.jpg",
            CloudImageUrl.resizeForTarget(encodedUpper, 240),
        )

        val encodedLower = "https://imgessl.kugou.com/stdmusic/%7bsize%7d/20240101/cover.jpg"
        assertEquals(
            "https://imgessl.kugou.com/stdmusic/1024/20240101/cover.jpg",
            CloudImageUrl.resizeForTarget(encodedLower, 1600),
        )
    }

    @Test
    fun `resizeForTarget handles stdmusic sizes and preserves player hd cover`() {
        val url400 = "https://imge.kugou.com/stdmusic/400/20240101/cover.jpg"
        assertEquals(
            "https://imge.kugou.com/stdmusic/240/20240101/cover.jpg",
            CloudImageUrl.resizeForTarget(url400, 240),
        )
        assertEquals(url400, CloudImageUrl.resizeForTarget(url400, 480))
        assertEquals(url400, CloudImageUrl.resizeForTarget(url400, 0))

        val url1024 = "https://imge.kugou.com/stdmusic/1024/20240101/cover.jpg"
        assertEquals(url1024, CloudImageUrl.resizeForTarget(url1024, 1600))
        assertEquals(
            "https://imge.kugou.com/stdmusic/400/20240101/cover.jpg",
            CloudImageUrl.resizeForTarget(url1024, 480),
        )
        assertEquals(
            "https://imge.kugou.com/stdmusic/240/20240101/cover.jpg",
            CloudImageUrl.resizeForTarget(url1024, 240),
        )
    }

    @Test
    fun `resizeForTarget downsizes known collection and softhead paths`() {
        val collectionUrl = "https://imge.kugou.com/soft/collection/400/20240101/list.jpg?t=2"
        assertEquals(
            "https://imge.kugou.com/soft/collection/240/20240101/list.jpg?t=2",
            CloudImageUrl.resizeForTarget(collectionUrl, 240),
        )

        val softheadUrl = "https://singerimg.kugou.com/uploadpic/softhead/400/20240101/artist.jpg"
        assertEquals(
            "https://singerimg.kugou.com/uploadpic/softhead/240/20240101/artist.jpg",
            CloudImageUrl.resizeForTarget(softheadUrl, 240),
        )
    }

    @Test
    fun `resizeForTarget leaves unknown segments local uris and non kugou hosts untouched`() {
        val unknownSegment = "https://imge.kugou.com/v2/album_cover/1234/abc.jpg"
        assertEquals(unknownSegment, CloudImageUrl.resizeForTarget(unknownSegment, 240))

        val localAura = "aura-art://local?uri=content%3A%2F%2Fmedia%2F1&v=1"
        assertEquals(localAura, CloudImageUrl.resizeForTarget(localAura, 240))

        val contentUri = "content://media/external/audio/albumart/12"
        assertEquals(contentUri, CloudImageUrl.resizeForTarget(contentUri, 240))

        val external = "https://example.com/stdmusic/400/cover.jpg"
        assertEquals(external, CloudImageUrl.resizeForTarget(external, 240))
    }

    @Test
    fun `headersForMediaUrl applies anti hotlink headers only for supported domains`() {
        assertEquals(
            "https://www.kugou.com/",
            CloudHttpClient.headersForMediaUrl("https://imge.kugou.com/stdmusic/400/a.jpg")["Referer"],
        )
        assertEquals(
            "https://www.kugou.com/",
            CloudHttpClient.headersForMediaUrl("https://kugou.net/a.jpg")["Referer"],
        )
        assertEquals(
            "https://www.kugou.com/",
            CloudHttpClient.headersForMediaUrl("https://sub.kugou.cn/a.jpg")["Referer"],
        )
        assertEquals(
            "https://www.kuwo.cn/",
            CloudHttpClient.headersForMediaUrl("https://img1.kuwo.cn/star/albumcover/a.jpg")["Referer"],
        )
        assertTrue(CloudHttpClient.headersForMediaUrl("https://evil-kugou.com/a.jpg").isEmpty())
        assertTrue(CloudHttpClient.headersForMediaUrl("https://example.com/a.jpg").isEmpty())
        assertTrue(CloudHttpClient.headersForMediaUrl("aura-art://local?uri=1").isEmpty())
    }
}
