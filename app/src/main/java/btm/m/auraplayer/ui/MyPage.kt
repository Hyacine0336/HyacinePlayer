package btm.m.auraplayer.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudAccount
import btm.m.auraplayer.data.CloudVipInfo
import btm.m.auraplayer.data.ArchivePeriod
import btm.m.auraplayer.data.ListeningArchiveSnapshot
import btm.m.auraplayer.data.ListeningProfileAggregator
import btm.m.auraplayer.data.ListeningSource
import btm.m.auraplayer.data.ListenTimeSlot
import btm.m.auraplayer.data.MyShortcutAction
import btm.m.auraplayer.ui.player.neutralSheetMaterial
import btm.m.auraplayer.ui.player.sheetForeground
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.AiScan
import top.yukonga.miuix.kmp.icon.symbol.Album1
import top.yukonga.miuix.kmp.icon.symbol.BookmarkSelected
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.Music1
import top.yukonga.miuix.kmp.icon.symbol.Notes
import top.yukonga.miuix.kmp.icon.symbol.Playlist
import top.yukonga.miuix.kmp.icon.symbol.Recent
import top.yukonga.miuix.kmp.icon.symbol.Remove1
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Sort1
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private const val PROVIDER_KUGOU = "kugou"

private data class MyAction(
    val type: MyShortcutAction,
    val label: String,
    val description: String,
    val icon: ImageVector,
    val onClick: () -> Unit,
)

@Composable
private fun MyShortcutAction.toMyAction(
    model: AuraViewModel,
    open: (String) -> Unit,
): MyAction = when (this) {
    MyShortcutAction.DAILY_RECOMMEND -> MyAction(
        type = this,
        label = tr("daily_recommend", "每日推荐"),
        description = "个性化每日歌单",
        icon = MiuixIcons.Symbol.Music1.toImageVector(),
        onClick = { model.openKugouDaily() },
    )
    MyShortcutAction.NEW_SONGS -> MyAction(
        type = this,
        label = tr("new_songs", "新歌速递"),
        description = "最新发行单曲",
        icon = MiuixIcons.Symbol.Notes.toImageVector(),
        onClick = { model.openKugouNew() },
    )
    MyShortcutAction.SETTINGS -> MyAction(
        type = this,
        label = tr("settings", "设置"),
        description = "应用偏好与功能",
        icon = MiuixIcons.Symbol.Settings.toImageVector(),
        onClick = { open("settings") },
    )
    MyShortcutAction.PURCHASED -> MyAction(
        type = this,
        label = tr("purchased_music", "已购"),
        description = "已购单曲与专辑",
        icon = MiuixIcons.Symbol.Album1.toImageVector(),
        onClick = { open("kugou_purchased") },
    )
    MyShortcutAction.HISTORY -> MyAction(
        type = this,
        label = tr("history", "历史播放"),
        description = "最近听过的曲目",
        icon = MiuixIcons.Symbol.Recent.toImageVector(),
        onClick = { model.openRecentPlayed() },
    )
    MyShortcutAction.CHARTS -> MyAction(
        type = this,
        label = tr("charts", "排行榜"),
        description = "热门榜单与飙升",
        icon = MiuixIcons.Symbol.Sort1.toImageVector(),
        onClick = { open("kugou_charts") },
    )
    MyShortcutAction.DOWNLOADS -> MyAction(
        type = this,
        label = tr("downloaded_music_short", "已下载"),
        description = "离线缓存的歌曲",
        icon = MiuixIcons.Symbol.Download.toImageVector(),
        onClick = { open("downloads") },
    )
    MyShortcutAction.LOCAL_PLAYLISTS -> MyAction(
        type = this,
        label = tr("local_playlists", "本地歌单"),
        description = "管理本地自建歌单",
        icon = MiuixIcons.Symbol.Playlist.toImageVector(),
        onClick = { open("localPlaylists") },
    )
    MyShortcutAction.LYRIC_BOOKMARKS -> MyAction(
        type = this,
        label = tr("lyric_bookmarks_short", "歌词收藏"),
        description = "收藏的歌词片段",
        icon = MiuixIcons.Symbol.BookmarkSelected.toImageVector(),
        onClick = { open("lyric_bookmarks") },
    )
    MyShortcutAction.LIKED_SONGS -> MyAction(
        type = this,
        label = tr("liked_songs", "我喜欢"),
        description = "酷狗红心歌单",
        icon = MiuixIcons.Symbol.FavoritesFill.toImageVector(),
        onClick = {
            model.kugouPlaylists.firstOrNull { it.specialType == 5 }
                ?.let { model.openCloudPlaylist(it) }
                ?: if (model.kugouLoggedIn) model.openKugouDaily() else open("localPlaylists")
        },
    )
    MyShortcutAction.APPEARANCE -> MyAction(
        type = this,
        label = tr("appearance", "外观"),
        description = "主题、材质与字体",
        icon = MiuixIcons.Symbol.Theme.toImageVector(),
        onClick = { open("appearance_settings") },
    )
    MyShortcutAction.CLOUD_SETTINGS -> MyAction(
        type = this,
        label = tr("cloud", "云端"),
        description = "账号与云端设置",
        icon = MiuixIcons.Symbol.CloudFill.toImageVector(),
        onClick = { open("cloud_settings") },
    )
    MyShortcutAction.DIAGNOSTICS -> MyAction(
        type = this,
        label = tr("diagnostics_short", "诊断"),
        description = "性能与日志导出",
        icon = MiuixIcons.Symbol.AiScan.toImageVector(),
        onClick = { open("diagnostics") },
    )
}

private data class MyProviderState(
    val key: String,
    val title: String,
    val account: CloudAccount?,
    val vip: CloudVipInfo,
    val loginRoute: String,
    val qualityLabel: String,
)

private fun qualityText(level: String): String = when (level) {
    "standard" -> "标准"
    "higher" -> "较高"
    "exhigh" -> "极高"
    "lossless" -> "无损"
    "hires" -> "Hi-Res"
    "jyeffect" -> "全景环绕"
    "sky" -> "天空音效"
    "dolby" -> "杜比"
    "vivid" -> "臻品"
    "jymaster" -> "母带"
    else -> level
}

/**
 * 「我的」页面：账号卡 + 圆形快捷入口 + 会员/音质设置项。
 * 圆角、内边距与设置页的 SeamlessCard / ArrowPreference 保持一致。
 */
/** 「我的」页卡片复用侧边栏的材质参数（圆角、描边），两边共用同一份设置，不各写一套。 */
private data class MyCardStyle(val radius: Dp = 22.5.dp, val outlined: Boolean = false)

private val LocalMyCardStyle = staticCompositionLocalOf { MyCardStyle() }

@Composable
private fun Modifier.myCardOutline(style: MyCardStyle = LocalMyCardStyle.current): Modifier = if (style.outlined) {
    this.border(0.8.dp, MiuixTheme.colorScheme.outline.copy(alpha = 0.16f), RoundedCornerShape(style.radius))
} else {
    this
}

/** 和侧边栏内部卡片同一套材质：surfaceContainer + 0.58/0.76 透明度 + 共用圆角/描边。 */
@Composable
private fun MyGlassCard(
    modifier: Modifier = Modifier,
    style: MyCardStyle = LocalMyCardStyle.current,
    content: @Composable ColumnScope.() -> Unit,
) {
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val container = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = if (dark) 0.58f else 0.76f)
    Column(
        modifier
            .clip(RoundedCornerShape(style.radius))
            .background(container)
            .myCardOutline(style),
        content = content,
    )
}

@Composable
internal fun MyPage(
    model: AuraViewModel,
    padding: PaddingValues,
    open: (String) -> Unit,
) {
    val settings = model.settings.value
    val providers = listOf(
        MyProviderState(
            PROVIDER_KUGOU, tr("kugou_music", "酷狗概念版"), model.kugouAccount, model.kugouVipInfo,
            "kugou_login", qualityText(model.kugouQuality.level),
        ),
    )
    val current = providers.first()

    val activeShortcuts = MyShortcutAction.normalize(settings.myShortcuts)
    val actions = activeShortcuts.map { it.toMyAction(model, open) }
    var showShortcutsSheet by rememberSaveable { mutableStateOf(false) }

    val pullToRefreshState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    val pageFade = remember { Animatable(1f) }
    var lastProviderKey by remember { mutableStateOf(current.key) }
    LaunchedEffect(current.key) {
        if (lastProviderKey == current.key) return@LaunchedEffect
        lastProviderKey = current.key
        pageFade.animateTo(0f, tween(110, easing = FastOutSlowInEasing))
        pageFade.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
    }
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshKugou(force = true)
            model.refreshKugouLiked(force = true)
            snapshotFlow { model.kugouLoading }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    val sharedCard = MyCardStyle(settings.homeSidebar.cornerRadiusDp.dp, settings.homeSidebar.showBorder)
    CompositionLocalProvider(LocalMyCardStyle provides sharedCard) {
    PullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = pageFade.value },
        pullToRefreshState = pullToRefreshState,
        contentPadding = padding,
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        WheelLazyColumn(
            modifier = pageContentModifier(),
            contentPadding = PaddingValues(
                start = LocalAuraLayout.current.pageMargin,
                end = LocalAuraLayout.current.pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (providers.size > 1) item("my_providers") {
                ProviderRow(providers, current.key, settings.navigation) { model.selectMusicSource(it) }
            }
            item("my_account") { AccountCard(current, open) }
            item("my_signin") { KugouSignCard(model, open) }
            item("my_listening_stats") { MyListeningStatsCard(model) }
            item("my_actions") {
                MyShortcutsCard(
                    actions = actions,
                    onCustomize = { showShortcutsSheet = true },
                )
            }
        }
    }
    MyShortcutsCustomizeSheet(
        show = showShortcutsSheet,
        active = activeShortcuts,
        model = model,
        open = open,
        onDismiss = { showShortcutsSheet = false },
    )
    }
}

@Composable
private fun ProviderRow(
    providers: List<MyProviderState>,
    selected: String,
    navigationStyle: String,
    onSelect: (String) -> Unit,
) {
    if (providers.isEmpty()) return
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val shape = RoundedCornerShape(22.dp)
    val fill = scheme.surfaceContainer.copy(alpha = if (dark) .58f else .76f)
    Box(
        Modifier.fillMaxWidth().height(46.dp)
            .clip(shape)
            .background(fill)
            .border(0.8.dp, scheme.outline.copy(alpha = 0.10f), shape),
    ) {
        val selectedIndex = providers.indexOfFirst { it.key == selected }.coerceAtLeast(0)
        val progress by animateFloatAsState(
            targetValue = selectedIndex.toFloat(),
            animationSpec = tween(260, easing = FastOutSlowInEasing),
            label = "providerIndicator",
        )
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val segment = size.width / providers.size
            drawRoundRect(
                color = scheme.primaryContainer.copy(alpha = if (dark) .58f else .72f),
                topLeft = Offset(segment * progress, 0f),
                size = Size(segment, size.height),
                cornerRadius = CornerRadius(16.dp.toPx()),
            )
        }
            Row(Modifier.fillMaxSize()) {
                providers.forEach { item ->
                    val active = item.key == selected
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable { onSelect(item.key) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = item.title,
                            color = if (active) scheme.onPrimaryContainer else scheme.onSurfaceVariantSummary,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
    }
}

@Composable
private fun AccountCard(state: MyProviderState, open: (String) -> Unit) {
    MyGlassCard(Modifier.fillMaxWidth().clickable { open(state.loginRoute) }) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = state.account?.avatar.orEmpty()
                if (avatar.isNotEmpty()) {
                    Artwork(avatar, Modifier.fillMaxSize(), circular = true)
                } else {
                    Image(
                        MiuixIcons.Symbol.ContactsCircle.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                    )
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(
                    text = state.account?.nickname?.takeIf { it.isNotBlank() }
                        ?: tr("not_logged_in", "未登录"),
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val subtitle = buildString {
                    append(state.title)
                    if (state.vip.active) {
                        append(" · ")
                        append(state.vip.label.ifBlank { tr("vip", "会员") })
                    }
                    state.account?.let { if (it.userId > 0L) append(" · ${it.userId}") }
                }
                Text(
                    text = subtitle,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Image(
                MiuixIcons.Symbol.ChevronForward.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
            )
        }
    }
}

@Composable
private fun MyShortcutsCard(
    actions: List<MyAction>,
    onCustomize: () -> Unit,
) {
    val customizeInteraction = remember { MutableInteractionSource() }
    MyGlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("my_shortcuts_title", "快捷入口"),
                    modifier = Modifier.weight(1f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Box(
                    modifier = Modifier
                        .pressScale(customizeInteraction, pressedScale = 0.94f)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh)
                        .clickable(
                            interactionSource = customizeInteraction,
                            indication = null,
                            onClick = onCustomize,
                        )
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tr("customize", "自定义"),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            ActionRow(
                actions = actions,
                onCustomize = onCustomize,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionRow(
    actions: List<MyAction>,
    onCustomize: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        actions.forEach { action ->
            val interaction = remember { MutableInteractionSource() }
            Column(
                modifier = Modifier
                    .width(58.dp)
                    .pressScale(interaction, pressedScale = 0.92f)
                    .clip(RoundedCornerShape(14.dp))
                    .combinedClickable(
                        interactionSource = interaction,
                        indication = null,
                        onClick = action.onClick,
                        onLongClick = onCustomize,
                    )
                    .padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        imageVector = action.icon,
                        contentDescription = action.label,
                        modifier = Modifier.size(23.dp),
                        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurface),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = action.label,
                    color = MiuixTheme.colorScheme.onSurface,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun MyShortcutsCustomizeSheet(
    show: Boolean,
    active: List<MyShortcutAction>,
    model: AuraViewModel,
    open: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val backdrop = LocalDialogBackdrop.current
    val tablet = LocalAuraLayout.current.tablet
    val foreground = sheetForeground()
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val primary = MiuixTheme.colorScheme.primary
    val canReset = active != MyShortcutAction.DEFAULT_ORDER
    val canRemove = active.size > MyShortcutAction.MIN_COUNT
    val canAdd = active.size < MyShortcutAction.MAX_COUNT
    val available = MyShortcutAction.entries.filterNot { it in active }

    val applyOrder: (List<MyShortcutAction>) -> Unit = { next ->
        model.updateSettings { it.copy(myShortcuts = MyShortcutAction.normalize(next)) }
    }

    val sheetModifier = (if (tablet) Modifier.widthIn(max = 540.dp) else Modifier)
        .then(Modifier.neutralSheetMaterial(backdrop))

    val groupBg = foreground.copy(alpha = if (dark) 0.06f else 0.045f)
    val dividerColor = foreground.copy(alpha = if (dark) 0.10f else 0.08f)

    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        modifier = sheetModifier,
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = foreground.copy(alpha = 0.45f),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 22.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = tr("my_shortcuts_customize_title", "自定义快捷入口"),
                    modifier = Modifier.weight(1f),
                    color = foreground,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                val resetInteraction = remember { MutableInteractionSource() }
                Text(
                    text = tr("restore_default", "恢复默认"),
                    color = if (canReset) primary else foreground.copy(alpha = 0.35f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .pressScale(resetInteraction, pressedScale = 0.94f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(
                            interactionSource = resetInteraction,
                            indication = null,
                            enabled = canReset,
                            onClick = { applyOrder(MyShortcutAction.DEFAULT_ORDER) },
                        )
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "长按卡片中的任意入口图标也可直接打开",
                color = foreground.copy(alpha = 0.60f),
                fontSize = 12.sp,
            )

            Spacer(Modifier.height(16.dp))
            Text(
                text = "已启用（${active.size} / ${MyShortcutAction.MAX_COUNT}）",
                color = foreground.copy(alpha = 0.72f),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .background(groupBg),
            ) {
                active.forEachIndexed { index, item ->
                    val action = item.toMyAction(model, open)
                    if (index > 0) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = dividerColor,
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(foreground.copy(alpha = if (dark) 0.12f else 0.08f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                imageVector = action.icon,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                colorFilter = ColorFilter.tint(foreground),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = action.label,
                                color = foreground,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = action.description,
                                color = foreground.copy(alpha = 0.56f),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        ShortcutControlIconButton(
                            icon = MiuixIcons.Symbol.ExpandLess.toImageVector(),
                            contentDescription = "上移",
                            enabled = index > 0,
                            tint = foreground,
                            onClick = {
                                val next = active.toMutableList()
                                next[index] = next[index - 1].also { next[index - 1] = next[index] }
                                applyOrder(next)
                            },
                        )
                        ShortcutControlIconButton(
                            icon = MiuixIcons.Symbol.ExpandMore1.toImageVector(),
                            contentDescription = "下移",
                            enabled = index < active.lastIndex,
                            tint = foreground,
                            onClick = {
                                val next = active.toMutableList()
                                next[index] = next[index + 1].also { next[index + 1] = next[index] }
                                applyOrder(next)
                            },
                        )
                        ShortcutControlIconButton(
                            icon = MiuixIcons.Symbol.Remove1.toImageVector(),
                            contentDescription = "移除",
                            enabled = canRemove,
                            tint = foreground.copy(alpha = 0.85f),
                            onClick = {
                                if (active.size > MyShortcutAction.MIN_COUNT) {
                                    applyOrder(active.filterNot { it == item })
                                }
                            },
                        )
                    }
                }
            }

            if (available.isNotEmpty()) {
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "添加更多入口",
                        modifier = Modifier.weight(1f),
                        color = foreground.copy(alpha = 0.72f),
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    if (!canAdd) {
                        Text(
                            text = "已达上限",
                            color = foreground.copy(alpha = 0.45f),
                            fontSize = 11.5.sp,
                        )
                    }
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(groupBg),
                ) {
                    available.forEachIndexed { index, item ->
                        val action = item.toMyAction(model, open)
                        if (index > 0) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = dividerColor,
                            )
                        }
                        val addInteraction = remember { MutableInteractionSource() }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(foreground.copy(alpha = if (dark) 0.12f else 0.08f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Image(
                                    imageVector = action.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    colorFilter = ColorFilter.tint(foreground.copy(alpha = if (canAdd) 1f else 0.45f)),
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = action.label,
                                    color = foreground.copy(alpha = if (canAdd) 1f else 0.50f),
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = action.description,
                                    color = foreground.copy(alpha = if (canAdd) 0.56f else 0.35f),
                                    fontSize = 11.5.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Row(
                                modifier = Modifier
                                    .pressScale(addInteraction, pressedScale = 0.92f)
                                    .clip(CircleShape)
                                    .background(
                                        if (canAdd) primary.copy(alpha = if (dark) 0.22f else 0.14f)
                                        else foreground.copy(alpha = 0.06f),
                                    )
                                    .clickable(
                                        interactionSource = addInteraction,
                                        indication = null,
                                        enabled = canAdd,
                                        onClick = {
                                            if (active.size < MyShortcutAction.MAX_COUNT) {
                                                applyOrder(active + item)
                                            }
                                        },
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Image(
                                    imageVector = MiuixIcons.Symbol.Add.toImageVector(),
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    colorFilter = ColorFilter.tint(
                                        if (canAdd) primary else foreground.copy(alpha = 0.32f),
                                    ),
                                )
                                Text(
                                    text = "添加",
                                    color = if (canAdd) primary else foreground.copy(alpha = 0.32f),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShortcutControlIconButton(
    icon: ImageVector,
    contentDescription: String,
    enabled: Boolean,
    tint: Color,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(32.dp)
            .pressScale(interaction, pressedScale = 0.88f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(tint.copy(alpha = if (enabled) 0.88f else 0.24f)),
        )
    }
}

@Composable
private fun KugouSignCard(model: AuraViewModel, open: (String) -> Unit) {
    val colors = MiuixTheme.colorScheme
    val today = remember { java.time.LocalDate.now() }
    val signed = today.dayOfMonth in model.kugouSignedDays
    val monthDays = remember(today.year, today.monthValue) {
        java.time.YearMonth.of(today.year, today.monthValue).lengthOfMonth()
    }
    val leading = remember(today.year, today.monthValue) {
        java.time.LocalDate.of(today.year, today.monthValue, 1).dayOfWeek.value - 1
    }
    LaunchedEffect(model.kugouLoggedIn) {
        if (model.kugouLoggedIn) model.refreshKugouSign()
    }
    MyGlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr("kugou_sign_title", "每日签到"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (model.settings.value.kugouAutoSign) {
                            tr("kugou_sign_subtitle", "自动签到已开启 · 领取畅听与概念版会员")
                        } else {
                            tr("kugou_sign_subtitle_manual", "手动签到 · 领取畅听与概念版会员")
                        },
                        fontSize = 12.sp,
                        color = colors.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (signed) colors.surfaceContainerHigh else colors.primary)
                        .clickable(enabled = !signed && !model.kugouSigning) {
                            if (model.kugouLoggedIn) model.kugouSignIn() else open("kugou_login")
                        }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        when {
                            !model.kugouLoggedIn -> tr("kugou_login_action", "登录")
                            model.kugouSigning -> tr("kugou_signing", "签到中…")
                            signed -> tr("kugou_signed", "已签到")
                            else -> tr("kugou_sign_action", "签到")
                        },
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (signed) colors.onSurfaceVariantSummary else colors.onPrimary,
                    )
                }
            }
            if (model.kugouSignMessage.isNotBlank()) {
                Text(
                    model.kugouSignMessage,
                    modifier = Modifier.padding(top = 6.dp),
                    fontSize = 11.5.sp,
                    color = colors.primary,
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "${today.year} 年 ${today.monthValue} 月",
                fontSize = 12.sp,
                color = colors.onSurfaceVariantSummary,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        fontSize = 10.5.sp,
                        color = colors.onSurfaceVariantSummary,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val totalCells = leading + monthDays
            val rows = (totalCells + 6) / 7
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { col ->
                        val day = row * 7 + col - leading + 1
                        Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                            if (day in 1..monthDays) {
                                val isSigned = day in model.kugouSignedDays
                                val isToday = day == today.dayOfMonth
                                Box(
                                    modifier = Modifier
                                        .size(26.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSigned -> colors.primary
                                                isToday -> colors.primaryContainer
                                                else -> androidx.compose.ui.graphics.Color.Transparent
                                            },
                                        ),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        day.toString(),
                                        fontSize = 11.sp,
                                        color = when {
                                            isSigned -> colors.onPrimary
                                            isToday -> colors.onPrimaryContainer
                                            else -> colors.onSurfaceVariantSummary
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MyListeningStatsCard(model: AuraViewModel) {
    val colors = MiuixTheme.colorScheme
    val profileRev = model.app.listeningProfileStore.revision
    val historyRev = model.history.revision
    var snapshot by remember { mutableStateOf<ListeningArchiveSnapshot?>(null) }
    LaunchedEffect(profileRev, historyRev, model.songs.size) {
        val localSongs = model.songs
        snapshot = withContext(Dispatchers.IO) {
            ListeningProfileAggregator.aggregate(
                profileRecords = model.app.listeningProfileStore.allRecords(),
                localSongs = localSongs,
                history = model.history,
                period = ArchivePeriod.MONTH,
                sources = ListeningSource.ALL_SET,
                topSongsLimit = 3,
                topAlbumsLimit = 2,
                allTimeLabel = tr("sidebar_date_all_time", "全部记录"),
            )
        }
    }
    val data = snapshot
    val minutes = ((data?.totalDurationSec ?: 0L) / 60L).toInt()
    MyGlassCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("my_listening_stats", "听歌统计"), modifier = Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text(tr("my_stats_this_month", "本月"), fontSize = 12.sp, color = colors.onSurfaceVariantSummary)
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCell(tr("my_stats_minutes", "分钟"), minutes.toString(), Modifier.weight(1f))
                StatCell(tr("my_stats_plays", "播放次数"), (data?.totalPlayCount ?: 0).toString(), Modifier.weight(1f))
                StatCell(tr("my_stats_tracks", "首歌"), (data?.uniqueTrackCount ?: 0).toString(), Modifier.weight(1f))
            }
            val top = data?.topSongs?.firstOrNull()
            if (top != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    tr("my_stats_top_song", "最常听") + " · " + top.song.title + " - " + top.song.artist,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariantSummary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun StatCell(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
        Text(label, fontSize = 11.sp, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
    }
}
