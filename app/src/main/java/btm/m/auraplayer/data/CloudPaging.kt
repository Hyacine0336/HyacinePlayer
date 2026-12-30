package btm.m.auraplayer.data

import androidx.compose.runtime.*
import kotlinx.coroutines.Job

data class CloudPage<T>(val items: List<T>, val nextOffset: Int, val hasMore: Boolean, val total: Int? = null)

internal fun mergePlaylistPageOrder(
    existingRaw: List<Song>,
    incomingPageItems: List<Song>,
    reverseOrder: Boolean,
): Pair<List<Song>, List<Song>> {
    val existingKeys = existingRaw.mapTo(HashSet(existingRaw.size)) { it.key }
    val addedRaw = incomingPageItems.distinctBy { it.key }.filterNot { it.key in existingKeys }
    val updatedRaw = if (addedRaw.isEmpty()) existingRaw else existingRaw + addedRaw
    val displayed = if (reverseOrder) updatedRaw.reversed() else updatedRaw
    return updatedRaw to displayed
}

/** Shared by the visible collection and its playback queue, including after the page is closed. */
class CloudPlaylistContent(playlist: CloudPlaylist, val source: String = "playlist", val remoteId: String = "") {
    /** 歌单元信息；收藏/取消收藏后同步 count，避免再进页面时因计数不一致被当成过期缓存扔掉。 */
    var playlist: CloudPlaylist = playlist
        internal set
    var songs by mutableStateOf<List<Song>>(emptyList()); internal set
    var loading by mutableStateOf(false); internal set
    var prefetching by mutableStateOf(false); internal set
    var failed by mutableStateOf(false); internal set
    var hasMore by mutableStateOf(true); internal set
    var total by mutableIntStateOf(playlist.count); internal set
    var catalog by mutableStateOf<CatalogInfo?>(null); internal set
    var albums by mutableStateOf<List<CatalogAlbum>>(emptyList()); internal set
    var albumsLoading by mutableStateOf(false); internal set
    var albumsFailed by mutableStateOf(false); internal set
    var albumsHasMore by mutableStateOf(true); internal set
    internal var albumsOffset = 0
    internal var albumsJob: Job? = null
    internal var albumTracksJob: Job? = null
    internal var offset = 0
    internal var loadedAt = 0L
    internal var job: Job? = null
    internal var resolvedListSource: Pair<Boolean, String>? = null
    internal var resolvedPageSize: Int = 0
    internal var rawSongs: List<Song> = emptyList()
    internal var nextPage: Int = 1
    internal var prefetchJob: Job? = null
    internal var enrichJob: Job? = null
    internal var fromDiskSnapshot: Boolean = false
    internal var revalidating: Boolean = false
}

data class CatalogAlbum(
    val id: Long,
    val title: String,
    val artwork: String,
    val artistId: Long,
    val artist: String,
    val published: Long = 0,
    val count: Int = 0,
    val type: String = "",
    val subType: String = "",
    val tracks: List<Song> = emptyList(),
    val provider: String = "",
    val remoteId: String = "",
)
data class CatalogInfo(val artistId: Long = 0, val artist: String = "", val published: Long = 0,
                       val company: String = "", val description: String = "", val albums: List<CatalogAlbum> = emptyList(),
                       val artistAliases: List<String> = emptyList(), val artistIdentity: String = "",
                       val artistSongCount: Int = 0, val artistAlbumCount: Int = 0)
data class CloudCatalogPage(val title: String, val artwork: String, val page: CloudPage<Song>, val info: CatalogInfo? = null)

/** Each detail route retains its own content and scroll composition while another route covers it. */
class CollectionDestination(val id: Long, initial: MusicCollection, initialCloud: CloudPlaylistContent?) {
    var collection by mutableStateOf(initial); internal set
    var cloud by mutableStateOf(initialCloud); internal set
}
