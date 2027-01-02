package btm.m.auraplayer.tags

import androidx.annotation.DrawableRes
import btm.m.auraplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

internal enum class OnlineMetadataSource(
    val id: String,
    val labelKey: String,
    val fallbackLabel: String,
    @DrawableRes val iconRes: Int,
) {
    APPLE_MUSIC("apple_music", "tag_source_apple_music", "Apple Music", R.drawable.ic_source_apple_music),
    KUGOU("kugou", "tag_source_kugou", "KuGou Music", R.drawable.ic_source_kugou),
    KUWO("kuwo", "tag_source_kuwo", "KuWo Music", R.drawable.ic_source_kuwo),
}

internal data class OnlineTagCandidate(
    val source: OnlineMetadataSource,
    val id: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val releaseDate: String = "",
    val trackNumber: String = "",
    val composer: String = "",
    val lyricist: String = "",
    val lyrics: String = "",
    val coverUrl: String = "",
    val highResCoverUrl: String = "",
    val durationMs: Long = 0L,
    val extraId: String = "",
    val detailsLoaded: Boolean = false,
) {
    val bestCoverUrl: String
        get() = highResCoverUrl.ifBlank { coverUrl }

    fun fieldValue(field: AudioTagField): String = when (field) {
        AudioTagField.TITLE -> title
        AudioTagField.ARTIST -> artist
        AudioTagField.ALBUM -> album
        AudioTagField.COMPOSER -> composer
        AudioTagField.LYRICIST -> lyricist
        AudioTagField.YEAR -> year
        AudioTagField.TRACK -> trackNumber.filter { it in '0'..'9' }
        AudioTagField.ALBUM_ARTIST -> albumArtist
        AudioTagField.RELEASE_DATE -> releaseDate
        AudioTagField.COMMENT -> ""
        AudioTagField.LYRICS -> lyrics
    }

    fun availableFields(): List<AudioTagField> =
        AudioTagField.entries.filter { fieldValue(it).isNotBlank() }
}

internal object OnlineTagMetadataClient {
    private const val WEB_UA =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0 Mobile Safari/537.36"
    private const val KUWO_SEARCH_URL = "https://search.kuwo.cn/r.s"
    private const val KUWO_ALBUM_INFO_URL = "https://search.kuwo.cn/r.s"
    private const val KUWO_RID_PIC_URL = "https://artistpicserver.kuwo.cn/pic.web"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    suspend fun search(source: OnlineMetadataSource, rawQuery: String): List<OnlineTagCandidate> =
        withContext(Dispatchers.IO) {
            val query = rawQuery.trim()
            if (query.isEmpty()) return@withContext emptyList()
            when (source) {
                OnlineMetadataSource.APPLE_MUSIC -> searchAppleMusic(query)
                OnlineMetadataSource.KUGOU -> searchKugou(query)
                OnlineMetadataSource.KUWO -> searchKuwo(query)
            }
        }

    suspend fun enrichDetails(candidate: OnlineTagCandidate): OnlineTagCandidate =
        withContext(Dispatchers.IO) {
            if (candidate.detailsLoaded) return@withContext candidate
            runCatching {
                when (candidate.source) {
                    OnlineMetadataSource.KUGOU -> enrichKugou(candidate)
                    OnlineMetadataSource.KUWO -> enrichKuwo(candidate)
                    OnlineMetadataSource.APPLE_MUSIC -> candidate.copy(detailsLoaded = true)
                }
            }.getOrElse { candidate.copy(detailsLoaded = true) }
        }

    suspend fun downloadCover(url: String, fallbackUrl: String = ""): TagCover =
        withContext(Dispatchers.IO) {
            val candidates = listOf(url, fallbackUrl).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            var lastError: Exception? = null
            for (target in candidates) {
                try {
                    val req = Request.Builder()
                        .url(target)
                        .header("User-Agent", WEB_UA)
                        .apply {
                            when {
                                target.contains("kugou.com") -> header("Referer", "https://www.kugou.com/")
                                target.contains("kuwo.cn") -> header("Referer", "https://www.kuwo.cn/")
                            }
                        }
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
                        val bytes = resp.body?.bytes() ?: throw IOException("EMPTY_BODY")
                        return@withContext LocalAudioTags.importCoverBytes(bytes)
                    }
                } catch (e: Exception) {
                    lastError = e
                }
            }
            throw lastError ?: IOException("COVER_DOWNLOAD_FAILED")
        }

    // ------------------------------------------------------------------ Apple Music (iTunes Search)

    private fun searchAppleMusic(query: String): List<OnlineTagCandidate> {
        val cn = queryItunes(query, "cn")
        if (cn.isNotEmpty()) return cn
        return queryItunes(query, "us")
    }

    private fun queryItunes(query: String, country: String): List<OnlineTagCandidate> {
        val req = Request.Builder()
            .url("https://itunes.apple.com/search?term=${encode(query)}&entity=song&country=$country&limit=20")
            .header("User-Agent", WEB_UA)
            .header("Accept", "application/json")
            .build()
        val body = executeText(req) ?: return emptyList()
        val results = runCatching { JSONObject(body).optJSONArray("results") }.getOrNull() ?: return emptyList()
        val out = ArrayList<OnlineTagCandidate>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val trackId = item.optLong("trackId", 0L).takeIf { it > 0L }?.toString() ?: continue
            val title = item.optString("trackName", "").trim()
            if (title.isEmpty()) continue
            val artist = item.optString("artistName", "").trim()
            val album = item.optString("collectionName", "").trim()
            val albumArtist = item.optString("collectionArtistName", "").trim()
            val art100 = item.optString("artworkUrl100", "").trim().toHttps()
            val thumb = art100.replace("100x100bb", "300x300bb")
            val highRes = art100.replace("100x100bb", "1200x1200bb")
            val rawDate = item.optString("releaseDate", "").trim()
            val releaseDate = if (rawDate.length >= 10) rawDate.substring(0, 10) else ""
            val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
            val trackNo = item.optInt("trackNumber", 0).takeIf { it > 0 }?.toString().orEmpty()
            val durationMs = item.optLong("trackTimeMillis", 0L)
            out += OnlineTagCandidate(
                source = OnlineMetadataSource.APPLE_MUSIC,
                id = trackId,
                title = title,
                artist = artist,
                album = album,
                albumArtist = albumArtist,
                year = year,
                releaseDate = releaseDate,
                trackNumber = trackNo,
                coverUrl = thumb,
                highResCoverUrl = highRes,
                durationMs = durationMs,
                detailsLoaded = true,
            )
        }
        return out
    }

    // ------------------------------------------------------------------ KuGou Music

    private fun searchKugou(query: String): List<OnlineTagCandidate> {
        val req = Request.Builder()
            .url("https://mobileservice.kugou.com/api/v3/search/song?version=9108&plat=0&pagesize=20&showtype=0&keyword=${encode(query)}")
            .header("User-Agent", WEB_UA)
            .build()
        val body = executeText(req) ?: return emptyList()
        val info = runCatching {
            JSONObject(body).optJSONObject("data")?.optJSONArray("info")
        }.getOrNull() ?: return emptyList()

        val out = ArrayList<OnlineTagCandidate>(info.length())
        for (i in 0 until info.length()) {
            val s = info.optJSONObject(i) ?: continue
            val hash = s.optString("hash", "").trim()
            val title = s.optString("songname", "").trim()
            if (hash.isEmpty() || title.isEmpty()) continue
            val artist = s.optString("singername", "").trim()
            val album = s.optString("album_name", "").trim()
            val albumId = s.optString("album_id", "").trim()
            val rawCover = s.optJSONObject("trans_param")?.optString("union_cover", "").orEmpty().trim().toHttps()
            val thumb = rawCover.replace("{size}", "400")
            val highRes = rawCover.replace("{size}", "1000")
            val durationMs = s.optLong("duration", 0L) * 1000L
            out += OnlineTagCandidate(
                source = OnlineMetadataSource.KUGOU,
                id = hash,
                title = title,
                artist = artist,
                album = album,
                coverUrl = thumb,
                highResCoverUrl = highRes,
                durationMs = durationMs,
                extraId = albumId,
                detailsLoaded = false,
            )
        }
        return out
    }

    private fun enrichKugou(candidate: OnlineTagCandidate): OnlineTagCandidate {
        var updated = candidate
        // 1. Fetch song playInfo for cover image if missing.
        if (updated.bestCoverUrl.isBlank()) {
            val infoReq = Request.Builder()
                .url("https://m.kugou.com/app/i/getSongInfo.php?cmd=playInfo&hash=${encode(updated.id)}")
                .header("User-Agent", WEB_UA)
                .build()
            runCatching { executeText(infoReq) }.getOrNull()?.let { text ->
                runCatching {
                    val obj = JSONObject(text)
                    val img = obj.optString("album_img", "")
                        .ifBlank { obj.optString("imgUrl", "") }
                        .trim()
                        .toHttps()
                    if (img.isNotEmpty()) {
                        updated = updated.copy(
                            coverUrl = img.replace("{size}", "400"),
                            highResCoverUrl = img.replace("{size}", "1000"),
                        )
                    }
                }
            }
        }
        // 2. Fetch album info for publish_time, albumArtist, and high-res cover.
        if (updated.extraId.isNotBlank() && updated.extraId != "0") {
            val albumReq = Request.Builder()
                .url("https://mobilecdn.kugou.com/api/v3/album/info?albumid=${encode(updated.extraId)}")
                .header("User-Agent", WEB_UA)
                .build()
            runCatching { executeText(albumReq) }.getOrNull()?.let { text ->
                runCatching {
                    val data = JSONObject(text).optJSONObject("data") ?: return@runCatching
                    val publishTime = data.optString("publishtime", "").trim()
                    val releaseDate = if (publishTime.length >= 10) publishTime.substring(0, 10) else ""
                    val year = if (publishTime.length >= 4) publishTime.substring(0, 4) else ""
                    val albumArtist = data.optString("singername", "").trim()
                    val img = data.optString("imgurl", "").trim().toHttps()
                    updated = updated.copy(
                        year = updated.year.ifBlank { year },
                        releaseDate = updated.releaseDate.ifBlank { releaseDate },
                        albumArtist = updated.albumArtist.ifBlank { albumArtist },
                        coverUrl = updated.coverUrl.ifBlank { img.replace("{size}", "400") },
                        highResCoverUrl = updated.highResCoverUrl.ifBlank { img.replace("{size}", "1000") },
                    )
                }
            }
        }
        return updated.copy(detailsLoaded = true)
    }

    // ------------------------------------------------------------------ KuWo Music

    private fun searchKuwo(query: String): List<OnlineTagCandidate> {
        val url = "$KUWO_SEARCH_URL?client=kt&all=${encode(query)}" +
            "&pn=0&rn=20&uid=794762570&ver=kwplayer_ar_9.2.2.1&vipver=1&show_copyright_off=1" +
            "&newver=1&ft=music&cluster=0&strategy=2012&encoding=utf8&rformat=json" +
            "&vermerge=1&mobi=1&issubtitle=1"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "okhttp/3.10.0")
            .header("Accept-Encoding", "identity")
            .build()
        val body = executeText(req) ?: return emptyList()
        return parseKuwoSearchResults(body)
    }

    internal fun parseKuwoSearchResults(body: String): List<OnlineTagCandidate> {
        val list = try {
            JSONObject(body).optJSONArray("abslist")
        } catch (_: JSONException) {
            return emptyList()
        } ?: return emptyList()

        val out = ArrayList<OnlineTagCandidate>(list.length())
        for (i in 0 until list.length()) {
            val item = list.optJSONObject(i) ?: continue
            val id = item.optNonNullString("DC_TARGETID").ifEmpty {
                item.optNonNullString("MUSICRID").removePrefix("MUSIC_")
            }
            val title = decodeHtmlEntities(
                item.optNonNullString("SONGNAME").ifBlank { item.optNonNullString("NAME") },
            )
            if (id.isEmpty() || title.isEmpty()) continue
            val artist = decodeHtmlEntities(item.optNonNullString("ARTIST"))
            val album = decodeHtmlEntities(item.optNonNullString("ALBUM"))
            val albumId = item.optNonNullString("ALBUMID").takeIf { it.isNotEmpty() && it != "0" }.orEmpty()
            val releaseDate = normalizeReleaseDate(item.optNonNullString("RELEASEDATE"))
            val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
            val shortPic = item.optNonNullString("web_albumpic_short").removePrefix("/")
            val rawCover = when {
                shortPic.startsWith("http://") || shortPic.startsWith("https://") || shortPic.startsWith("//") ->
                    shortPic.toHttps()
                shortPic.isNotEmpty() -> "https://img1.kuwo.cn/star/albumcover/$shortPic"
                else -> item.optNonNullString("hts_MVPIC").toHttps()
            }
            val (thumb, highRes) = buildKuwoCoverUrls(rawCover)
            val durationMs = item.optNonNullString("DURATION").toLongOrNull()?.coerceAtLeast(0L)?.times(1000L) ?: 0L
            out += OnlineTagCandidate(
                source = OnlineMetadataSource.KUWO,
                id = id,
                title = title,
                artist = artist,
                album = album,
                year = year,
                releaseDate = releaseDate,
                coverUrl = thumb,
                highResCoverUrl = highRes,
                durationMs = durationMs,
                extraId = albumId,
                detailsLoaded = albumId.isBlank() && releaseDate.isNotBlank() && highRes.isNotBlank(),
            )
        }
        return out
    }

    private fun enrichKuwo(candidate: OnlineTagCandidate): OnlineTagCandidate {
        var updated = candidate
        if (updated.extraId.isNotBlank()) {
            val albumReq = Request.Builder()
                .url("$KUWO_ALBUM_INFO_URL?albumid=${encode(updated.extraId)}&stype=albuminfo&pcjson=1")
                .header("User-Agent", "okhttp/3.10.0")
                .header("Accept-Encoding", "identity")
                .build()
            runCatching { executeText(albumReq) }.getOrNull()?.let { text ->
                updated = mergeKuwoAlbumInfo(updated, text)
            }
        }
        if (updated.bestCoverUrl.isBlank()) {
            val picReq = Request.Builder()
                .url("$KUWO_RID_PIC_URL?corp=kuwo&type=rid_pic&pictype=500&size=500&rid=${encode(updated.id)}")
                .header("User-Agent", "okhttp/3.10.0")
                .header("Accept-Encoding", "identity")
                .build()
            runCatching { executeText(picReq) }.getOrNull()?.trim()?.let { rawUrl ->
                val (thumb, highRes) = buildKuwoCoverUrls(rawUrl)
                if (highRes.isNotBlank() || thumb.isNotBlank()) {
                    updated = updated.copy(
                        coverUrl = updated.coverUrl.ifBlank { thumb },
                        highResCoverUrl = updated.highResCoverUrl.ifBlank { highRes },
                    )
                }
            }
        }
        return updated.copy(detailsLoaded = true)
    }

    internal fun mergeKuwoAlbumInfo(candidate: OnlineTagCandidate, body: String): OnlineTagCandidate {
        val data = try {
            JSONObject(body)
        } catch (_: JSONException) {
            return candidate
        }
        val rawCover = data.optNonNullString("hts_img")
            .ifBlank { data.optNonNullString("img") }
            .toHttps()
        val (thumb, highRes) = buildKuwoCoverUrls(rawCover)
        val releaseDate = normalizeReleaseDate(data.optNonNullString("pub"))
        val year = if (releaseDate.length >= 4) releaseDate.substring(0, 4) else ""
        val albumArtist = decodeHtmlEntities(data.optNonNullString("artist"))
        val musicList = data.optJSONArray("musiclist")
        var trackNumber = candidate.trackNumber
        if (trackNumber.isBlank() && musicList != null) {
            for (i in 0 until musicList.length()) {
                val track = musicList.optJSONObject(i) ?: continue
                if (track.optNonNullString("id") == candidate.id) {
                    trackNumber = (i + 1).toString()
                    break
                }
            }
        }
        return candidate.copy(
            year = candidate.year.ifBlank { year },
            releaseDate = candidate.releaseDate.ifBlank { releaseDate },
            albumArtist = candidate.albumArtist.ifBlank { albumArtist },
            trackNumber = trackNumber,
            coverUrl = candidate.coverUrl.ifBlank { thumb },
            highResCoverUrl = candidate.highResCoverUrl.ifBlank { highRes },
        )
    }

    private val KUWO_CDN_HOST_REGEX = Regex("^https?://img\\d+\\.(?:kwcdn|sycdn)\\.kuwo\\.cn/")
    private val KUWO_SIZE_REGEX = Regex("/(?:70|100|120|150|240|300)/")
    private val DATE_REGEX = Regex("^(\\d{4})(?:-(\\d{1,2})(?:-(\\d{1,2}))?)?")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
    private val HEX_ENTITY_REGEX = Regex("&#x([0-9a-fA-F]+);")

    internal fun buildKuwoCoverUrls(rawUrl: String): Pair<String, String> {
        val normalized = rawUrl.trim().toHttps()
            .replace(KUWO_CDN_HOST_REGEX, "https://img1.kuwo.cn/")
        if (!normalized.startsWith("https://") && !normalized.startsWith("http://")) return "" to ""
        val highRes = normalized.replace(KUWO_SIZE_REGEX, "/500/")
        val thumb = if (normalized.contains("/120/")) normalized.replace("/120/", "/240/") else normalized
        return thumb to highRes
    }

    private fun normalizeReleaseDate(raw: String): String {
        val m = DATE_REGEX.find(raw.trim()) ?: return ""
        val year = m.groupValues[1].toIntOrNull() ?: return ""
        if (year !in 1900..2100) return ""
        return m.value
    }

    private fun decodeHtmlEntities(s: String): String {
        if (s.indexOf('&') < 0) return s
        var out = s.replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace("&nbsp;", " ")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
        out = NUMERIC_ENTITY_REGEX.replace(out) { m ->
            m.groupValues[1].toIntOrNull()?.takeIf { it in 32..0x10FFFF }?.toChar()?.toString() ?: m.value
        }
        out = HEX_ENTITY_REGEX.replace(out) { m ->
            m.groupValues[1].toIntOrNull(16)?.takeIf { it in 32..0x10FFFF }?.toChar()?.toString() ?: m.value
        }
        return out
    }

    private fun JSONObject.optNonNullString(key: String): String =
        if (isNull(key)) "" else optString(key, "").trim()

    // ------------------------------------------------------------------ Helpers

    private fun executeText(request: Request): String? {
        client.newCall(request).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return resp.body?.string()
        }
    }

    private fun encode(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun String.toHttps(): String = when {
        startsWith("//") -> "https:$this"
        startsWith("http://") -> "https://" + substring(7)
        else -> this
    }
}
