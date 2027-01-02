// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.LinearEasing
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.MusicSearchHit
import btm.m.auraplayer.data.SearchCategory
import btm.m.auraplayer.data.SearchContentScope
import btm.m.auraplayer.ui.player.SongActionRequest
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.distinctUntilChanged
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SearchPage(
    model: AuraViewModel,
    expanded: Boolean,
    interactionEnabled: Boolean,
    restored: Boolean,
    onOpenSongActions: (SongActionRequest) -> Unit,
    onDismiss: () -> Unit,
    onClosed: () -> Unit,
    onProgress: (Float) -> Unit,
) {
    val motion = remember { Animatable(0f) }
    val latestOnClosed by rememberUpdatedState(onClosed)
    val latestOnProgress by rememberUpdatedState(onProgress)
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(expanded) {
        if (!expanded) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
        val spec = if (expanded) {
            AuraMotion.pageSlideSpring<Float>()
        } else {
            spring(dampingRatio = 0.94f, stiffness = 480f)
        }
        motion.animateTo(if (expanded) 1f else 0f, spec)
        if (!expanded) latestOnClosed()
    }
    LaunchedEffect(motion) {
        snapshotFlow { motion.value }
            .distinctUntilChanged()
            .collect { latestOnProgress(it) }
    }
    BackHandler(enabled = interactionEnabled) { onDismiss() }

    val settings = model.settings.value
    val searchConfig = settings.search
    val allowedScopes = searchConfig.effectiveSources(settings.cloudDisabled)
    val showScopeTabs = model.cloudEnabled && allowedScopes.size > 1
    val showCategoryTabs = searchConfig.showCategoryTabs
    val query = model.searchQuery
    val searchCloud = model.searchCloud
    val searchCategory = model.searchCategory
    val hits = model.searchHits
    val hasMore = model.searchHasMore
    val searching = model.searching
    val searchHistory = if (searchConfig.historyEnabled) model.searchHistory else emptyList()
    val kugouSuggestionsEnabled = settings.kugouOnly || settings.cloudSearchSource == "kugou"
    val suggestions = if (kugouSuggestionsEnabled) model.kugouSuggestions else emptyList()

    val scope = if (searchCloud) SearchContentScope.CLOUD else SearchContentScope.LOCAL
    val types = remember(scope, settings.cloudSearchSource, searchConfig) {
        searchConfig.categories(scope, settings.cloudSearchSource)
    }
    val tabLabels = remember(types, I18n.language) {
        types.map { searchCategoryLabel(it) }
    }
    val selectedCategoryIndex = types.indexOf(searchCategory).coerceAtLeast(0)

    val emptyHint = when {
        !model.cloudEnabled || allowedScopes == setOf(SearchContentScope.LOCAL) ->
            tr("search_start_local_only", "搜索本地歌曲、艺术家或专辑")
        allowedScopes == setOf(SearchContentScope.CLOUD) ->
            tr("search_start_cloud_only", "搜索云端歌曲、艺术家或专辑")
        else -> tr("category_search_start", "搜索本地与酷狗歌曲、歌手或专辑")
    }
    val searchTitle = tr("category_search_title", "搜索")
    val materialUi = LocalAppUiStyle.current == AppUiStyle.MATERIAL
    val expressiveScheme = if (materialUi) rememberActiveExpressiveScheme() else null
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val pageBackground = if (materialUi && expressiveScheme != null) {
        expressiveScheme.surface
    } else {
        MiuixTheme.colorScheme.background
    }
    val searchContentBackdrop = rememberLayerBackdrop {
        drawRect(pageBackground)
        drawContent()
    }

    val listState = rememberLazyListState()
    val savedScrollPositions = remember(query) {
        mutableMapOf<Pair<Boolean, SearchCategory>, Pair<Int, Int>>()
    }
    val activeScrollKey = searchCloud to searchCategory
    var lastScrollKey by remember(query) { mutableStateOf(activeScrollKey) }
    LaunchedEffect(activeScrollKey) {
        if (lastScrollKey != activeScrollKey) {
            savedScrollPositions[lastScrollKey] =
                listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
            val target = savedScrollPositions[activeScrollKey] ?: (0 to 0)
            if (listState.firstVisibleItemIndex != target.first ||
                listState.firstVisibleItemScrollOffset != target.second
            ) {
                listState.scrollToItem(target.first, target.second)
            }
            lastScrollKey = activeScrollKey
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .zIndex(20f)
            .semantics { paneTitle = searchTitle }
            .graphicsLayer {
                val p = motion.value
                alpha = p.coerceIn(0f, 1f)
                translationY = if (p >= 0.999f) 0f else (1f - p) * 28.dp.toPx()
            },
    ) {
        CompositionLocalProvider(LocalDialogBackdrop provides searchContentBackdrop) {
            BoxWithConstraints(
                Modifier
                    .fillMaxSize()
                    .layerBackdrop(searchContentBackdrop)
                    .background(pageBackground)
                    .clickable(enabled = interactionEnabled, interactionSource = null, indication = null, onClick = {}),
            ) {
                val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
                val bottomInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                val maxContentWidth = 920.dp
                val fieldMargin = 16.dp
                val containerWidth = maxWidth
                val resultColumns = if (containerWidth >= 720.dp) 2 else 1

                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(top = topInset)
                        .imePadding(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    // Header row: Back button + 「本地 | 在线」 switcher
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = maxContentWidth)
                            .padding(horizontal = 8.dp, vertical = 6.dp)
                            .height(48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            enabled = interactionEnabled && expanded,
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Symbol.Back.toImageVector(),
                                contentDescription = tr("back", "返回"),
                                modifier = Modifier.size(22.dp),
                                tint = expressiveScheme?.onSurface ?: MiuixTheme.colorScheme.onSurface,
                            )
                        }
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (showScopeTabs && !settings.cloudDisabled) {
                                SearchScopeBar(
                                    searchCloud = searchCloud,
                                    expressiveScheme = expressiveScheme,
                                    dark = dark,
                                    enabled = interactionEnabled && expanded,
                                    onSelect = model::changeSearchScope,
                                )
                            } else {
                                Text(
                                    searchTitle,
                                    style = MiuixTheme.textStyles.title3,
                                    color = expressiveScheme?.onSurface ?: MiuixTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                )
                            }
                        }
                        Spacer(Modifier.size(44.dp))
                    }

                    // Search input bar (native themed surface, zero offscreen shader flash)
                    SearchInputBar(
                        query = query,
                        hint = tr("category_search_placeholder", "搜索歌曲、艺术家或专辑"),
                        expressiveScheme = expressiveScheme,
                        dark = dark,
                        autoFocus = searchConfig.autoFocusKeyboard && !restored && interactionEnabled && expanded,
                        enabled = interactionEnabled && expanded,
                        onQueryChange = { value ->
                            model.search(value)
                            if (kugouSuggestionsEnabled) model.updateKugouSuggestions(value)
                        },
                        onSubmit = {
                            model.submitCurrentSearch()
                            model.recordSearchHistory()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = maxContentWidth)
                            .padding(start = fieldMargin, end = fieldMargin, top = 4.dp, bottom = 8.dp),
                    )

                    // Category filter bar (continuous draw-phase sliding pill)
                    if (showCategoryTabs && tabLabels.isNotEmpty()) {
                        val tabsWidth = (containerWidth.coerceAtMost(maxContentWidth) - fieldMargin * 2).coerceAtLeast(0.dp)
                        SearchCategoryBar(
                            tabs = tabLabels,
                            selectedIndex = selectedCategoryIndex,
                            tabsWidth = tabsWidth,
                            expressiveScheme = expressiveScheme,
                            dark = dark,
                            onSelect = { index ->
                                if (expanded && interactionEnabled) {
                                    types.getOrNull(index)?.let(model::changeSearchCategory)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = maxContentWidth)
                                .padding(bottom = 4.dp),
                        )
                    }

                    // Subtle fixed-height loading hairline (never dims or shifts results)
                    SearchLoadingHairline(
                        active = searching && query.isNotBlank() && hits.isNotEmpty(),
                        color = expressiveScheme?.primary ?: MiuixTheme.colorScheme.primary,
                        modifier = Modifier
                            .widthIn(max = maxContentWidth)
                            .fillMaxWidth()
                            .padding(horizontal = fieldMargin + 4.dp)
                            .height(3.dp),
                    )

                    // Results / history / suggestions list
                    WheelLazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = maxContentWidth)
                            .weight(1f),
                        state = listState,
                        userScrollEnabled = expanded,
                        contentPadding = PaddingValues(
                            start = fieldMargin,
                            end = fieldMargin,
                            top = 4.dp,
                            bottom = bottomInset + 24.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (query.isNotBlank() && suggestions.isNotEmpty()) {
                            item("suggestions") {
                                SearchCardContainer(expressiveScheme = expressiveScheme, dark = dark) {
                                    SearchSuggestionsList(
                                        suggestions = suggestions,
                                        enabled = interactionEnabled && expanded,
                                        onSelect = { term ->
                                            model.search(term, immediate = true)
                                            model.recordSearchHistory(term)
                                        },
                                    )
                                }
                            }
                        }
                        when {
                            query.isBlank() && searchHistory.isNotEmpty() -> {
                                item("history") {
                                    SearchCardContainer(expressiveScheme = expressiveScheme, dark = dark) {
                                        SearchHistoryList(
                                            history = searchHistory,
                                            enabled = interactionEnabled && expanded,
                                            onSelect = { term ->
                                                model.search(term, immediate = true)
                                                model.recordSearchHistory(term)
                                            },
                                            onRemove = model::removeSearchHistoryItem,
                                            onClear = model::clearSearchHistory,
                                        )
                                    }
                                }
                            }
                            query.isBlank() -> {
                                item("empty_hint") {
                                    SearchCardContainer(expressiveScheme = expressiveScheme, dark = dark) {
                                        Text(
                                            emptyHint,
                                            modifier = Modifier.padding(20.dp),
                                            style = MiuixTheme.textStyles.body2,
                                            color = expressiveScheme?.onSurfaceVariant
                                                ?: MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                            hits.isEmpty() && searching -> {
                                item("searching") {
                                    SearchCardContainer(expressiveScheme = expressiveScheme, dark = dark) {
                                        Text(
                                            tr("searching", "正在搜索…"),
                                            modifier = Modifier.padding(20.dp),
                                            style = MiuixTheme.textStyles.body2,
                                            color = expressiveScheme?.onSurfaceVariant
                                                ?: MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                            hits.isEmpty() -> {
                                item("no_results") {
                                    SearchCardContainer(expressiveScheme = expressiveScheme, dark = dark) {
                                        Text(
                                            tr("category_search_no_results", "没有找到匹配的音乐"),
                                            modifier = Modifier.padding(20.dp),
                                            style = MiuixTheme.textStyles.body2,
                                            color = expressiveScheme?.onSurfaceVariant
                                                ?: MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        )
                                    }
                                }
                            }
                            else -> {
                                val rows = hits.chunked(resultColumns)
                                itemsIndexed(
                                    rows,
                                    key = { _, row -> row.joinToString("|") { it.key } },
                                ) { _, row ->
                                    Row(
                                        Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        row.forEach { hit ->
                                            val songForMenu = hit.song?.takeIf {
                                                searchConfig.showResultMore &&
                                                    hit.kind != SearchCategory.ALBUM &&
                                                    hit.kind != SearchCategory.ARTIST
                                            }
                                            SearchResultCard(
                                                hit = hit,
                                                showCategoryTag = searchCategory == SearchCategory.ALL,
                                                showVipBadge = hit.song?.shouldShowVipBadge(settings) == true,
                                                expressiveScheme = expressiveScheme,
                                                dark = dark,
                                                enabled = interactionEnabled && expanded,
                                                onMore = songForMenu?.let { song ->
                                                    { onOpenSongActions(SongActionRequest(song, searchContentBackdrop)) }
                                                },
                                                onClick = {
                                                    model.openSearchHit(hit)
                                                    val closeAfterPlayback = searchConfig.closeOnPlay && hit.kind in listOf(
                                                        SearchCategory.SONG,
                                                        SearchCategory.LYRICS,
                                                        SearchCategory.VOICE,
                                                    )
                                                    if (closeAfterPlayback) onDismiss()
                                                },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        repeat(resultColumns - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                                if (hasMore) {
                                    item("load_more") {
                                        Box(
                                            Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            val moreBg = expressiveScheme?.surfaceContainerHigh
                                                ?: MiuixTheme.colorScheme.surfaceContainer
                                            val moreFg = expressiveScheme?.primary
                                                ?: MiuixTheme.colorScheme.primary
                                            val interaction = remember { MutableInteractionSource() }
                                            Box(
                                                Modifier
                                                    .pressScaleInDraw(interaction, pressedScale = 0.96f)
                                                    .clip(CircleShape)
                                                    .background(moreBg, CircleShape)
                                                    .clickable(
                                                        interactionSource = interaction,
                                                        indication = null,
                                                        enabled = interactionEnabled && expanded && !searching,
                                                    ) { model.loadMoreSearch() }
                                                    .padding(horizontal = 24.dp, vertical = 10.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                Text(
                                                    tr("load_more", "加载更多"),
                                                    style = MiuixTheme.textStyles.body2.copy(fontWeight = FontWeight.Medium),
                                                    color = moreFg,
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
        }
    }
}

@Composable
private fun SearchScopeBar(
    searchCloud: Boolean,
    expressiveScheme: AuraExpressiveScheme?,
    dark: Boolean,
    enabled: Boolean,
    onSelect: (Boolean) -> Unit,
) {
    val containerColor = when {
        expressiveScheme != null -> expressiveScheme.surfaceContainerHigh
        dark -> Color(0xFF1E1E22)
        else -> MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val indicatorColor = when {
        expressiveScheme != null -> expressiveScheme.secondaryContainer
        dark -> Color(0xFF3A3A40)
        else -> MiuixTheme.colorScheme.surface
    }
    val selectedFg = expressiveScheme?.onSecondaryContainer ?: MiuixTheme.colorScheme.onSurface
    val unselectedFg = expressiveScheme?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    val slideFraction = animateFloatAsState(
        targetValue = if (searchCloud) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.86f, stiffness = 540f),
        label = "searchScopeSlide",
    )
    val options = listOf(false to tr("local", "本地"), true to tr("cloud", "在线"))
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .padding(3.dp),
    ) {
        Row(
            modifier = Modifier
                .width(156.dp)
                .height(36.dp)
                .drawBehind {
                    val slotW = size.width / 2f
                    val left = slideFraction.value * slotW
                    drawRoundRect(
                        color = indicatorColor,
                        topLeft = Offset(left, 0f),
                        size = Size(slotW, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            options.forEach { (isCloud, label) ->
                val active = searchCloud == isCloud
                val interaction = remember { MutableInteractionSource() }
                val textColor by animateColorAsState(
                    targetValue = if (active) selectedFg else unselectedFg,
                    animationSpec = tween(160, easing = AuraMotion.EmphasizedDecelerate),
                    label = "searchScopeFg",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .pressScaleInDraw(interaction, pressedScale = 0.96f)
                        .clip(CircleShape)
                        .semantics { this.selected = active }
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            enabled = enabled && !active,
                            role = Role.Tab,
                        ) { onSelect(isCloud) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MiuixTheme.textStyles.body2.copy(
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = textColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchInputBar(
    query: String,
    hint: String,
    expressiveScheme: AuraExpressiveScheme?,
    dark: Boolean,
    autoFocus: Boolean,
    enabled: Boolean,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val containerColor = when {
        expressiveScheme != null -> expressiveScheme.surfaceContainerHigh
        dark -> Color(0xFF1E1E22)
        else -> MiuixTheme.colorScheme.surfaceContainerHigh
    }
    val primaryColor = expressiveScheme?.primary ?: MiuixTheme.colorScheme.primary
    val idleBorder = expressiveScheme?.outlineVariant?.copy(alpha = 0.30f)
        ?: MiuixTheme.colorScheme.outline.copy(alpha = if (dark) 0.16f else 0.14f)
    val borderColor by animateColorAsState(
        targetValue = if (focused) primaryColor.copy(alpha = 0.45f) else idleBorder,
        animationSpec = tween(160, easing = AuraMotion.EmphasizedDecelerate),
        label = "searchInputBorder",
    )
    val textColor = expressiveScheme?.onSurface ?: MiuixTheme.colorScheme.onSurface
    val mutedColor = expressiveScheme?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary

    Row(
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .border(0.8.dp, borderColor, CircleShape)
            .clickable(enabled = enabled, interactionSource = null, indication = null) {
                focusRequester.requestFocus()
                keyboard?.show()
            }
            .padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            MiuixIcons.Symbol.Search.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = if (focused) primaryColor else mutedColor,
        )
        Spacer(Modifier.width(10.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .focusRequester(focusRequester)
                .onFocusChanged { focused = it.isFocused }
                .semantics { contentDescription = hint },
            singleLine = true,
            enabled = enabled,
            textStyle = MiuixTheme.textStyles.body1.copy(color = textColor),
            cursorBrush = SolidColor(primaryColor),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                focusManager.clearFocus()
                keyboard?.hide()
                onSubmit()
            }),
            decorationBox = { input ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            hint,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MiuixTheme.textStyles.body1,
                            color = mutedColor,
                        )
                    }
                    input()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(
                onClick = { if (enabled) onQueryChange("") },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    MiuixIcons.Symbol.Close1.toImageVector(),
                    contentDescription = tr("category_search_clear", "清除"),
                    modifier = Modifier.size(18.dp),
                    tint = mutedColor,
                )
            }
        } else {
            Spacer(Modifier.width(10.dp))
        }
    }
}

@Composable
private fun SearchCategoryBar(
    tabs: List<String>,
    selectedIndex: Int,
    tabsWidth: Dp,
    expressiveScheme: AuraExpressiveScheme?,
    dark: Boolean,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val scheme = MiuixTheme.colorScheme
    val dynamicColorEnabled = LocalAuraColorStyle.current.isDynamicEnabled
    val resolved = resolveSoftGlassHeaderTabsColors(
        surface = scheme.surface,
        surfaceContainer = scheme.surfaceContainer,
        primary = scheme.primary,
        primaryContainer = scheme.primaryContainer,
        onSurface = scheme.onSurface,
        dynamicColorEnabled = dynamicColorEnabled,
    )
    val containerColor = when {
        expressiveScheme != null -> expressiveScheme.surfaceContainerHighest
        dark -> Color(0xFF1D1D21)
        else -> resolved.surfaceTint
    }
    val indicatorColor = expressiveScheme?.secondaryContainer ?: resolved.selectedContainer
    val selectedFg = expressiveScheme?.onSecondaryContainer ?: resolved.selectedContent
    val unselectedFg = expressiveScheme?.onSurfaceVariant ?: resolved.unselectedContent
    val borderColor = when {
        expressiveScheme != null -> expressiveScheme.outlineVariant.copy(alpha = 0.25f)
        dark -> Color.White.copy(alpha = 0.08f)
        else -> scheme.outline.copy(alpha = 0.14f)
    }

    val safeSelected = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    val useScroll = tabsWidth < (tabs.size * 58).dp
    val colorSpec: AnimationSpec<Color> = remember(expressiveScheme != null) {
        if (expressiveScheme != null) m3ExpressiveEffectsSpring()
        else tween(160, easing = AuraMotion.EmphasizedDecelerate)
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        if (!useScroll) {
            val indicatorFraction = animateFloatAsState(
                targetValue = safeSelected.toFloat(),
                animationSpec = spring(dampingRatio = 0.88f, stiffness = 560f),
                label = "searchCategorySlide",
            )
            val count = tabs.size.coerceAtLeast(1)
            Row(
                modifier = Modifier
                    .width(tabsWidth)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(containerColor, CircleShape)
                    .border(0.75.dp, borderColor, CircleShape)
                    .padding(4.dp)
                    .drawBehind {
                        val slotW = size.width / count
                        val left = indicatorFraction.value.coerceIn(0f, (count - 1).toFloat()) * slotW
                        drawRoundRect(
                            color = indicatorColor,
                            topLeft = Offset(left, 0f),
                            size = Size(slotW, size.height),
                            cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                        )
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, label ->
                    val active = index == safeSelected
                    val interaction = remember { MutableInteractionSource() }
                    val textColor by animateColorAsState(
                        targetValue = if (active) selectedFg else unselectedFg,
                        animationSpec = colorSpec,
                        label = "searchCatFg",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .pressScaleInDraw(interaction, pressedScale = 0.97f)
                            .clip(CircleShape)
                            .semantics { this.selected = active }
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                            ) { if (!active) onSelect(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = textColor,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                    }
                }
            }
        } else {
            val scrollState = rememberScrollState()
            LaunchedEffect(safeSelected, tabs.size) {
                val tabPx = with(density) { 64.dp.roundToPx() }
                val itemStart = safeSelected * tabPx
                val itemEnd = itemStart + tabPx
                val viewport = scrollState.viewportSize
                if (viewport <= 0 || itemStart < scrollState.value || itemEnd > scrollState.value + viewport) {
                    val targetOffset = (itemStart - (viewport - tabPx).coerceAtLeast(0) / 2)
                        .coerceIn(0, scrollState.maxValue)
                    scrollState.animateScrollTo(targetOffset)
                }
            }
            Row(
                modifier = Modifier
                    .width(tabsWidth)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(containerColor, CircleShape)
                    .border(0.75.dp, borderColor, CircleShape)
                    .horizontalScroll(scrollState)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, label ->
                    val active = index == safeSelected
                    val interaction = remember { MutableInteractionSource() }
                    val bgState = animateColorAsState(
                        targetValue = if (active) indicatorColor else Color.Transparent,
                        animationSpec = colorSpec,
                        label = "searchCatScrollBg",
                    )
                    val textColor by animateColorAsState(
                        targetValue = if (active) selectedFg else unselectedFg,
                        animationSpec = colorSpec,
                        label = "searchCatScrollFg",
                    )
                    Box(
                        modifier = Modifier
                            .widthIn(min = 60.dp)
                            .fillMaxHeight()
                            .pressScaleInDraw(interaction, pressedScale = 0.97f)
                            .clip(CircleShape)
                            .drawBehind {
                                val c = bgState.value
                                if (c.alpha > 0f) drawRect(c)
                            }
                            .semantics { this.selected = active }
                            .clickable(
                                interactionSource = interaction,
                                indication = null,
                                role = Role.Tab,
                            ) { if (!active) onSelect(index) }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = textColor,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchLoadingHairline(
    active: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
) {
    val alpha by animateFloatAsState(
        targetValue = if (active) 1f else 0f,
        animationSpec = tween(150, easing = AuraMotion.EmphasizedDecelerate),
        label = "searchHairlineAlpha",
    )
    if (alpha <= 0.01f) {
        Spacer(modifier)
        return
    }
    val transition = rememberInfiniteTransition(label = "searchHairline")
    val offset by transition.animateFloat(
        initialValue = -0.35f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "searchHairlineOffset",
    )
    Box(
        modifier.drawBehind {
            val barW = size.width * 0.35f
            val x = offset * size.width
            drawRoundRect(
                color = color.copy(alpha = 0.65f * alpha),
                topLeft = Offset(x, (size.height - 2.dp.toPx()) / 2f),
                size = Size(barW, 2.dp.toPx()),
                cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
            )
        },
    )
}

@Composable
private fun SearchCardContainer(
    expressiveScheme: AuraExpressiveScheme?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val bg = expressiveScheme?.surfaceContainerLow ?: MiuixTheme.colorScheme.surfaceContainer
    val border = expressiveScheme?.outlineVariant?.copy(alpha = 0.28f)
        ?: MiuixTheme.colorScheme.outline.copy(alpha = if (dark) 0.12f else 0.10f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(bg, shape)
            .border(0.75.dp, border, shape),
    ) {
        content()
    }
}

@Composable
private fun SearchSuggestionsList(
    suggestions: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            tr("search_suggestion_title", "搜索建议"),
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
            style = MiuixTheme.textStyles.footnote1,
            color = colors.onSurfaceVariantSummary,
        )
        suggestions.take(8).forEach { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onSelect(term) }
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    MiuixIcons.Symbol.Search.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) .8f else .38f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    term,
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.body2,
                    color = colors.onSurface.copy(alpha = if (enabled) 1f else .38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SearchHistoryList(
    history: List<String>,
    enabled: Boolean,
    onSelect: (String) -> Unit,
    onRemove: (String) -> Unit,
    onClear: () -> Unit,
) {
    val colors = MiuixTheme.colorScheme
    Column(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                tr("search_history_title", "搜索历史"),
                modifier = Modifier.weight(1f),
                style = MiuixTheme.textStyles.footnote1,
                color = colors.onSurfaceVariantSummary,
            )
            Text(
                tr("clear", "清空"),
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = enabled, onClick = onClear)
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                style = MiuixTheme.textStyles.footnote1,
                color = colors.primary.copy(alpha = if (enabled) 1f else .38f),
            )
        }
        history.forEach { term ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = enabled) { onSelect(term) }
                    .padding(start = 16.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    MiuixIcons.Symbol.Search.toImageVector(),
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) .8f else .38f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    term,
                    modifier = Modifier.weight(1f),
                    style = MiuixTheme.textStyles.body2,
                    color = colors.onSurface.copy(alpha = if (enabled) 1f else .38f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                IconButton(
                    onClick = { onRemove(term) },
                    enabled = enabled,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        MiuixIcons.Symbol.Close1.toImageVector(),
                        contentDescription = tr("remove", "移除"),
                        modifier = Modifier.size(16.dp),
                        tint = colors.onSurfaceVariantSummary.copy(alpha = if (enabled) .75f else .38f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultCard(
    hit: MusicSearchHit,
    showCategoryTag: Boolean,
    showVipBadge: Boolean,
    expressiveScheme: AuraExpressiveScheme?,
    dark: Boolean,
    enabled: Boolean,
    onMore: (() -> Unit)?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(18.dp)
    val bg = expressiveScheme?.surfaceContainerLow ?: MiuixTheme.colorScheme.surfaceContainer
    val border = expressiveScheme?.outlineVariant?.copy(alpha = 0.25f)
        ?: MiuixTheme.colorScheme.outline.copy(alpha = if (dark) 0.12f else 0.10f)
    val onSurface = expressiveScheme?.onSurface ?: MiuixTheme.colorScheme.onSurface
    val muted = expressiveScheme?.onSurfaceVariant ?: MiuixTheme.colorScheme.onSurfaceVariantSummary
    val primary = expressiveScheme?.primary ?: MiuixTheme.colorScheme.primary
    val interaction = remember { MutableInteractionSource() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .pressScaleInDraw(interaction, pressedScale = 0.985f)
            .clip(shape)
            .background(bg, shape)
            .border(0.75.dp, border, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(start = 14.dp, end = if (onMore != null) 6.dp else 14.dp, top = 11.dp, bottom = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hit.artwork.isNotBlank()) {
            Artwork(
                uri = hit.artwork,
                modifier = Modifier.size(48.dp),
                circular = hit.kind == SearchCategory.ARTIST,
                cornerRadius = ListArtworkCornerRadius,
                requestSize = 160,
                deferInSeamlessLite = false,
            )
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                hit.title,
                style = MiuixTheme.textStyles.body1.copy(fontWeight = FontWeight.Medium),
                color = onSurface.copy(alpha = if (enabled) 1f else .38f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (hit.subtitle.isNotBlank() || showVipBadge || showCategoryTag) {
                Row(
                    modifier = Modifier.padding(top = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    if (showVipBadge) {
                        SongVipBadge(primary.copy(alpha = if (enabled) 1f else .38f))
                    }
                    if (showCategoryTag) {
                        Text(
                            searchCategoryLabel(hit.kind),
                            style = MiuixTheme.textStyles.footnote1.copy(fontWeight = FontWeight.Medium),
                            color = primary.copy(alpha = if (enabled) .85f else .38f),
                            maxLines = 1,
                        )
                    }
                    if (hit.subtitle.isNotBlank()) {
                        Text(
                            hit.subtitle,
                            style = MiuixTheme.textStyles.body2,
                            color = muted.copy(alpha = if (enabled) 1f else .38f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }
        }
        if (onMore != null) {
            IconButton(
                onClick = onMore,
                enabled = enabled,
                modifier = Modifier.size(40.dp),
            ) {
                Image(
                    imageVector = AuraMoreHorizontalIcon,
                    contentDescription = tr("more", "更多"),
                    modifier = Modifier.size(20.dp),
                    colorFilter = ColorFilter.tint(muted.copy(alpha = if (enabled) 1f else .38f)),
                )
            }
        } else {
            Image(
                imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
                contentDescription = null,
                modifier = Modifier.padding(start = 8.dp).size(18.dp),
                colorFilter = ColorFilter.tint(muted.copy(alpha = if (enabled) .75f else .38f)),
            )
        }
    }
}
