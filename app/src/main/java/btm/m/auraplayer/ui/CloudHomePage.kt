// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberOverscrollEffect
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.ListeningSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import btm.m.auraplayer.ui.player.homePressBloom
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.R
import btm.m.auraplayer.data.CatalogAlbum
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.CloudHomeItem
import btm.m.auraplayer.data.HomeBackgroundStyle
import btm.m.auraplayer.data.HomeBannerTarget
import btm.m.auraplayer.data.HomeSectionTarget
import btm.m.auraplayer.data.LocalBannerStyle
import btm.m.auraplayer.data.MusicCollection
import btm.m.auraplayer.data.Song
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur as backdropBlur
import com.kyant.backdrop.effects.vibrancy
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme


@Composable
private fun CloudHomeHeader(
    title: String,
    arrow: Boolean = false,
    accentOverride: Color? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit = {},
) {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        Row(
            Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 2.dp).clip(RoundedCornerShape(14.dp)).clickable(enabled = arrow, onClick = onClick).padding(vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(title, Modifier.weight(1f), color = scheme.onSurface, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            trailing?.invoke()
            if (arrow) Box(
                modifier = Modifier.size(30.dp).clip(CircleShape).background(scheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(16.dp), colorFilter = ColorFilter.tint(accentOverride ?: scheme.onSecondaryContainer))
            }
        }
        return
    }
    Row(
        Modifier.fillMaxWidth().padding(vertical = 2.dp).clickable(enabled = arrow, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(title, Modifier.weight(1f), style = MiuixTheme.textStyles.title3, fontWeight = FontWeight.Bold)
        trailing?.invoke()
        if (arrow) Image(MiuixIcons.Symbol.ChevronForward.toImageVector(), null, Modifier.size(22.dp), colorFilter = ColorFilter.tint(accentOverride ?: MiuixTheme.colorScheme.primary))
    }
}

/** 酷狗推荐歌单列表页（首页 / 我的 → 推荐歌单）。 */
@Composable
internal fun KugouRecommendedPage(model: AuraViewModel, padding: PaddingValues) {
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        items(model.kugouRecommended, key = { "kugou-rec-${it.id}" }) { item ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(MiuixTheme.colorScheme.surfaceContainer)
                    .clickable { model.openCloudPlaylist(item) }
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Artwork(item.artwork, Modifier.size(64.dp), cornerRadius = 12.dp)
                Column(Modifier.padding(start = 12.dp).weight(1f)) {
                    Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.SemiBold)
                    if (item.count > 0) {
                        Text(
                            "${item.count} ${tr("song_count", "首歌曲")}",
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            fontSize = 12.sp,
                        )
                    }
                }
                Image(
                    MiuixIcons.Symbol.ChevronForward.toImageVector(),
                    null,
                    Modifier.size(22.dp),
                    colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.primary),
                )
            }
        }
        if (model.kugouRecommended.isEmpty()) item {
            Text(
                tr("no_kugou_playlists", "暂无推荐歌单"),
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(20.dp),
            )
        }
    }
}

private data class CloudSpotlightCard(
    val key: String,
    val eyebrow: String,
    val title: String,
    val artwork: String,
    val onOpen: () -> Unit,
    val onPlay: () -> Unit,
)

private fun androidx.compose.foundation.lazy.LazyListScope.spotlightItems(
    model: AuraViewModel,
    cards: List<CloudSpotlightCard>,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
    cardWidth: Dp = 178.dp,
) {
    // 模型在 item lambda 内传入：只有正在播放的卡片会读取 playing，避免整行随播放状态重组。
    items(cards, key = { it.key }) { card -> CloudSpotlightTile(card, model, bannerTheme, isBlurBg, cardWidth) }
}

/** 酷狗概念版「今日精选」横滑卡：每日推荐、猜你喜欢、新歌速递、榜单与推荐歌单，样式与网易云一致。 */
@Composable
private fun kugouSpotlightCards(model: AuraViewModel, login: () -> Unit): List<CloudSpotlightCard> {
    val today = tr("today_for_you", "今日精选")
    val dailyTitle = tr("daily_recommend", "每日推荐")
    val guessTitle = tr("kugou_guess_for_you", "猜你喜欢")
    val newTitle = tr("new_songs", "新歌速递")
    val chartsTitle = tr("charts", "排行榜")
    val playlistTitle = tr("recommended_playlists", "推荐歌单")
    val loggedIn = model.kugouLoggedIn
    val daily = model.kugouDailySongs
    val guess = model.kugouGuessSongs
    val fresh = model.kugouNewSongs
    val chart = model.kugouCharts.firstOrNull()
    val playlist = model.kugouRecommended.firstOrNull()
    return buildList {
        // 每日推荐（需登录）：未登录时点击去登录，已登录但列表为空时点击重试。
        val dailyArtwork = daily.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
        val dailyAction: () -> Unit = {
            when {
                daily.isNotEmpty() -> Unit
                !loggedIn -> login()
                else -> model.refreshKugouHome(force = true)
            }
        }
        add(
            CloudSpotlightCard(
                key = "kugou-daily",
                eyebrow = today,
                title = dailyTitle,
                artwork = dailyArtwork,
                onOpen = { if (daily.isEmpty()) dailyAction() else model.openKugouDaily() },
                onPlay = { if (daily.isEmpty()) dailyAction() else model.playKugouDaily() },
            )
        )
        // 猜你喜欢：复用酷狗「心动」个性化推荐，本地集合页打开。
        val guessArtwork = guess.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
        add(
            CloudSpotlightCard(
                key = "kugou-guess",
                eyebrow = today,
                title = guessTitle,
                artwork = guessArtwork,
                onOpen = {
                    if (guess.isEmpty()) model.refreshKugouGuess(force = true)
                    else model.openCollection(MusicCollection("kugou:guess", guessTitle, "", guess, guessArtwork))
                },
                onPlay = {
                    if (guess.isEmpty()) model.refreshKugouGuess(force = true) else model.play(guess, 0)
                },
            )
        )
        if (fresh.isNotEmpty()) {
            add(
                CloudSpotlightCard(
                    key = "kugou-new",
                    eyebrow = today,
                    title = newTitle,
                    artwork = fresh.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty(),
                    onOpen = { model.openKugouNew() },
                    onPlay = { model.playKugouNew() },
                )
            )
        }
        if (chart != null) {
            add(
                CloudSpotlightCard(
                    key = "kugou-chart-${chart.id}",
                    eyebrow = today,
                    title = chart.name.ifBlank { chartsTitle },
                    artwork = chart.artwork,
                    onOpen = { model.openKugouChart(chart) },
                    onPlay = { model.playKugouChart(chart) },
                )
            )
        }
        if (playlist != null) {
            add(
                CloudSpotlightCard(
                    key = "kugou-playlist-${playlist.id}",
                    eyebrow = today,
                    title = playlist.name.ifBlank { playlistTitle },
                    artwork = playlist.artwork,
                    onOpen = { model.openCloudPlaylist(playlist) },
                    onPlay = { model.playKugouHomePlaylist(playlist) },
                )
            )
        }
    }
}


@Composable
private fun CloudSpotlightTile(
    card: CloudSpotlightCard,
    model: AuraViewModel,
    bannerTheme: HomeBannerTheme? = null,
    isBlurBg: Boolean = false,
    cardWidth: Dp = 178.dp,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val resolvedTheme = when {
        bannerTheme == null -> null
        bannerTheme.isCustom -> bannerTheme
        else -> rememberHomeBannerTheme(card.artwork).takeIf { it.isCustom }
    }
    val cardColors = if (resolvedTheme != null) {
        val fill = if (isBlurBg) {
            resolvedTheme.cardContainer.copy(alpha = if (dark) 0.72f else 0.78f)
        } else {
            resolvedTheme.cardContainer
        }
        top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(color = fill)
    } else {
        top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors()
    }
    val eyebrowColor = resolvedTheme?.mutedInk ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    val playBgColor = resolvedTheme?.accent ?: MiuixTheme.colorScheme.primary
    val playFgColor = resolvedTheme?.onAccent ?: MiuixTheme.colorScheme.onPrimary

    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = 20.dp,
        containerColor = cardColors.color,
    )
    // 卡片本身不再整体可点：封面/文字区与播放按钮各自独立可点，避免嵌套点击导致播放按钮无响应。
    SeamlessCard(
        modifier = Modifier.width(cardWidth).then(seamlessSource?.modifier ?: Modifier),
        cornerRadius = 20.dp,
        insideMargin = PaddingValues(10.dp),
        colors = cardColors,
        showIndication = false,
    ) {
        Artwork(
            uri = card.artwork,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(13.dp))
                .clickable { seamlessSource.runClick(card.onOpen) },
            cornerRadius = 13.dp,
        )
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 2.dp, end = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { seamlessSource.runClick(card.onOpen) },
            ) {
                Text(
                    text = card.eyebrow,
                    color = eyebrowColor,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = card.title,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val active = model.spotlightPlayingKey == card.key
            val isPaused = active && model.playing
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(32.dp)
                    .homePressBloom(
                        glowColor = playFgColor,
                        pressScale = 1.18f,
                        flashAlpha = 0.45f,
                        onClick = {
                            if (model.spotlightPlayingKey == card.key) model.togglePlayback()
                            else model.playFromSpotlight(card.key) { card.onPlay() }
                        },
                    )
                    .clip(RoundedCornerShape(999.dp))
                    .background(playBgColor),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(if (isPaused) R.drawable.ic_player_pause else R.drawable.ic_player_play),
                    contentDescription = if (isPaused) tr("pause", "暂停") else tr("play", "播放"),
                    modifier = Modifier.size(13.dp),
                    colorFilter = ColorFilter.tint(playFgColor),
                )
            }
        }
    }
}

@Composable
private fun CloudFeatureCard(
    title: String,
    artwork: String,
    modifier: Modifier,
    cornerRadius: Dp = 16.dp,
    onClick: () -> Unit,
) {
    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = cornerRadius,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
    )
    Box(
        modifier
            .then(seamlessSource?.modifier ?: Modifier)
            .clip(RoundedCornerShape(cornerRadius))
            .clickable { seamlessSource.runClick(onClick) },
    ) {
        Artwork(artwork, Modifier.fillMaxSize(), cornerRadius = cornerRadius, adaptIrregular = false)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = .78f)))))
        Text(title, Modifier.align(Alignment.BottomStart).padding(13.dp), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}


@Composable
internal fun CloudHomeBannerCard(
    item: CloudHomeItem,
    modifier: Modifier = Modifier,
    enableGlassBackdrop: Boolean = true,
) {
    val surfaceColor = MiuixTheme.colorScheme.surfaceContainerHigh
    val useGlassBackdrop = enableGlassBackdrop && LocalAdvancedMaterialEnabled.current
    val tagBackdrop = if (useGlassBackdrop) {
        rememberLayerBackdrop {
            drawRect(surfaceColor)
            drawContent()
        }
    } else {
        null
    }
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(surfaceColor),
    ) {
        val badge = item.section.takeIf { it.isNotBlank() }
        val showTitleLine = item.title.isNotBlank() && item.title != badge && item.title.length > 8
        Box(
            Modifier
                .fillMaxSize()
                .then(if (tagBackdrop != null) Modifier.layerBackdrop(tagBackdrop) else Modifier),
        ) {
            Artwork(
                item.artwork,
                Modifier.fillMaxSize(),
                cornerRadius = 18.dp,
            )
            if (showTitleLine) {
                Box(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .height(64.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)))),
                )
            }
        }
        if (showTitleLine) {
            Text(
                text = item.title,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, end = if (badge != null) 76.dp else 14.dp, bottom = 12.dp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontWeight = FontWeight.Bold,
            )
        }
        val tag = badge ?: item.title.takeIf { it.isNotBlank() && !showTitleLine }
        if (tag != null) {
            val tagShape = RoundedCornerShape(999.dp)
            val tagBgModifier = if (tagBackdrop != null) {
                Modifier.drawAppGlassPlainBackdrop(
                    backdrop = tagBackdrop,
                    shape = { tagShape },
                    effects = {
                        vibrancy()
                        backdropBlur(14.dp.toPx())
                    },
                    onDrawSurface = { drawRect(Color.Black.copy(alpha = 0.22f)) },
                )
            } else {
                Modifier.background(Color.Black.copy(alpha = 0.50f), tagShape)
            }
            Box(
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp)
                    .clip(tagShape)
                    .then(tagBgModifier)
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = tag,
                    color = Color.White,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 酷狗概念版首页：头像横幅、每日推荐、新歌速递、推荐歌单、排行榜。 */
@Composable
internal fun KugouHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: Dp,
    onCharts: () -> Unit,
    onOverpull: (Float) -> Unit = {},
) {
    val user = model.kugouAccount
    val settings = model.settings.value
    val bannerConfig = settings.bannerConfig(HomeBannerTarget.KUGOU)
    val styleConfig = bannerConfig.styleConfig(bannerConfig.style)
    val immersiveBanner = (bannerConfig.style == LocalBannerStyle.IMMERSIVE ||
        bannerConfig.style == LocalBannerStyle.IMMERSIVE_GLASS) && immersiveTopPadding > 0.dp
    val layout = LocalAuraLayout.current
    val isTablet = layout.tablet
    val standardCardWidth = if (isTablet) (if (layout.landscape) 168.dp else 160.dp) else 144.dp
    val featuredCardWidth = if (isTablet) (if (layout.landscape) 216.dp else 204.dp) else 186.dp
    val unifiedRowSpacing = 12.dp
    val pageMargin = layout.pageMargin
    val railBleed = LocalRailContentInset.current
    // 列表容器不再整体左避让（否则横滑行会被裁在 Rail 右缘），
    // 改由每一项自己的左侧内距承担，横滑行才有机会伸到 Rail 底下。
    val layoutDirection = LocalLayoutDirection.current
    val pagePadding = if (railBleed <= 0.dp) padding else PaddingValues(
        start = 0.dp,
        top = padding.calculateTopPadding(),
        end = padding.calculateEndPadding(layoutDirection),
        bottom = padding.calculateBottomPadding(),
    )
    val itemHorizontalPadding = (if (immersiveBanner) pageMargin else 0.dp) + railBleed
    // 横滑行向左出血到悬浮导航栏下方：静止时第一项位置不变，只有往左滑才会滑到 Rail 底下。
    val rowContentPadding = PaddingValues(
        start = (if (immersiveBanner) pageMargin else 0.dp) + railBleed,
        end = if (immersiveBanner) pageMargin else 0.dp,
    )
    val coloredBg = immersiveBanner && styleConfig.backgroundStyle != HomeBackgroundStyle.DEFAULT
    val isBlurBg = styleConfig.backgroundStyle == HomeBackgroundStyle.COLOR_BLUR
    val activeBannerTheme = if (coloredBg) rememberHomeBannerTheme(bannerConfig.imagePath) else null
    val recommended = model.kugouRecommended
    val daily = model.kugouDailySongs
    val fresh = model.kugouNewSongs
    // 排序页（HomeOrderPage）写进设置的分区顺序与隐藏项，首页必须按它渲染。
    val kugouHomeLayout = settings.homeLayout(HomeSectionTarget.KUGOU)
    val visibleSections = kugouHomeLayout.order.filter { it !in kugouHomeLayout.hidden }
    var kugouShuffleSeed by remember { mutableIntStateOf(kotlin.random.Random.nextInt()) }
    val kugouShuffleSongs = remember(model.songs, kugouShuffleSeed) { pickShuffleSongs(model.songs, 5, kugouShuffleSeed) }
    val showKugouSkeleton = model.kugouLoading && recommended.isEmpty() && daily.isEmpty() && fresh.isEmpty() && model.kugouCharts.isEmpty()
    val needKugouHome = "daily_radar" in visibleSections || "singles" in visibleSections || "today_pick" in visibleSections
    val needKugouPlaylists = "my_playlists" in visibleSections || "playlists" in visibleSections || "today_pick" in visibleSections
    val needKugouCharts = "charts" in visibleSections || "today_pick" in visibleSections
    val needKugouGuess = "today_pick" in visibleSections
    val needKugouFm = "personal_fm" in visibleSections
    LaunchedEffect(model.kugouLoggedIn, visibleSections) {
        if (needKugouPlaylists && (recommended.isEmpty() || (model.kugouLoggedIn && model.kugouPlaylists.isEmpty()))) model.refreshKugou()
        if (needKugouHome) model.refreshKugouHome()
        if (needKugouCharts) model.refreshKugouCharts()
        if (needKugouGuess) model.refreshKugouGuess()
        if (needKugouFm) model.refreshKugouFmPreview()
    }
    var myPlaylistFilter by remember { mutableIntStateOf(0) }
    val kugouSpotlightCards = kugouSpotlightCards(model, login)
    val listState = rememberLazyListState()
    val immersivePull = rememberImmersiveHomePullState(
        enabled = immersiveBanner,
        atTop = { listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0 },
    )
    val pullReportDensity = LocalDensity.current
    LaunchedEffect(immersivePull) {
        if (immersivePull == null) {
            onOverpull(0f)
            return@LaunchedEffect
        }
        val refPx = with(pullReportDensity) { 150.dp.toPx() }
        snapshotFlow { (immersivePull.pullOffsetPx / refPx).coerceIn(0f, 1f) }.collect(onOverpull)
    }
    DisposableEffect(Unit) { onDispose { onOverpull(0f) } }
    val density = LocalDensity.current
    val profileCollapse = remember(listState, immersiveBanner) {
        derivedStateOf {
            when {
                !immersiveBanner -> 0f
                listState.firstVisibleItemIndex > 0 -> 1f
                else -> (listState.firstVisibleItemScrollOffset / with(density) { 190.dp.toPx() }).coerceIn(0f, 1f)
            }
        }
    }
    Box(Modifier.fillMaxSize()) {
    WheelLazyColumn(
        modifier = pageContentModifier().immersivePullGestureGate(immersivePull) {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
        },
        state = listState,
        contentPadding = pagePadding,
        verticalArrangement = Arrangement.spacedBy(if (isTablet) 18.dp else 14.dp),
        overscrollEffect = immersivePull?.overscrollEffect ?: rememberOverscrollEffect(),
    ) {
        item("kugou_home_welcome") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                HomeProfileHeader(
                    avatarUri = user?.avatar.orEmpty(),
                    displayName = user?.nickname?.takeIf { it.isNotBlank() }
                        ?: model.kugouNickname.takeIf { it.isNotBlank() }
                        ?: tr("kugou_music", "酷狗概念版"),
                    signature = if (user != null && user.userId > 0L) "KG ${user.userId}" else tr("account_manage", "管理账号与连接"),
                    bannerStyle = bannerConfig.style,
                    bannerUri = bannerConfig.imagePath,
                    styleConfig = styleConfig,
                    immersiveTopPadding = immersiveTopPadding,
                    pageMargin = pageMargin,
                    contentStartInset = railBleed,
                    motionPlayMode = bannerConfig.motionPlayMode,
                    pullState = immersivePull,
                    listening = rememberHomeListeningSnapshot(model),
                    onClick = login,
                )
                if (model.kugouLoggedIn) {
                    KugouHomeQuickActionStrip(
                        model = model,
                        contentPadding = rowContentPadding,
                        bannerTheme = activeBannerTheme,
                        isBlurBg = isBlurBg,
                        onCharts = onCharts,
                    )
                } else {
                    Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                        Preference(tr("kugou_login_required", "请先登录酷狗概念版"), tr("account_manage", "管理账号与连接"), onClick = login)
                    }
                }
            }
        }
        if (showKugouSkeleton) item("kugou_home_skeleton") {
            HomeSkeletonPlaceholder(horizontalPadding = itemHorizontalPadding)
        }
        if (!showKugouSkeleton) visibleSections.forEach { sectionId ->
            when (sectionId) {
                "shuffle_pick" -> Unit
                "my_playlists" -> if (model.kugouLoggedIn && model.kugouPlaylists.isNotEmpty()) item("kugou_home_my_playlists") {
                    val liked = model.kugouPlaylists.firstOrNull { it.specialType == 5 }
                    val created = model.kugouPlaylists.filter { it.specialType != 5 && model.isKugouOwnPlaylist(it) }
                    val collected = model.kugouPlaylists.filter { it.specialType != 5 && !model.isKugouOwnPlaylist(it) }
                    val bothKinds = created.isNotEmpty() && collected.isNotEmpty()
                    val activeFilter = if (bothKinds) myPlaylistFilter else 0
                    val otherPlaylists = when (activeFilter) {
                        1 -> created.map { it to true }
                        2 -> collected.map { it to false }
                        else -> created.map { it to true } + collected.map { it to false }
                    }
                    val countColor = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
                        rememberActiveExpressiveScheme().onSurfaceVariant
                    } else {
                        MiuixTheme.colorScheme.onSurfaceVariantSummary
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("my_playlists", "我的歌单"),
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                trailing = {
                                    Text(
                                        text = tr("playlist_total_count", "共 %d 个").format(model.kugouPlaylists.size),
                                        color = countColor,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                    )
                                },
                            )
                        }
                        if (liked != null) {
                            KugouHomeLikedPlaylistCard(
                                playlist = liked,
                                bannerTheme = activeBannerTheme,
                                isBlurBg = isBlurBg,
                                modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                                onClick = { model.openCloudPlaylist(liked) },
                                onPlay = { model.playKugouHomePlaylist(liked) },
                            )
                        }
                        if (bothKinds) {
                            KugouPlaylistFilterRow(
                                selectedIndex = activeFilter,
                                bannerTheme = activeBannerTheme,
                                isBlurBg = isBlurBg,
                                contentPadding = rowContentPadding,
                                onSelect = { myPlaylistFilter = it },
                            )
                        }
                        if (otherPlaylists.isNotEmpty()) {
                            LazyRow(
                                contentPadding = rowContentPadding,
                                horizontalArrangement = Arrangement.spacedBy(unifiedRowSpacing),
                            ) {
                                items(
                                    items = otherPlaylists,
                                    key = { (playlist, isOwn) -> "${if (isOwn) "own" else "col"}_${playlist.id}" },
                                ) { (playlist, isOwn) ->
                                    KugouHomeMyPlaylistCard(
                                        playlist = playlist,
                                        isOwn = isOwn,
                                        cardWidth = standardCardWidth,
                                        onClick = { model.openCloudPlaylist(playlist) },
                                    )
                                }
                            }
                        }
                    }
                }
                "personal_fm" -> item("kugou_personal_fm") {
                    val fmActive = model.roamingActiveProvider != null
                    val fmPreview: Song = model.kugouFmPreviewSong
                        ?: (if (fmActive) model.current else null) ?: return@item
                    val fmSong = if (fmActive) model.current ?: fmPreview else fmPreview
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(tr("personal_fm", "私人FM"))
                        }
                        PersonalFmGlassCard(
                            model = model,
                            song = fmSong,
                            fmActive = fmActive,
                            modifier = Modifier.padding(horizontal = itemHorizontalPadding),
                            onStart = { model.startKugouRoamingMode() },
                        )
                    }
                }
                "today_pick" -> item("kugou_home_today_pick") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("today_for_you", "今日精选"),
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                            )
                        }
                        LazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(unifiedRowSpacing)) {
                            spotlightItems(model, kugouSpotlightCards, activeBannerTheme, isBlurBg, cardWidth = featuredCardWidth)
                        }
                    }
                }
                "daily_radar" -> if (daily.isNotEmpty()) item("kugou_home_daily") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("daily_recommend", "每日推荐"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                onClick = { model.openKugouDaily() },
                            )
                        }
                        LazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(unifiedRowSpacing)) {
                            items(daily.take(20), key = { it.key }) { song ->
                                KugouHomeSongCard(song, cardWidth = standardCardWidth) { model.playFromListTap(daily, daily.indexOf(song)) }
                            }
                        }
                    }
                }

                "singles" -> if (fresh.isNotEmpty()) item("kugou_home_new") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("new_songs", "新歌速递"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                                onClick = { model.openKugouNew() },
                            )
                        }
                        LazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(unifiedRowSpacing)) {
                            items(fresh.take(20), key = { it.key }) { song ->
                                KugouHomeSongCard(song, cardWidth = standardCardWidth) { model.playFromListTap(fresh, fresh.indexOf(song)) }
                            }
                        }
                    }
                }

                "playlists" -> if (recommended.isNotEmpty()) item("kugou_home_playlists") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("recommended_playlists", "推荐歌单"),
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent,
                            )
                        }
                        LazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(unifiedRowSpacing)) {
                            items(recommended.take(12), key = { it.id }) { playlist ->
                                CloudFeatureCard(
                                    title = playlist.name,
                                    artwork = playlist.artwork,
                                    modifier = Modifier.width(standardCardWidth).height(standardCardWidth),
                                    cornerRadius = 16.dp,
                                ) { model.openCloudPlaylist(playlist) }
                            }
                        }
                    }
                }

                "charts" -> item("kugou_home_charts") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                            CloudHomeHeader(
                                tr("charts", "排行榜"), arrow = true,
                                accentOverride = activeBannerTheme?.takeIf { it.isCustom }?.accent, onClick = onCharts,
                            )
                        }
                        val charts = model.kugouCharts.take(4)
                        if (charts.isNotEmpty()) {
                            CloudHomeChartsRow(
                                charts = charts.map { it.toChartCard(model) },
                                contentPadding = rowContentPadding,
                                bannerTheme = activeBannerTheme,
                                isBlurBg = isBlurBg,
                                cardWidth = featuredCardWidth,
                            )
                        } else if (model.kugouChartsLoading || model.kugouChartsFailed) {
                            Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                                CloudPagingFooter(model.kugouChartsLoading, model.kugouChartsFailed) { model.refreshKugouCharts(force = true) }
                            }
                        }
                    }
                }
            }
        }
        if (!showKugouSkeleton && recommended.isEmpty() && daily.isEmpty() && fresh.isEmpty() && (model.kugouLoading || model.kugouFailed)) {
            item("kugou_home_loading") {
                Box(Modifier.padding(horizontal = itemHorizontalPadding)) {
                    CloudPagingFooter(model.kugouLoading, model.kugouFailed, model::refreshKugou)
                }
            }
        }
    }
    }
}

/**
 * 首页歌曲卡的无涟漪点击：深色主题下系统涟漪是白色，点卡片会闪出一块白底。
 * 这里关掉指示层（indication = null）消除白闪，但不像纯 indication = null 那样点下去毫无反馈——
 * 复用全局的 pressScaleInDraw 做按压缩放弹簧（走 draw 阶段，不建离屏图层、不触发整行重组），
 * 点击、长按与无障碍语义仍与普通 clickable 一致。
 */
@Composable
private fun Modifier.cardPressClickable(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    return this
        .pressScaleInDraw(interaction)
        .clickable(interactionSource = interaction, indication = null, onClick = onClick)
}

@Composable
private fun KugouHomeQuickActionStrip(
    model: AuraViewModel,
    contentPadding: PaddingValues,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
    onCharts: () -> Unit,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val scheme = if (isMaterial) rememberActiveExpressiveScheme() else null
    val dark = (scheme?.surface ?: MiuixTheme.colorScheme.surface).luminance() < 0.5f
    val customTheme = bannerTheme?.takeIf { it.isCustom }
    val fill = when {
        customTheme != null -> if (isBlurBg) {
            customTheme.cardContainer.copy(alpha = if (dark) 0.72f else 0.78f)
        } else {
            customTheme.cardContainer
        }
        isMaterial && scheme != null -> scheme.surfaceContainerLow
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    val borderColor = if (customTheme != null) {
        customTheme.accent.copy(alpha = if (dark) 0.22f else 0.16f)
    } else {
        (scheme?.outlineVariant ?: MiuixTheme.colorScheme.outline).copy(alpha = if (dark) 0.20f else 0.14f)
    }
    val iconTint = customTheme?.accent ?: (scheme?.primary ?: MiuixTheme.colorScheme.primary)
    val labelColor = scheme?.onSurface ?: MiuixTheme.colorScheme.onSurface
    val guessTitle = tr("kugou_guess_for_you", "猜你喜欢")
    val pillShape = RoundedCornerShape(999.dp)

    LazyRow(
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item("qa_daily") {
            KugouQuickActionPill(
                label = tr("daily_recommend", "每日推荐"),
                fill = fill,
                borderColor = borderColor,
                labelColor = labelColor,
                shape = pillShape,
                icon = {
                    Image(
                        imageVector = MiuixIcons.Symbol.Notes.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        colorFilter = ColorFilter.tint(iconTint),
                    )
                },
                onClick = {
                    if (model.kugouDailySongs.isEmpty()) model.refreshKugouHome(force = true)
                    else model.openKugouDaily()
                },
            )
        }
        item("qa_roaming") {
            KugouQuickActionPill(
                label = tr("personal_roaming", "私人漫游"),
                fill = fill,
                borderColor = borderColor,
                labelColor = labelColor,
                shape = pillShape,
                icon = {
                    Image(
                        painter = painterResource(R.drawable.ic_player_roaming),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        colorFilter = ColorFilter.tint(iconTint),
                    )
                },
                onClick = { model.startKugouRoamingMode() },
            )
        }
        item("qa_guess") {
            KugouQuickActionPill(
                label = guessTitle,
                fill = fill,
                borderColor = borderColor,
                labelColor = labelColor,
                shape = pillShape,
                icon = {
                    Image(
                        painter = painterResource(R.drawable.ic_player_heartbeat),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        colorFilter = ColorFilter.tint(iconTint),
                    )
                },
                onClick = {
                    val guess = model.kugouGuessSongs
                    if (guess.isEmpty()) model.refreshKugouGuess(force = true)
                    else {
                        val guessArtwork = guess.firstOrNull { it.artwork.isNotBlank() }?.artwork.orEmpty()
                        model.openCollection(MusicCollection("kugou:guess", guessTitle, "", guess, guessArtwork))
                    }
                },
            )
        }
        item("qa_charts") {
            KugouQuickActionPill(
                label = tr("charts", "排行榜"),
                fill = fill,
                borderColor = borderColor,
                labelColor = labelColor,
                shape = pillShape,
                icon = {
                    Image(
                        painter = painterResource(R.drawable.ic_player_queue),
                        contentDescription = null,
                        modifier = Modifier.size(15.dp),
                        colorFilter = ColorFilter.tint(iconTint),
                    )
                },
                onClick = onCharts,
            )
        }
    }
}

@Composable
private fun KugouQuickActionPill(
    label: String,
    fill: Color,
    borderColor: Color,
    labelColor: Color,
    shape: RoundedCornerShape,
    icon: @Composable () -> Unit,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .pressScaleInDraw(interaction)
            .clip(shape)
            .background(fill)
            .border(0.75.dp, borderColor, shape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        icon()
        Text(
            text = label,
            color = labelColor,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun KugouPlaylistFilterRow(
    selectedIndex: Int,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
    contentPadding: PaddingValues,
    onSelect: (Int) -> Unit,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val scheme = if (isMaterial) rememberActiveExpressiveScheme() else null
    val dark = (scheme?.surface ?: MiuixTheme.colorScheme.surface).luminance() < 0.5f
    val customTheme = bannerTheme?.takeIf { it.isCustom }
    val activeBg = customTheme?.accent ?: (scheme?.secondaryContainer ?: MiuixTheme.colorScheme.primary)
    val activeFg = customTheme?.onAccent ?: (scheme?.onSecondaryContainer ?: MiuixTheme.colorScheme.onPrimary)
    val inactiveBg = when {
        customTheme != null -> if (isBlurBg) {
            customTheme.cardContainer.copy(alpha = if (dark) 0.58f else 0.68f)
        } else {
            customTheme.cardContainer.copy(alpha = 0.72f)
        }
        isMaterial && scheme != null -> scheme.surfaceContainerLow
        else -> MiuixTheme.colorScheme.surfaceContainer
    }
    val inactiveFg = customTheme?.mutedInk ?: (scheme?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary)
    val labels = listOf(
        tr("all", "全部"),
        tr("created_short", "自建"),
        tr("collected_short", "收藏"),
    )
    val shape = RoundedCornerShape(999.dp)
    val renderPill: @Composable (Int, String, Modifier) -> Unit = { index, label, itemModifier ->
        val selected = index == selectedIndex
        val interaction = remember { MutableInteractionSource() }
        Box(
            modifier = itemModifier
                .pressScaleInDraw(interaction)
                .clip(shape)
                .background(if (selected) activeBg else inactiveBg)
                .clickable(interactionSource = interaction, indication = null) { onSelect(index) }
                .padding(horizontal = 12.dp, vertical = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                color = if (selected) activeFg else inactiveFg,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
    if (LocalAuraLayout.current.tablet) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(contentPadding),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            labels.forEachIndexed { index, label ->
                renderPill(index, label, Modifier.weight(1f))
            }
        }
    } else {
        LazyRow(
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(labels) { index, label ->
                renderPill(index, label, Modifier)
            }
        }
    }
}

@Composable
private fun KugouHomeSongCard(song: Song, cardWidth: Dp = 132.dp, onClick: () -> Unit) {
    Column(Modifier.width(cardWidth).cardPressClickable(onClick = onClick)) {
        Artwork(song.artwork, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 16.dp, requestSize = 256)
        Text(song.title, Modifier.padding(top = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MiuixTheme.textStyles.body2)
        Text(song.artist, color = MiuixTheme.colorScheme.onSurfaceVariantSummary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun KugouHomeLikedPlaylistCard(
    playlist: CloudPlaylist,
    bannerTheme: HomeBannerTheme?,
    isBlurBg: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onPlay: () -> Unit = onClick,
) {
    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val scheme = if (isMaterial) rememberActiveExpressiveScheme() else null
    val dark = (scheme?.surface ?: MiuixTheme.colorScheme.surface).luminance() < 0.5f
    val customTheme = bannerTheme?.takeIf { it.isCustom }
    val accent = customTheme?.accent ?: (scheme?.primary ?: MiuixTheme.colorScheme.primary)
    val onAccent = customTheme?.onAccent ?: (scheme?.onPrimary ?: MiuixTheme.colorScheme.onPrimary)
    val subtitleText = if (playlist.count > 0) {
        "${playlist.count} ${tr("song_count", "首歌曲")}"
    } else {
        tr("kugou_liked_sync_hint", "酷狗红心同步")
    }
    val interaction = remember { MutableInteractionSource() }
    val rowContent: @Composable RowScope.(Color, Color) -> Unit = { titleColor, subtitleColor ->
        Artwork(
            uri = playlist.artwork,
            modifier = Modifier.size(68.dp),
            cornerRadius = 15.dp,
            requestSize = 256,
        )
        Spacer(Modifier.width(14.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = tr("liked_songs", "我喜欢的音乐"),
                color = titleColor,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitleText,
                color = subtitleColor,
                fontSize = 12.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(
            modifier = Modifier
                .size(38.dp)
                .homePressBloom(
                    glowColor = onAccent,
                    pressScale = 1.15f,
                    flashAlpha = 0.40f,
                    onClick = onPlay,
                )
                .clip(CircleShape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = MiuixIcons.Symbol.Play.toImageVector(),
                contentDescription = tr("play", "播放"),
                modifier = Modifier.size(16.dp),
                colorFilter = ColorFilter.tint(onAccent),
            )
        }
    }
    if (isMaterial && scheme != null) {
        val baseContainer = customTheme?.cardContainer ?: scheme.primaryContainer
        val containerColor = if (isBlurBg && customTheme != null) {
            baseContainer.copy(alpha = if (dark) 0.78f else 0.84f)
        } else {
            baseContainer
        }
        val titleColor = if (customTheme != null) MiuixTheme.colorScheme.onSurface else scheme.onPrimaryContainer
        val subtitleColor = customTheme?.mutedInk ?: scheme.onPrimaryContainer.copy(alpha = 0.74f)
        val seamlessSource = rememberSeamlessCardSource(
            cornerRadius = 22.dp,
            containerColor = containerColor,
        )
        Row(
            modifier = modifier
                .fillMaxWidth()
                .then(seamlessSource?.modifier ?: Modifier)
                .pressScaleInDraw(interaction)
                .clip(RoundedCornerShape(22.dp))
                .background(containerColor)
                .clickable(interactionSource = interaction, indication = null) {
                    seamlessSource.runClick(onClick)
                }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            rowContent(titleColor, subtitleColor)
        }
    } else {
        val baseSurface = MiuixTheme.colorScheme.surfaceContainer
        val tintedContainer = customTheme?.cardContainer
            ?: lerpColorAmount(baseSurface, accent, if (dark) 0.16f else 0.10f)
        val containerColor = if (isBlurBg && customTheme != null) {
            tintedContainer.copy(alpha = if (dark) 0.72f else 0.78f)
        } else {
            tintedContainer
        }
        val subtitleColor = customTheme?.mutedInk ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
        val cardColors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(color = containerColor)
        val seamlessSource = rememberSeamlessCardSource(
            cornerRadius = 22.dp,
            containerColor = cardColors.color,
        )
        SeamlessCard(
            modifier = modifier
                .fillMaxWidth()
                .then(seamlessSource?.modifier ?: Modifier)
                .pressScaleInDraw(interaction)
                .clickable(interactionSource = interaction, indication = null) {
                    seamlessSource.runClick(onClick)
                },
            cornerRadius = 22.dp,
            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            colors = cardColors,
            showIndication = false,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowContent(MiuixTheme.colorScheme.onSurface, subtitleColor)
            }
        }
    }
}

@Composable
private fun KugouHomeMyPlaylistCard(
    playlist: CloudPlaylist,
    isOwn: Boolean,
    cardWidth: Dp,
    onClick: () -> Unit,
) {
    val seamlessSource = rememberSeamlessCardSource(
        cornerRadius = 16.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
    )
    val interaction = remember { MutableInteractionSource() }
    val subtitle = if (isOwn) {
        if (playlist.count > 0) tr("own_playlist_count", "自建 · %d 首").format(playlist.count)
        else tr("created_playlists", "自建歌单")
    } else {
        if (playlist.count > 0) tr("collected_playlist_count", "收藏 · %d 首").format(playlist.count)
        else tr("collected_playlists", "收藏歌单")
    }
    val subtitleColor = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        rememberActiveExpressiveScheme().onSurfaceVariant
    } else {
        MiuixTheme.colorScheme.onSurfaceVariantSummary
    }
    Column(
        modifier = Modifier
            .width(cardWidth)
            .then(seamlessSource?.modifier ?: Modifier)
            .pressScaleInDraw(interaction)
            .clickable(interactionSource = interaction, indication = null) {
                seamlessSource.runClick(onClick)
            },
    ) {
        Artwork(
            uri = playlist.artwork,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            cornerRadius = 16.dp,
            requestSize = 256,
        )
        Text(
            text = playlist.name,
            modifier = Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            text = subtitle,
            color = subtitleColor,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ── 首页新分区：私人FM 提取色玻璃卡 / 随手播放推荐卡 / 骨架屏 ─────────────────────

/** 从本地歌库按随机种子抽 [count] 首（只做 O(count) 的索引抽样，不复制整张列表）。 */
private fun pickShuffleSongs(songs: List<Song>, count: Int, seed: Int): List<Song> {
    if (songs.size <= count) return songs
    val random = kotlin.random.Random(seed)
    val picked = LinkedHashSet<Int>(count)
    while (picked.size < count) picked.add(random.nextInt(songs.size))
    return picked.map { songs[it] }
}

/** 随手播放推荐卡：横向 5 首随机本地歌，标题栏带「换一批」。 */
@Composable
private fun ShufflePickSection(
    songs: List<Song>,
    model: AuraViewModel,
    horizontalPadding: Dp,
    rowContentPadding: PaddingValues,
    showTitle: Boolean,
    accentOverride: Color?,
    onShuffle: () -> Unit,
) {
    if (songs.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (showTitle) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = horizontalPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f)) {
                    CloudHomeHeader(tr("shuffle_pick", "随手播放"), accentOverride = accentOverride)
                }
                IconButton(onClick = onShuffle, modifier = Modifier.size(40.dp)) {
                    Image(
                        MiuixIcons.Symbol.Refresh.toImageVector(),
                        tr("shuffle_pick_refresh", "换一批"),
                        Modifier.size(20.dp),
                        colorFilter = ColorFilter.tint(accentOverride ?: MiuixTheme.colorScheme.primary),
                    )
                }
            }
        }
        LazyRow(contentPadding = rowContentPadding, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            itemsIndexed(songs, key = { _, song -> "shuffle-pick-${song.key}" }) { index, song ->
                val layout = LocalAuraLayout.current
                val cardWidth = if (layout.tablet) (if (layout.landscape) 168.dp else 160.dp) else 144.dp
                ShufflePickCard(song, Modifier.width(cardWidth)) { model.playFromListTap(songs, index) }
            }
        }
    }
}

@Composable
private fun ShufflePickCard(song: Song, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.cardPressClickable(onClick = onClick)) {
        Artwork(song.artwork, Modifier.fillMaxWidth().aspectRatio(1f), cornerRadius = 16.dp, requestSize = 384)
        Text(
            song.title,
            Modifier.padding(top = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MiuixTheme.textStyles.body2,
            fontWeight = FontWeight.SemiBold,
        )
        Text(
            song.artist,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 私人FM 提取色玻璃卡：主色直接复用首页横幅的封面色提取（IO 解码 + 缓存），
 * 卡片只用渐变 + 高光描边模拟玻璃质感，不引入实时模糊/重采样。
 */
@Composable
private fun PersonalFmGlassCard(
    model: AuraViewModel,
    song: Song,
    fmActive: Boolean,
    modifier: Modifier = Modifier,
    onStart: () -> Unit,
) {
    val context = LocalContext.current
    val theme = rememberHomeBannerTheme(song.artwork)
    val shape = RoundedCornerShape(26.dp)
    val radius = 26.dp
    // 切歌时底色、强调色跟着取色平滑过渡，避免背景瞬间跳变。
    val colorSpec = tween<Color>(520, easing = AuraMotion.EmphasizedDecelerate)
    val accent by animateColorAsState(theme.accent, colorSpec, label = "fmAccent")
    val onAccent by animateColorAsState(theme.onAccent, colorSpec, label = "fmOnAccent")
    val mutedInk by animateColorAsState(theme.mutedInk, colorSpec, label = "fmMutedInk")
    val topTint by animateColorAsState(theme.cardContainer, colorSpec, label = "fmTopTint")
    val bottomTint by animateColorAsState(
        lerpColorAmount(theme.cardContainer, theme.surfaceColor, 0.45f),
        colorSpec,
        label = "fmBottomTint",
    )
    val brush = Brush.linearGradient(listOf(topTint, bottomTint))
    val playing = model.playing
    // 漫游进行中：点歌名/封面展开播放器；否则点击开启漫游。
    val openOrStart: () -> Unit = {
        if (fmActive) {
            runCatching { (context as? btm.m.auraplayer.MainActivity)?.requestOpenPlayer() }
        } else {
            onStart()
        }
    }
    val toggle: () -> Unit = { if (fmActive) model.togglePlayback() else onStart() }
    val skipPrevious: () -> Unit = { if (fmActive) model.previous() else onStart() }
    val skipNext: () -> Unit = { if (fmActive) model.next() else onStart() }
    Box(
        modifier
            .fillMaxWidth()
            .heroHighlightSurface(shape, radius, brush),
    ) {
        Crossfade(
            targetState = song,
            animationSpec = tween(460, easing = AuraMotion.EmphasizedDecelerate),
            label = "fmSongCrossfade",
            modifier = Modifier.padding(16.dp),
        ) { shown ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Artwork(
                    shown.artwork,
                    Modifier
                        .size(96.dp)
                        .shadow(9.dp, RoundedCornerShape(22.dp), clip = false)
                        .clip(RoundedCornerShape(22.dp))
                        .clickable(onClick = openOrStart),
                    cornerRadius = 22.dp,
                    requestSize = 384,
                )
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Image(
                            painter = painterResource(R.drawable.ic_player_roaming),
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            colorFilter = ColorFilter.tint(accent),
                        )
                        Text(
                            text = tr("personal_fm", "私人FM"),
                            color = accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                    Text(
                        text = shown.title,
                        color = MiuixTheme.colorScheme.onSurface,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = openOrStart),
                    )
                    Text(
                        text = shown.artist.ifBlank { tr("personal_fm_subtitle", "为你私人定制的电台") },
                        color = mutedInk,
                        fontSize = 12.5.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        // 上一首
                        Box(
                            Modifier
                                .size(34.dp)
                                .homePressBloom(
                                    glowColor = accent,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.36f,
                                    onClick = skipPrevious,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_player_previous),
                                contentDescription = tr("previous_track", "上一首"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(accent),
                            )
                        }
                        // 播放/暂停：按下即触发的弹簧放大 + 高光闪光反馈。
                        Box(
                            Modifier
                                .size(36.dp)
                                .homePressBloom(
                                    glowColor = Color.White,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.42f,
                                    onClick = toggle,
                                )
                                .clip(CircleShape)
                                .background(accent),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(
                                    if (fmActive && playing) R.drawable.ic_player_pause else R.drawable.ic_player_play,
                                ),
                                contentDescription = if (fmActive && playing) tr("pause", "暂停") else tr("play", "播放"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(onAccent),
                            )
                        }
                        // 下一首：漫游中切到队列下一首，未开启时直接开启漫游。
                        Box(
                            Modifier
                                .size(34.dp)
                                .homePressBloom(
                                    glowColor = accent,
                                    pressScale = 1.16f,
                                    flashAlpha = 0.36f,
                                    onClick = skipNext,
                                )
                                .clip(CircleShape)
                                .background(accent.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.ic_player_next),
                                contentDescription = tr("next_track", "下一首"),
                                modifier = Modifier.size(14.dp),
                                colorFilter = ColorFilter.tint(accent),
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun lerpColorAmount(from: Color, to: Color, fraction: Float): Color {
    val t = fraction.coerceIn(0f, 1f)
    return Color(
        red = from.red + (to.red - from.red) * t,
        green = from.green + (to.green - from.green) * t,
        blue = from.blue + (to.blue - from.blue) * t,
        alpha = from.alpha + (to.alpha - from.alpha) * t,
    )
}

/**
 * 首页骨架屏：首次加载且尚无数据时占位。
 * 只对容器做一次 graphicsLayer 透明度呼吸（动画值在绘制阶段读取），不触发逐帧重组。
 */
@Composable
private fun HomeSkeletonPlaceholder(horizontalPadding: Dp) {
    val transition = rememberInfiniteTransition(label = "home_skeleton")
    val pulse = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900, easing = AuraMotion.EmphasizedDecelerate), RepeatMode.Reverse),
        label = "home_skeleton_pulse",
    )
    val block = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    val corner = RoundedCornerShape(8.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding)
            .graphicsLayer { alpha = 0.55f + 0.35f * pulse.value },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(118.dp).height(20.dp).clip(corner).background(block))
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cardWidth = ((maxWidth - 24.dp) / 3f).coerceAtLeast(96.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(Modifier.width(cardWidth)) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(block),
                        )
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.fillMaxWidth(0.82f).height(13.dp).clip(corner).background(block))
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth(0.50f).height(11.dp).clip(corner).background(block))
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            repeat(3) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(block))
                    Column(Modifier.padding(start = 12.dp).weight(1f)) {
                        Box(Modifier.fillMaxWidth(0.62f).height(13.dp).clip(corner).background(block))
                        Spacer(Modifier.height(7.dp))
                        Box(Modifier.fillMaxWidth(0.36f).height(11.dp).clip(corner).background(block))
                    }
                }
            }
        }
    }
}
