package btm.m.auraplayer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

internal data class PlaylistSnapshot(
    val songs: List<Song>,
    val total: Int,
    val expectedCount: Int,
    val savedAtMs: Long,
    val isFresh: Boolean,
)

/**
 * Lightweight SWR disk snapshot cache for cloud playlist tracks.
 * Reuses [CloudMetadataCache] under [KEY_PREFIX]; never stores cookies or expiring audio URLs.
 */
internal class CloudPlaylistSnapshotCache(
    private val cache: CloudMetadataCache,
    private val now: () -> Long = System::currentTimeMillis,
) {
    constructor(
        context: Context,
        now: () -> Long = System::currentTimeMillis,
    ) : this(
        cache = CloudMetadataCache(File(context.cacheDir, "cloud-metadata"), now = now),
        now = now,
    )

    companion object {
        const val KEY_PREFIX = "kugou:playlist_snapshot:v2:"
        private const val LEGACY_KEY_PREFIX = "kugou:playlist_snapshot:"
        const val MAX_SNAPSHOT_SONGS = 2000

        internal fun encodeSnapshot(
            songs: List<Song>,
            total: Int,
            expectedCount: Int,
            savedAtMs: Long,
        ): JSONObject {
            val array = JSONArray()
            songs.take(MAX_SNAPSHOT_SONGS).forEach { song ->
                array.put(encodeSong(song))
            }
            return JSONObject()
                .put("total", total)
                .put("expectedCount", expectedCount)
                .put("savedAtMs", savedAtMs)
                .put("songs", array)
        }

        internal fun decodeSnapshot(
            data: JSONObject,
            expectedCount: Int,
            nowMs: Long,
            freshMs: Long = CloudMetadataCache.FRESH_MS,
        ): PlaylistSnapshot? {
            val array = data.optJSONArray("songs") ?: return null
            val songs = ArrayList<Song>(array.length())
            for (i in 0 until array.length()) {
                val obj = array.optJSONObject(i) ?: continue
                decodeSong(obj)?.let(songs::add)
            }
            if (songs.isEmpty()) return null
            val total = data.optInt("total", songs.size).coerceAtLeast(songs.size)
            val savedExpected = data.optInt("expectedCount", 0)
            val savedAtMs = data.optLong("savedAtMs", 0L)
            val age = nowMs - savedAtMs
            val countMatches = expectedCount <= 0 || savedExpected == expectedCount
            val isFresh = savedAtMs > 0L && age in 0..freshMs && countMatches
            return PlaylistSnapshot(
                songs = songs,
                total = total,
                expectedCount = savedExpected,
                savedAtMs = savedAtMs,
                isFresh = isFresh,
            )
        }

        private fun encodeSong(song: Song): JSONObject = JSONObject()
            .put("id", song.id)
            .put("title", song.title)
            .put("artist", song.artist)
            .put("album", song.album)
            .put("albumId", song.albumId)
            .put("artistId", song.artistId)
            .put("duration", song.duration)
            .put("uri", song.uri)
            .put("artwork", song.artwork)
            .put("cloud", song.cloud)
            .put("provider", song.provider)
            .put("vip", song.vip)
            .put("albumRemoteId", song.albumRemoteId)

        private fun decodeSong(o: JSONObject): Song? {
            val id = o.optLong("id", 0L)
            val title = o.optString("title", "")
            val uri = o.optString("uri", "")
            if (id == 0L && title.isBlank() && uri.isBlank()) return null
            return Song(
                id = id,
                title = title,
                artist = o.optString("artist", ""),
                album = o.optString("album", ""),
                albumId = o.optLong("albumId", 0L),
                artistId = o.optLong("artistId", 0L),
                duration = o.optLong("duration", 0L),
                uri = uri,
                artwork = o.optString("artwork", ""),
                cloud = o.optBoolean("cloud", true),
                provider = o.optString("provider", PROVIDER_KUGOU),
                vip = o.optBoolean("vip", false),
                albumRemoteId = o.optString("albumRemoteId", ""),
            )
        }
    }

    fun read(key: String, expectedCount: Int): PlaylistSnapshot? {
        val data = cache.read(KEY_PREFIX + key, stale = true) ?: return null
        return decodeSnapshot(data, expectedCount = expectedCount, nowMs = now())
    }

    fun write(key: String, songs: List<Song>, total: Int, expectedCount: Int) {
        if (songs.isEmpty()) return
        cache.write(KEY_PREFIX + key, encodeSnapshot(songs, total, expectedCount, now()))
    }

    fun remove(key: String) {
        cache.remove(KEY_PREFIX + key)
    }

    fun clearAll() {
        cache.removePrefix(LEGACY_KEY_PREFIX)
    }
}
