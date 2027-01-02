package btm.m.auraplayer.ui

import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.BottomNavigationTab
import btm.m.auraplayer.data.CloudAccount
import btm.m.auraplayer.data.HomeBannerTarget
import btm.m.auraplayer.data.LibraryFilter
import btm.m.auraplayer.data.NAVIGATION_OFFSET_DP_RANGE
import btm.m.auraplayer.data.AppGlassMaterial
import btm.m.auraplayer.data.LiquidGlassVersion
import btm.m.auraplayer.data.SettingsIconStyle
import btm.m.auraplayer.data.SettingsBackup
import btm.m.auraplayer.data.homeContentSources
import btm.m.auraplayer.ui.navigation.NavigationMaterialSettings
import btm.m.auraplayer.ui.navigation.NavigationStyle
import top.yukonga.miuix.kmp.basic.*
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Audio
import top.yukonga.miuix.kmp.icon.symbol.Camera1
import top.yukonga.miuix.kmp.icon.symbol.CloudFill
import top.yukonga.miuix.kmp.icon.symbol.ExpandLess
import top.yukonga.miuix.kmp.icon.symbol.ExpandMore1
import top.yukonga.miuix.kmp.icon.symbol.Financial
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.MyDevice
import top.yukonga.miuix.kmp.icon.symbol.PptNotes
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.SearchDevice
import top.yukonga.miuix.kmp.icon.symbol.SharedMembers
import top.yukonga.miuix.kmp.icon.symbol.Sidebar
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.icon.symbol.Update
import top.yukonga.miuix.kmp.icon.symbol.WeatherForecastPlay
import top.yukonga.miuix.kmp.icon.symbol.Widget
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun SettingsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    open: (String) -> Unit,
    searchQuery: String = "",
    searchExpanded: Boolean = false,
    onDismissSearch: () -> Unit = {},
    onEnterOobe: () -> Unit = {},
) {
    val value = model.settings.value
    val widgetState by model.app.desktopWidget.state.collectAsState()
    val cutoutRingState by model.app.cutoutRing.state.collectAsState()
    val filtering = searchQuery.isNotBlank()
    val searchActive = filtering || searchExpanded
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val keyboard = LocalSoftwareKeyboardController.current
    val highlightController = LocalSettingsHighlight.current
    LaunchedEffect(searchQuery) { listState.scrollToItem(0) }
    if (!filtering) {
        HandleSettingsHighlightScroll(listState) { targetId ->
            when (targetId) {
                "appearance_settings" -> 0
                else -> null
            }
        }
    }

    val matchedByCategory = if (filtering) {
        val entries = buildSettingsSearchEntries(
            settings = value,
            widgetState = widgetState,
            cutoutRingState = cutoutRingState,
        )
        val matched = filterSettingsSearchEntries(entries, searchQuery)
        SettingsSearchCategory.entries.mapNotNull { category ->
            val items = matched.filter { it.category == category }
            if (items.isEmpty()) null else category to items
        }
    } else {
        emptyList()
    }

    val settingsBackground = if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        rememberActiveExpressiveScheme().surface
    } else if (MiuixTheme.colorScheme.surface.luminance() < .5f) {
        Color(0xFF1C1C1E)
    } else {
        Color(0xFFF2F2F7)
    }
    val layout = LocalAuraLayout.current
    val twoPane = layout.tablet && layout.landscape && layout.width >= 840f && !filtering
    val inlineDetailRoutes = remember {
        setOf(
            "appearance_settings",
            "cloud_settings",
            "local_settings",
            "search_settings",
            "home_sidebar_settings",
            "now_playing_settings",
            "lyrics_settings",
            "audio_settings",
            "desktop_widget_settings",
            "diagnostics",
            "about",
            "theme",
            "navigation_material",
            "alive_material",
            "home_order",
            "kugou_login",
            "blocked_songs",
            "artist_album_settings",
            "cutout_ring",
            "software_update",
            "update_log",
            "performance_monitor",
            "crash_logs",
            "donate",
        )
    }
    var detailStack by rememberSaveable { mutableStateOf(listOf("appearance_settings")) }
    var lastTransitionIsPush by remember { mutableStateOf<Boolean?>(null) }
    var cloudTab by rememberSaveable { mutableIntStateOf(0) }
    var widgetTierTab by rememberSaveable { mutableIntStateOf(3) }
    val currentDetailRoute = detailStack.lastOrNull() ?: "appearance_settings"
    val rootCategory = detailStack.firstOrNull() ?: "appearance_settings"
    val highlightTarget = highlightController?.current
    LaunchedEffect(twoPane) {
        if (!twoPane && detailStack.size > 1) {
            detailStack = listOf(rootCategory)
        }
    }
    LaunchedEffect(highlightTarget, currentDetailRoute) {
        if (currentDetailRoute == "cloud_settings" && highlightTarget?.targetId == "cloud_kugou_account") {
            cloudTab = 3
        }
    }
    BackHandler(enabled = twoPane && detailStack.size > 1) {
        lastTransitionIsPush = false
        detailStack = detailStack.dropLast(1)
    }
    val selectCategory: (String) -> Unit = { route ->
        if (twoPane && route in inlineDetailRoutes) {
            lastTransitionIsPush = null
            detailStack = listOf(route)
        } else {
            open(route)
        }
    }
    val inPaneOpen: (String) -> Unit = { route ->
        if (twoPane && route in inlineDetailRoutes) {
            if (detailStack.lastOrNull() != route) {
                lastTransitionIsPush = true
                detailStack = detailStack + route
            }
        } else {
            open(route)
        }
    }

    val settingsListContent: LazyListScope.() -> Unit = {
        if (filtering) {
            if (matchedByCategory.isEmpty()) {
                item(key = "settings_search_empty") {
                    SeamlessCard(
                        Modifier.fillMaxWidth(),
                        cornerRadius = 22.5.dp,
                        insideMargin = PaddingValues(0.dp),
                    ) {
                        EmptyState(
                            title = tr("settings_search_empty_title", "未找到相关设置"),
                            summary = tr("settings_search_empty_summary", "试试更换关键词，例如“主题”“歌词”“音频”"),
                            icon = MiuixIcons.Symbol.Search.toImageVector(),
                        )
                    }
                }
            } else {
                matchedByCategory.forEach { (category, entries) ->
                    item(key = "settings_search_group_${category.name}") {
                        Group(settingsSearchCategoryTitle(category)) {
                            entries.forEach { entry ->
                                Preference(
                                    title = entry.title,
                                    summary = formatSettingsSearchSummary(entry),
                                ) {
                                    keyboard?.hide()
                                    when (val target = entry.target) {
                                        is SettingsSearchTarget.Inline -> {
                                            highlightController?.request(entry.id)
                                            onDismissSearch()
                                        }
                                        is SettingsSearchTarget.Route -> {
                                            highlightController?.request(entry.id)
                                            if (twoPane && target.route in inlineDetailRoutes) {
                                                selectCategory(target.route)
                                            } else {
                                                open(target.route)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val iconStyle = value.settingsIconStyle
            val dynamicColor = value.dynamicColorEnabled
            fun iconSlot(icon: ImageVector, color: Color): (@Composable () -> Unit)? =
                if (iconStyle == SettingsIconStyle.NONE) {
                    null
                } else {
                    {
                        SettingsEntryIcon(
                            icon = icon,
                            tint = color,
                            style = iconStyle,
                            dynamicColorEnabled = dynamicColor,
                        )
                    }
                }
            val hyperBlue = Color(0xFF3480FC)
            val hyperGreen = Color(0xFF1CCC38)
            val hyperPurple = Color(0xFF7464FC)
            val hyperRed = Color(0xFFFC3430)
            val hyperYellow = Color(0xFFFCB810)
            val hyperGray = Color(0xFF8C9CAC)
            item {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    SettingsHighlightItem("appearance_settings") {
                        HyacineSplitSelectItem(selected = twoPane && rootCategory == "appearance_settings") {
                            Preference(
                                title = tr("appearance", "外观"),
                                summary = tr("appearance_entry_summary", "主题风格、深浅模式、取色和导航栏"),
                                startAction = iconSlot(MiuixIcons.Symbol.Theme.toImageVector(), hyperPurple),
                            ) { selectCategory("appearance_settings") }
                        }
                    }
                }
            }
            item {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    BlurAnimatedVisibility(visible = !value.cloudDisabled, label = "cloud-settings-entry") {
                        HyacineSplitSelectItem(selected = twoPane && rootCategory == "cloud_settings") {
                            Preference(
                                title = tr("cloud", "云端"),
                                summary = tr("cloud_entry_summary", "酷狗概念版登录、音质和自动签到"),
                                startAction = iconSlot(MiuixIcons.Symbol.CloudFill.toImageVector(), hyperBlue),
                            ) { selectCategory("cloud_settings") }
                        }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "local_settings") {
                        Preference(
                            title = tr("local", "本地"),
                            summary = tr("local_entry_summary", "本地扫描、文件夹和歌曲过滤"),
                            startAction = iconSlot(MiuixIcons.Symbol.MyDevice.toImageVector(), hyperGreen),
                        ) { selectCategory("local_settings") }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "search_settings") {
                        Preference(
                            title = tr("category_search_title", "搜索"),
                            summary = tr("search_entry_summary", "搜索栏样式、热词和历史记录"),
                            startAction = iconSlot(MiuixIcons.Symbol.Search.toImageVector(), hyperYellow),
                        ) { selectCategory("search_settings") }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "home_sidebar_settings") {
                        Preference(
                            title = tr("home_sidebar", "首页侧边栏"),
                            summary = tr("home_sidebar_entry_summary", "听歌统计与侧边栏开关"),
                            startAction = iconSlot(MiuixIcons.Symbol.Sidebar.toImageVector(), hyperPurple),
                        ) { selectCategory("home_sidebar_settings") }
                    }
                }
            }
            item {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "now_playing_settings") {
                        Preference(
                            title = tr("now_playing_page", "正在播放界面"),
                            summary = tr("now_playing_entry_summary", "封面样式、背景动效和播放页布局"),
                            startAction = iconSlot(MiuixIcons.Symbol.WeatherForecastPlay.toImageVector(), hyperPurple),
                        ) { selectCategory("now_playing_settings") }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "lyrics_settings") {
                        Preference(
                            title = tr("lyrics", "歌词"),
                            summary = tr("lyrics_entry_summary", "逐字歌词、SuperLyric、状态栏与蓝牙歌词"),
                            startAction = iconSlot(MiuixIcons.Symbol.PptNotes.toImageVector(), hyperBlue),
                        ) { selectCategory("lyrics_settings") }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "audio_settings") {
                        Preference(
                            title = tr("audio_settings", "音频"),
                            summary = tr("audio_entry_summary", "输出设备、USB 独占、淡入淡出和缓存"),
                            startAction = iconSlot(MiuixIcons.Symbol.Audio.toImageVector(), hyperRed),
                        ) { selectCategory("audio_settings") }
                    }
                }
            }
            item {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "desktop_widget_settings") {
                        Preference(
                            title = tr("desktop_widgets", "桌面小部件"),
                            summary = tr("desktop_widgets_entry_summary", "桌面卡片样式、透明度和刷新设置"),
                            startAction = iconSlot(MiuixIcons.Symbol.Widget.toImageVector(), hyperBlue),
                        ) { selectCategory("desktop_widget_settings") }
                    }
                }
            }
            item {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(0.dp)) {
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "diagnostics") {
                        Preference(
                            title = tr("diagnostics_center", "诊断与导出"),
                            summary = tr("diagnostics_center_summary", "导出日志、性能查看和设置备份"),
                            startAction = iconSlot(MiuixIcons.Symbol.SearchDevice.toImageVector(), hyperBlue),
                        ) { selectCategory("diagnostics") }
                    }
                    HyacineSplitSelectItem(selected = twoPane && rootCategory == "about") {
                        Preference(
                            title = tr("about", "关于"),
                            summary = tr("about_entry_summary", "版本信息、开源许可和项目主页"),
                            startAction = iconSlot(MiuixIcons.Symbol.Info.toImageVector(), hyperGray),
                        ) { selectCategory("about") }
                    }
                }
            }
        }
    }

    if (twoPane) {
        val innerDetailPadding = PaddingValues(
            start = 16.dp,
            top = 12.dp,
            end = 16.dp,
            bottom = padding.calculateBottomPadding() + 12.dp,
        )
        val detailTitle = when (currentDetailRoute) {
            "cloud_settings" -> tr("cloud", "云端")
            "local_settings" -> tr("local", "本地")
            "search_settings" -> tr("category_search_title", "搜索")
            "home_sidebar_settings" -> tr("home_sidebar", "首页侧边栏")
            "now_playing_settings" -> tr("now_playing_page", "正在播放界面")
            "lyrics_settings" -> tr("lyrics", "歌词")
            "audio_settings" -> tr("audio_settings", "音频")
            "desktop_widget_settings" -> tr("desktop_widgets", "桌面小部件")
            "diagnostics" -> tr("diagnostics_center", "诊断与导出")
            "about" -> tr("about", "关于")
            "theme" -> tr("theme", "主题")
            "navigation_material" -> tr("navigation_material", "导航栏材质")
            "alive_material" -> tr("alive_material", "Alive 材质")
            "home_order" -> tr("home_order", "首页排序")
            "kugou_login" -> tr("kugou_concept_edition", "酷狗概念版")
            "blocked_songs" -> tr("blocked_songs", "已屏蔽的歌曲")
            "artist_album_settings" -> tr("artist_album_settings", "艺术家与专辑")
            "cutout_ring" -> tr("cutout_ring", "挖孔光环")
            "software_update" -> tr("software_update", "软件更新")
            "update_log" -> tr("update_log", "更新日志")
            "performance_monitor" -> tr("performance_monitor", "性能统计")
            "crash_logs" -> tr("crash_logs", "崩溃日志")
            "donate" -> tr("donate", "捐赠")
            else -> tr("appearance", "外观")
        }
        val detailHeaderExtra: (@Composable () -> Unit)? = when (currentDetailRoute) {
            "cloud_settings" -> {
                {
                    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
                    val expressive = if (isMaterial) rememberActiveExpressiveScheme() else null
                    val pillBg = expressive?.secondaryContainer?.copy(alpha = 0.65f)
                        ?: MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    val activeBg = expressive?.primary ?: MiuixTheme.colorScheme.primary
                    val activeInk = expressive?.onPrimary ?: MiuixTheme.colorScheme.onPrimary
                    val inactiveInk = expressive?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(3.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        listOf(
                            0 to tr("general", "通用"),
                            3 to tr("kugou_concept_edition", "酷狗概念版"),
                        ).forEach { (tabIdx, label) ->
                            val active = cloudTab == tabIdx
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(if (active) activeBg else Color.Transparent)
                                    .clickable { cloudTab = tabIdx }
                                    .padding(horizontal = 12.dp, vertical = 5.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = label,
                                    color = if (active) activeInk else inactiveInk,
                                    fontSize = 12.sp,
                                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }
            }
            "desktop_widget_settings" -> {
                {
                    val isMaterial = LocalAppUiStyle.current == AppUiStyle.MATERIAL
                    val expressive = if (isMaterial) rememberActiveExpressiveScheme() else null
                    val pillBg = expressive?.secondaryContainer?.copy(alpha = 0.65f)
                        ?: MiuixTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    val activeBg = expressive?.primary ?: MiuixTheme.colorScheme.primary
                    val activeInk = expressive?.onPrimary ?: MiuixTheme.colorScheme.onPrimary
                    val inactiveInk = expressive?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Box(
                        modifier = Modifier
                            .widthIn(max = 260.dp)
                            .clip(CircleShape)
                            .background(pillBg)
                            .padding(3.dp),
                    ) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            listOf("2×1", "2×2", "4×1", "4×2", "4×3", "4×4").forEachIndexed { tabIdx, label ->
                                val active = widgetTierTab == tabIdx
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(if (active) activeBg else Color.Transparent)
                                        .clickable { widgetTierTab = tabIdx }
                                        .padding(horizontal = 8.dp, vertical = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = label,
                                        color = if (active) activeInk else inactiveInk,
                                        fontSize = 11.sp,
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> null
        }
        HyacineSplitScaffold(
            masterWidth = 340.dp,
            topPadding = padding.calculateTopPadding(),
            bottomPadding = 0.dp,
            canvasColor = settingsBackground,
            detailTitle = detailTitle,
            canNavigateBack = detailStack.size > 1,
            onNavigateBack = {
                lastTransitionIsPush = false
                detailStack = detailStack.dropLast(1)
            },
            detailHeaderExtra = detailHeaderExtra,
            masterPane = {
                WheelLazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(bottom = padding.calculateBottomPadding()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    content = settingsListContent,
                )
            },
            detailPane = {
                HyacineSplitDetailTransition(
                    targetState = currentDetailRoute,
                    isPush = lastTransitionIsPush,
                    modifier = Modifier.fillMaxSize(),
                ) { route ->
                    when (route) {
                        "cloud_settings" -> CloudSettingsPage(model, innerDetailPadding, cloudTab, inPaneOpen)
                        "local_settings" -> LocalSettingsPage(model, innerDetailPadding)
                        "search_settings" -> SearchSettingsPage(model, innerDetailPadding)
                        "home_sidebar_settings" -> HomeSidebarSettingsPage(model, innerDetailPadding)
                        "now_playing_settings" -> NowPlayingSettingsPage(innerDetailPadding, inPaneOpen)
                        "lyrics_settings" -> LyricsSettingsPage(innerDetailPadding, inPaneOpen)
                        "audio_settings" -> AudioPreferencesPage(model, innerDetailPadding, inPaneOpen)
                        "desktop_widget_settings" -> DesktopWidgetSettingsPage(model, innerDetailPadding, widgetTierTab)
                        "diagnostics" -> DiagnosticsPage(model, innerDetailPadding, inPaneOpen)
                        "about" -> AboutPage(model, innerDetailPadding, inPaneOpen, onEnterOobe)
                        "theme" -> ThemePage(model, innerDetailPadding)
                        "navigation_material" -> NavigationMaterialPage(model, innerDetailPadding)
                        "alive_material" -> AliveMaterialPage(model, innerDetailPadding)
                        "home_order" -> HomeOrderPage(
                            model = model,
                            target = btm.m.auraplayer.data.HomeSectionTarget.KUGOU,
                            padding = innerDetailPadding,
                        )
                        "kugou_login" -> CloudSettingsPage(model, innerDetailPadding, 3, inPaneOpen)
                        "blocked_songs" -> BlockedSongsPage(model, innerDetailPadding)
                        "artist_album_settings" -> ArtistAlbumSettingsPage(innerDetailPadding)
                        "cutout_ring" -> CutoutRingSettingsPage(innerDetailPadding)
                        "software_update" -> SoftwareUpdatePage(innerDetailPadding, inPaneOpen)
                        "update_log" -> UpdateLogPage(innerDetailPadding)
                        "performance_monitor" -> PerformanceMonitorPage(model, innerDetailPadding)
                        "crash_logs" -> CrashLogPage(innerDetailPadding)
                        "donate" -> DonatePage(innerDetailPadding)
                        else -> AppearanceSettingsPage(model, innerDetailPadding, inPaneOpen)
                    }
                }
            },
        )
    } else {
        WheelLazyColumn(
            (if (layout.tablet && !filtering) settingsFormModifier() else pageContentModifier())
                .background(settingsBackground)
                .let { if (searchActive) it.imePadding() else it },
            state = listState,
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = settingsListContent,
        )
    }
}

@Composable
private fun SettingsEntryIcon(
    icon: ImageVector,
    tint: Color,
    style: SettingsIconStyle,
    dynamicColorEnabled: Boolean,
) {
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < 0.5f
    val accent = if (dynamicColorEnabled) scheme.primary else tint
    val glyphOnFilled = if (dynamicColorEnabled && accent.luminance() > 0.62f) scheme.onPrimary else Color.White

    @Composable
    fun FilledBadge(shape: Shape) {
        Box(
            modifier = Modifier
                .padding(end = 4.dp)
                .size(29.dp)
                .clip(shape)
                .background(accent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = glyphOnFilled,
            )
        }
    }

    when (style) {
        SettingsIconStyle.NONE -> Unit
        SettingsIconStyle.ELEMENT -> {
            Box(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(28.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = accent,
                )
            }
        }
        SettingsIconStyle.ROUNDED -> FilledBadge(RoundedCornerShape(9.dp))
        SettingsIconStyle.CIRCLE -> FilledBadge(CircleShape)
        SettingsIconStyle.HOLLOW -> {
            val badgeShape = RoundedCornerShape(9.dp)
            Box(
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(29.dp)
                    .clip(badgeShape)
                    .background(accent.copy(alpha = if (dark) 0.16f else 0.10f))
                    .border(width = 1.dp, color = accent.copy(alpha = 0.55f), shape = badgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                    tint = accent,
                )
            }
        }
    }
}


@Composable
internal fun InlineSettingControl(key: InlineSettingKey, model: AuraViewModel) {
    val value = model.settings.value
    val highlightId = when (key) {
        InlineSettingKey.NAVIGATION_STYLE -> "navigation_style"
        InlineSettingKey.NAV_VERTICAL_OFFSET -> "nav_vertical_offset"
        InlineSettingKey.NAVIGATION_LABELS -> "navigation_labels"
        InlineSettingKey.PREDICTIVE_BACK -> "predictive_back"
        InlineSettingKey.ADAPT_IRREGULAR_COVERS -> "adapt_irregular_covers"
        InlineSettingKey.DISABLE_CLOUD -> "disable_cloud"
        InlineSettingKey.SELECT_LANGUAGE -> "select_language"
    }
    SettingsHighlightItem(highlightId) {
        when (key) {
            InlineSettingKey.NAVIGATION_STYLE -> {
                val navOptions = listOf(
                    NavigationStyle.HYPER_OS to tr("nav_hyper_glass", "HyperOS 玻璃"),
                    NavigationStyle.LIQUID_GLASS to tr("nav_liquid", "液态玻璃导航栏"),
                    NavigationStyle.SMOOTH to tr("nav_smooth", "流畅材质"),
                )
                val navigation = NavigationStyle.fromPreference(value.navigation)
                GlassDropdownPreference(
                    tr("app_glass_material", "材质"),
                    navOptions.map { it.second },
                    navOptions.indexOfFirst { it.first == navigation },
                    backdrop = LocalToolbarBackdrop.current,
                ) { index ->
                    model.updateSettings { it.copy(navigation = navOptions[index].first.preferenceValue) }
                }
            }
            InlineSettingKey.NAV_VERTICAL_OFFSET -> {
                SliderPreference(
                    tr("nav_vertical_offset", "底部导航栏垂直偏移"),
                    value.navigationOffsetDp.toFloat(),
                    NAVIGATION_OFFSET_DP_RANGE.first.toFloat()..NAVIGATION_OFFSET_DP_RANGE.last.toFloat(),
                    "${value.navigationOffsetDp} dp",
                    steps = NAVIGATION_OFFSET_DP_RANGE.last - NAVIGATION_OFFSET_DP_RANGE.first - 1,
                    defaultValue = 0f,
                    centerValue = 0f,
                ) { offset ->
                    model.updateSettings { it.copy(navigationOffsetDp = offset.roundToInt()) }
                }
            }
            InlineSettingKey.NAVIGATION_LABELS -> {
                GlassDropdownPreference(
                    tr("navigation_labels", "底部导航栏标签显示方式"),
                    listOf(tr("icons_and_text", "图标和文本"), tr("icons_only", "仅图标"), tr("text_only", "仅文本")),
                    listOf("icon_and_text", "icon_only", "text_only").indexOf(value.labels).coerceAtLeast(0),
                    backdrop = LocalToolbarBackdrop.current,
                ) { index ->
                    model.updateSettings { it.copy(labels = listOf("icon_and_text", "icon_only", "text_only")[index]) }
                }
            }
            InlineSettingKey.PREDICTIVE_BACK -> {
                SwitchPreference(
                    tr("predictive_back", "预测性返回动画"),
                    checked = value.predictive,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(predictive = checked) } },
                )
            }
            InlineSettingKey.ADAPT_IRREGULAR_COVERS -> {
                SwitchPreference(
                    title = tr("adapt_irregular_covers", "适配不规则封面"),
                    summary = tr("adapt_irregular_covers_summary", "非 1:1 比例的封面将按原图比例自适应容器尺寸，不再强制裁剪为正方形"),
                    checked = value.adaptIrregularCovers,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(adaptIrregularCovers = checked) } },
                )
            }
            InlineSettingKey.DISABLE_CLOUD -> {
                SwitchPreference(
                    tr("disable_cloud", "关闭所有云端功能"),
                    tr("disable_cloud_summary", "开启后隐藏并关闭酷狗概念版云端功能，成为纯本地播放器"),
                    checked = value.cloudDisabled,
                    onCheckedChange = { checked -> model.updateSettings { it.copy(cloudDisabled = checked) } },
                )
            }
            InlineSettingKey.SELECT_LANGUAGE -> {
                GlassDropdownPreference(
                    tr("select_language", "选择语言"),
                    listOf(tr("chinese", "简体中文"), tr("english", "English")),
                    if (value.language == "en") 1 else 0,
                    backdrop = LocalToolbarBackdrop.current,
                ) { index ->
                    model.updateSettings { it.copy(language = if (index == 0) "zh" else "en") }
                    I18n.language = model.settings.value.language
                }
            }
        }
    }
}

@Composable
internal fun BlacklistDialog(model: AuraViewModel, close: () -> Unit) {
    val context = LocalContext.current
    var folders by remember { mutableStateOf(model.settings.value.blacklist) }
    var confirmClear by remember { mutableStateOf(false) }
    var folderError by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrDefault("")
            val path = id.substringAfter(':', "")
            val volume = id.substringBefore(':').let { if (it == "primary") "external_primary" else it.lowercase() }
            if (path.isNotBlank() && uri.authority == "com.android.externalstorage.documents") {
                folders = folders + "$volume:${LibraryFilter.normalize(path)}"
                saved = false
                folderError = ""
            } else folderError = tr("unsupported_folder", "请选择手机或存储卡中的音乐文件夹")
        }
    }
    WindowDialog(true, title = tr("blacklist", "黑名单"), summary = tr("blacklist_summary", "媒体库中将会隐藏黑名单文件夹中的内容"),
        titleTextAlign = TextAlign.Start, summaryTextAlign = TextAlign.Start, onDismissRequest = close) {
        WheelLazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
            if (folders.isEmpty()) item { Text(tr("blacklist_empty", "尚未添加文件夹"), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, modifier = Modifier.padding(vertical = 18.dp)) }
            items(folders.sorted()) { folder ->
                val volume = folder.substringBefore(':', "")
                val path = folder.substringAfter(':', folder)
                val storage = if (volume == "external_primary") tr("internal_storage", "内部存储") else tr("storage_card", "存储卡")
                BasicComponent(title = path, summary = storage, onClick = {}, endActions = {
                    IconButton(onClick = { folders = folders - folder; saved = false }) { Text("×") }
                })
            }
        }
        if (folderError.isNotBlank()) Text(folderError, color = MiuixTheme.colorScheme.error, style = MiuixTheme.textStyles.body2)
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ confirmClear = true }, Modifier.weight(1f), enabled = folders.isNotEmpty()) { Text(tr("clear", "清空")) }
            GlassDialogButton({ picker.launch(null) }, Modifier.weight(1f)) { Text(tr("add", "添加")) }
        }
        GlassDialogButton({ model.updateSettings { it.copy(blacklist = folders) }; saved = true }, Modifier.fillMaxWidth().padding(top = 12.dp), colors = ButtonDefaults.buttonColorsPrimary()) {
            Text(if (saved) tr("saved", "已保存") else tr("save", "保存"))
        }
        GlassDialogButton({ model.updateSettings { it.copy(blacklist = folders) }; close() }, Modifier.fillMaxWidth().padding(top = 10.dp)) { Text(tr("done", "完成")) }
    }
    WindowDialog(confirmClear, title = tr("clear_blacklist", "清空黑名单？"), summary = tr("clear_blacklist_summary", "保存后，这些文件夹中的音乐将重新出现在媒体库"), onDismissRequest = { confirmClear = false }) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ confirmClear = false }, Modifier.weight(1f)) { Text(tr("cancel", "取消")) }
            GlassDialogButton({ folders = emptySet(); saved = false; confirmClear = false }, Modifier.weight(1f)) { Text(tr("clear", "清空")) }
        }
    }
}

@Composable
fun ThemePage(model: AuraViewModel, padding: PaddingValues) {
    val value = model.settings.value
    DisposableEffect(Unit) { onDispose { model.settings.previewColor = null; model.settings.previewPageBackgroundColor = null } }
    val colorIds = listOf("system", "cover") + colorPresets.map { it.first } + "custom"
    val colorNames = listOf(tr("follow_system", "跟随系统"), tr("follow_cover", "跟随封面")) + colorPresets.map { tr("color_${it.first}", it.second) } + tr("custom", "自定义")
    val listState = rememberLazyListState()
    HandleSettingsHighlightScroll(listState) { targetId ->
        when (targetId) {
            "disable_advanced_material" -> 0
            "color_extraction_mode" -> 1
            else -> null
        }
    }
    WheelLazyColumn(pageContentModifier(), state = listState, contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Group(tr("theme", "主题与风格")) {
                SettingsHighlightItem("disable_advanced_material") {
                    SwitchPreference(
                        tr("disable_advanced_material", "关闭玻璃与流光效果"),
                        tr("disable_advanced_material_summary", "开启后统一改为纯色界面，更省电也更清爽"),
                        value.disableAdvancedMaterial,
                    ) { checked -> model.updateSettings { it.copy(disableAdvancedMaterial = checked) } }
                }
            }
        }
        item {
            Group(tr("colors", "颜色")) {
                val extractionModes = listOf(
                    btm.m.auraplayer.data.ColorExtractionMode.OFF,
                    btm.m.auraplayer.data.ColorExtractionMode.OKLAB,
                    btm.m.auraplayer.data.ColorExtractionMode.MONET,
                )
                val extractionLabels = listOf(
                    tr("color_extraction_off", "关闭"),
                    tr("color_extraction_oklab", "Oklab 颜色"),
                    tr("color_extraction_monet", "Monet 颜色"),
                )
                SettingsHighlightItem("color_extraction_mode") {
                    GlassDropdownPreference(
                        tr("color_extraction_mode", "取色模式"),
                        extractionLabels,
                        extractionModes.indexOf(value.colorExtractionMode).coerceAtLeast(0),
                        backdrop = LocalToolbarBackdrop.current,
                    ) { index ->
                        val nextMode = extractionModes[index]
                        if (nextMode == btm.m.auraplayer.data.ColorExtractionMode.OFF) {
                            model.settings.previewColor = null
                        }
                        model.updateSettings { it.copy(colorExtractionMode = nextMode) }
                    }
                }
                AnimatedVisibility(value.dynamicColorEnabled,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f)) {
                    Column {
                        GlassDropdownPreference(tr("color_theme", "颜色主题"), colorNames, colorIds.indexOf(value.color).coerceAtLeast(0), backdrop = LocalToolbarBackdrop.current) { index ->
                            model.settings.previewColor = null
                            model.updateSettings { it.copy(color = colorIds[index]) }
                        }
                        GlassDropdownPreference(tr("palette", "调色盘"), listOf(tr("palette_tonal", "柔和彩调"), tr("palette_neutral", "中性"), tr("palette_vibrant", "鲜艳"),
                            tr("palette_expressive", "丰富表现"), tr("palette_rainbow", "彩虹"), tr("palette_fruit", "水果沙拉"), tr("palette_mono", "单色"), tr("palette_fidelity", "保真"), tr("palette_content", "内容")),
                            value.palette.coerceIn(0, 8), backdrop = LocalToolbarBackdrop.current) { index -> model.updateSettings { it.copy(palette = index) } }
                        AnimatedVisibility(value.color == "custom",
                            enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f)) {
                            ThemeSeedColorPreference(tr("choose_color", "选择颜色"), model.settings.previewColor ?: value.customColor,
                                onPreviewColor = { model.settings.previewColor = it },
                                onDismissPreview = { model.settings.previewColor = null },
                                onColorChange = { color -> model.updateSettings { it.copy(customColor = color, color = "custom") } })
                        }
                    }
                }
            }
        }
        item {
            Group(tr("page_background", "页面背景色")) {
                val bgModes = listOf(
                    btm.m.auraplayer.data.PageBackgroundMode.DEFAULT,
                    btm.m.auraplayer.data.PageBackgroundMode.CUSTOM,
                    btm.m.auraplayer.data.PageBackgroundMode.COVER_COLOR,
                    btm.m.auraplayer.data.PageBackgroundMode.COVER_COLOR_BLUR,
                    btm.m.auraplayer.data.PageBackgroundMode.COVER_BLUR,
                )
                val bgLabels = listOf(
                    tr("page_bg_default", "默认"),
                    tr("page_bg_custom", "自定义颜色"),
                    tr("page_bg_cover_color", "封面取色"),
                    tr("page_bg_cover_color_blur", "封面取色模糊"),
                    tr("page_bg_cover_blur", "封面模糊"),
                )
                GlassDropdownPreference(
                    tr("page_background_mode", "背景色来源"),
                    bgLabels,
                    bgModes.indexOf(value.pageBackgroundMode).coerceAtLeast(0),
                    backdrop = LocalToolbarBackdrop.current,
                ) { index ->
                    val nextMode = bgModes[index]
                    if (nextMode != btm.m.auraplayer.data.PageBackgroundMode.CUSTOM) {
                        model.settings.previewPageBackgroundColor = null
                    }
                    model.updateSettings { it.copy(pageBackgroundMode = nextMode) }
                }
                AnimatedVisibility(
                    value.pageBackgroundMode == btm.m.auraplayer.data.PageBackgroundMode.CUSTOM,
                    enter = fadeIn(tween(180)) + scaleIn(tween(180), initialScale = .96f),
                    exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = .96f),
                ) {
                    ThemeSeedColorPreference(
                        tr("choose_color", "选择颜色"),
                        model.settings.previewPageBackgroundColor ?: value.pageBackgroundColor,
                        onPreviewColor = { model.settings.previewPageBackgroundColor = it },
                        onDismissPreview = { model.settings.previewPageBackgroundColor = null },
                        onColorChange = { color ->
                            model.updateSettings { it.copy(pageBackgroundColor = color, pageBackgroundMode = btm.m.auraplayer.data.PageBackgroundMode.CUSTOM) }
                        },
                    )
                }
            }
        }
    }

}

/** 云端设置二级页面，按「通用 / 酷狗概念版」分页承载全部云端相关配置。 */
@Composable
fun CloudSettingsPage(
    model: AuraViewModel,
    padding: PaddingValues,
    selectedTab: Int,
    open: (String) -> Unit,
) {
    WheelLazyColumn(pageContentModifier(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when (selectedTab) {
            0 -> cloudGeneralItems(model)
            else -> kugouCloudItems(model, open)
        }
    }
}

private fun LazyListScope.cloudGeneralItems(model: AuraViewModel) {
    item(key = "cloud_general_display") {
        val value = model.settings.value
        Group(tr("cloud_general_display", "内容与显示")) {
            SwitchPreference(
                title = tr("cloud_show_vip_level", "显示账号 VIP 等级"),
                summary = tr("cloud_show_vip_level_summary", "在云端页面显示会员标识，关闭则显示 UID"),
                checked = value.cloudShowVipLevel,
                onCheckedChange = { enabled -> model.updateSettings { it.copy(cloudShowVipLevel = enabled) } },
            )
        }
    }
    item(key = "cloud_general_cache") {
        Group(tr("cache_and_traffic", "流量与缓存")) {
            val cellularOptions = listOf(
                btm.m.auraplayer.playback.StreamQuality.STANDARD,
                btm.m.auraplayer.playback.StreamQuality.HIGHER,
                btm.m.auraplayer.playback.StreamQuality.HIGH,
                btm.m.auraplayer.playback.StreamQuality.LOSSLESS,
                null,
            )
            val cellularLabels = listOf(
                tr("quality_standard", "标准"),
                tr("quality_higher", "较高"),
                tr("quality_high", "极高"),
                tr("quality_lossless", "无损"),
                tr("cellular_quality_follow", "跟随默认音质"),
            )
            GlassDropdownPreference(
                title = tr("cellular_quality", "移动网络音质"),
                items = cellularLabels,
                selectedIndex = cellularOptions.indexOf(model.cellularQuality).coerceAtLeast(0),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeCellularQuality(cellularOptions[index])
            }
            val preloadOptions = btm.m.auraplayer.playback.NextTrackPreloadPolicy.entries
            val preloadLabels = listOf(
                tr("next_track_preload_off", "关闭"),
                tr("next_track_preload_wifi", "仅 Wi-Fi"),
                tr("next_track_preload_all", "Wi-Fi 与移动网络"),
            )
            GlassDropdownPreference(
                title = tr("next_track_preload", "下一首预加载"),
                items = preloadLabels,
                selectedIndex = preloadOptions.indexOf(model.nextTrackPreload).takeIf { it >= 0 } ?: 1,
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeNextTrackPreload(preloadOptions[index])
            }
            val cacheOptions = btm.m.auraplayer.playback.PlaybackPreferences.AUDIO_CACHE_LIMIT_OPTIONS_MB
            val cacheLabels = cacheOptions.map { mb -> if (mb >= 1024) "${mb / 1024} GB" else "$mb MB" }
            GlassDropdownPreference(
                title = tr("audio_cache_limit", "音频缓存上限"),
                items = cacheLabels,
                selectedIndex = cacheOptions.indexOf(model.audioCacheMaxMb).coerceAtLeast(2),
                backdrop = LocalToolbarBackdrop.current,
            ) { index ->
                model.changeAudioCacheMaxMb(cacheOptions[index])
            }
            CloudCachePreference(model)
        }
    }
}

fun openUrl(context: android.content.Context, url: String) {
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
}
