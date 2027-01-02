// SPDX-License-Identifier: AGPL-3.0-or-later
// Ported from HyperChanger MainActivity.kt; renderer retained.
package btm.m.auraplayer.ui
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import btm.m.auraplayer.ui.softGlassSurface
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.shapes.Capsule
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported

internal data class SoftGlassHeaderTabsColors(
    val surfaceTint: Color,
    val selectedContainer: Color,
    val selectedContent: Color,
    val unselectedContent: Color,
)

internal fun resolveSoftGlassHeaderTabsColors(
    surface: Color,
    surfaceContainer: Color,
    primary: Color,
    primaryContainer: Color,
    onSurface: Color,
    selectionOpacity: Int = 100,
    dynamicColorEnabled: Boolean = true,
): SoftGlassHeaderTabsColors {
    val dark = surface.luminance() < .5f
    if (!dynamicColorEnabled) {
        return SoftGlassHeaderTabsColors(
            surfaceTint = surfaceContainer,
            selectedContainer = if (dark) {
                Color.White.copy(alpha = (0.18f * selectionOpacity / 100f).coerceIn(0f, 0.42f))
            } else {
                Color.White.copy(alpha = (0.86f * selectionOpacity / 100f).coerceIn(0f, 0.96f))
            },
            selectedContent = onSurface,
            unselectedContent = onSurface.copy(alpha = 0.62f),
        )
    }
    val baseSelectedAlpha = if (dark) .36f else .30f
    return SoftGlassHeaderTabsColors(
        surfaceTint = lerp(surfaceContainer, primaryContainer, if (dark) .22f else .16f),
        selectedContainer = lerp(primaryContainer, primary, if (dark) .22f else .12f)
            .copy(alpha = (baseSelectedAlpha * selectionOpacity / 100f).coerceIn(0f, .82f)),
        selectedContent = if (dark) Color.White else primary,
        unselectedContent = onSurface.copy(alpha = .70f),
    )
}

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    navigationStyle: String = "",
    material: NavigationMaterial? = null,
    forceSoft: Boolean = false,
    pillInset: Dp? = null,
    onSelected: (Int) -> Unit,
) = SoftGlassHeaderTabs(tabs, selected, 1f, navigationStyle = navigationStyle, material = material, forceSoft = forceSoft, pillInset = pillInset, onSelected = onSelected)

@Composable
internal fun SoftGlassHeaderTabs(
    tabs: List<String>,
    selected: Int,
    widthScale: Float,
    finalWidthScale: Float = 1f,
    scrollable: Boolean = false,
    navigationStyle: String = "",
    material: NavigationMaterial? = null,
    forceSoft: Boolean = false,
    pillInset: Dp? = null,
    onSelected: (Int) -> Unit,
) {
    val density = LocalDensity.current
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val expressive = rememberActiveExpressiveScheme()
        val layout = LocalAuraLayout.current
        val inset = pillInset ?: layout.pageMargin
        val shape = remember { Capsule() }
        val colorSpec = m3ExpressiveEffectsSpring<Color>()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val effectiveWidthScale = if (layout.tablet) 1f else widthScale
            val effectiveFinalWidthScale = if (layout.tablet) 1f else finalWidthScale
            val tabsWidth = ((maxWidth - inset * 2).coerceAtLeast(0.dp) * effectiveWidthScale)
                .coerceAtMost(maxWidth) * effectiveFinalWidthScale
            val useScroll = scrollable && tabsWidth < (tabs.size * 64).dp
            val scrollState = rememberScrollState()
            if (useScroll) {
                LaunchedEffect(selected, tabs.size) {
                    val tabPx = with(density) { 68.dp.roundToPx() }
                    val itemStart = selected * tabPx
                    val itemEnd = itemStart + tabPx
                    val viewport = scrollState.viewportSize
                    if (viewport <= 0 || itemStart < scrollState.value || itemEnd > scrollState.value + viewport) {
                        val targetOffset = (itemStart - (viewport - tabPx).coerceAtLeast(0) / 2)
                            .coerceIn(0, scrollState.maxValue)
                        scrollState.animateScrollTo(targetOffset)
                    }
                }
            }
            Row(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(tabsWidth)
                    .padding(vertical = 8.dp)
                    .clip(shape)
                    .background(expressive.surfaceContainerHighest, shape)
                    .then(if (useScroll) Modifier.horizontalScroll(scrollState) else Modifier)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEachIndexed { index, label ->
                    SoftGlassTabItem(
                        label = label,
                        active = index == selected,
                        useScroll = useScroll,
                        shape = shape,
                        selectedContainer = expressive.secondaryContainer,
                        selectedContent = expressive.onSecondaryContainer,
                        unselectedContent = expressive.onSurfaceVariant,
                        colorSpec = colorSpec,
                        modifier = (if (useScroll) Modifier.widthIn(min = 68.dp) else Modifier.weight(1f))
                            .height(53.dp * 0.93f * 0.97f * 0.92f - 8.dp),
                        onClick = { onSelected(index) },
                    )
                }
            }
        }
        return
    }
    val backdrop = LocalToolbarBackdrop.current
    val scheme = MiuixTheme.colorScheme
    val dark = scheme.surface.luminance() < .5f
    val colorStyle = LocalAppInterfaceStyle.current == AppInterfaceStyle.COLOR
    val dynamicColorEnabled = LocalAuraColorStyle.current.isDynamicEnabled
    val colors = resolveSoftGlassHeaderTabsColors(
        surface = scheme.surface,
        surfaceContainer = scheme.surfaceContainer,
        primary = scheme.primary,
        primaryContainer = scheme.primaryContainer,
        onSurface = scheme.onSurface,
        selectionOpacity = material?.selectionOpacity ?: 100,
        dynamicColorEnabled = dynamicColorEnabled,
    )
    val shape = remember { Capsule() }
    val advancedMaterial = LocalAdvancedMaterialEnabled.current
    val colorSpec = remember { tween<Color>(180, easing = AuraMotion.EmphasizedDecelerate) }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val layout = LocalAuraLayout.current
        val inset = pillInset ?: layout.pageMargin
        val effectiveWidthScale = if (layout.tablet) 1f else widthScale
        val effectiveFinalWidthScale = if (layout.tablet) 1f else finalWidthScale
        val tabsWidth = ((maxWidth - inset * 2).coerceAtLeast(0.dp) * effectiveWidthScale).coerceAtMost(maxWidth) * effectiveFinalWidthScale
        val useScroll = scrollable && tabsWidth < (tabs.size * 64).dp
        val scrollState = rememberScrollState()
        if (useScroll) {
            LaunchedEffect(selected, tabs.size) {
                val tabPx = with(density) { 68.dp.roundToPx() }
                val itemStart = selected * tabPx
                val itemEnd = itemStart + tabPx
                val viewport = scrollState.viewportSize
                if (viewport <= 0 || itemStart < scrollState.value || itemEnd > scrollState.value + viewport) {
                    val targetOffset = (itemStart - (viewport - tabPx).coerceAtLeast(0) / 2)
                        .coerceIn(0, scrollState.maxValue)
                    scrollState.animateScrollTo(targetOffset)
                }
            }
        }
        Box(Modifier.align(Alignment.Center).width(tabsWidth).padding(vertical = 8.dp)) {
            SoftGlassTabsBackdrop(
                modifier = Modifier.matchParentSize(),
                backdrop = backdrop,
                shape = shape,
                targetSurfaceTint = colors.surfaceTint,
                dark = dark,
                navigationStyle = navigationStyle,
                material = material,
                forceSoft = forceSoft,
                advancedMaterial = advancedMaterial,
                colorStyle = colorStyle,
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(53.dp * 0.93f * 0.97f * 0.92f)
                    .clip(shape)
                    .then(if (useScroll) Modifier.horizontalScroll(scrollState) else Modifier)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                tabs.forEachIndexed { index, label ->
                    SoftGlassTabItem(
                        label = label,
                        active = index == selected,
                        useScroll = useScroll,
                        shape = shape,
                        selectedContainer = colors.selectedContainer,
                        selectedContent = colors.selectedContent,
                        unselectedContent = colors.unselectedContent,
                        colorSpec = colorSpec,
                        modifier = (if (useScroll) Modifier.widthIn(min = 68.dp) else Modifier.weight(1f))
                            .fillMaxHeight(),
                        onClick = { onSelected(index) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SoftGlassTabsBackdrop(
    modifier: Modifier,
    backdrop: Backdrop?,
    shape: Shape,
    targetSurfaceTint: Color,
    dark: Boolean,
    navigationStyle: String,
    material: NavigationMaterial?,
    forceSoft: Boolean,
    advancedMaterial: Boolean,
    colorStyle: Boolean,
) {
    val surfaceTint by animateColorAsState(
        targetSurfaceTint,
        tween(320, easing = AuraMotion.EmphasizedDecelerate),
        label = "tabsSurfaceTint",
    )
    val glassSpec = material?.let {
        resolveFloatingGlassMaterialSpec(navigationStyle, it, dark, colorStyle)
    }
    val useSoftSurface = advancedMaterial && backdrop != null && isRuntimeShaderSupported() && (forceSoft || usesSoftGlass())
    val glass = if (advancedMaterial && backdrop != null && isRuntimeShaderSupported()) {
        if (useSoftSurface) {
            Modifier.softGlassSurface(
                backdrop = backdrop,
                shape = shape,
                fill = surfaceTint,
                dark = dark,
                navigationMaterial = material ?: btm.m.auraplayer.ui.LocalSoftGlassNavigationMaterial.current,
                shadow = if (forceSoft) null else ({ SearchMaterialTokens.shadow(SearchMaterialTokens.Filter, dark) }),
                opticsFollowLight = false,
            )
        } else Modifier
            .materialSurfaceShadow(
                shape,
                SearchMaterialTokens.shadow(SearchMaterialTokens.Filter, dark),
                (material ?: btm.m.auraplayer.ui.LocalSoftGlassNavigationMaterial.current).shadowScale(),
            )
            .drawAppGlassBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    if (glassSpec != null) {
                        blur(glassSpec.blurRadius.toPx())
                        lens(
                            glassSpec.refractionHeight.toPx(),
                            glassSpec.refractionAmount.toPx(),
                            depthEffect = glassSpec.depthEffect,
                            chromaticAberration = glassSpec.chromaticAberration,
                        )
                    } else {
                        blur(3.dp.toPx())
                        lens(10.dp.toPx(), 24.dp.toPx(), depthEffect = true, chromaticAberration = true)
                    }
                },
                highlight = { Highlight.Default.copy(alpha = glassSpec?.highlightAlpha ?: .62f) },
                shadow = null,
                onDrawSurface = { drawRect(surfaceTint.copy(alpha = glassSpec?.surfaceAlpha ?: .6f)) },
            )
    } else Modifier.background(if (!advancedMaterial) surfaceTint.copy(alpha = 1f) else surfaceTint, shape)
    val softShadow = if (forceSoft && useSoftSurface) {
        Modifier.materialSurfaceShadow(
            shape,
            SearchMaterialTokens.shadow(SearchMaterialTokens.Filter, dark),
            (material ?: btm.m.auraplayer.ui.LocalSoftGlassNavigationMaterial.current).shadowScale(),
        )
    } else Modifier
    Box(
        modifier
            .then(softShadow)
            .then(if (useSoftSurface) Modifier else Modifier.clip(shape))
            .then(glass),
    )
}

@Composable
private fun SoftGlassTabItem(
    label: String,
    active: Boolean,
    useScroll: Boolean,
    shape: Shape,
    selectedContainer: Color,
    selectedContent: Color,
    unselectedContent: Color,
    colorSpec: AnimationSpec<Color>,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val tabBackgroundState = animateColorAsState(
        if (active) selectedContainer else Color.Transparent,
        colorSpec,
        label = "tabContainer",
    )
    val tabTextColor by animateColorAsState(
        if (active) selectedContent else unselectedContent,
        colorSpec,
        label = "tabText",
    )
    Box(
        modifier
            .pressScaleInDraw(interaction, pressedScale = .97f)
            .clip(shape)
            .drawBehind {
                val c = tabBackgroundState.value
                if (c.alpha > 0f) drawRect(c)
            }
            .semantics { this.selected = active }
            .clickable(interactionSource = interaction, indication = null, role = Role.Tab) {
                if (!active) onClick()
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            color = tabTextColor,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = if (useScroll) 14.dp else 6.dp),
        )
    }
}
