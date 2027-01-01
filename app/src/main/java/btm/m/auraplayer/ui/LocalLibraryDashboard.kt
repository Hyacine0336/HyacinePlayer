package btm.m.auraplayer.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.R
import btm.m.auraplayer.data.MusicCollection
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.SongSort
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.DropdownEntry
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Album2
import top.yukonga.miuix.kmp.icon.symbol.BookmarkSelected
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val LocalLocatePlayingIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "LocalLocatePlaying",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        ) {
            moveTo(12f, 5.5f)
            arcToRelative(6.5f, 6.5f, 0f, true, true, 0f, 13f)
            arcToRelative(6.5f, 6.5f, 0f, true, true, 0f, -13f)
            close()
            moveTo(12f, 2.5f)
            lineTo(12f, 5.5f)
            moveTo(12f, 18.5f)
            lineTo(12f, 21.5f)
            moveTo(2.5f, 12f)
            lineTo(5.5f, 12f)
            moveTo(18.5f, 12f)
            lineTo(21.5f, 12f)
        }
        path(fill = SolidColor(Color.Black)) {
            moveTo(12f, 9.6f)
            arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, 4.8f)
            arcToRelative(2.4f, 2.4f, 0f, true, true, 0f, -4.8f)
            close()
        }
    }.build()
}

private fun formatLocalTotalDuration(durationMs: Long): String {
    val totalMinutes = durationMs / 60_000L
    if (totalMinutes <= 0L) return ""
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> tr("local_duration_hours_minutes", "%d 小时 %d 分").format(hours, minutes)
        hours > 0L -> tr("local_duration_hours", "%d 小时").format(hours)
        else -> tr("local_duration_minutes", "%d 分钟").format(minutes)
    }
}

@Immutable
internal data class LocalLibrarySummary(
    val songCount: Int,
    val albumCount: Int,
    val artistCount: Int,
    val recentAlbums: List<MusicCollection>,
    val totalDurationMs: Long = 0L,
    val collageArtworks: List<String> = emptyList(),
)

@Composable
internal fun rememberLocalLibrarySummary(songs: List<Song>): LocalLibrarySummary {
    val unknownAlbumLabel = tr("unknown_album", "未知专辑")
    return remember(songs, unknownAlbumLabel) {
        if (songs.isEmpty()) {
            return@remember LocalLibrarySummary(0, 0, 0, emptyList())
        }
        val albumGroups = LinkedHashMap<String, MutableList<Song>>()
        val artistKeys = HashSet<String>()
        var totalDurationMs = 0L
        for (song in songs) {
            val albumKey = "${song.volume}:${song.albumId}:${song.album}"
            albumGroups.getOrPut(albumKey) { ArrayList() }.add(song)
            artistKeys.add("${song.volume}:${song.artistId}:${song.artist}")
            if (song.duration > 0L) totalDurationMs += song.duration
        }
        val recentAlbums = albumGroups.entries
            .map { (key, tracks) ->
                var maxAdded = 0L
                var maxModified = 0L
                var artSong: Song? = null
                for (t in tracks) {
                    if (t.added > maxAdded) maxAdded = t.added
                    if (t.modified > maxModified) maxModified = t.modified
                    if (artSong == null && t.artwork.isNotBlank()) artSong = t
                }
                val representative = artSong ?: tracks.first()
                val title = representative.album.ifBlank { unknownAlbumLabel }
                Triple(maxAdded, maxModified, MusicCollection("album:$key", title, representative.artist, tracks, representative.artwork))
            }
            .sortedWith(
                compareByDescending<Triple<Long, Long, MusicCollection>> { it.first }
                    .thenByDescending { it.second }
                    .thenBy { it.third.title },
            )
            .take(10)
            .map { (_, _, collection) ->
                collection.copy(songs = collection.songs.sortedBy { it.track })
            }
        val collageSet = LinkedHashSet<String>(4)
        for (album in recentAlbums) {
            if (album.artwork.isNotBlank()) {
                collageSet.add(album.artwork)
                if (collageSet.size >= 4) break
            }
        }
        if (collageSet.size < 4) {
            for (song in songs) {
                if (song.artwork.isNotBlank()) {
                    collageSet.add(song.artwork)
                    if (collageSet.size >= 4) break
                }
            }
        }
        LocalLibrarySummary(
            songCount = songs.size,
            albumCount = albumGroups.size,
            artistCount = artistKeys.size,
            recentAlbums = recentAlbums,
            totalDurationMs = totalDurationMs,
            collageArtworks = collageSet.toList(),
        )
    }
}

@Composable
internal fun LocalDashboardTopSection(
    summary: LocalLibrarySummary,
    downloadedCount: Int,
    playlistCount: Int,
    bookmarkCount: Int,
    playEnabled: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    onOpenSecondary: (Int) -> Unit,
    onOpenDownloads: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val layout = LocalAuraLayout.current
    val isTabletLandscape = layout.tablet && layout.landscape
    if (isTabletLandscape) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            LocalOverviewHeroCard(
                songCount = summary.songCount,
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                downloadedCount = downloadedCount,
                totalDurationMs = summary.totalDurationMs,
                collageArtworks = summary.collageArtworks,
                playEnabled = playEnabled,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onOpenDownloads = onOpenDownloads,
                expandHeight = true,
                modifier = Modifier
                    .weight(0.45f)
                    .fillMaxHeight(),
            )
            LocalCategoryGrid(
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                playlistCount = playlistCount,
                bookmarkCount = bookmarkCount,
                onOpenSecondary = onOpenSecondary,
                expandRows = true,
                modifier = Modifier
                    .weight(0.55f)
                    .fillMaxHeight(),
            )
        }
    } else if (layout.tablet) {
        Row(
            modifier = modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LocalOverviewHeroCard(
                songCount = summary.songCount,
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                downloadedCount = downloadedCount,
                totalDurationMs = summary.totalDurationMs,
                collageArtworks = summary.collageArtworks,
                playEnabled = playEnabled,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onOpenDownloads = onOpenDownloads,
                expandHeight = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
            LocalCategoryGrid(
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                playlistCount = playlistCount,
                bookmarkCount = bookmarkCount,
                onOpenSecondary = onOpenSecondary,
                expandRows = true,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )
        }
    } else {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LocalOverviewHeroCard(
                songCount = summary.songCount,
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                downloadedCount = downloadedCount,
                totalDurationMs = summary.totalDurationMs,
                collageArtworks = summary.collageArtworks,
                playEnabled = playEnabled,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
                onOpenDownloads = onOpenDownloads,
                modifier = Modifier.fillMaxWidth(),
            )
            LocalCategoryGrid(
                albumCount = summary.albumCount,
                artistCount = summary.artistCount,
                playlistCount = playlistCount,
                bookmarkCount = bookmarkCount,
                onOpenSecondary = onOpenSecondary,
                expandRows = false,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun LocalHeroCollage(
    artworks: List<String>,
    fallbackBg: Color,
    fallbackTint: Color,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val distinct = remember(artworks) { artworks.filter { it.isNotBlank() }.take(4) }
    when {
        distinct.size >= 2 -> {
            val topLeft = distinct[0]
            val topRight = distinct[1]
            val bottomLeft = if (distinct.size >= 3) distinct[2] else distinct[1]
            val bottomRight = if (distinct.size >= 4) distinct[3] else if (distinct.size == 3) "" else distinct[0]
            Column(
                modifier = modifier
                    .size(52.dp)
                    .clip(shape)
                    .background(fallbackBg),
                verticalArrangement = Arrangement.spacedBy(1.5.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    CollageTile(topLeft, fallbackBg, fallbackTint, Modifier.weight(1f).fillMaxHeight())
                    CollageTile(topRight, fallbackBg, fallbackTint, Modifier.weight(1f).fillMaxHeight())
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(1.5.dp),
                ) {
                    CollageTile(bottomLeft, fallbackBg, fallbackTint, Modifier.weight(1f).fillMaxHeight())
                    CollageTile(bottomRight, fallbackBg, fallbackTint, Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
        distinct.size == 1 -> {
            Artwork(
                uri = distinct.first(),
                modifier = modifier.size(52.dp),
                cornerRadius = 14.dp,
                adaptIrregular = false,
                useMemoryPlaceholderScan = false,
                useLocalThumbnail = true,
                requestSize = 128,
            )
        }
        else -> {
            Box(
                modifier = modifier
                    .size(52.dp)
                    .clip(shape)
                    .background(fallbackBg),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = MiuixIcons.Symbol.Music1.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(24.dp),
                    colorFilter = ColorFilter.tint(fallbackTint),
                )
            }
        }
    }
}

@Composable
private fun CollageTile(
    uri: String,
    fallbackBg: Color,
    fallbackTint: Color,
    modifier: Modifier = Modifier,
) {
    if (uri.isNotBlank()) {
        Artwork(
            uri = uri,
            modifier = modifier,
            cornerRadius = 0.dp,
            adaptIrregular = false,
            useMemoryPlaceholderScan = false,
            useLocalThumbnail = true,
            requestSize = 128,
        )
    } else {
        Box(
            modifier = modifier.background(fallbackBg),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = MiuixIcons.Symbol.Music1.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                colorFilter = ColorFilter.tint(fallbackTint.copy(alpha = 0.65f)),
            )
        }
    }
}

@Composable
private fun DownloadedCountPill(
    downloadedCount: Int,
    background: Color,
    contentColor: Color,
    isMaterial: Boolean,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScaleInDraw(interaction)
            .clip(CircleShape)
            .background(background)
            .clickable(
                interactionSource = interaction,
                indication = if (isMaterial) LocalIndication.current else null,
                onClick = onClick,
            )
            .padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = tr("local_downloaded_pill", "已下载 %d 首").format(downloadedCount),
            color = contentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Image(
            imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(12.dp),
            colorFilter = ColorFilter.tint(contentColor.copy(alpha = 0.85f)),
        )
    }
}

@Composable
internal fun LocalOverviewHeroCard(
    songCount: Int,
    albumCount: Int,
    artistCount: Int,
    downloadedCount: Int,
    playEnabled: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    totalDurationMs: Long = 0L,
    collageArtworks: List<String> = emptyList(),
    onOpenDownloads: () -> Unit = {},
    expandHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val isTablet = LocalAuraLayout.current.tablet
    val cardHPad = if (isTablet) 18.dp else 16.dp
    val cardVPad = if (isTablet) 18.dp else 14.dp
    val innerSpacing = if (isTablet) 10.dp else 8.dp
    val buttonTopPad = if (isTablet) 14.dp else 10.dp
    val buttonHeight = if (isTablet) 44.dp else 40.dp
    val baseStats = tr("local_overview_stats", "共 %d 首歌曲 · %d 张专辑 · %d 位歌手")
        .format(songCount, albumCount, artistCount)
    val durationLabel = remember(totalDurationMs) { formatLocalTotalDuration(totalDurationMs) }
    val statsText = if (durationLabel.isNotEmpty()) {
        "$baseStats · $durationLabel"
    } else {
        baseStats
    }
    val playInteraction = remember { MutableInteractionSource() }
    val shuffleInteraction = remember { MutableInteractionSource() }
    val buttonShape = if (isMaterial) CircleShape else RoundedCornerShape(14.dp)

    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        val secondaryBg = if (scheme.dark) {
            scheme.surfaceContainerHighest.copy(alpha = 0.72f)
        } else {
            scheme.surfaceContainerLowest.copy(alpha = 0.82f)
        }
        val badgeBg = scheme.primary.copy(alpha = if (scheme.dark) 0.22f else 0.14f)
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.primaryContainer)
                .padding(horizontal = cardHPad, vertical = cardVPad),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(innerSpacing)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LocalHeroCollage(
                        artworks = collageArtworks,
                        fallbackBg = badgeBg,
                        fallbackTint = scheme.primary,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(
                            text = tr("local_library", "本地曲库"),
                            color = scheme.onPrimaryContainer,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = statsText,
                            color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                            fontSize = 12.5.sp,
                            lineHeight = 17.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (downloadedCount > 0) {
                    DownloadedCountPill(
                        downloadedCount = downloadedCount,
                        background = secondaryBg,
                        contentColor = scheme.onPrimaryContainer,
                        isMaterial = true,
                        onClick = onOpenDownloads,
                    )
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = buttonTopPad),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                HeroActionButton(
                    label = tr("play_all", "全部播放"),
                    iconRes = R.drawable.ic_player_play,
                    background = scheme.primary,
                    contentColor = scheme.onPrimary,
                    shape = buttonShape,
                    enabled = playEnabled,
                    isMaterial = true,
                    interactionSource = playInteraction,
                    onClick = onPlayAll,
                    height = buttonHeight,
                    modifier = Modifier.weight(1f),
                )
                HeroActionButton(
                    label = tr("shuffle", "随机播放"),
                    iconRes = R.drawable.ic_player_shuffle,
                    background = secondaryBg,
                    contentColor = scheme.onPrimaryContainer,
                    shape = buttonShape,
                    enabled = playEnabled,
                    isMaterial = true,
                    interactionSource = shuffleInteraction,
                    onClick = onShufflePlay,
                    height = buttonHeight,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    } else {
        val colors = MiuixTheme.colorScheme
        val isDark = colors.surface.luminance() < 0.5f
        val tintedSurface = lerp(
            colors.surfaceContainer,
            colors.primary,
            if (isDark) 0.14f else 0.08f,
        )
        val badgeBg = colors.primary.copy(alpha = if (isDark) 0.24f else 0.14f)
        val secondaryBg = colors.onSurface.copy(alpha = if (isDark) 0.12f else 0.07f)
        SeamlessCard(
            modifier = modifier,
            cornerRadius = 22.5.dp,
            insideMargin = PaddingValues(horizontal = cardHPad, vertical = cardVPad),
            colors = CardDefaults.defaultColors(color = tintedSurface),
        ) {
            Column(
                modifier = if (expandHeight) Modifier.fillMaxHeight() else Modifier,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(innerSpacing)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LocalHeroCollage(
                            artworks = collageArtworks,
                            fallbackBg = badgeBg,
                            fallbackTint = colors.primary,
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = tr("local_library", "本地曲库"),
                                color = colors.onSurface,
                                fontSize = 19.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = statsText,
                                color = colors.onSurfaceVariantSummary,
                                fontSize = 12.5.sp,
                                lineHeight = 17.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (downloadedCount > 0) {
                        DownloadedCountPill(
                            downloadedCount = downloadedCount,
                            background = badgeBg,
                            contentColor = colors.primary,
                            isMaterial = false,
                            onClick = onOpenDownloads,
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = buttonTopPad),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    HeroActionButton(
                        label = tr("play_all", "全部播放"),
                        iconRes = R.drawable.ic_player_play,
                        background = colors.primary,
                        contentColor = colors.onPrimary,
                        shape = buttonShape,
                        enabled = playEnabled,
                        isMaterial = false,
                        interactionSource = playInteraction,
                        onClick = onPlayAll,
                        height = buttonHeight,
                        modifier = Modifier.weight(1f),
                    )
                    HeroActionButton(
                        label = tr("shuffle", "随机播放"),
                        iconRes = R.drawable.ic_player_shuffle,
                        background = secondaryBg,
                        contentColor = colors.onSurface,
                        shape = buttonShape,
                        enabled = playEnabled,
                        isMaterial = false,
                        interactionSource = shuffleInteraction,
                        onClick = onShufflePlay,
                        height = buttonHeight,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun HeroActionButton(
    label: String,
    iconRes: Int,
    background: Color,
    contentColor: Color,
    shape: androidx.compose.ui.graphics.Shape,
    enabled: Boolean,
    isMaterial: Boolean,
    interactionSource: MutableInteractionSource,
    onClick: () -> Unit,
    height: androidx.compose.ui.unit.Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(height)
            .alpha(if (enabled) 1f else 0.45f)
            .pressScaleInDraw(interactionSource)
            .clip(shape)
            .background(background)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = if (isMaterial) LocalIndication.current else null,
                onClick = onClick,
            )
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(contentColor),
        )
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private data class LocalCategoryEntry(
    val title: String,
    val badge: String,
    val target: Int,
    val icon: ImageVector,
)

@Composable
internal fun LocalCategoryGrid(
    albumCount: Int,
    artistCount: Int,
    playlistCount: Int,
    bookmarkCount: Int,
    onOpenSecondary: (Int) -> Unit,
    expandRows: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val entries = listOf(
        LocalCategoryEntry(
            title = tr("albums", "专辑"),
            badge = tr("local_count_albums", "%d 张").format(albumCount),
            target = 0,
            icon = MiuixIcons.Symbol.Album2.toImageVector(),
        ),
        LocalCategoryEntry(
            title = tr("artists", "艺术家"),
            badge = tr("local_count_artists", "%d 位").format(artistCount),
            target = 1,
            icon = MiuixIcons.Symbol.ContactsCircle.toImageVector(),
        ),
        LocalCategoryEntry(
            title = tr("playback_lists", "播放列表"),
            badge = tr("local_count_playlists", "%d 个").format(playlistCount),
            target = 2,
            icon = MiuixIcons.Symbol.Playlist.toImageVector(),
        ),
        LocalCategoryEntry(
            title = tr("lyric_bookmarks", "歌词收藏夹"),
            badge = tr("local_count_bookmarks", "%d 条").format(bookmarkCount),
            target = 3,
            icon = MiuixIcons.Symbol.BookmarkSelected.toImageVector(),
        ),
    )

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        entries.chunked(2).forEach { pair ->
            Row(
                modifier = if (expandRows) Modifier.fillMaxWidth().weight(1f) else Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                pair.forEach { entry ->
                    LocalCategoryCard(
                        entry = entry,
                        onClick = { onOpenSecondary(entry.target) },
                        expandHeight = expandRows,
                        modifier = if (expandRows) Modifier.weight(1f).fillMaxHeight() else Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocalCategoryCard(
    entry: LocalCategoryEntry,
    onClick: () -> Unit,
    expandHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val interaction = remember { MutableInteractionSource() }

    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        val (badgeBg, badgeTint) = when (entry.target) {
            0 -> scheme.primaryContainer to scheme.onPrimaryContainer
            1 -> scheme.secondaryContainer to scheme.onSecondaryContainer
            2 -> scheme.tertiaryContainer to scheme.onTertiaryContainer
            else -> scheme.primary.copy(alpha = if (scheme.dark) 0.22f else 0.14f) to scheme.primary
        }
        Row(
            modifier = modifier
                .pressScaleInDraw(interaction)
                .clip(RoundedCornerShape(20.dp))
                .background(scheme.surfaceContainerHigh)
                .clickable(
                    interactionSource = interaction,
                    indication = LocalIndication.current,
                    onClick = onClick,
                )
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = entry.icon,
                    contentDescription = null,
                    modifier = Modifier.size(19.dp),
                    colorFilter = ColorFilter.tint(badgeTint),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    color = scheme.onSurface,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = entry.badge,
                    color = scheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                )
            }
        }
    } else {
        val colors = MiuixTheme.colorScheme
        val isDark = colors.surface.luminance() < 0.5f
        val badgeBg = colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
        SeamlessCard(
            modifier = modifier.pressScaleInDraw(interaction),
            cornerRadius = 18.dp,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(color = colors.surfaceContainer),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (expandHeight) Modifier.fillMaxHeight() else Modifier)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = onClick,
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(11.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        imageVector = entry.icon,
                        contentDescription = null,
                        modifier = Modifier.size(19.dp),
                        colorFilter = ColorFilter.tint(colors.primary),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = entry.title,
                        color = colors.onSurface,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = entry.badge,
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 1.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LocalRecentAlbumsRow(
    albums: List<MusicCollection>,
    onOpenAlbum: (MusicCollection) -> Unit,
    onViewAllAlbums: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (albums.isEmpty()) return
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val isTablet = LocalAuraLayout.current.tablet
    val cardWidth = if (isTablet) 132.dp else 118.dp
    val titleColor: Color
    val subColor: Color
    val accentColor: Color
    val containerColor: Color
    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        titleColor = scheme.onSurface
        subColor = scheme.onSurfaceVariant
        accentColor = scheme.primary
        containerColor = scheme.surfaceContainer
    } else {
        val colors = MiuixTheme.colorScheme
        titleColor = colors.onSurface
        subColor = colors.onSurfaceVariantSummary
        accentColor = colors.primary
        containerColor = colors.surfaceContainer
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = tr("local_recent_albums", "最近专辑"),
                color = titleColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = tr("view_all", "查看全部"),
                color = accentColor,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(onClick = onViewAllAlbums)
                    .padding(horizontal = 6.dp, vertical = 3.dp),
            )
        }
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(albums, key = { it.key }) { album ->
                val interaction = remember { MutableInteractionSource() }
                val seamlessSource = rememberSeamlessCardSource(
                    cornerRadius = 14.dp,
                    containerColor = containerColor,
                )
                Column(
                    modifier = Modifier
                        .width(cardWidth)
                        .pressScaleInDraw(interaction)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(
                            interactionSource = interaction,
                            indication = if (isMaterial) LocalIndication.current else null,
                        ) {
                            seamlessSource.runClick { onOpenAlbum(album) }
                        },
                ) {
                    Artwork(
                        uri = album.artwork,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f)
                            .then(seamlessSource?.modifier ?: Modifier),
                        cornerRadius = 14.dp,
                        requestSize = 256,
                        useLocalThumbnail = true,
                    )
                    Text(
                        text = album.title,
                        color = titleColor,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 7.dp),
                    )
                    Text(
                        text = album.subtitle.ifBlank { tr("unknown_artist", "未知艺术家") },
                        color = subColor,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
internal fun LocalAllSongsHeader(
    songCount: Int,
    selectionMode: Boolean,
    onShufflePlay: () -> Unit = {},
    currentSort: SongSort? = null,
    onSelectSort: ((SongSort) -> Unit)? = null,
    filterActive: Boolean = false,
    onToggleFilter: (() -> Unit)? = null,
    canLocatePlaying: Boolean = false,
    onLocatePlaying: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val colors = MiuixTheme.colorScheme
    val isDark = colors.surface.luminance() < 0.5f
    val titleColor: Color
    val badgeBg: Color
    val badgeText: Color
    val pillBg: Color
    val pillText: Color
    val iconSurfaceBg: Color
    val iconTint: Color
    val activeIconBg: Color
    val activeIconTint: Color
    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        titleColor = scheme.onSurface
        badgeBg = scheme.secondaryContainer
        badgeText = scheme.onSecondaryContainer
        pillBg = scheme.surfaceContainerHigh
        pillText = scheme.onSurface
        iconSurfaceBg = scheme.surfaceContainerHigh
        iconTint = scheme.onSurfaceVariant
        activeIconBg = scheme.primaryContainer
        activeIconTint = scheme.primary
    } else {
        titleColor = colors.onSurface
        badgeBg = colors.onSurface.copy(alpha = if (isDark) 0.12f else 0.08f)
        badgeText = colors.onSurfaceVariantSummary
        pillBg = colors.onSurface.copy(alpha = if (isDark) 0.10f else 0.06f)
        pillText = colors.onSurface
        iconSurfaceBg = colors.onSurface.copy(alpha = if (isDark) 0.10f else 0.06f)
        iconTint = colors.onSurfaceVariantSummary
        activeIconBg = colors.primary.copy(alpha = if (isDark) 0.22f else 0.12f)
        activeIconTint = colors.primary
    }
    val hasCluster = (currentSort != null && onSelectSort != null) || onToggleFilter != null || (canLocatePlaying && onLocatePlaying != null)

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f, fill = false),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = tr("all_songs", "全部歌曲"),
                color = titleColor,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = songCount.toString(),
                    color = badgeText,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        if (!selectionMode && (songCount > 0 || filterActive)) {
            if (hasCluster) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 8.dp),
                ) {
                    if (canLocatePlaying && onLocatePlaying != null) {
                        val locateInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .pressScaleInDraw(locateInteraction)
                                .clip(CircleShape)
                                .background(iconSurfaceBg)
                                .clickable(
                                    interactionSource = locateInteraction,
                                    indication = if (isMaterial) LocalIndication.current else null,
                                    onClick = onLocatePlaying,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                imageVector = LocalLocatePlayingIcon,
                                contentDescription = tr("locate_playing", "定位当前播放"),
                                modifier = Modifier.size(16.dp),
                                colorFilter = ColorFilter.tint(activeIconTint),
                            )
                        }
                    }
                    if (onToggleFilter != null) {
                        val filterInteraction = remember { MutableInteractionSource() }
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .pressScaleInDraw(filterInteraction)
                                .clip(CircleShape)
                                .background(if (filterActive) activeIconBg else iconSurfaceBg)
                                .clickable(
                                    interactionSource = filterInteraction,
                                    indication = if (isMaterial) LocalIndication.current else null,
                                    onClick = onToggleFilter,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                imageVector = MiuixIcons.Symbol.Search.toImageVector(),
                                contentDescription = tr("quick_filter", "快速筛选"),
                                modifier = Modifier.size(15.dp),
                                colorFilter = ColorFilter.tint(if (filterActive) activeIconTint else iconTint),
                            )
                        }
                    }
                    if (currentSort != null && onSelectSort != null && songCount > 0) {
                        val sortItems = remember(currentSort, onSelectSort) {
                            SongSort.entries.map { sort ->
                                DropdownItem(
                                    text = songSortLabel(sort),
                                    selected = sort == currentSort,
                                    onClick = { onSelectSort(sort) },
                                )
                            }
                        }
                        GlassIconDropdownMenu(
                            entry = DropdownEntry(items = sortItems),
                            backdrop = LocalToolbarBackdrop.current,
                            maxHeight = 360.dp,
                            trigger = { onClick, enabled ->
                                val sortInteraction = remember { MutableInteractionSource() }
                                Row(
                                    modifier = Modifier
                                        .height(32.dp)
                                        .alpha(if (enabled) 1f else 0.5f)
                                        .pressScaleInDraw(sortInteraction)
                                        .clip(CircleShape)
                                        .background(pillBg)
                                        .clickable(
                                            enabled = enabled,
                                            interactionSource = sortInteraction,
                                            indication = if (isMaterial) LocalIndication.current else null,
                                            onClick = onClick,
                                        )
                                        .padding(horizontal = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Image(
                                        imageVector = MiuixIcons.Symbol.Sort1.toImageVector(),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        colorFilter = ColorFilter.tint(activeIconTint),
                                    )
                                    Text(
                                        text = songSortLabel(currentSort),
                                        color = pillText,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            },
                        )
                    }
                }
            } else if (songCount > 0) {
                val interaction = remember { MutableInteractionSource() }
                Row(
                    modifier = Modifier
                        .pressScaleInDraw(interaction)
                        .clip(CircleShape)
                        .background(activeIconBg)
                        .clickable(
                            interactionSource = interaction,
                            indication = if (isMaterial) LocalIndication.current else null,
                            onClick = onShufflePlay,
                        )
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_player_shuffle),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        colorFilter = ColorFilter.tint(activeIconTint),
                    )
                    Text(
                        text = tr("shuffle_short", "随机"),
                        color = activeIconTint,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
internal fun LocalQuickFilterBar(
    query: String,
    onQueryChange: (String) -> Unit,
    resultCount: Int,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val focusManager = LocalFocusManager.current
    val containerColor: Color
    val textColor: Color
    val hintColor: Color
    val accentColor: Color
    val badgeBg: Color
    val badgeText: Color
    val shape: androidx.compose.ui.graphics.Shape
    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        containerColor = scheme.surfaceContainerHigh
        textColor = scheme.onSurface
        hintColor = scheme.onSurfaceVariant
        accentColor = scheme.primary
        badgeBg = scheme.secondaryContainer
        badgeText = scheme.onSecondaryContainer
        shape = CircleShape
    } else {
        val colors = MiuixTheme.colorScheme
        val isDark = colors.surface.luminance() < 0.5f
        containerColor = colors.surfaceContainer
        textColor = colors.onSurface
        hintColor = colors.onSurfaceVariantSummary
        accentColor = colors.primary
        badgeBg = colors.onSurface.copy(alpha = if (isDark) 0.12f else 0.08f)
        badgeText = colors.onSurfaceVariantSummary
        shape = RoundedCornerShape(14.dp)
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(shape)
            .background(containerColor)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            imageVector = MiuixIcons.Symbol.Search.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            colorFilter = ColorFilter.tint(if (query.isNotBlank()) accentColor else hintColor),
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            singleLine = true,
            textStyle = MiuixTheme.textStyles.body2.copy(color = textColor, fontSize = 14.sp),
            cursorBrush = SolidColor(accentColor),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = tr("local_quick_filter_hint", "筛选歌名、歌手或专辑"),
                            color = hintColor,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    inner()
                }
            },
        )
        if (query.isNotBlank()) {
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(badgeBg)
                    .padding(horizontal = 7.dp, vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = resultCount.toString(),
                    color = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
        if (query.isNotEmpty()) {
            val clearInteraction = remember { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .size(26.dp)
                    .pressScaleInDraw(clearInteraction)
                    .clip(CircleShape)
                    .clickable(
                        interactionSource = clearInteraction,
                        indication = if (isMaterial) LocalIndication.current else null,
                        onClick = onClear,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    imageVector = MiuixIcons.Symbol.Close1.toImageVector(),
                    contentDescription = tr("clear", "清空"),
                    modifier = Modifier.size(15.dp),
                    colorFilter = ColorFilter.tint(hintColor),
                )
            }
        }
    }
}
