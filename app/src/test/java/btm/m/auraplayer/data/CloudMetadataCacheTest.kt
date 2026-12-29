package btm.m.auraplayer.data

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.InetAddress

class CloudMetadataCacheTest {
    @get:Rule val temp = TemporaryFolder(File("build/tmp/cloud-cache-tests").apply { mkdirs() })

    @Test fun persistsAcrossInstancesExpiresAndRejectsCorruptEntries() {
        var now = 1000L
        val directory = temp.newFolder()
        val cache = CloudMetadataCache(directory, { now })
        cache.write("one", JSONObject().put("name", "歌单"))
        assertEquals("歌单", CloudMetadataCache(directory, { now }).read("one")!!.getString("name"))
        now += CloudMetadataCache.FRESH_MS + 1
        assertNull(cache.read("one"))
        assertNotNull(cache.read("one", stale = true))
        File(directory, CloudMetadataCache.digest("one") + ".json").writeText("broken")
        assertNull(cache.read("one", stale = true))
    }

    @Test fun boundedCacheEvictsAndSelectiveInvalidationKeepsOtherPlaylists() {
        val directory = temp.newFolder()
        val cache = CloudMetadataCache(directory, maxBytes = 1500)
        repeat(20) { cache.write("p/$it", JSONObject().put("text", "x".repeat(180))) }
        assertTrue(directory.listFiles()!!.sumOf { it.length() } <= 1500)
        cache.write("a/page/0", JSONObject().put("id", 1))
        cache.write("b/page/0", JSONObject().put("id", 2))
        cache.removePrefix("a/")
        assertNull(cache.read("a/page/0"))
        assertNotNull(cache.read("b/page/0"))
        cache.clear()
        assertEquals(0, directory.listFiles()!!.size)
    }
}
