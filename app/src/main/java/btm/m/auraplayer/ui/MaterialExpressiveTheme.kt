// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button as M3Button
import androidx.compose.material3.ButtonDefaults as M3ButtonDefaults
import androidx.compose.material3.Checkbox as M3Checkbox
import androidx.compose.material3.CheckboxDefaults as M3CheckboxDefaults
import androidx.compose.material3.ColorScheme as M3ColorScheme
import androidx.compose.material3.FilledTonalButton as M3FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton as M3FilledTonalIconButton
import androidx.compose.material3.IconButton as M3IconButton
import androidx.compose.material3.IconButtonDefaults as M3IconButtonDefaults
import androidx.compose.material3.LocalTextStyle as M3LocalTextStyle
import androidx.compose.material3.MaterialTheme as M3MaterialTheme
import androidx.compose.material3.OutlinedTextField as M3OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults as M3OutlinedTextFieldDefaults
import androidx.compose.material3.Shapes as M3Shapes
import androidx.compose.material3.Slider as M3Slider
import androidx.compose.material3.SliderDefaults as M3SliderDefaults
import androidx.compose.material3.Switch as M3Switch
import androidx.compose.material3.SwitchDefaults as M3SwitchDefaults
import androidx.compose.material3.Typography as M3Typography
import androidx.compose.material3.darkColorScheme as m3DarkColorScheme
import androidx.compose.material3.lightColorScheme as m3LightColorScheme
import androidx.compose.material3.ripple as m3Ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Measured
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.VerticalAlignmentLine
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.data.AppFont
import btm.m.auraplayer.data.AppFontManager
import btm.m.auraplayer.data.adjustedFontWeight
import btm.m.auraplayer.data.shiftFontWeight
import btm.m.auraplayer.data.Appearance
import btm.m.auraplayer.data.AppGlassMaterial
import btm.m.auraplayer.data.ColorExtractionMode
import btm.m.auraplayer.ui.navigation.DampedDragAnimation
import btm.m.auraplayer.ui.navigation.HostTab
import btm.m.auraplayer.ui.navigation.NavigationMaterialSettings
import btm.m.auraplayer.ui.navigation.NavigationScaleSettings
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.player.PlayerExpressiveColors
import btm.m.auraplayer.ui.player.rememberSmoothArtworkColorSeed
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeContent
import com.materialkolor.scheme.SchemeExpressive
import com.materialkolor.scheme.SchemeFidelity
import com.materialkolor.scheme.SchemeFruitSalad
import com.materialkolor.scheme.SchemeMonochrome
import com.materialkolor.scheme.SchemeNeutral
import com.materialkolor.scheme.SchemeRainbow
import com.materialkolor.scheme.SchemeTonalSpot
import com.materialkolor.scheme.SchemeVibrant
import top.yukonga.miuix.kmp.theme.ColorSchemeMode
import top.yukonga.miuix.kmp.theme.ThemeColorSpec
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.Colors
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.theme.TextStyles
import top.yukonga.miuix.kmp.theme.ThemeController
import top.yukonga.miuix.kmp.theme.darkColorScheme
import top.yukonga.miuix.kmp.theme.lightColorScheme
import kotlin.math.roundToInt

enum class AppUiStyle { HYPER, MATERIAL }

val LocalAppUiStyle = staticCompositionLocalOf { AppUiStyle.HYPER }

val LocalAdvancedMaterialEnabled = staticCompositionLocalOf { true }

val LocalAdaptIrregularCovers = staticCompositionLocalOf { false }

/** 底部导航栏、导航搜索按钮及胶囊迷你播放器仅跟随导航栏样式，不随 One/Material 界面风格变化。 */
internal fun resolveBottomBarChromeUiStyle(navigationStyle: String): AppUiStyle = when (navigationStyle) {
    "material" -> AppUiStyle.MATERIAL
    else -> AppUiStyle.HYPER
}

@Immutable
internal data class AuraExpressiveScheme(
    val dark: Boolean,
    val surface: Color,
    val surfaceContainerLowest: Color,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val surfaceContainerHighest: Color,
    val onSurface: Color,
    val onSurfaceVariant: Color,
    val primary: Color,
    val onPrimary: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val secondary: Color,
    val onSecondary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
    val tertiary: Color,
    val onTertiary: Color,
    val tertiaryContainer: Color,
    val onTertiaryContainer: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val outline: Color,
    val outlineVariant: Color,
) {
    fun toPlayerExpressiveColors(): PlayerExpressiveColors = PlayerExpressiveColors(
        dark = dark,
        surface = surface,
        surfaceContainerLow = surfaceContainerLow,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHighest,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiaryContainer = tertiaryContainer,
        onTertiaryContainer = onTertiaryContainer,
        outlineVariant = outlineVariant,
        activeInk = onSurface,
        secondaryInk = lerp(onSurfaceVariant, primary, if (dark) .40f else .32f),
        timeInk = lerp(onSurfaceVariant, primary, .24f),
        iconInk = lerp(onSurfaceVariant, secondary, .28f),
        dragHandleColor = lerp(onSurfaceVariant, primary, .35f).copy(alpha = if (dark) .70f else .56f),
    )

    fun toMaterial3ColorScheme(): M3ColorScheme = if (dark) {
        m3DarkColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = lerp(primary, Color.Black, 0.30f),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceContainerHighest,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            inverseSurface = Color(0xFFE6E1E5),
            inverseOnSurface = Color(0xFF313033),
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = Color.Black,
            surfaceBright = surfaceContainerHighest,
            surfaceDim = surfaceContainerLowest,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    } else {
        m3LightColorScheme(
            primary = primary,
            onPrimary = onPrimary,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            inversePrimary = lerp(primary, Color.White, 0.45f),
            secondary = secondary,
            onSecondary = onSecondary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = tertiary,
            onTertiary = onTertiary,
            tertiaryContainer = tertiaryContainer,
            onTertiaryContainer = onTertiaryContainer,
            background = surface,
            onBackground = onSurface,
            surface = surface,
            onSurface = onSurface,
            surfaceVariant = surfaceContainerHighest,
            onSurfaceVariant = onSurfaceVariant,
            surfaceTint = primary,
            inverseSurface = Color(0xFF313033),
            inverseOnSurface = Color(0xFFF4EFF4),
            error = error,
            onError = onError,
            errorContainer = errorContainer,
            onErrorContainer = onErrorContainer,
            outline = outline,
            outlineVariant = outlineVariant,
            scrim = Color.Black,
            surfaceBright = surfaceContainerLowest,
            surfaceDim = surfaceContainerHighest,
            surfaceContainerLowest = surfaceContainerLowest,
            surfaceContainerLow = surfaceContainerLow,
            surfaceContainer = surfaceContainer,
            surfaceContainerHigh = surfaceContainerHigh,
            surfaceContainerHighest = surfaceContainerHighest,
        )
    }
}

internal fun auraMaterial3Shapes(): M3Shapes = M3Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

internal fun auraMaterial3Typography(
    fontFamily: FontFamily? = null,
    fontWeightOffset: Int = 0,
): M3Typography {
    val base = M3Typography()
    val platformStyle = PlatformTextStyle(includeFontPadding = false)
    val lineHeightStyle = LineHeightStyle(
        alignment = LineHeightStyle.Alignment.Center,
        trim = LineHeightStyle.Trim.None,
    )
    fun TextStyle.applyFont(minLineHeightRatio: Float) = copy(
        fontFamily = fontFamily ?: this.fontFamily,
        fontWeight = shiftFontWeight(this.fontWeight, fontWeightOffset),
        lineHeight = if (lineHeight != TextUnit.Unspecified && fontSize != TextUnit.Unspecified) {
            maxOf(lineHeight.value, fontSize.value * minLineHeightRatio).sp
        } else if (fontSize != TextUnit.Unspecified) {
            (fontSize.value * minLineHeightRatio).sp
        } else lineHeight,
        platformStyle = platformStyle,
        lineHeightStyle = lineHeightStyle,
    )
    return M3Typography(
        displayLarge = base.displayLarge.applyFont(1.30f),
        displayMedium = base.displayMedium.applyFont(1.30f),
        displaySmall = base.displaySmall.applyFont(1.30f),
        headlineLarge = base.headlineLarge.applyFont(1.30f),
        headlineMedium = base.headlineMedium.applyFont(1.30f),
        headlineSmall = base.headlineSmall.applyFont(1.30f),
        titleLarge = base.titleLarge.applyFont(1.30f),
        titleMedium = base.titleMedium.applyFont(1.30f),
        titleSmall = base.titleSmall.applyFont(1.30f),
        bodyLarge = base.bodyLarge.applyFont(1.38f),
        bodyMedium = base.bodyMedium.applyFont(1.38f),
        bodySmall = base.bodySmall.applyFont(1.38f),
        labelLarge = base.labelLarge.applyFont(1.38f),
        labelMedium = base.labelMedium.applyFont(1.38f),
        labelSmall = base.labelSmall.applyFont(1.38f),
    )
}

internal val LocalAppFont = staticCompositionLocalOf { AppFont.SYSTEM }
internal val LocalAppFontFamily = staticCompositionLocalOf<FontFamily?> { null }
internal val LocalAppFontWeightOffset = staticCompositionLocalOf { 0 }
internal val LocalAppTypeface = staticCompositionLocalOf<android.graphics.Typeface?> { null }
internal val LocalAuraExpressiveScheme = staticCompositionLocalOf<AuraExpressiveScheme?> { null }
internal val LocalAuraOklabScheme = staticCompositionLocalOf<OklabColorScheme?> { null }

internal fun <T> m3ExpressiveSpatialSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioMediumBouncy,
    stiffness = Spring.StiffnessMediumLow,
)

internal fun <T> m3ExpressiveEffectsSpring() = spring<T>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMedium,
)

internal const val DEFAULT_MATERIAL_EXPRESSIVE_SEED: Int = 0xFF6750A4.toInt()
internal val ThemeColorTransitionEasing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
internal const val THEME_COLOR_TRANSITION_MS: Int = 520
internal const val THEME_COLOR_PREVIEW_MS: Int = 90

internal fun lerpAuraExpressiveScheme(
    start: AuraExpressiveScheme,
    stop: AuraExpressiveScheme,
    fraction: Float,
): AuraExpressiveScheme {
    val t = fraction.coerceIn(0f, 1f)
    return AuraExpressiveScheme(
        dark = stop.dark,
        surface = lerp(start.surface, stop.surface, t),
        surfaceContainerLowest = lerp(start.surfaceContainerLowest, stop.surfaceContainerLowest, t),
        surfaceContainerLow = lerp(start.surfaceContainerLow, stop.surfaceContainerLow, t),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, t),
        onSurface = lerp(start.onSurface, stop.onSurface, t),
        onSurfaceVariant = lerp(start.onSurfaceVariant, stop.onSurfaceVariant, t),
        primary = lerp(start.primary, stop.primary, t),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, t),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, t),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, t),
        secondary = lerp(start.secondary, stop.secondary, t),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, t),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, t),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, t),
        tertiary = lerp(start.tertiary, stop.tertiary, t),
        onTertiary = lerp(start.onTertiary, stop.onTertiary, t),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, t),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, t),
        error = lerp(start.error, stop.error, t),
        onError = lerp(start.onError, stop.onError, t),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, t),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, t),
        outline = lerp(start.outline, stop.outline, t),
        outlineVariant = lerp(start.outlineVariant, stop.outlineVariant, t),
    )
}

internal fun lerpMiuixColors(start: Colors, stop: Colors, fraction: Float): Colors {
    val t = fraction.coerceIn(0f, 1f)
    return stop.copy(
        primary = lerp(start.primary, stop.primary, t),
        onPrimary = lerp(start.onPrimary, stop.onPrimary, t),
        primaryVariant = lerp(start.primaryVariant, stop.primaryVariant, t),
        onPrimaryVariant = lerp(start.onPrimaryVariant, stop.onPrimaryVariant, t),
        error = lerp(start.error, stop.error, t),
        onError = lerp(start.onError, stop.onError, t),
        errorContainer = lerp(start.errorContainer, stop.errorContainer, t),
        onErrorContainer = lerp(start.onErrorContainer, stop.onErrorContainer, t),
        disabledPrimary = lerp(start.disabledPrimary, stop.disabledPrimary, t),
        disabledOnPrimary = lerp(start.disabledOnPrimary, stop.disabledOnPrimary, t),
        disabledPrimaryButton = lerp(start.disabledPrimaryButton, stop.disabledPrimaryButton, t),
        disabledOnPrimaryButton = lerp(start.disabledOnPrimaryButton, stop.disabledOnPrimaryButton, t),
        disabledPrimarySlider = lerp(start.disabledPrimarySlider, stop.disabledPrimarySlider, t),
        primaryContainer = lerp(start.primaryContainer, stop.primaryContainer, t),
        onPrimaryContainer = lerp(start.onPrimaryContainer, stop.onPrimaryContainer, t),
        secondary = lerp(start.secondary, stop.secondary, t),
        onSecondary = lerp(start.onSecondary, stop.onSecondary, t),
        secondaryVariant = lerp(start.secondaryVariant, stop.secondaryVariant, t),
        onSecondaryVariant = lerp(start.onSecondaryVariant, stop.onSecondaryVariant, t),
        disabledSecondary = lerp(start.disabledSecondary, stop.disabledSecondary, t),
        disabledOnSecondary = lerp(start.disabledOnSecondary, stop.disabledOnSecondary, t),
        disabledSecondaryVariant = lerp(start.disabledSecondaryVariant, stop.disabledSecondaryVariant, t),
        disabledOnSecondaryVariant = lerp(start.disabledOnSecondaryVariant, stop.disabledOnSecondaryVariant, t),
        secondaryContainer = lerp(start.secondaryContainer, stop.secondaryContainer, t),
        onSecondaryContainer = lerp(start.onSecondaryContainer, stop.onSecondaryContainer, t),
        secondaryContainerVariant = lerp(start.secondaryContainerVariant, stop.secondaryContainerVariant, t),
        onSecondaryContainerVariant = lerp(start.onSecondaryContainerVariant, stop.onSecondaryContainerVariant, t),
        tertiaryContainer = lerp(start.tertiaryContainer, stop.tertiaryContainer, t),
        onTertiaryContainer = lerp(start.onTertiaryContainer, stop.onTertiaryContainer, t),
        tertiaryContainerVariant = lerp(start.tertiaryContainerVariant, stop.tertiaryContainerVariant, t),
        background = lerp(start.background, stop.background, t),
        onBackground = lerp(start.onBackground, stop.onBackground, t),
        onBackgroundVariant = lerp(start.onBackgroundVariant, stop.onBackgroundVariant, t),
        surface = lerp(start.surface, stop.surface, t),
        onSurface = lerp(start.onSurface, stop.onSurface, t),
        surfaceVariant = lerp(start.surfaceVariant, stop.surfaceVariant, t),
        onSurfaceSecondary = lerp(start.onSurfaceSecondary, stop.onSurfaceSecondary, t),
        onSurfaceVariantSummary = lerp(start.onSurfaceVariantSummary, stop.onSurfaceVariantSummary, t),
        onSurfaceVariantActions = lerp(start.onSurfaceVariantActions, stop.onSurfaceVariantActions, t),
        disabledOnSurface = lerp(start.disabledOnSurface, stop.disabledOnSurface, t),
        surfaceContainer = lerp(start.surfaceContainer, stop.surfaceContainer, t),
        onSurfaceContainer = lerp(start.onSurfaceContainer, stop.onSurfaceContainer, t),
        onSurfaceContainerVariant = lerp(start.onSurfaceContainerVariant, stop.onSurfaceContainerVariant, t),
        surfaceContainerHigh = lerp(start.surfaceContainerHigh, stop.surfaceContainerHigh, t),
        onSurfaceContainerHigh = lerp(start.onSurfaceContainerHigh, stop.onSurfaceContainerHigh, t),
        surfaceContainerHighest = lerp(start.surfaceContainerHighest, stop.surfaceContainerHighest, t),
        onSurfaceContainerHighest = lerp(start.onSurfaceContainerHighest, stop.onSurfaceContainerHighest, t),
        outline = lerp(start.outline, stop.outline, t),
        dividerLine = lerp(start.dividerLine, stop.dividerLine, t),
        windowDimming = lerp(start.windowDimming, stop.windowDimming, t),
        sliderKeyPoint = lerp(start.sliderKeyPoint, stop.sliderKeyPoint, t),
        sliderKeyPointForeground = lerp(start.sliderKeyPointForeground, stop.sliderKeyPointForeground, t),
        sliderBackground = lerp(start.sliderBackground, stop.sliderBackground, t),
    )
}

private fun miuixColorsFingerprint(c: Colors): Long {
    var h = -0x340d631b7bdddcdbL
    fun mix(color: Color) {
        h = (h xor color.value.toLong()) * 0x100000001b3L
    }
    mix(c.primary); mix(c.onPrimary); mix(c.primaryVariant); mix(c.onPrimaryVariant)
    mix(c.error); mix(c.onError); mix(c.errorContainer); mix(c.onErrorContainer)
    mix(c.disabledPrimary); mix(c.disabledOnPrimary); mix(c.disabledPrimaryButton)
    mix(c.disabledOnPrimaryButton); mix(c.disabledPrimarySlider)
    mix(c.primaryContainer); mix(c.onPrimaryContainer)
    mix(c.secondary); mix(c.onSecondary); mix(c.secondaryVariant); mix(c.onSecondaryVariant)
    mix(c.disabledSecondary); mix(c.disabledOnSecondary); mix(c.disabledSecondaryVariant)
    mix(c.disabledOnSecondaryVariant); mix(c.secondaryContainer); mix(c.onSecondaryContainer)
    mix(c.secondaryContainerVariant); mix(c.onSecondaryContainerVariant)
    mix(c.tertiaryContainer); mix(c.onTertiaryContainer); mix(c.tertiaryContainerVariant)
    mix(c.background); mix(c.onBackground); mix(c.onBackgroundVariant)
    mix(c.surface); mix(c.onSurface); mix(c.surfaceVariant); mix(c.onSurfaceSecondary)
    mix(c.onSurfaceVariantSummary); mix(c.onSurfaceVariantActions); mix(c.disabledOnSurface)
    mix(c.surfaceContainer); mix(c.onSurfaceContainer); mix(c.onSurfaceContainerVariant)
    mix(c.surfaceContainerHigh); mix(c.onSurfaceContainerHigh)
    mix(c.surfaceContainerHighest); mix(c.onSurfaceContainerHighest)
    mix(c.outline); mix(c.dividerLine); mix(c.windowDimming)
    mix(c.sliderKeyPoint); mix(c.sliderKeyPointForeground); mix(c.sliderBackground)
    return h
}

@Composable
internal fun rememberAnimatedMiuixColors(
    target: Colors,
    durationMillis: Int = THEME_COLOR_TRANSITION_MS,
): Colors {
    val targetKey = miuixColorsFingerprint(target)
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    var toKey by remember { mutableStateOf(targetKey) }
    val progress = remember { Animatable(1f) }
    val current = if (progress.value >= 1f) to else lerpMiuixColors(from, to, progress.value)
    val latestCurrent by rememberUpdatedState(current)
    val latestTarget by rememberUpdatedState(target)
    LaunchedEffect(targetKey) {
        if (toKey != targetKey) {
            from = latestCurrent
            to = latestTarget
            toKey = targetKey
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = ThemeColorTransitionEasing),
            )
        }
    }
    return current
}

@Composable
internal fun rememberAuraExpressiveScheme(
    seed: Int,
    isDark: Boolean,
    paletteIndex: Int = 3,
    durationMillis: Int = THEME_COLOR_TRANSITION_MS,
): AuraExpressiveScheme {
    val target = remember(seed, isDark, paletteIndex) {
        val hct = Hct.fromInt(seed)
        val spec = ColorSpec.SpecVersion.SPEC_2025
        val scheme = when (paletteIndex.coerceIn(0, 8)) {
            0 -> SchemeTonalSpot(hct, isDark, 0.0, spec)
            1 -> SchemeNeutral(hct, isDark, 0.0, spec)
            2 -> SchemeVibrant(hct, isDark, 0.0, spec)
            3 -> SchemeExpressive(hct, isDark, 0.0, spec)
            4 -> SchemeRainbow(hct, isDark, 0.0, spec)
            5 -> SchemeFruitSalad(hct, isDark, 0.0, spec)
            6 -> SchemeMonochrome(hct, isDark, 0.0, spec)
            7 -> SchemeFidelity(hct, isDark, 0.0, spec)
            else -> SchemeContent(hct, isDark, 0.0, spec)
        }
        AuraExpressiveScheme(
            dark = isDark,
            surface = Color(scheme.surface),
            surfaceContainerLowest = Color(scheme.surfaceContainerLowest),
            surfaceContainerLow = Color(scheme.surfaceContainerLow),
            surfaceContainer = Color(scheme.surfaceContainer),
            surfaceContainerHigh = Color(scheme.surfaceContainerHigh),
            surfaceContainerHighest = Color(scheme.surfaceContainerHighest),
            onSurface = Color(scheme.onSurface),
            onSurfaceVariant = Color(scheme.onSurfaceVariant),
            primary = Color(scheme.primary),
            onPrimary = Color(scheme.onPrimary),
            primaryContainer = Color(scheme.primaryContainer),
            onPrimaryContainer = Color(scheme.onPrimaryContainer),
            secondary = Color(scheme.secondary),
            onSecondary = Color(scheme.onSecondary),
            secondaryContainer = Color(scheme.secondaryContainer),
            onSecondaryContainer = Color(scheme.onSecondaryContainer),
            tertiary = Color(scheme.tertiary),
            onTertiary = Color(scheme.onTertiary),
            tertiaryContainer = Color(scheme.tertiaryContainer),
            onTertiaryContainer = Color(scheme.onTertiaryContainer),
            error = Color(scheme.error),
            onError = Color(scheme.onError),
            errorContainer = Color(scheme.errorContainer),
            onErrorContainer = Color(scheme.onErrorContainer),
            outline = Color(scheme.outline),
            outlineVariant = Color(scheme.outlineVariant),
        )
    }
    var from by remember { mutableStateOf(target) }
    var to by remember { mutableStateOf(target) }
    val progress = remember { Animatable(1f) }
    val current = if (progress.value >= 1f) to else lerpAuraExpressiveScheme(from, to, progress.value)
    val latestCurrent by rememberUpdatedState(current)
    LaunchedEffect(target) {
        if (to != target) {
            from = latestCurrent
            to = target
            progress.snapTo(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMillis, easing = ThemeColorTransitionEasing),
            )
        }
    }
    return current
}

internal fun Colors.withExpressiveColors(e: AuraExpressiveScheme): Colors = copy(
    primary = e.primary,
    onPrimary = e.onPrimary,
    primaryVariant = e.primaryContainer,
    onPrimaryVariant = e.onPrimaryContainer,
    error = e.error,
    onError = e.onError,
    errorContainer = e.errorContainer,
    onErrorContainer = e.onErrorContainer,
    disabledPrimary = e.onSurface.copy(alpha = 0.12f),
    disabledOnPrimary = e.onSurface.copy(alpha = 0.38f),
    disabledPrimaryButton = e.onSurface.copy(alpha = 0.12f),
    disabledOnPrimaryButton = e.onSurface.copy(alpha = 0.38f),
    disabledPrimarySlider = e.onSurface.copy(alpha = 0.38f),
    primaryContainer = e.primaryContainer,
    onPrimaryContainer = e.onPrimaryContainer,
    secondary = e.secondary,
    onSecondary = e.onSecondary,
    secondaryVariant = e.secondaryContainer,
    onSecondaryVariant = e.onSecondaryContainer,
    secondaryContainer = e.secondaryContainer,
    onSecondaryContainer = e.onSecondaryContainer,
    secondaryContainerVariant = e.secondaryContainer,
    onSecondaryContainerVariant = e.onSecondaryContainer,
    tertiaryContainer = e.tertiaryContainer,
    onTertiaryContainer = e.onTertiaryContainer,
    tertiaryContainerVariant = e.tertiaryContainer,
    background = e.surface,
    onBackground = e.onSurface,
    onBackgroundVariant = e.onSurfaceVariant,
    surface = e.surface,
    onSurface = e.onSurface,
    surfaceVariant = e.surfaceContainerHigh,
    onSurfaceSecondary = e.onSurfaceVariant,
    onSurfaceVariantSummary = e.onSurfaceVariant,
    onSurfaceVariantActions = e.onSurfaceVariant,
    disabledOnSurface = e.onSurface.copy(alpha = 0.38f),
    surfaceContainer = e.surfaceContainer,
    onSurfaceContainer = e.onSurface,
    onSurfaceContainerVariant = e.onSurfaceVariant,
    surfaceContainerHigh = e.surfaceContainerHigh,
    onSurfaceContainerHigh = e.onSurface,
    surfaceContainerHighest = e.surfaceContainerHighest,
    onSurfaceContainerHighest = e.onSurface,
    outline = e.outline,
    dividerLine = e.outlineVariant.copy(alpha = 0.55f),
    sliderKeyPoint = e.primary.copy(alpha = 0.35f),
    sliderKeyPointForeground = e.primary,
    sliderBackground = e.secondaryContainer,
)

@Composable
internal fun ProvideAuraAppTheme(
    settings: Appearance,
    previewColor: Int? = null,
    coverArtwork: String = "",
    textStyles: TextStyles? = null,
    content: @Composable () -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val app = context.applicationContext as AuraApplication
    val weightOffset = settings.appFontWeightOffset
    val activeFontFamily = remember(context, settings.appFont, weightOffset) {
        AppFontManager.fontFamilyForWeightOffset(context, settings.appFont, weightOffset)
    }
    val styleWeightOffset = if (activeFontFamily != null) 0 else weightOffset
    val activeTypeface = remember(context, settings.appFont, weightOffset) {
        if (settings.appFont == AppFont.SYSTEM) null
        else AppFontManager.typefaceForWeight(context, settings.appFont, adjustedFontWeight(400, weightOffset), false)
    }
    val resolvedTextStyles = remember(textStyles, activeFontFamily, styleWeightOffset) {
        textStyles ?: auraTextStyles(activeFontFamily, styleWeightOffset)
    }
    val navigationMaterials by app.navigationMaterial.state.collectAsState()
    val softGlassRecipe = navigationMaterials[NavigationStyle.HYPER_OS]
        ?: NavigationMaterialSettings.defaults(NavigationStyle.HYPER_OS)
    val systemSeed = MonetTones.seedOf(context).takeIf { it != 0 }
        ?: context.getColor(android.R.color.system_accent1_500)
    val coverSeed = if (settings.dynamicColorEnabled && settings.color == "cover") {
        rememberSmoothArtworkColorSeed(
            artwork = coverArtwork,
            useOklab = settings.isOklabColor,
            fallbackSeed = systemSeed,
        )
    } else {
        null
    }
    val seed = when (settings.color) {
        "custom" -> previewColor ?: settings.customColor
        "cover" -> coverSeed ?: systemSeed
        "system" -> systemSeed
        else -> colorPresets.firstOrNull { it.first == settings.color }?.third?.toInt()
    }
    val controller = remember(
        settings.theme,
        settings.colorExtractionMode,
        seed,
        settings.palette,
        settings.colorSpec,
    ) {
        val mode = if (settings.colorExtractionMode == ColorExtractionMode.MONET) when (settings.theme) {
            "light" -> ColorSchemeMode.MonetLight
            "dark" -> ColorSchemeMode.MonetDark
            else -> ColorSchemeMode.MonetSystem
        } else when (settings.theme) {
            "light" -> ColorSchemeMode.Light
            "dark" -> ColorSchemeMode.Dark
            else -> ColorSchemeMode.System
        }
        ThemeController(
            mode,
            keyColor = if (settings.colorExtractionMode == ColorExtractionMode.OFF) null else seed?.let(::Color),
            paletteStyle = paletteStyles[settings.palette.coerceIn(paletteStyles.indices)],
            colorSpec = if (settings.colorSpec == 0) ThemeColorSpec.Spec2021 else ThemeColorSpec.Spec2025,
        )
    }
    val colorStyle = remember(settings.colorExtractionMode, settings.palette) {
        AuraColorStyle(mode = settings.colorExtractionMode, palette = settings.palette)
    }
    val colorTransitionMs = if (previewColor != null) THEME_COLOR_PREVIEW_MS else THEME_COLOR_TRANSITION_MS
    val systemDensity = LocalDensity.current
    val uiScale = settings.uiScale
    val density = remember(systemDensity, uiScale) {
        if (uiScale == 1f) systemDensity else Density(systemDensity.density * uiScale, systemDensity.fontScale)
    }
    CompositionLocalProvider(
        LocalDensity provides density,
        LocalAdvancedMaterialEnabled provides (!settings.disableAdvancedMaterial && settings.appGlassMaterial != AppGlassMaterial.SOLID),
        LocalAppGlassMaterial provides settings.appGlassMaterial,
        LocalHyperOsMaterialPreset provides btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset.fromPreference(settings.hyperOsPreset),
        LocalSoftGlassNavigationMaterial provides softGlassRecipe,
        LocalLiquidGlassVersion provides settings.liquidGlassVersion,
        LocalAdaptIrregularCovers provides settings.adaptIrregularCovers,
        LocalAuraColorStyle provides colorStyle,
    ) {
        AuraUiTheme(
            themeMode = settings.theme,
            uiStyle = settings.uiStyle,
            colorExtractionMode = settings.colorExtractionMode,
            paletteIndex = settings.palette,
            seed = seed,
            useSystemSeed = settings.color == "system",
            colorTransitionMs = colorTransitionMs,
            controller = controller,
            textStyles = resolvedTextStyles,
            appFont = settings.appFont,
            appFontFamily = activeFontFamily,
            appFontWeightOffset = weightOffset,
            appTypeface = activeTypeface,
        ) {
            content()
        }
    }
}

@Composable
internal fun AuraUiTheme(
    themeMode: String,
    uiStyle: String,
    colorExtractionMode: ColorExtractionMode,
    paletteIndex: Int,
    seed: Int?,
    useSystemSeed: Boolean = false,
    colorTransitionMs: Int = THEME_COLOR_TRANSITION_MS,
    controller: ThemeController,
    textStyles: TextStyles,
    appFont: AppFont = AppFont.SYSTEM,
    appFontFamily: FontFamily? = null,
    appFontWeightOffset: Int = 0,
    appTypeface: android.graphics.Typeface? = null,
    content: @Composable () -> Unit,
) {
    val style = when (uiStyle) {
        "material" -> AppUiStyle.MATERIAL
        else -> AppUiStyle.HYPER
    }
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val isOklab = colorExtractionMode == ColorExtractionMode.OKLAB
    val isMonet = colorExtractionMode == ColorExtractionMode.MONET
    val oklabScheme = if (isOklab) {
        if (style == AppUiStyle.MATERIAL) {
            rememberOklabScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex, durationMillis = colorTransitionMs)
        } else {
            remember(seed, isDark, paletteIndex) {
                OklabThemeEngine.generateScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex)
            }
        }
    } else null
    val expressiveSeed = if (colorExtractionMode != ColorExtractionMode.OFF && seed != null) seed else DEFAULT_MATERIAL_EXPRESSIVE_SEED
    val expressivePalette = if (colorExtractionMode == ColorExtractionMode.MONET) paletteIndex else 3
    val expressiveScheme = if (isOklab && oklabScheme != null) {
        oklabScheme.toAuraExpressiveScheme()
    } else {
        rememberAuraExpressiveScheme(expressiveSeed, isDark, expressivePalette, durationMillis = colorTransitionMs)
    }
    when (style) {
        AppUiStyle.MATERIAL -> {
            val base = if (isDark) darkColorScheme() else lightColorScheme()
            val mapped = base.withExpressiveColors(expressiveScheme)
            val m3Scheme = remember(expressiveScheme) { expressiveScheme.toMaterial3ColorScheme() }
            val styleWeightOffset = if (appFontFamily != null) 0 else appFontWeightOffset
            val m3Typography = remember(appFontFamily, styleWeightOffset) {
                auraMaterial3Typography(appFontFamily, styleWeightOffset)
            }
            M3MaterialTheme(
                colorScheme = m3Scheme,
                shapes = auraMaterial3Shapes(),
                typography = m3Typography,
            ) {
                MiuixTheme(colors = mapped, textStyles = textStyles) {
                    val baseTextStyle = M3LocalTextStyle.current
                    val providedTextStyle = remember(baseTextStyle, appFontFamily, styleWeightOffset) {
                        if (appFontFamily != null || styleWeightOffset != 0) {
                            baseTextStyle.copy(
                                fontFamily = appFontFamily ?: baseTextStyle.fontFamily,
                                fontWeight = shiftFontWeight(baseTextStyle.fontWeight, styleWeightOffset),
                            )
                        } else baseTextStyle
                    }
                    CompositionLocalProvider(
                        LocalAppUiStyle provides AppUiStyle.MATERIAL,
                        LocalAuraExpressiveScheme provides expressiveScheme,
                        LocalAuraOklabScheme provides oklabScheme,
                        LocalAppFont provides appFont,
                        LocalAppFontFamily provides appFontFamily,
                        LocalAppFontWeightOffset provides appFontWeightOffset,
                        LocalAppTypeface provides appTypeface,
                        M3LocalTextStyle provides providedTextStyle,
                        androidx.compose.foundation.LocalIndication provides m3Ripple(),
                        content = content,
                    )
                }
            }
        }
        AppUiStyle.HYPER -> {
            val targetColors = if (isOklab) {
                val rawOklab = remember(seed, isDark, paletteIndex) {
                    OklabThemeEngine.generateScheme(seed ?: DEFAULT_OKLAB_SEED, isDark, paletteIndex)
                }
                val base = if (isDark) darkColorScheme() else lightColorScheme()
                remember(base, rawOklab) { base.withOklabColors(rawOklab) }
            } else {
                controller.currentColors()
            }
            val styleWeightOffset = if (appFontFamily != null) 0 else appFontWeightOffset
            val animatedColors = rememberAnimatedMiuixColors(targetColors, durationMillis = colorTransitionMs)
            MiuixTheme(colors = animatedColors, textStyles = textStyles) {
                val baseTextStyle = M3LocalTextStyle.current
                val providedTextStyle = remember(baseTextStyle, appFontFamily, styleWeightOffset) {
                    if (appFontFamily != null || styleWeightOffset != 0) {
                        baseTextStyle.copy(
                            fontFamily = appFontFamily ?: baseTextStyle.fontFamily,
                            fontWeight = shiftFontWeight(baseTextStyle.fontWeight, styleWeightOffset),
                        )
                    } else baseTextStyle
                }
                CompositionLocalProvider(
                    LocalAppUiStyle provides AppUiStyle.HYPER,
                    LocalAuraExpressiveScheme provides expressiveScheme,
                    LocalAuraOklabScheme provides if (isOklab) oklabScheme else null,
                    LocalAppFont provides appFont,
                    LocalAppFontFamily provides appFontFamily,
                    LocalAppFontWeightOffset provides appFontWeightOffset,
                    LocalAppTypeface provides appTypeface,
                    M3LocalTextStyle provides providedTextStyle,
                    content = content,
                )
            }
        }
    }
}

@Composable
internal fun rememberActiveExpressiveScheme(): AuraExpressiveScheme {
    LocalAuraExpressiveScheme.current?.let { return it }
    val isDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    return rememberAuraExpressiveScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDark)
}

private object ExpressiveColumnScope : ColumnScope {
    override fun Modifier.weight(weight: Float, fill: Boolean): Modifier = this
    override fun Modifier.align(alignment: Alignment.Horizontal): Modifier = this
    override fun Modifier.alignBy(alignmentLine: VerticalAlignmentLine): Modifier = this
    override fun Modifier.alignBy(alignmentLineBlock: (Measured) -> Int): Modifier = this
}

@Composable
internal fun MaterialExpressiveSegmentedColumn(
    modifier: Modifier = Modifier,
    containerColor: Color = rememberActiveExpressiveScheme().surfaceContainer,
    gap: Dp = 2.5.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val gapPx = with(LocalDensity.current) { gap.roundToPx() }
    val itemRecords = remember { ArrayList<Triple<Int, Int, RoundedCornerShape>>() }
    Layout(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                val w = size.width
                for ((y, h, shape) in itemRecords) {
                    val outline = shape.createOutline(Size(w, h.toFloat()), layoutDirection, this)
                    withTransform({ translate(top = y.toFloat()) }) {
                        drawOutline(outline, color = containerColor)
                    }
                }
            },
        content = { ExpressiveColumnScope.content() },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(constraints.copy(minHeight = 0)) }
        val visibleIndices = ArrayList<Int>(placeables.size)
        for (i in placeables.indices) {
            if (placeables[i].height > 0) visibleIndices.add(i)
        }
        itemRecords.clear()
        val totalHeight = if (visibleIndices.isEmpty()) 0 else {
            visibleIndices.sumOf { placeables[it].height } + gapPx * (visibleIndices.size - 1)
        }
        val width = (placeables.maxOfOrNull { it.width } ?: constraints.minWidth)
            .coerceIn(constraints.minWidth, constraints.maxWidth)
        var y = 0
        val planned = ArrayList<Pair<Placeable, Pair<Int, RoundedCornerShape>>>(visibleIndices.size)
        visibleIndices.forEachIndexed { vIndex, idx ->
            val p = placeables[idx]
            val shape = when {
                visibleIndices.size == 1 -> RoundedCornerShape(22.dp)
                vIndex == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp, bottomStart = 6.dp, bottomEnd = 6.dp)
                vIndex == visibleIndices.lastIndex -> RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp, bottomStart = 22.dp, bottomEnd = 22.dp)
                else -> RoundedCornerShape(6.dp)
            }
            itemRecords.add(Triple(y, p.height, shape))
            planned.add(p to (y to shape))
            y += p.height + gapPx
        }
        layout(width, totalHeight) {
            for ((p, placement) in planned) {
                val (itemY, shape) = placement
                p.placeRelativeWithLayer(0, itemY) {
                    clip = true
                    this.shape = shape
                }
            }
        }
    }
}

@Composable
internal fun MaterialExpressiveGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = rememberActiveExpressiveScheme()
    Column(Modifier.fillMaxWidth()) {
        Text(
            text = title,
            color = scheme.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 8.dp),
        )
        MaterialExpressiveSegmentedColumn(
            containerColor = scheme.surfaceContainer,
            content = content,
        )
    }
}

@Composable
internal fun MaterialExpressivePreferenceRow(
    title: String,
    summary: String? = null,
    enabled: Boolean = true,
    startAction: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = {
        val scheme = rememberActiveExpressiveScheme()
        Image(
            imageVector = MiuixIcons.Symbol.ChevronForward.toImageVector(),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            colorFilter = ColorFilter.tint(scheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else .38f)),
        )
    },
) {
    val scheme = rememberActiveExpressiveScheme()
    val alpha = if (enabled) 1f else .38f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) Modifier.clickable(enabled = enabled, onClick = onClick) else Modifier
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (startAction != null) {
            startAction()
            Spacer(Modifier.width(11.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = scheme.onSurface.copy(alpha = alpha),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = scheme.onSurfaceVariant.copy(alpha = alpha),
                    fontSize = 13.sp,
                )
            }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}

@Composable
internal fun MaterialExpressiveSwitch(
    checked: Boolean,
    enabled: Boolean = true,
    pressed: Boolean = false,
) {
    val scheme = rememberActiveExpressiveScheme()
    M3Switch(
        checked = checked,
        onCheckedChange = null,
        enabled = enabled,
        thumbContent = if (checked) {
            {
                Canvas(Modifier.size(14.dp)) {
                    val stroke = 2.dp.toPx()
                    drawLine(
                        color = scheme.primary,
                        start = Offset(size.width * .18f, size.height * .52f),
                        end = Offset(size.width * .42f, size.height * .76f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = scheme.primary,
                        start = Offset(size.width * .42f, size.height * .76f),
                        end = Offset(size.width * .84f, size.height * .26f),
                        strokeWidth = stroke,
                        cap = StrokeCap.Round,
                    )
                }
            }
        } else {
            null
        },
        colors = M3SwitchDefaults.colors(
            checkedThumbColor = scheme.onPrimary,
            checkedTrackColor = scheme.primary,
            checkedBorderColor = Color.Transparent,
            uncheckedThumbColor = scheme.outline,
            uncheckedTrackColor = scheme.surfaceContainerHighest,
            uncheckedBorderColor = scheme.outline,
            disabledCheckedThumbColor = scheme.surface,
            disabledCheckedTrackColor = scheme.onSurface.copy(alpha = 0.12f),
            disabledUncheckedThumbColor = scheme.onSurface.copy(alpha = 0.38f),
            disabledUncheckedTrackColor = scheme.surfaceContainerHighest.copy(alpha = 0.12f),
            disabledUncheckedBorderColor = scheme.onSurface.copy(alpha = 0.12f),
        ),
    )
}

@Composable
internal fun MaterialExpressiveSwitchPreference(
    title: String,
    summary: String? = null,
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: (Boolean) -> Unit,
) {
    val scheme = rememberActiveExpressiveScheme()
    val alpha = if (enabled) 1f else .38f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val haptics = LocalHapticFeedback.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                enabled = enabled,
                role = Role.Switch,
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCheckedChange(!checked)
                },
            )
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = scheme.onSurface.copy(alpha = alpha),
                fontSize = 15.5.sp,
                fontWeight = FontWeight.Medium,
            )
            if (!summary.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = summary,
                    color = scheme.onSurfaceVariant.copy(alpha = alpha),
                    fontSize = 13.sp,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        MaterialExpressiveSwitch(checked = checked, enabled = enabled, pressed = pressed)
    }
}

@Composable
internal fun MaterialExpressiveSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit = {},
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = rememberActiveExpressiveScheme()
    M3Slider(
        value = value,
        onValueChange = onValueChange,
        onValueChangeFinished = onValueChangeFinished,
        valueRange = valueRange,
        steps = steps,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        colors = M3SliderDefaults.colors(
            thumbColor = scheme.primary,
            activeTrackColor = scheme.primary,
            inactiveTrackColor = scheme.secondaryContainer,
            activeTickColor = scheme.onPrimary.copy(alpha = 0.5f),
            inactiveTickColor = scheme.onSurfaceVariant.copy(alpha = 0.38f),
            disabledThumbColor = scheme.onSurface.copy(alpha = 0.38f),
            disabledActiveTrackColor = scheme.onSurface.copy(alpha = 0.38f),
            disabledInactiveTrackColor = scheme.onSurface.copy(alpha = 0.12f),
        ),
    )
}

@Composable
internal fun MaterialExpressiveButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val scheme = rememberActiveExpressiveScheme()
    val m3Colors = if (colors != null) {
        M3ButtonDefaults.buttonColors(
            containerColor = colors.color,
            contentColor = colors.contentColor,
            disabledContainerColor = colors.disabledColor,
            disabledContentColor = colors.disabledContentColor,
        )
    } else if (primary) {
        M3ButtonDefaults.buttonColors(
            containerColor = scheme.primary,
            contentColor = scheme.onPrimary,
            disabledContainerColor = scheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        )
    } else {
        M3ButtonDefaults.filledTonalButtonColors(
            containerColor = scheme.secondaryContainer,
            contentColor = scheme.onSecondaryContainer,
            disabledContainerColor = scheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        )
    }
    if (primary) {
        M3Button(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = m3Colors,
            content = content,
        )
    } else {
        M3FilledTonalButton(
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            colors = m3Colors,
            content = content,
        )
    }
}

@Composable
internal fun MaterialExpressiveIconButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tonal: Boolean = true,
    tint: Color? = null,
    buttonSize: Dp = 42.dp,
    iconSize: Dp = 21.dp,
) {
    val scheme = rememberActiveExpressiveScheme()
    val iconColor = tint ?: scheme.onSurface
    if (tonal) {
        M3FilledTonalIconButton(
            onClick = onClick,
            modifier = modifier.size(buttonSize),
            colors = M3IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = scheme.surfaceContainerHigh,
                contentColor = iconColor,
            ),
        ) {
            Image(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(iconColor),
            )
        }
    } else {
        M3IconButton(
            onClick = onClick,
            modifier = modifier.size(buttonSize),
            colors = M3IconButtonDefaults.iconButtonColors(
                contentColor = iconColor,
            ),
        ) {
            Image(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(iconSize),
                colorFilter = ColorFilter.tint(iconColor),
            )
        }
    }
}

@Composable
internal fun MaterialExpressiveSegmentedTabs(
    tabs: List<String>,
    selected: Int,
    scrollable: Boolean = false,
    onSelected: (Int) -> Unit,
) {
    if (tabs.isEmpty()) return
    val scheme = rememberActiveExpressiveScheme()
    val layout = LocalAuraLayout.current
    val haptics = LocalHapticFeedback.current
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = layout.pageMargin, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        val useScroll = scrollable && !layout.tablet && maxWidth < (tabs.size * 84).dp
        val scrollModifier = if (useScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()
        Row(
            modifier = Modifier
                .then(scrollModifier)
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh)
                .padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tabs.forEachIndexed { index, label ->
                val isSelected = index == selected
                val interactionSource = remember { MutableInteractionSource() }
                val pressed by interactionSource.collectIsPressedAsState()
                val pressScaleModifier = Modifier.pressScale(interactionSource, pressedScale = .96f)
                val bgColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.primary else Color.Transparent,
                    animationSpec = m3ExpressiveEffectsSpring(),
                    label = "m3eTabBg",
                )
                val fgColor by animateColorAsState(
                    targetValue = if (isSelected) scheme.onPrimary else scheme.onSurfaceVariant,
                    animationSpec = m3ExpressiveEffectsSpring(),
                    label = "m3eTabFg",
                )
                val itemCorner by animateDpAsState(
                    targetValue = if (pressed) 12.dp else 999.dp,
                    animationSpec = m3ExpressiveSpatialSpring(),
                    label = "m3eTabCorner",
                )
                Box(
                    modifier = (if (useScroll) Modifier else Modifier.weight(1f))
                        .then(pressScaleModifier)
                        .clip(RoundedCornerShape(itemCorner))
                        .background(bgColor)
                        .clickable(interactionSource = interactionSource, indication = null, role = Role.Tab) {
                            if (!isSelected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onSelected(index)
                        }
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        color = fgColor,
                        fontSize = 13.5.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
internal fun MaterialExpressiveNavigationBar(
    tabs: List<HostTab>,
    selectedIndex: MutableIntState,
    showIcons: Boolean,
    showLabels: Boolean,
    isDarkTheme: Boolean,
    tabImageVector: ((Int) -> ImageVector)?,
    tabIconContent: (@Composable (Int, Color) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    if (tabs.isEmpty()) return
    val view = LocalView.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val scheme = rememberAuraExpressiveScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDarkTheme).let {
        LocalAuraExpressiveScheme.current ?: it
    }
    val tabCount = tabs.size.coerceAtLeast(1)
    val currentSelected = selectedIndex.intValue.coerceIn(0, tabCount - 1)
    val latestTabs by rememberUpdatedState(tabs)
    val latestSelected by rememberUpdatedState(currentSelected)
    val dragAnimation = remember(tabCount) {
        DampedDragAnimation(
            animationScope = scope,
            initialValue = currentSelected.toFloat(),
            valueRange = 0f..(tabCount - 1).toFloat(),
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 0.96f,
            onDragStopped = {
                val target = targetValue.roundToInt().coerceIn(0, tabCount - 1)
                animateToValue(target.toFloat())
                if (target != latestSelected) {
                    view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                    latestTabs[target].onClick()
                }
            },
            onDrag = { size, amount ->
                val slot = size.width.toFloat() / tabCount
                if (slot > 0f) updateValue((targetValue + amount.x / slot).coerceIn(0f, (tabCount - 1).toFloat()))
            },
            awaitTargetBeforeRelease = false,
            followFingerImmediately = true,
            onDragStarted = { size, pos ->
                val slot = size.width.toFloat() / tabCount
                if (slot > 0f) updateValue((pos.x / slot - .5f).coerceIn(0f, (tabCount - 1).toFloat()))
            },
            onTap = { size, pos ->
                val slot = size.width.toFloat() / tabCount
                if (slot > 0f) {
                    val target = (pos.x / slot).toInt().coerceIn(0, tabCount - 1)
                    animateToValue(target.toFloat())
                    if (target != latestSelected) {
                        view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                        latestTabs[target].onClick()
                    }
                }
            },
            onDragCancelled = { animateToValue(latestSelected.toFloat()) },
        )
    }
    LaunchedEffect(dragAnimation, currentSelected) {
        if (!dragAnimation.isDragging) dragAnimation.animateToValue(currentSelected.toFloat())
    }
    val containerColor by animateColorAsState(scheme.surfaceContainer, m3ExpressiveEffectsSpring(), label = "m3eNavBg")
    val pillColor by animateColorAsState(scheme.secondaryContainer, m3ExpressiveEffectsSpring(), label = "m3eNavPill")
    val activeContent by animateColorAsState(scheme.onSecondaryContainer, m3ExpressiveEffectsSpring(), label = "m3eNavActive")
    val inactiveContent by animateColorAsState(scheme.onSurfaceVariant, m3ExpressiveEffectsSpring(), label = "m3eNavInactive")

    BoxWithConstraints(
        modifier = modifier
            .shadow(
                elevation = 3.dp,
                shape = CircleShape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (isDarkTheme) .32f else .12f),
                spotColor = Color.Black.copy(alpha = if (isDarkTheme) .32f else .12f),
            )
            .clip(CircleShape)
            .background(containerColor, CircleShape)
            .border(BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = if (isDarkTheme) .32f else .48f)), CircleShape),
        contentAlignment = Alignment.CenterStart,
    ) {
        val innerPadding = 4.dp
        val innerWidthPx = with(density) { (maxWidth - innerPadding * 2).toPx().coerceAtLeast(0f) }
        val tabWidthPx = innerWidthPx / tabCount
        val tabWidth = with(density) { tabWidthPx.toDp() }
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            Box(
                Modifier
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = dragAnimation.value * tabWidthPx
                        scaleX = dragAnimation.scaleX
                        scaleY = dragAnimation.scaleY
                    }
                    .clip(CircleShape)
                    .background(pillColor, CircleShape)
            )
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == currentSelected
                    val contentColor = if (selected) activeContent else inactiveContent
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = m3ExpressiveSpatialSpring(),
                        label = "m3eNavIconScale",
                    )
                    val adaptiveLabelMode = showIcons && showLabels && !tab.iconOnly
                    val spatialReveal by animateFloatAsState(
                        targetValue = if (!adaptiveLabelMode || selected) 1f else 0f,
                        animationSpec = m3ExpressiveSpatialSpring(),
                        label = "m3eNavLabelSpatial",
                    )
                    val effectReveal by animateFloatAsState(
                        targetValue = if (!adaptiveLabelMode || selected) 1f else 0f,
                        animationSpec = m3ExpressiveEffectsSpring(),
                        label = "m3eNavLabelEffect",
                    )
                    val revealClamped = effectReveal.coerceIn(0f, 1f)
                    val labelAlpha = if (adaptiveLabelMode) ((revealClamped - 0.12f) / 0.88f).coerceIn(0f, 1f) else 1f
                    val tabModifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(interactionSource = null, indication = null, role = Role.Tab) {
                            if (index != latestSelected) {
                                view.performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK)
                                dragAnimation.animateToValue(index.toFloat())
                                latestTabs[index].onClick()
                            }
                        }
                    if (adaptiveLabelMode) {
                        val gapPx = with(density) { 4.dp.roundToPx() }
                        val slideOffsetPx = with(density) { 8.dp.toPx() }
                        Layout(
                            modifier = tabModifier,
                            content = {
                                Box(
                                    modifier = Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    when {
                                        tabImageVector != null -> Image(
                                            imageVector = tabImageVector(index),
                                            contentDescription = tab.label,
                                            colorFilter = ColorFilter.tint(contentColor),
                                            modifier = Modifier.size(22.dp),
                                        )
                                        tabIconContent != null -> tabIconContent(index, contentColor)
                                    }
                                }
                                Box(
                                    modifier = Modifier.graphicsLayer { alpha = labelAlpha },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    BasicText(
                                        text = tab.label,
                                        maxLines = 1,
                                        style = TextStyle(
                                            color = contentColor,
                                            fontFamily = LocalAppFontFamily.current,
                                            fontSize = MATERIAL_NAV_SELECTED_LABEL_SP.sp,
                                            lineHeight = (MATERIAL_NAV_SELECTED_LABEL_SP * 1.30f).sp,
                                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            platformStyle = PlatformTextStyle(includeFontPadding = false),
                                            lineHeightStyle = LineHeightStyle(
                                                alignment = LineHeightStyle.Alignment.Center,
                                                trim = LineHeightStyle.Trim.Both,
                                            ),
                                        ),
                                    )
                                }
                            },
                        ) { measurables, constraints ->
                            val loose = constraints.copy(minWidth = 0, minHeight = 0)
                            val iconPlaceable = measurables[0].measure(loose)
                            val labelPlaceable = measurables[1].measure(loose)
                            val slotWidth = constraints.maxWidth
                            val slotHeight = constraints.maxHeight
                            val placement = computeMaterialTabPlacement(
                                slotWidth = slotWidth,
                                slotHeight = slotHeight,
                                iconWidth = iconPlaceable.width,
                                iconHeight = iconPlaceable.height,
                                labelWidth = labelPlaceable.width,
                                labelHeight = labelPlaceable.height,
                                gapPx = gapPx,
                                slideOffsetPx = slideOffsetPx,
                                spatialReveal = spatialReveal,
                            )
                            layout(slotWidth, slotHeight) {
                                iconPlaceable.placeRelative(placement.iconX, placement.iconY)
                                if (labelAlpha > 0.001f) {
                                    labelPlaceable.placeRelative(placement.labelX, placement.labelY)
                                }
                            }
                        }
                    } else {
                        Box(tabModifier, contentAlignment = Alignment.Center) {
                            if (showIcons || tab.iconOnly) {
                                Box(Modifier.graphicsLayer { scaleX = iconScale; scaleY = iconScale }) {
                                    when {
                                        tabImageVector != null -> Image(
                                            imageVector = tabImageVector(index),
                                            contentDescription = tab.label,
                                            colorFilter = ColorFilter.tint(contentColor),
                                            modifier = Modifier.size(25.dp),
                                        )
                                        tabIconContent != null -> tabIconContent(index, contentColor)
                                    }
                                }
                            } else if (showLabels) {
                                BasicText(
                                    text = tab.label,
                                    maxLines = 1,
                                    style = TextStyle(
                                        color = contentColor,
                                        fontFamily = LocalAppFontFamily.current,
                                        fontSize = 13.5.sp,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                        textAlign = TextAlign.Center,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            Box(Modifier.fillMaxSize().then(dragAnimation.modifier))
        }
    }
}

internal const val MATERIAL_NAV_BASE_LABEL_SP: Float = 11f
internal const val MATERIAL_NAV_SELECTED_LABEL_SP: Float = MATERIAL_NAV_BASE_LABEL_SP * 1.08f

internal data class MaterialTabItemPlacement(
    val iconX: Int,
    val iconY: Int,
    val labelX: Int,
    val labelY: Int,
)

internal fun computeMaterialTabPlacement(
    slotWidth: Int,
    slotHeight: Int,
    iconWidth: Int,
    iconHeight: Int,
    labelWidth: Int,
    labelHeight: Int,
    gapPx: Int,
    slideOffsetPx: Float,
    spatialReveal: Float,
): MaterialTabItemPlacement {
    val iconX = ((slotWidth - iconWidth - (gapPx + labelWidth) * spatialReveal) / 2f).roundToInt()
    val iconY = (slotHeight - iconHeight) / 2
    val labelX = (iconX + iconWidth + gapPx - (1f - spatialReveal) * slideOffsetPx).roundToInt()
    val labelY = (slotHeight - labelHeight) / 2
    return MaterialTabItemPlacement(iconX, iconY, labelX, labelY)
}

@Composable
internal fun MaterialExpressiveSearchButton(
    size: Dp,
    primary: Boolean,
    closeProgress: Float,
    icon: ImageVector? = null,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    motionAlpha: Float = 1f,
    onClick: () -> Unit,
) {
    val isDark = MiuixTheme.colorScheme.surface.luminance() < .5f
    val scheme = LocalAuraExpressiveScheme.current ?: rememberAuraExpressiveScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDark)
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val corner by animateDpAsState(
        targetValue = if (pressed) 16.dp else size / 2f,
        animationSpec = m3ExpressiveSpatialSpring(),
        label = "m3eSearchFabCorner",
    )
    val containerColor = if (primary) scheme.primary else scheme.primaryContainer
    val contentColor = if (primary) scheme.onPrimary else scheme.onPrimaryContainer
    val shape = RoundedCornerShape(corner)
    Box(
        modifier = modifier
            .requiredSize(size)
            .graphicsLayer { alpha = motionAlpha }
            .shadow(
                elevation = 6.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = if (isDark) .42f else .18f),
                spotColor = Color.Black.copy(alpha = if (isDark) .42f else .18f),
            )
            .clip(shape)
            .background(containerColor, shape)
            .clickable(enabled = enabled, interactionSource = interactions, indication = androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon ?: MiuixIcons.Symbol.Search.toImageVector(),
            if (closeProgress < .5f) tr("category_search_open", "搜索音乐") else null,
            Modifier.size(23.dp).graphicsLayer { alpha = 1f - closeProgress },
            tint = contentColor,
        )
        Icon(
            MiuixIcons.Symbol.Close1.toImageVector(),
            if (closeProgress >= .5f) tr("category_search_close", "关闭搜索") else null,
            Modifier.size(23.dp).graphicsLayer { alpha = closeProgress },
            tint = contentColor,
        )
    }
}

@Composable
internal fun AuraCheckbox(
    checked: Boolean,
    enabled: Boolean = true,
    onCheckedChange: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.HYPER -> {
            Checkbox(
                state = ToggleableState(checked),
                enabled = enabled,
                onClick = onCheckedChange,
                modifier = modifier,
            )
            return
        }
        AppUiStyle.MATERIAL -> Unit
    }
    val scheme = rememberActiveExpressiveScheme()
    M3Checkbox(
        checked = checked,
        onCheckedChange = { onCheckedChange() },
        enabled = enabled,
        modifier = modifier,
        colors = M3CheckboxDefaults.colors(
            checkedColor = scheme.primary,
            uncheckedColor = scheme.onSurfaceVariant,
            checkmarkColor = scheme.onPrimary,
            disabledCheckedColor = scheme.onSurface.copy(alpha = 0.38f),
            disabledUncheckedColor = scheme.onSurface.copy(alpha = 0.38f),
        ),
    )
}

@Composable
internal fun AuraTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    useLabelAsPlaceholder: Boolean = false,
    enabled: Boolean = true,
    singleLine: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    cornerRadius: Dp = 16.dp,
) {
    when (LocalAppUiStyle.current) {
        AppUiStyle.HYPER -> {
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = modifier,
                label = label,
                useLabelAsPlaceholder = useLabelAsPlaceholder,
                enabled = enabled,
                singleLine = singleLine,
                keyboardOptions = keyboardOptions,
                keyboardActions = keyboardActions,
                cornerRadius = cornerRadius,
            )
            return
        }
        AppUiStyle.MATERIAL -> Unit
    }
    val scheme = rememberActiveExpressiveScheme()
    val shape = RoundedCornerShape(cornerRadius.coerceAtMost(28.dp))
    M3OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier,
        enabled = enabled,
        singleLine = singleLine,
        shape = shape,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        label = if (!useLabelAsPlaceholder && label.isNotBlank()) {
            { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else {
            null
        },
        placeholder = if (useLabelAsPlaceholder && label.isNotBlank()) {
            { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        } else {
            null
        },
        colors = M3OutlinedTextFieldDefaults.colors(
            focusedTextColor = scheme.onSurface,
            unfocusedTextColor = scheme.onSurface,
            disabledTextColor = scheme.onSurface.copy(alpha = 0.38f),
            focusedContainerColor = scheme.surfaceContainerHigh,
            unfocusedContainerColor = scheme.surfaceContainerHighest,
            disabledContainerColor = scheme.surfaceContainerHighest.copy(alpha = 0.38f),
            focusedBorderColor = scheme.primary,
            unfocusedBorderColor = scheme.outlineVariant.copy(alpha = 0.7f),
            focusedLabelColor = scheme.primary,
            unfocusedLabelColor = scheme.onSurfaceVariant,
            cursorColor = scheme.primary,
        ),
    )
}
