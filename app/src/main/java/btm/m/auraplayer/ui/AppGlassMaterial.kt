// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.data.AppGlassMaterial
import btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.navigation.withNavigationHighlight
import btm.m.auraplayer.ui.navigation.alive.aliveSurface
import btm.m.auraplayer.ui.navigation.alive.rememberAliveMaterialSettings
import btm.m.auraplayer.data.LiquidGlassVersion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbar
import top.yukonga.miuix.kmp.glass.GlassFloatingToolbarDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.EdgeStroke
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassShadow
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassStyle
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.min

internal val LocalAppGlassMaterial = staticCompositionLocalOf { AppGlassMaterial.GLASS }
internal val LocalLiquidGlassVersion = staticCompositionLocalOf { LiquidGlassVersion.V26 }
internal val LocalHyperOsMaterialPreset = staticCompositionLocalOf { HyperOsMaterialPreset.DEFAULT }

/** 材质家族：Alive 复用液态玻璃的组件分支，纯色复用 Hyper Glass 的纯色回退。 */
internal val AppGlassMaterial.renderFamily: AppGlassMaterial
    get() = when (this) {
        AppGlassMaterial.ALIVE -> AppGlassMaterial.GLASS
        AppGlassMaterial.SOLID -> AppGlassMaterial.HYPER_GLASS
        else -> this
    }

@Composable
@ReadOnlyComposable
internal fun usesHyperGlass(): Boolean = LocalAppGlassMaterial.current.renderFamily == AppGlassMaterial.HYPER_GLASS

@Composable
@ReadOnlyComposable
internal fun usesSoftGlass(): Boolean = LocalAppGlassMaterial.current.renderFamily == AppGlassMaterial.SOFT_GLASS

@Composable
@ReadOnlyComposable
internal fun usesAliveGlass(): Boolean = LocalAppGlassMaterial.current == AppGlassMaterial.ALIVE

@Composable
@ReadOnlyComposable
internal fun usesSolidGlass(): Boolean = LocalAppGlassMaterial.current == AppGlassMaterial.SOLID

internal fun AppGlassMaterial.label(): String = when (this) {
    AppGlassMaterial.GLASS -> tr("app_glass_material_glass", "Liquid Glass")
    AppGlassMaterial.HYPER_GLASS -> tr("app_glass_material_hyper", "Hyper Glass")
    AppGlassMaterial.SOFT_GLASS -> tr("app_glass_material_soft", "柔光玻璃")
    AppGlassMaterial.ALIVE -> tr("alive_material_title", "Alive 材质")
    AppGlassMaterial.SOLID -> tr("search_material_solid", "纯色")
}

@Composable
@ReadOnlyComposable
internal fun usesMochiGlass(@Suppress("UNUSED_PARAMETER") followAppGlassMaterial: Boolean = true): Boolean = false

/** Reuse the content recording and its coordinates, with MIUIX owning the material render. */
private class MiuixBackdropSource(private val source: Backdrop) : MiuixBackdrop {
    override val isCoordinatesDependent: Boolean get() = source.isCoordinatesDependent

    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?,
        downscaleFactor: Float,
    ) {
        val sampleScale = 1f / downscaleFactor.coerceAtLeast(1f)
        scale(sampleScale, pivot = Offset.Zero) {
            with(source) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}

/** Reuses Aura's Kyant backdrop with the MIUIX texture-blur renderer. */
@Composable
internal fun rememberMiuixBackdropSource(backdrop: Backdrop): MiuixBackdrop =
    remember(backdrop) { MiuixBackdropSource(backdrop) }

@Composable
internal fun Modifier.hyperGlassProgressiveBlur(
    backdrop: Backdrop,
    blurRadius: Dp,
    startFraction: Float,
): Modifier {
    if (!LocalAdvancedMaterialEnabled.current || !isRuntimeShaderSupported()) return this
    val source = remember(backdrop) { MiuixBackdropSource(backdrop) }
    val radius = with(androidx.compose.ui.platform.LocalDensity.current) { blurRadius.toPx() }
    return progressiveTextureBlur(
        backdrop = source,
        shape = RectangleShape,
        blurRadius = radius,
        gradient = ProgressiveBlur.Top.copy(startFraction = startFraction),
    )
}

@Composable
internal fun GlassMaterial.translucentHyperGlass(
    navigationMaterial: NavigationMaterial? = null,
    preset: HyperOsMaterialPreset = LocalHyperOsMaterialPreset.current,
): GlassMaterial {
    if (preset == HyperOsMaterialPreset.DEFAULT &&
        (navigationMaterial == null || (navigationMaterial.blur == 100 && navigationMaterial.opacity == 100))
    ) {
        return this
    }
    return remember(this, navigationMaterial?.blur, navigationMaterial?.opacity, preset) {
        val blurFactor = when (preset) {
            HyperOsMaterialPreset.ALIVE -> 0.58f
            HyperOsMaterialPreset.HARMONY_OS -> 1.20f
            HyperOsMaterialPreset.DEFAULT -> 1f
        }
        val opacityFactor = when (preset) {
            HyperOsMaterialPreset.ALIVE -> 0.54f
            HyperOsMaterialPreset.HARMONY_OS -> 0.82f
            HyperOsMaterialPreset.DEFAULT -> 1f
        }
        val blurMul = (navigationMaterial?.blur ?: 100) / 100f * blurFactor
        fun Color.translucent(): Color {
            val baseAlpha = alpha * opacityFactor
            return copy(alpha = navigationMaterial?.alpha(baseAlpha) ?: baseAlpha.coerceIn(0f, 1f))
        }
        copy(
            blurRadius = blurRadius * blurMul,
            first = first.copy(color = first.color.translucent()),
            second = second?.let { it.copy(color = it.color.translucent()) },
            third = third?.let { it.copy(color = it.color.translucent()) },
        )
    }
}

/** 取形状的主圆角（像素）。圆形与胶囊取短边一半。 */
internal fun Shape.aliveCornerRadiusPx(size: Size, density: Density): Float = when (this) {
    CircleShape -> min(size.width, size.height) / 2f
    is CornerBasedShape -> topStart.toPx(size, density)
    else -> 0f
}

/** 材质选择 Alive 时，玻璃表面改走 Alive 单表面渲染。 */
@Composable
internal fun Modifier.aliveAwareGlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    fill: Color,
    modifier: Modifier = Modifier,
): Modifier? {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) return null
    val settings = rememberAliveMaterialSettings()
    if (!usesAliveGlass()) return null
    val density = androidx.compose.ui.platform.LocalDensity.current
    val dark = MiuixTheme.colorScheme.surface.luminance() < .5f
    return modifier.aliveSurface(
        backdrop = backdrop,
        shape = shape,
        radius = { size -> shape.aliveCornerRadiusPx(size, density) },
        dark = dark,
        accent = MiuixTheme.colorScheme.primary,
        material = settings.material(),
        fallback = fill,
    )
}

@Composable
internal fun Modifier.hyperGlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    material: GlassMaterial = GlassFloatingToolbarDefaults.material(),
    stroke: EdgeStroke? = GlassFloatingToolbarDefaults.stroke(),
    shadow: GlassShadow? = GlassShadows.Regular,
    fill: Color = GlassFloatingToolbarDefaults.fill(),
    alpha: Float = 1f,
): Modifier {
    aliveAwareGlassSurface(backdrop, shape, fill, this)?.let { return it }
    val source = if (backdrop != null && LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()) {
        remember(backdrop) { MiuixBackdropSource(backdrop) }
    } else null
    return miuixHyperGlassSurface(source, shape, material, stroke, shadow, fill, alpha)
}

@Composable
internal fun rememberTunedMiuixGlassStyle(
    dark: Boolean,
    recipe: NavigationMaterial,
    preset: HyperOsMaterialPreset = LocalHyperOsMaterialPreset.current,
): GlassStyle {
    val base = if (dark) GlassStyles.CommonMediumRegularDark else GlassStyles.CommonMediumRegularLowLight
    return remember(base, recipe, dark, preset) {
        val blurScale = (recipe.blur / 100f).coerceIn(0f, 3f)
        val opacityScale = (recipe.opacity / 100f).coerceIn(0f, 2.5f)
        val refractScale = (recipe.refraction / 100f).coerceIn(0f, 2f)
        val thickScale = (recipe.thickness / 100f).coerceIn(0.2f, 2f)
        val lightScale = (recipe.highlight / 100f).coerceIn(0f, 2f)
        val glowScale = (recipe.innerGlow / 100f).coerceIn(0f, 3f)
        when (preset) {
            HyperOsMaterialPreset.ALIVE -> base.copy(
                blur = base.blur.copy(
                    small = base.blur.small * blurScale * 0.65f,
                    big = base.blur.big * blurScale * 0.72f,
                ),
                inner = base.inner.copy(
                    alpha = (base.inner.alpha * opacityScale * 0.62f).coerceIn(0f, 1f),
                    bottom = (base.inner.bottom * glowScale * 1.15f).coerceIn(0f, if (dark) 0.85f else 1f),
                ),
                edge = base.edge.copy(thickness = base.edge.thickness * thickScale),
                refract = base.refract.copy(ior = 1f + (base.refract.ior - 1f) * refractScale),
                light = base.light.copy(
                    intensity = (base.light.intensity * lightScale).coerceIn(0f, 1.4f),
                    oppositeIntensity = (base.light.oppositeIntensity * lightScale).coerceIn(0f, 1.4f),
                ),
                reflect = base.reflect.copy(strength = (base.reflect.strength * lightScale).coerceIn(0f, 1.4f)),
            )
            HyperOsMaterialPreset.HARMONY_OS -> {
                val maxLight = if (dark) 0.72f else 1.35f
                base.copy(
                    blur = base.blur.copy(
                        small = base.blur.small * blurScale * 1.15f,
                        big = base.blur.big * blurScale * 1.32f,
                    ),
                    inner = base.inner.copy(
                        alpha = (base.inner.alpha * opacityScale * 0.88f).coerceIn(0f, 1f),
                        bottom = (base.inner.bottom * glowScale * 0.55f).coerceIn(0f, 1f),
                    ),
                    edge = base.edge.copy(thickness = base.edge.thickness * thickScale * 0.88f),
                    refract = base.refract.copy(ior = 1f + (base.refract.ior - 1f) * refractScale * 0.70f),
                    light = base.light.copy(
                        intensity = (base.light.intensity * lightScale).coerceIn(0f, maxLight),
                        oppositeIntensity = (base.light.oppositeIntensity * lightScale).coerceIn(0f, maxLight),
                    ),
                    reflect = base.reflect.copy(strength = (base.reflect.strength * lightScale).coerceIn(0f, maxLight)),
                )
            }
            HyperOsMaterialPreset.DEFAULT -> base.copy(
                blur = base.blur.copy(
                    small = base.blur.small * blurScale,
                    big = base.blur.big * blurScale,
                ),
                inner = base.inner.copy(
                    alpha = (base.inner.alpha * opacityScale).coerceIn(0f, 1f),
                    bottom = (base.inner.bottom * glowScale).coerceIn(0f, 1f),
                ),
                edge = base.edge.copy(thickness = base.edge.thickness * thickScale),
                refract = base.refract.copy(ior = 1f + (base.refract.ior - 1f) * refractScale),
                light = base.light.copy(
                    intensity = (base.light.intensity * lightScale).coerceIn(0f, 1.4f),
                    oppositeIntensity = (base.light.oppositeIntensity * lightScale).coerceIn(0f, 1.4f),
                ),
                reflect = base.reflect.copy(strength = (base.reflect.strength * lightScale).coerceIn(0f, 1.4f)),
            )
        }
    }
}

@Composable
internal fun Modifier.miuixHyperGlassSurface(
    backdrop: MiuixBackdrop?,
    shape: Shape,
    material: GlassMaterial = GlassFloatingToolbarDefaults.material(),
    stroke: EdgeStroke? = GlassFloatingToolbarDefaults.stroke(),
    shadow: GlassShadow? = GlassShadows.Regular,
    fill: Color = GlassFloatingToolbarDefaults.fill(),
    alpha: Float = 1f,
    navigationMaterial: NavigationMaterial? = null,
): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        val m3Base = if (shadow != null) {
            materialSurfaceShadow(shape, Shadow.Default.copy(radius = 8.dp, alpha = .20f))
        } else this
        return m3Base
            .clip(shape)
            .background(scheme.surfaceContainerHigh, shape)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f), shape)
    }
    val glassShape = remember(shape) {
        when (shape) {
            is GlassShape -> shape
            is CornerBasedShape -> GlassShape(shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart)
            RectangleShape -> GlassShape(0.dp)
            else -> GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50))
        }
    }
    if (usesSolidGlass()) return background(fill.copy(alpha = 1f), shape)
    if (!LocalAdvancedMaterialEnabled.current || backdrop == null || !isRuntimeShaderSupported()) {
        return background(fill.copy(alpha = alpha), shape)
    }
    val activeRecipe = navigationMaterial ?: rememberModuleNavigationMaterial(NavigationStyle.HYPER_OS.preferenceValue)
    val preset = LocalHyperOsMaterialPreset.current
    val dark = MiuixTheme.colorScheme.surface.luminance() < 0.5f
    val glassStyle = rememberTunedMiuixGlassStyle(dark, activeRecipe, preset)
    val base = if (shadow != null) {
        materialSurfaceShadow(shape, Shadow.Default.copy(radius = 8.dp, alpha = .20f), activeRecipe.shadowScale()).clip(shape)
    } else {
        clip(shape)
    }
    return base.glassPanel(
        backdrop = backdrop,
        shape = glassShape,
        style = glassStyle,
        material = material.translucentHyperGlass(activeRecipe, preset),
        stroke = stroke?.withNavigationHighlight(activeRecipe),
        shadow = null,
        alpha = alpha,
        shading = true,
        fallback = Modifier.background(fill.copy(alpha = 1f), shape),
    )
}

@Composable
internal fun Modifier.drawAppGlassBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    highlight: (() -> Highlight?)? = { Highlight.Default },
    shadow: (() -> Shadow?)? = { Shadow.Default },
    innerShadow: (() -> InnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        val m3Outline = shape()
        return background(scheme.surfaceContainerHigh, m3Outline)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f), m3Outline)
            .clip(m3Outline)
            .drawBehind { onDrawSurface?.invoke(this) }
    }
    val aliveSettings = rememberAliveMaterialSettings()
    if (usesAliveGlass()) {
        val aliveOutline = shape()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val aliveDark = MiuixTheme.colorScheme.surface.luminance() < .5f
        return aliveSurface(
            backdrop = backdrop,
            shape = aliveOutline,
            radius = { size -> aliveOutline.aliveCornerRadiusPx(size, density) },
            dark = aliveDark,
            accent = MiuixTheme.colorScheme.primary,
            material = aliveSettings.material(),
            fallback = MiuixTheme.colorScheme.surfaceContainer,
        ).then(if (onDrawSurface != null) Modifier.drawBehind { onDrawSurface() } else Modifier)
    }
    if (usesSolidGlass()) {
        val solidOutline = shape()
        return background(MiuixTheme.colorScheme.surfaceContainer, solidOutline)
            .clip(solidOutline)
            .drawBehind { onDrawSurface?.invoke(this) }
    }
    if (usesSoftGlass()) {
        return softGlassSurface(
            backdrop = backdrop,
            shape = shape(),
            shadow = shadow,
            layerBlock = layerBlock,
            onDrawSurface = onDrawSurface,
        )
    }
    if (!usesHyperGlass()) {
        val resolvedShadow = shadow?.invoke()
        return (if (resolvedShadow != null) materialSurfaceShadow(shape(), resolvedShadow) else this)
            .drawLiquidGlassBackdrop(
                backdrop = backdrop,
                shape = shape,
                effects = effects,
                highlight = highlight,
                shadow = null,
                innerShadow = innerShadow,
                layerBlock = layerBlock,
                onDrawSurface = onDrawSurface,
            )
    }
    val outline = shape()
    return this
        .then(if (layerBlock != null) Modifier.graphicsLayer(layerBlock) else Modifier)
        .hyperGlassSurface(backdrop, outline, shadow = if (shadow == null) null else GlassShadows.Regular)
        .then(if (onDrawSurface != null) Modifier.drawBehind { onDrawSurface() } else Modifier)
}

/** Small controls retain their readability tint above the MIUIX surface. */
@Composable
internal fun Modifier.drawAppGlassPlainBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    onDrawSurface: DrawScope.() -> Unit,
): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        val m3Outline = shape()
        return background(scheme.surfaceContainerHigh, m3Outline)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f), m3Outline)
            .clip(m3Outline)
            .drawBehind(onDrawSurface)
    }
    val aliveSettings = rememberAliveMaterialSettings()
    if (usesAliveGlass()) {
        val aliveOutline = shape()
        val density = androidx.compose.ui.platform.LocalDensity.current
        val aliveDark = MiuixTheme.colorScheme.surface.luminance() < .5f
        return aliveSurface(
            backdrop = backdrop,
            shape = aliveOutline,
            radius = { size -> aliveOutline.aliveCornerRadiusPx(size, density) },
            dark = aliveDark,
            accent = MiuixTheme.colorScheme.primary,
            material = aliveSettings.material(),
            fallback = MiuixTheme.colorScheme.surfaceContainer,
        ).clip(aliveOutline).drawBehind(onDrawSurface)
    }
    if (usesSolidGlass()) {
        val solidOutline = shape()
        return background(MiuixTheme.colorScheme.surfaceContainer, solidOutline)
            .clip(solidOutline)
            .drawBehind(onDrawSurface)
    }
    if (usesSoftGlass()) {
        return softGlassSurface(backdrop, shape(), highlight = false, shadow = null, onDrawSurface = onDrawSurface)
    }
    if (!usesHyperGlass()) {
        // Mochi removed; fall through to standard backdrop.
        return clip(shape()).drawPlainBackdrop(backdrop = backdrop, shape = shape, effects = effects, onDrawSurface = onDrawSurface)
    }
    val outline = shape()
    return hyperGlassSurface(backdrop, outline, stroke = null, shadow = null)
        .clip(outline)
        .drawBehind(onDrawSurface)
}

@Composable
internal fun rememberMiuixBackdropFromKyant(backdrop: Backdrop?): MiuixBackdrop? =
    if (backdrop != null && LocalAdvancedMaterialEnabled.current && isRuntimeShaderSupported()) {
        remember(backdrop) { MiuixBackdropSource(backdrop) }
    } else null

/** Capsule GlassFloatingToolbar that adapts to Backdrop and Liquid Glass / Hyper Glass / UI styles. */
@Composable
internal fun AuraCapsuleGlassFloatingToolbar(
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = LocalToolbarBackdrop.current,
    outSidePadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable () -> Unit,
) {
    val capsuleShape = remember {
        GlassShape(CornerSize(50), CornerSize(50), CornerSize(50), CornerSize(50))
    }
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        GlassFloatingToolbar(
            modifier = modifier
                .clip(CircleShape)
                .background(scheme.surfaceContainerHigh, CircleShape)
                .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f), CircleShape),
            backdrop = null,
            cornerRadius = GlassFloatingToolbarDefaults.CornerRadius,
            shape = capsuleShape,
            outSidePadding = outSidePadding,
            fill = Color.Transparent,
            stroke = null,
            shadow = null,
            content = content,
        )
        return
    }
    if (usesHyperGlass() && !usesSolidGlass()) {
        val activeRecipe = rememberModuleNavigationMaterial(NavigationStyle.HYPER_OS.preferenceValue)
        GlassFloatingToolbar(
            modifier = modifier
                .materialSurfaceShadow(CircleShape, Shadow.Default.copy(radius = 8.dp, alpha = .18f), activeRecipe.shadowScale())
                .clip(CircleShape),
            backdrop = rememberMiuixBackdropFromKyant(backdrop),
            cornerRadius = GlassFloatingToolbarDefaults.CornerRadius,
            shape = capsuleShape,
            outSidePadding = outSidePadding,
            material = GlassFloatingToolbarDefaults.material().translucentHyperGlass(activeRecipe),
            stroke = GlassFloatingToolbarDefaults.stroke().withNavigationHighlight(activeRecipe),
            shadow = null,
            fill = GlassFloatingToolbarDefaults.fill(),
            content = content,
        )
    } else {
        GlassFloatingToolbar(
            modifier = modifier.glassMenuSurface(backdrop, CircleShape),
            backdrop = null,
            cornerRadius = GlassFloatingToolbarDefaults.CornerRadius,
            shape = capsuleShape,
            outSidePadding = outSidePadding,
            fill = Color.Transparent,
            stroke = null,
            shadow = null,
            content = content,
        )
    }
}
