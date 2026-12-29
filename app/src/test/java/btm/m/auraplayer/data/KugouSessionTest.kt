package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.GeneralSecurityException
import java.util.Base64

class KugouSessionTest {
    private class InMemoryStore(var failCommit: Boolean = false) : SessionKeyValueStore {
        val map = mutableMapOf<String, String>()
        override fun getString(key: String): String? = map[key]
        override fun putStringCommit(key: String, value: String): Boolean {
            if (failCommit) return false
            map[key] = value
            return true
        }
        override fun removeCommit(key: String): Boolean {
            map.remove(key)
            return true
        }
    }

    private class FakeCipher(var throwSecurityError: Boolean = false) : SessionCipher {
        private var counter = 0
        override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
            if (throwSecurityError) throw GeneralSecurityException("keystore locked")
            val iv = byteArrayOf((++counter).toByte(), 2, 3, 4)
            return iv to plaintext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }

        override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
            if (throwSecurityError) throw GeneralSecurityException("keystore locked")
            return ciphertext.map { (it.toInt() xor 0x5A).toByte() }.toByteArray()
        }
    }

    @Test
    fun roundTripPreservesCookieWithEqualsAndLargeUserId() {
        val store = InMemoryStore()
        val cipher = FakeCipher()
        val session = SecureSession(store, cipher)
        val cookie = "token=abc==def; userid=987654321012; dfid=df-123"
        val saved = session.saveKugouSession(
            KugouStoredSession(cookie = cookie, userId = 987654321012L, nickname = "Tester", avatar = "https://img"),
        )
        assertTrue(saved)

        val loaded = session.loadKugouSession()
        assertTrue(loaded is KugouSessionLoadResult.Loaded)
        val value = (loaded as KugouSessionLoadResult.Loaded).session
        assertEquals(cookie, value.cookie)
        assertEquals(987654321012L, value.userId)
        assertEquals("Tester", value.nickname)
    }

    @Test
    fun distinguishesEmptyCorruptedAndKeyUnavailable() {
        val store = InMemoryStore()
        val cipher = FakeCipher()
        val session = SecureSession(store, cipher)
        assertTrue(session.loadKugouSession() is KugouSessionLoadResult.Empty)

        store.map["kugou.session.v1"] = "bad-format"
        assertTrue(session.loadKugouSession() is KugouSessionLoadResult.Corrupted)

        assertTrue(session.saveKugouSession(KugouStoredSession(cookie = "token=xyz; userid=42")))
        cipher.throwSecurityError = true
        assertTrue(session.loadKugouSession() is KugouSessionLoadResult.KeyUnavailable)
    }

    @Test
    fun rejectsControlCharsAndFailedCommit() {
        val store = InMemoryStore(failCommit = true)
        val session = SecureSession(store, FakeCipher())
        assertFalse(session.saveKugouSession(KugouStoredSession(cookie = "token=a\nb; userid=1")))
        assertFalse(session.saveKugouSession(KugouStoredSession(cookie = "token=valid; userid=1")))
        assertTrue(store.map.isEmpty())
    }

    @Test
    fun clearRemovesStoredEntry() {
        val store = InMemoryStore()
        val session = SecureSession(store, FakeCipher())
        assertTrue(session.saveKugouSession(KugouStoredSession(cookie = "token=valid; userid=10")))
        assertTrue(session.clearKugouSession())
        assertTrue(session.loadKugouSession() is KugouSessionLoadResult.Empty)
    }
}
