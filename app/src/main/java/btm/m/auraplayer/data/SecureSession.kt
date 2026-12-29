package btm.m.auraplayer.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class KugouStoredSession(
    val cookie: String,
    val userId: Long = 0L,
    val nickname: String = "",
    val avatar: String = "",
    val savedAtMs: Long = 0L,
    val version: Int = SecureSession.CURRENT_VERSION,
)

sealed class KugouSessionLoadResult {
    data object Empty : KugouSessionLoadResult()
    data class Loaded(val session: KugouStoredSession) : KugouSessionLoadResult()
    data class Corrupted(val reason: String) : KugouSessionLoadResult()
    data class KeyUnavailable(val reason: String) : KugouSessionLoadResult()
}

internal interface SessionCipher {
    fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray>
    fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray
}

internal interface SessionKeyValueStore {
    fun getString(key: String): String?
    fun putStringCommit(key: String, value: String): Boolean
    fun removeCommit(key: String): Boolean
}

internal fun parseKugouCookieParts(cookie: String): Map<String, String> {
    if (cookie.isBlank() || cookie.any { it == '\r' || it == '\n' || it == '\u0000' }) return emptyMap()
    val out = LinkedHashMap<String, String>()
    for (part in cookie.split(';')) {
        val trimmed = part.trim()
        val eq = trimmed.indexOf('=')
        if (eq <= 0) continue
        val key = trimmed.substring(0, eq).trim()
        val value = trimmed.substring(eq + 1).trim()
        if (key.isNotEmpty() && !key.any { it.isWhitespace() }) {
            out[key] = value
        }
    }
    return out
}

internal fun isValidKugouCookie(cookie: String): Boolean {
    val parts = parseKugouCookieParts(cookie)
    val token = parts["token"].orEmpty()
    val userId = parts["userid"]?.toLongOrNull() ?: 0L
    return token.isNotBlank() && userId > 0L
}

private class SharedPrefsSessionStore(context: Context) : SessionKeyValueStore {
    private val prefs = context.applicationContext.getSharedPreferences("aura.session", Context.MODE_PRIVATE)
    override fun getString(key: String): String? = prefs.getString(key, null)
    override fun putStringCommit(key: String, value: String): Boolean = prefs.edit().putString(key, value).commit()
    override fun removeCommit(key: String): Boolean = prefs.edit().remove(key).commit()
}

private class AndroidKeyStoreAesGcmCipher(
    private val alias: String = "hyacine.kugou.session.v1",
) : SessionCipher {
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(alias, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder(
                    alias,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build(),
            )
        }.generateKey()
    }

    override fun encrypt(plaintext: ByteArray): Pair<ByteArray, ByteArray> {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        return cipher.iv to cipher.doFinal(plaintext)
    }

    override fun decrypt(iv: ByteArray, ciphertext: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
        }
        return cipher.doFinal(ciphertext)
    }
}

/**
 * HyacinePlayer 酷狗会话加密存储。
 * 使用 AndroidKeyStore AES-GCM 密钥加密，每次写入使用新 IV 并执行 commit + 解密回读校验。
 */
class SecureSession internal constructor(
    private val store: SessionKeyValueStore,
    private val cipher: SessionCipher,
) {
    constructor(context: Context) : this(
        store = SharedPrefsSessionStore(context),
        cipher = AndroidKeyStoreAesGcmCipher(),
    )

    companion object {
        const val CURRENT_VERSION = 1
        private const val KUGOU_KEY = "kugou.session.v1"
        private const val LEGACY_KEY = "cookie"
    }

    fun loadKugouSession(): KugouSessionLoadResult {
        val payload = store.getString(KUGOU_KEY)?.takeIf { it.isNotBlank() } ?: return KugouSessionLoadResult.Empty
        val parts = payload.split(':')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
            return KugouSessionLoadResult.Corrupted("invalid envelope")
        }
        val iv: ByteArray
        val ciphertext: ByteArray
        try {
            iv = decodeBase64(parts[0])
            ciphertext = decodeBase64(parts[1])
        } catch (_: IllegalArgumentException) {
            return KugouSessionLoadResult.Corrupted("invalid base64")
        }
        val plaintext = try {
            cipher.decrypt(iv, ciphertext)
        } catch (e: GeneralSecurityException) {
            return KugouSessionLoadResult.KeyUnavailable(e.javaClass.simpleName)
        } catch (_: RuntimeException) {
            return KugouSessionLoadResult.Corrupted("decrypt failure")
        }
        val json = try {
            JSONObject(String(plaintext, Charsets.UTF_8))
        } catch (_: Exception) {
            return KugouSessionLoadResult.Corrupted("invalid json")
        }
        val cookie = json.optString("cookie").trim()
        if (!isValidKugouCookie(cookie)) {
            return KugouSessionLoadResult.Corrupted("invalid cookie payload")
        }
        val parsedUserId = parseKugouCookieParts(cookie)["userid"]?.toLongOrNull() ?: 0L
        val userId = json.optLong("userId", 0L).takeIf { it > 0L } ?: parsedUserId
        return KugouSessionLoadResult.Loaded(
            KugouStoredSession(
                cookie = cookie,
                userId = userId,
                nickname = json.optString("nickname"),
                avatar = json.optString("avatar"),
                savedAtMs = json.optLong("savedAt", 0L),
                version = json.optInt("v", CURRENT_VERSION),
            ),
        )
    }

    fun saveKugouSession(session: KugouStoredSession): Boolean {
        val cleanCookie = session.cookie.trim()
        if (!isValidKugouCookie(cleanCookie)) return false
        val parsedUserId = parseKugouCookieParts(cleanCookie)["userid"]?.toLongOrNull() ?: 0L
        val userId = session.userId.takeIf { it > 0L } ?: parsedUserId
        val json = JSONObject().apply {
            put("v", CURRENT_VERSION)
            put("cookie", cleanCookie)
            put("userId", userId)
            put("nickname", session.nickname)
            put("avatar", session.avatar)
            put("savedAt", if (session.savedAtMs > 0L) session.savedAtMs else System.currentTimeMillis())
        }
        return try {
            val (iv, encrypted) = cipher.encrypt(json.toString().toByteArray(Charsets.UTF_8))
            val encoded = "${encodeBase64(iv)}:${encodeBase64(encrypted)}"
            if (!store.putStringCommit(KUGOU_KEY, encoded)) return false
            val verify = loadKugouSession()
            verify is KugouSessionLoadResult.Loaded && verify.session.cookie == cleanCookie
        } catch (_: Exception) {
            false
        }
    }

    private fun encodeBase64(bytes: ByteArray): String =
        java.util.Base64.getEncoder().encodeToString(bytes)

    private fun decodeBase64(value: String): ByteArray =
        java.util.Base64.getDecoder().decode(value)

    fun clearKugouSession(): Boolean {
        val a = store.removeCommit(KUGOU_KEY)
        val b = store.removeCommit(LEGACY_KEY)
        return a && b
    }
}
