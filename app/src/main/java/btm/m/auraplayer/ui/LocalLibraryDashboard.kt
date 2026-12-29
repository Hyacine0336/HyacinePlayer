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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.R
import btm.m.auraplayer.data.MusicCollection
import btm.m.auraplayer.data.Song
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Album2
import top.yukonga.miuix.kmp.icon.symbol.BookmarkSelected
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Immutable
internal data class LocalLibrarySummary(
    val songCount: Int,
    val albumCount: Int,
    val artistCount: Int,
    val recentAlbums: List<MusicCollection>,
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
        for (song in songs) {
            val albumKey = "${song.volume}:${song.albumId}:${song.album}"
            albumGroups.getOrPut(albumKey) { ArrayList() }.add(song)
            artistKeys.add("${song.volume}:${song.artistId}:${song.artist}")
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
        LocalLibrarySummary(
            songCount = songs.size,
            albumCount = albumGroups.size,
            artistCount = artistKeys.size,
            recentAlbums = recentAlbums,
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
    modifier: Modifier = Modifier,
) {
    val isTablet = LocalAuraLayout.current.tablet
    if (isTablet) {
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
                playEnabled = playEnabled,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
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
                playEnabled = playEnabled,
                onPlayAll = onPlayAll,
                onShufflePlay = onShufflePlay,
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
internal fun LocalOverviewHeroCard(
    songCount: Int,
    albumCount: Int,
    artistCount: Int,
    downloadedCount: Int,
    playEnabled: Boolean,
    onPlayAll: () -> Unit,
    onShufflePlay: () -> Unit,
    expandHeight: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val baseStats = tr("local_overview_stats", "共 %d 首歌曲 · %d 张专辑 · %d 位歌手")
        .format(songCount, albumCount, artistCount)
    val statsText = if (downloadedCount > 0) {
        baseStats + tr("local_overview_downloaded_suffix", " · 已下载 %d 首").format(downloadedCount)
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
        Column(
            modifier = modifier
                .clip(RoundedCornerShape(24.dp))
                .background(scheme.primaryContainer)
                .padding(18.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(scheme.primary.copy(alpha = if (scheme.dark) 0.22f else 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            imageVector = MiuixIcons.Symbol.Music1.toImageVector(),
                            contentDescription = null,
                            modifier = Modifier.size(19.dp),
                            colorFilter = ColorFilter.tint(scheme.primary),
                        )
                    }
                    Text(
                        text = tr("local_library", "本地曲库"),
                        color = scheme.onPrimaryContainer,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = statsText,
                    color = scheme.onPrimaryContainer.copy(alpha = 0.78f),
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp),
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
            insideMargin = PaddingValues(18.dp),
            colors = CardDefaults.defaultColors(color = tintedSurface),
        ) {
            Column(
                modifier = if (expandHeight) Modifier.fillMaxHeight() else Modifier,
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(badgeBg),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                imageVector = MiuixIcons.Symbol.Music1.toImageVector(),
                                contentDescription = null,
                                modifier = Modifier.size(19.dp),
                                colorFilter = ColorFilter.tint(colors.primary),
                            )
                        }
                        Text(
                            text = tr("local_library", "本地曲库"),
                            color = colors.onSurface,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = statsText,
                        color = colors.onSurfaceVariantSummary,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 14.dp),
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
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .height(44.dp)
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
    onShufflePlay: () -> Unit,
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
    if (isMaterial) {
        val scheme = rememberActiveExpressiveScheme()
        titleColor = scheme.onSurface
        badgeBg = scheme.secondaryContainer
        badgeText = scheme.onSecondaryContainer
        pillBg = scheme.surfaceContainerHigh
        pillText = scheme.primary
    } else {
        titleColor = colors.onSurface
        badgeBg = colors.onSurface.copy(alpha = if (isDark) 0.12f else 0.08f)
        badgeText = colors.onSurfaceVariantSummary
        pillBg = colors.primary.copy(alpha = if (isDark) 0.18f else 0.10f)
        pillText = colors.primary
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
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
        if (!selectionMode && songCount > 0) {
            val interaction = remember { MutableInteractionSource() }
            Row(
                modifier = Modifier
                    .pressScaleInDraw(interaction)
                    .clip(CircleShape)
                    .background(pillBg)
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
                    colorFilter = ColorFilter.tint(pillText),
                )
                Text(
                    text = tr("shuffle_short", "随机"),
                    color = pillText,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                )
            }
        }
    }
}
