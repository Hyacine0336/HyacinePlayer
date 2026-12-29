package btm.m.auraplayer.data

import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 未同步到酷狗「我喜欢」的本地操作队列，按账号 scope 分区隔离。
 *
 * 语义：本地先落地、后台同步，网络抖动/接口失败不回滚；
 * 失败的操作落到当前账号对应的分区键下，仅在同账号认证通过并刷新喜欢列表后重试。
 */
data class PendingKugouLike(
    val hash: String,
    val liked: Boolean,
    val song: Song?,
)

object KugouSyncQueue {
    private const val LEGACY_KEY = "kugouPendingLikes"
    private const val KEY_PREFIX = "kugouPendingLikes_"

    private fun keyFor(accountScope: String): String? {
        val scope = accountScope.trim()
        if (scope.isEmpty() || scope == "guest") return null
        return "$KEY_PREFIX$scope"
    }

    fun pending(prefs: SharedPreferences, accountScope: String): List<PendingKugouLike> {
        val key = keyFor(accountScope) ?: return emptyList()
        val raw = prefs.getString(key, "").orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val hash = o.optString("hash")
                    if (hash.isBlank()) continue
                    val song = o.optJSONObject("song")?.let(::songFromJson)
                    add(PendingKugouLike(hash, o.optBoolean("liked"), song))
                }
            }
        }.getOrDefault(emptyList())
    }

    /** 同一 hash 只保留最新意图；song 快照缺省时沿用队列里已有的快照。 */
    fun enqueue(prefs: SharedPreferences, accountScope: String, hash: String, liked: Boolean, song: Song?) {
        val key = keyFor(accountScope) ?: return
        if (hash.isBlank()) return
        val current = pending(prefs, accountScope).toMutableList()
        val existing = current.firstOrNull { it.hash == hash }
        val snapshot = song ?: existing?.song
        current.removeAll { it.hash == hash }
        current.add(PendingKugouLike(hash, liked, snapshot))
        persist(prefs, key, current)
    }

    fun markSynced(prefs: SharedPreferences, accountScope: String, hash: String) {
        val key = keyFor(accountScope) ?: return
        val current = pending(prefs, accountScope).filterNot { it.hash == hash }
        persist(prefs, key, current)
    }

    fun clearAccount(prefs: SharedPreferences, accountScope: String) {
        val key = keyFor(accountScope) ?: return
        prefs.edit().remove(key).apply()
    }

    /** 清理旧版未分区的全局队列，绝不自动重放到任何账号。 */
    fun purgeLegacyUnscoped(prefs: SharedPreferences) {
        if (prefs.contains(LEGACY_KEY)) {
            prefs.edit().remove(LEGACY_KEY).apply()
        }
    }

    private fun persist(prefs: SharedPreferences, key: String, items: List<PendingKugouLike>) {
        if (items.isEmpty()) {
            prefs.edit().remove(key).apply()
            return
        }
        val arr = JSONArray()
        items.forEach { op ->
            arr.put(
                JSONObject().apply {
                    put("hash", op.hash)
                    put("liked", op.liked)
                    op.song?.let { put("song", songToJson(it)) }
                },
            )
        }
        prefs.edit().putString(key, arr.toString()).apply()
    }

    private fun songToJson(song: Song) = JSONObject().apply {
        put("id", song.id)
        put("title", song.title)
        put("artist", song.artist)
        put("album", song.album)
        put("albumId", song.albumId)
        put("artistId", song.artistId)
        put("duration", song.duration)
        put("uri", song.uri)
        put("artwork", song.artwork)
        put("cloud", song.cloud)
        put("provider", song.provider)
        put("albumRemoteId", song.albumRemoteId)
    }

    private fun songFromJson(o: JSONObject) = Song(
        id = o.optLong("id"),
        title = o.optString("title"),
        artist = o.optString("artist"),
        album = o.optString("album"),
        albumId = o.optLong("albumId"),
        artistId = o.optLong("artistId"),
        duration = o.optLong("duration"),
        uri = o.optString("uri"),
        artwork = o.optString("artwork"),
        cloud = o.optBoolean("cloud", true),
        provider = o.optString("provider", PROVIDER_KUGOU),
        albumRemoteId = o.optString("albumRemoteId"),
    )
}
