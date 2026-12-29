// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

import org.json.JSONObject

/** 酷狗的 ID 可能是纯数字，也可能是 collection_3_xxx 这类字符串，统一转成稳定的 Long 做本地 key。 */
object KugouIds {
    fun numeric(raw: String): Long {
        val text = raw.trim()
        if (text.isEmpty()) return 0L
        return text.toLongOrNull() ?: ("kugou:$text").hashCode().toLong()
    }
}

internal fun String.kugouUrl(): String {
    val text = replace("\\/", "/")
        // 酷狗的 sizable_cover / union_cover 是模板地址，{size} 必须替换成实际像素
        .replace("{size}", "400")
        .replace("%7Bsize%7D", "400")
        .replace("%7bsize%7d", "400")
        .trim()
    return when {
        text.isEmpty() -> ""
        text.startsWith("//") -> "https:$text"
        text.startsWith("http://") -> "https://" + text.removePrefix("http://")
        else -> text
    }
}

/**
 * 播放页等大图场景用的高清封面：酷狗接口给的封面模板统一被 [kugouUrl] 换成了 400 档，
 * 播放页按 1600 请求放大 4 倍会发虚。CDN 的 stdmusic/{size}/ 支持 240/400/480/720/960/1000/1024/1600
 * 等档位，仅在播放页取图时升到 1024；列表缩略图仍走 400，不影响流量与流畅度。
 */
internal fun String.kugouArtworkAt(size: Int = 1024): String {
    if (isEmpty() || !contains("kugou.com") || !contains("stdmusic/")) return this
    return replace(Regex("(/stdmusic/)\\d{2,4}(/)"), "$1$size$2")
}

/** 只接受绝对地址：歌手专辑接口的 cover/pic 有时是裸文件名，直接用会加载失败。 */
internal fun JSONObject.kugouImage(vararg keys: String): String {
    for (key in keys) {
        val raw = opt(key)?.toString()?.takeIf { it.isNotBlank() && it != "null" } ?: continue
        val url = raw.kugouUrl()
        if (url.startsWith("http://") || url.startsWith("https://")) return url
    }
    return ""
}

/** 酷狗歌单。globalCollectionId 用于公开歌单取曲目，listId 用于自己的歌单取曲目。 */
data class KugouPlaylist(
    val globalCollectionId: String,
    val listId: String,
    val name: String,
    val artwork: String,
    val count: Int,
    val type: Int,
    val source: Int,
    val description: String = "",
    val creatorId: String = "",
    val albumId: String = "",
    /** 上游标记：`is_def == 2` 就是「我喜欢」默认歌单（对齐 md3Music）。 */
    val isDef: Int = 0,
    /** 收藏歌单副本记录的来源歌单 global_collection_id（服务端 list_create_gid，和副本自己的 gcid 不同时才有值）。 */
    val originGlobalCollectionId: String = "",
    /** 收藏歌单副本记录的来源歌单创建者用户 id（list_create_userid）。 */
    val sourceUserId: String = "",
    /** 收藏歌单副本记录的来源歌单 listid（list_create_listid，和自己的 listid 不同时才有值）。 */
    val sourceListId: String = "",
) {
    /** 收藏的专辑会混在用户歌单列表里（type=1 且 source=2）。 */
    val isCollectedAlbum: Boolean get() = type == 1 && source == 2
    /** 收藏来的歌单副本：type=1，或带来源元数据（即使上游偶尔把 type 回成 0）。 */
    val isCollectedCopy: Boolean
        get() = !isLiked && !isCollectedAlbum &&
            (type == 1 || originGlobalCollectionId.isNotBlank() || sourceListId.isNotBlank())

    /** 判断这条用户歌单记录是不是 [globalCollectionId] 收藏出来的副本。 */
    fun matchesCollectedOrigin(globalCollectionId: String): Boolean {
        val origin = globalCollectionId.trim()
        if (origin.isBlank()) return false
        if (originGlobalCollectionId.isNotBlank() && originGlobalCollectionId == origin) return true
        val parts = origin.split('_')
        return parts.size >= 4 && sourceUserId.isNotBlank() && sourceListId.isNotBlank() &&
            parts[2] == sourceUserId && parts[3] == sourceListId
    }
    // 对齐 md3Music：能否加歌只看 type == 0（自建）。source 不能参与判断：
    // 新建歌单请求本身带 source=1，若服务端原样回显，source==0 会把刚建的歌单也排除掉。
    val isOwn: Boolean get() = type == 0
    // 只认上游明确标记（is_def == 2）或系统默认名。"名字里带「喜欢/收藏」就算我喜欢"的
    // 宽松规则会把用户自建的「我喜欢的歌单 2026…」「收藏夹」误判成「我喜欢」，
    // 于是打开「我喜欢的音乐」实际加载的是另一个空歌单（歌曲像全没了一样）。
    val isLiked: Boolean get() = isDef == 2 || name.trim().let { it == "我喜欢" || it == "我喜欢的音乐" }

    fun toCloudPlaylist(): CloudPlaylist = CloudPlaylist(
        id = KugouIds.numeric(globalCollectionId.ifBlank { listId }),
        name = name,
        count = count,
        artwork = artwork,
        specialType = if (isLiked) 5 else 0,
        creatorId = creatorId.toLongOrNull() ?: 0L,
        provider = PROVIDER_KUGOU,
        remoteId = globalCollectionId.ifBlank { listId },
    )

    fun toCatalogAlbum(): CatalogAlbum? {
        if (!isCollectedAlbum) return null
        val id = albumId.ifBlank { globalCollectionId }.takeIf { it.isNotBlank() } ?: return null
        return CatalogAlbum(
            id = KugouIds.numeric(id),
            title = name,
            artwork = artwork,
            artistId = 0L,
            artist = "",
            count = count,
            provider = PROVIDER_KUGOU,
            remoteId = id,
        )
    }
}

/** 收藏歌单副本的来源信息；只保留和副本自身不同的值，避免自建歌单被误判成收藏。 */
internal fun parseKugouPlaylistOrigin(
    item: JSONObject,
    ownCollectionId: String,
    ownListId: String,
): Triple<String, String, String> {
    fun clean(key: String): String = item.opt(key)?.toString()?.trim().orEmpty().let {
        if (it == "null") "" else it
    }
    val createGid = clean("list_create_gid").takeIf { it.isNotBlank() && it != ownCollectionId }.orEmpty()
    val createListId = clean("list_create_listid")
        .takeIf { it.isNotBlank() && it != "0" && it != ownListId }.orEmpty()
    val createUserId = clean("list_create_userid")
    return Triple(createGid, createUserId, createListId)
}

/** 从 `/playlist/add` 响应里取新歌单 listid（本地服务放在 data.info.listid）。 */
internal fun parseKugouCollectedListId(json: JSONObject): String {
    fun clean(obj: JSONObject?, key: String): String {
        val raw = obj?.opt(key)?.toString()?.trim().orEmpty()
        return if (raw == "null") "" else raw
    }
    val data = json.optJSONObject("data")
    val info = data?.optJSONObject("info") ?: json.optJSONObject("info")
    return clean(info, "listid").ifBlank { clean(info, "list_id") }
        .ifBlank { clean(data, "listid") }.ifBlank { clean(data, "list_id") }
        .ifBlank { clean(json, "listid") }
}

/** 批量复制歌单曲目时 `/playlist/tracks/add` 的 data 串：`歌名|hash|专辑id|album_audio_id`。 */
internal fun buildKugouTrackAddData(songs: List<KugouSong>): String = songs.joinToString(",") { song ->
    listOf(
        song.title.replace('|', ' ').replace(',', ' '),
        song.hash,
        song.albumId.ifBlank { "0" },
        song.albumAudioId.ifBlank { "0" },
    ).joinToString("|")
}

data class KugouAlbum(
    val id: String,
    val name: String,
    val artwork: String,
    val artist: String,
    val artistId: String,
    val published: Long = 0L,
    val globalCollectionId: String = "",
    val description: String = "",
) {
    fun toCatalogAlbum(): CatalogAlbum = CatalogAlbum(
        id = KugouIds.numeric(id),
        title = name,
        artwork = artwork,
        artistId = artistId.toLongOrNull() ?: 0L,
        artist = artist,
        published = published,
        provider = PROVIDER_KUGOU,
        remoteId = id,
    )

    fun toPurchasedAlbum(): CloudPurchasedAlbum = CloudPurchasedAlbum(
        id = KugouIds.numeric(id),
        title = name,
        artist = artist,
        artwork = artwork,
        artistId = artistId.toLongOrNull() ?: 0L,
        provider = PROVIDER_KUGOU,
        remoteId = id,
    )
}

data class KugouArtist(
    val id: String,
    val name: String,
    val avatar: String,
    val description: String = "",
    val songCount: Int = 0,
    val albumCount: Int = 0,
)

data class KugouChart(
    val id: String,
    val name: String,
    val artwork: String,
    val count: Int,
    val updateText: String = "",
    val tracks: List<NeteaseChartTrackPreview> = emptyList(),
)
