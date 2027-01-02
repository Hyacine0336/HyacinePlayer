// SPDX-License-Identifier: GPL-3.0-or-later
// Width/orientation breakpoints and column counts follow Retro Music's resource qualifiers.
package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import btm.m.auraplayer.data.DeviceProfile
import btm.m.auraplayer.data.adjustedFontWeight
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.defaultTextStyles

/**
 * 让横向滚动行的可视区域向左延伸到悬浮导航栏（Rail）下方，但静止时的第一项位置不变。
 *
 * 做法：测量时把宽度加上 [inset] 并把整行左移同样距离，可见区因此多出左侧一段；
 * 调用方需要把 `contentPadding` 的 start 也加上同样的 [inset] 来抵消这次位移，
 * 于是默认状态和之前完全一致，只有往左滑时内容才会滑到 Rail 底下。
 */
internal fun Modifier.railBleedLeft(inset: Dp): Modifier = if (inset <= 0.dp) this else layout { measurable, constraints ->
    val bleed = inset.roundToPx()
    val placeable = measurable.measure(
        constraints.copy(
            minWidth = constraints.minWidth + bleed,
            maxWidth = constraints.maxWidth + bleed,
        ),
    )
    layout(placeable.width - bleed, placeable.height) {
        placeable.place(-bleed, 0)
    }
}

internal data class AuraLayoutInfo(
    val width: Float = 360f,
    val height: Float = 800f,
    val smallestScreenWidthDp: Int = 0,
    val deviceLooksLikeTablet: Boolean = false,
) {
    val tablet get() = width >= 600f && (height >= 600f || smallestScreenWidthDp >= 600 || deviceLooksLikeTablet)
    val landscape get() = width > height

    /** 宽度达到平板/折叠屏/大屏下限（与 tablet 宽度口径一致，不限定高度）。 */
    val wide get() = width >= 600f
    /** 横屏且宽屏：横屏侧栏、列表/详情双栏等大屏布局触发条件；竖屏手机恒为 false。 */
    val landscapeWide get() = landscape && wide
    /** 超宽屏内容可读最大宽度。 */
    val contentMaxWidth get() = when {
        tablet && landscape -> 800.dp
        tablet -> 720.dp
        wide -> 860.dp
        else -> Dp.Unspecified
    }
    /** 列表 + 详情左右双栏预留条件；具体页面后续按此开关接入。 */
    val detailTwoPane get() = landscapeWide

    val gridColumns get() = if (tablet) { if (landscape) 4 else 3 } else if (landscape) 4 else 2
    val listColumns get() = if (tablet) { if (landscape) 2 else 1 } else if (landscape) 2 else 1
    // 平板横屏左侧有悬浮 Rail，边距由 Rail 避让层 + 这里的内容边距共同组成；
    // 28dp 是相对 Rail 药丸与右缘都适中的内容留白，避免原先 64dp 叠加居中收口造成的大空档。
    val pageMargin get() = if (tablet) { if (landscape) 28.dp else 24.dp } else 16.dp
    val homeTileWidth get() = if (tablet) { if (landscape) 168.dp else 160.dp } else 144.dp
}

/** 三模导航：手机底栏 / 手机横屏侧栏 / 平板宽屏侧栏，所有页面用同一判定收口。 */
internal enum class AuraNavigationMode { BOTTOM_BAR, PHONE_LANDSCAPE_RAIL, TABLET_RAIL }

internal fun AuraLayoutInfo.navigationMode(orientationLandscape: Boolean = landscape): AuraNavigationMode = when {
    tablet && landscape -> AuraNavigationMode.TABLET_RAIL
    wide && orientationLandscape -> AuraNavigationMode.PHONE_LANDSCAPE_RAIL
    else -> AuraNavigationMode.BOTTOM_BAR
}

internal val AuraLayoutInfo.railNavigation get() = navigationMode() != AuraNavigationMode.BOTTOM_BAR

internal val LocalAuraLayout = staticCompositionLocalOf { AuraLayoutInfo() }
internal val CompactPreferencePadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)

@Composable
internal fun Modifier.centeredFormContent(): Modifier {
    val layout = LocalAuraLayout.current
    return if (layout.tablet && layout.contentMaxWidth != Dp.Unspecified) {
        fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = layout.contentMaxWidth)
    } else this
}

/**
 * 超宽屏内容统一收口：横向占满、封顶到 [AuraLayoutInfo.contentMaxWidth] 后水平居中，
 * 保证平板横屏 / 折叠屏展开 / 大屏上卡片不会被拉成超宽单行。竖屏与非宽屏手机行为与原先一致。
 * 各主页、详情页共用这一条规则，避免每页各写一套最大宽度与对齐。
 */
@Composable
internal fun AuraWideCenteredBox(
    modifier: Modifier = Modifier,
    startInsetOverride: Dp? = null,
    content: @Composable () -> Unit,
) {
    val layout = LocalAuraLayout.current
    if (layout.tablet) {
        Box(modifier.fillMaxSize()) {
            content()
        }
        return
    }
    // Rail 模式下内容区由页面自身（AuraPage 内部）统一让出导航宽度，这里只负责铺满：
    // 若在这里再 padding 一次，会和页内避让叠加成双倍间距，同时把整页背景也推离屏幕左缘，
    // 导致沉浸横幅与背景无法延伸到悬浮 Rail 下方。
    val railMode = LocalRailContentInset.current > 0.dp || startInsetOverride == 0.dp
    if (railMode) {
        Box(
            modifier
                .fillMaxHeight()
                .fillMaxWidth(),
        ) {
            content()
        }
        return
    }
    Box(
        modifier.fillMaxHeight().widthIn(max = layout.contentMaxWidth).wrapContentWidth(Alignment.CenterHorizontally),
    ) {
        content()
    }
}

@Composable
internal fun AuraAdaptiveLayout(content: @Composable () -> Unit) {
    val smallestScreenWidthDp = LocalConfiguration.current.smallestScreenWidthDp
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val layout = remember(maxWidth, maxHeight, smallestScreenWidthDp) {
            AuraLayoutInfo(maxWidth.value, maxHeight.value, smallestScreenWidthDp, DeviceProfile.looksLikeTablet)
        }
        CompositionLocalProvider(LocalAuraLayout provides layout, content = content)
    }
}

// Native sp retains the system font scale, including nonlinear accessibility scaling.
internal fun auraTextStyles(fontFamily: FontFamily? = null, fontWeightOffset: Int = 0): TextStyles {
    fun shiftedWeight(baseWeight: Int): FontWeight? =
        if (fontWeightOffset == 0) null else FontWeight(adjustedFontWeight(baseWeight, fontWeightOffset))
    val platformStyle = PlatformTextStyle(includeFontPadding = false)
    val lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )
    return defaultTextStyles(
        main = TextStyle(fontSize = 15.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        paragraph = TextStyle(fontSize = 15.sp, lineHeight = 1.45.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        body1 = TextStyle(fontSize = 15.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        body2 = TextStyle(fontSize = 13.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        button = TextStyle(fontSize = 15.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        headline1 = TextStyle(fontSize = 15.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        headline2 = TextStyle(fontSize = 14.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        title1 = TextStyle(fontSize = 28.sp, lineHeight = 1.30.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        title2 = TextStyle(fontSize = 22.sp, lineHeight = 1.30.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        title3 = TextStyle(fontSize = 18.sp, lineHeight = 1.30.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        title4 = TextStyle(fontSize = 16.sp, lineHeight = 1.30.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        subtitle = TextStyle(fontSize = 14.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = FontWeight(adjustedFontWeight(700, fontWeightOffset)), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        footnote1 = TextStyle(fontSize = 12.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
        footnote2 = TextStyle(fontSize = 10.sp, lineHeight = 1.38.em, fontFamily = fontFamily, fontWeight = shiftedWeight(400), platformStyle = platformStyle, lineHeightStyle = lineHeightStyle),
    )
}
