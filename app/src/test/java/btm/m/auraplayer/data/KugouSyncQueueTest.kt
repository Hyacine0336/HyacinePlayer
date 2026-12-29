package btm.m.auraplayer.data

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

class KugouSyncQueueTest {
    private fun fakePrefs(): Pair<SharedPreferences, MutableMap<String, Any?>> {
        val data = mutableMapOf<String, Any?>()
        val editor = Proxy.newProxyInstance(
            SharedPreferences.Editor::class.java.classLoader,
            arrayOf(SharedPreferences.Editor::class.java),
        ) { proxy, method, args ->
            when (method.name) {
                "putString" -> { data[args[0] as String] = args[1]; proxy }
                "remove" -> { data.remove(args[0] as String); proxy }
                "clear" -> { data.clear(); proxy }
                "apply" -> Unit
                "commit" -> true
                else -> proxy
            }
        } as SharedPreferences.Editor

        val prefs = Proxy.newProxyInstance(
            SharedPreferences::class.java.classLoader,
            arrayOf(SharedPreferences::class.java),
        ) { _, method, args ->
            when (method.name) {
                "getString" -> (data[args[0] as String] as? String) ?: (args.getOrNull(1) as? String)
                "contains" -> data.containsKey(args[0] as String)
                "edit" -> editor
                else -> null
            }
        } as SharedPreferences
        return prefs to data
    }

    private fun sampleSong(hash: String) = Song(
        id = 1L,
        title = "Track $hash",
        artist = "Artist",
        album = "Album",
        albumId = 2L,
        artistId = 3L,
        duration = 180_000L,
        uri = "aura://kugou/$hash",
        artwork = "",
        cloud = true,
        provider = PROVIDER_KUGOU,
    )

    @Test
    fun queuesAreIsolatedPerAccount() {
        val (prefs, _) = fakePrefs()
        KugouSyncQueue.enqueue(prefs, "k1001", "HASH_A", true, sampleSong("HASH_A"))
        assertEquals(1, KugouSyncQueue.pending(prefs, "k1001").size)
        assertTrue(KugouSyncQueue.pending(prefs, "k2002").isEmpty())

        KugouSyncQueue.clearAccount(prefs, "k1001")
        assertTrue(KugouSyncQueue.pending(prefs, "k1001").isEmpty())
    }

    @Test
    fun enqueueDeduplicatesAndPreservesSnapshot() {
        val (prefs, _) = fakePrefs()
        val song = sampleSong("HASH_1")
        KugouSyncQueue.enqueue(prefs, "k1001", "HASH_1", true, song)
        KugouSyncQueue.enqueue(prefs, "k1001", "HASH_1", false, null)

        val pending = KugouSyncQueue.pending(prefs, "k1001")
        assertEquals(1, pending.size)
        assertFalse(pending.first().liked)
        assertEquals("Track HASH_1", pending.first().song?.title)
    }

    @Test
    fun ignoresGuestScopeAndPurgesLegacyUnscopedKey() {
        val (prefs, data) = fakePrefs()
        data["kugouPendingLikes"] = """[{"hash":"OLD","liked":true}]"""
        KugouSyncQueue.enqueue(prefs, "guest", "HASH_G", true, sampleSong("HASH_G"))
        KugouSyncQueue.enqueue(prefs, "", "HASH_E", true, sampleSong("HASH_E"))
        assertTrue(KugouSyncQueue.pending(prefs, "guest").isEmpty())
        assertTrue(KugouSyncQueue.pending(prefs, "k1001").isEmpty())

        KugouSyncQueue.purgeLegacyUnscoped(prefs)
        assertFalse(data.containsKey("kugouPendingLikes"))
    }
}
