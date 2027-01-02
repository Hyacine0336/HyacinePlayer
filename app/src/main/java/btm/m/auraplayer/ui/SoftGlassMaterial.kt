// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset
import btm.m.auraplayer.ui.navigation.NavigationMaterial
import com.haooz.softglass.GlassMaterialLevel
import com.haooz.softglass.GlassPreset
import com.haooz.softglass.backdrop.GlassBackdrop
import com.haooz.softglass.backdrop.GlassEffectScope
import com.haooz.softglass.backdrop.drawBackdrop
import com.haooz.softglass.backdrop.effects.blur
import com.haooz.softglass.backdrop.effects.runtimeShaderEffect
import com.haooz.softglass.backdrop.shadow.Shadow as SoftShadow
import com.haooz.softglass.chromeStyle
import com.haooz.softglass.glass.BrightTone
import com.haooz.softglass.glass.NoneFill
import com.haooz.softglass.glass.SOFT_GLASS_LIVE_SHADER
import com.haooz.softglass.glass.applySoftGlassLive
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.RoundedRectangularShape
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.blur.textureBlur

/** 柔光玻璃的唯一参数源：由 HyperOS 底部的材质条目注入。 */
internal val LocalSoftGlassNavigationMaterial = staticCompositionLocalOf { NavigationMaterial() }

@Composable
internal fun Modifier.softGlassSurface(
    backdrop: Backdrop?,
    shape: Shape,
    fill: Color = MiuixTheme.colorScheme.surfaceContainer,
    thick: Boolean = false,
    alpha: Float = 1f,
    highlight: Boolean = true,
    shadow: (() -> Shadow?)? = { Shadow.Default },
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    dark: Boolean = MiuixTheme.colorScheme.surface.luminance() < .5f,
    navigationMaterial: NavigationMaterial = LocalSoftGlassNavigationMaterial.current,
    opticsInnerGlow: Boolean = true,
    opticsFollowLight: Boolean = true,
): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        return clip(shape).background(scheme.surfaceContainerHigh, shape)
    }
    if (backdrop == null || !LocalAdvancedMaterialEnabled.current || !isRuntimeShaderSupported()) {
        val positioned = if (layerBlock == null) this else graphicsLayer(layerBlock)
        return positioned.background(fill.copy(alpha = alpha), shape)
    }
    // Sample the existing Compose recording instead of adding a second recording of the page.
    val source = remember(backdrop) {
        object : GlassBackdrop {
            override val isCoordinatesDependent: Boolean get() = backdrop.isCoordinatesDependent

            override fun DrawScope.drawBackdrop(
                density: Density,
                coordinates: LayoutCoordinates?,
                layerBlock: (GraphicsLayerScope.() -> Unit)?,
            ) {
                if (isCoordinatesDependent && coordinates?.isAttached != true) return
                with(backdrop) { drawBackdrop(density, coordinates, layerBlock) }
            }
        }
    }
    val preset = LocalHyperOsMaterialPreset.current
    val blurScale = navigationMaterial.blur / 100f
    val refractionScale = navigationMaterial.refraction / 100f
    val thicknessScale = navigationMaterial.thickness / 100f
    val effects: GlassEffectScope.() -> Unit = remember(dark, thick, alpha, highlight, blurScale, refractionScale, thicknessScale, preset) {
        val basePreset = GlassPreset.Default.chromeStyle(
            level = GlassMaterialLevel.SOFT,
            isDark = dark,
            // Keep the sampled backdrop as the color source. A fixed BarFill or
            // CustomizeFill masks the content-aware color mix inside SoftGlass.
            fill = NoneFill,
            tone = BrightTone,
        )
        val style = when (preset) {
            HyperOsMaterialPreset.ALIVE -> basePreset.copy(
                alpha = (alpha * 0.78f).coerceIn(0f, 0.86f),
                thickness = 144f * thicknessScale,
                refractionScale = 1.3f * refractionScale,
                smallBlurRadius = basePreset.smallBlurRadius * blurScale,
                bigBlurRadius = basePreset.bigBlurRadius * blurScale,
                innerColorMix = 0.68f,
                bodyDensity = 0.62f,
                bgColorSaturation = 0.42f,
                bgColorBrightness = if (dark) -0.02f else 0.015f,
                saturation = if (dark) 1.28f else 1.45f,
                brightness = if (dark) -0.015f else 0.02f,
                edgeHighlight = highlight,
            )
            HyperOsMaterialPreset.HARMONY_OS -> basePreset.copy(
                alpha = (alpha * 0.72f).coerceIn(0f, 0.82f),
                thickness = 112f * thicknessScale,
                refractionScale = 0.82f * refractionScale,
                smallBlurRadius = basePreset.smallBlurRadius * blurScale * 1.25f,
                bigBlurRadius = basePreset.bigBlurRadius * blurScale * 1.35f,
                innerColorMix = 0.52f,
                bodyDensity = 0.72f,
                bgColorSaturation = 0.58f,
                bgColorBrightness = if (dark) -0.045f else 0.025f,
                saturation = if (dark) 1.22f else 1.38f,
                brightness = if (dark) -0.03f else 0.025f,
                edgeHighlight = highlight,
            )
            HyperOsMaterialPreset.DEFAULT -> basePreset.copy(
                alpha = (alpha * 0.78f).coerceIn(0f, 0.86f),
                thickness = 144f * thicknessScale,
                refractionScale = 1.3f * refractionScale,
                smallBlurRadius = basePreset.smallBlurRadius * blurScale * 1.15f,
                bigBlurRadius = basePreset.bigBlurRadius * blurScale,
                innerColorMix = 0.68f,
                bodyDensity = 0.62f,
                bgColorSaturation = 0.42f,
                bgColorBrightness = if (dark) -0.04f else 0.015f,
                saturation = if (dark) 1.18f else 1.45f,
                brightness = if (dark) -0.04f else 0.02f,
                edgeHighlight = highlight,
            )
        }
        val blurBaseDp = when (preset) {
            HyperOsMaterialPreset.ALIVE -> if (thick) 12.dp else 6.dp
            HyperOsMaterialPreset.HARMONY_OS -> if (thick) 22.dp else 16.dp
            HyperOsMaterialPreset.DEFAULT -> if (thick) 16.dp else 10.dp
        }
        val applyEffects: GlassEffectScope.() -> Unit = {
            if (size.isSpecified && size.minDimension > 0f) {
                val radius = cornerRadiusPx()
                if (blurScale > 0f) blur(blurBaseDp.toPx() * blurScale)
                runtimeShaderEffect("AuraSoftGlass", SOFT_GLASS_LIVE_SHADER, "content") {
                    applySoftGlassLive(style, size.width, size.height, padding, radius, density)
                }
            }
        }
        applyEffects
    }
    val shadowScale = navigationMaterial.shadowScale()
    val surfaceShadow = shadow?.invoke()
    val softShadow = surfaceShadow?.let {
        it.copy(
            alpha = (it.alpha * 0.55f).coerceAtMost(0.18f),
            radius = it.radius.coerceAtMost(10.dp),
        )
    }
    val tintAlpha = when (preset) {
        HyperOsMaterialPreset.ALIVE -> navigationMaterial.alpha(if (thick) (if (dark) .32f else .28f) else (if (dark) .22f else .24f))
        HyperOsMaterialPreset.HARMONY_OS -> navigationMaterial.alpha(if (thick) (if (dark) .48f else .46f) else (if (dark) .36f else .34f))
        HyperOsMaterialPreset.DEFAULT -> navigationMaterial.alpha(if (thick) (if (dark) .56f else .52f) else (if (dark) .44f else .40f))
    }
    val baseSurface: DrawScope.() -> Unit = onDrawSurface ?: remember(fill, tintAlpha, alpha) {
        { drawRect(fill.copy(alpha = tintAlpha * alpha)) }
    }
    val shapeProvider: () -> Shape = remember(shape) { { shape } }
    // Draw the inner glow as part of the glass surface, above the backdrop but below the
    // component's children. Relying on a modifier outside the glass layer can be covered by
    // some render paths, which is why search surfaces previously looked like plain outlines.
    val surface: DrawScope.() -> Unit = remember(
        baseSurface,
        opticsInnerGlow,
        shape,
        navigationMaterial,
        dark,
        preset,
    ) {
        {
            baseSurface()
            if (opticsInnerGlow) {
                val path = outlinePath(shape)
                drawMaterialInnerGlow(
                    path = path,
                    scale = navigationMaterial.innerGlowScale(),
                    dark = dark,
                    rangeScale = navigationMaterial.innerGlowRangeScale(),
                )
                if (preset == HyperOsMaterialPreset.HARMONY_OS) {
                    drawHarmonyBevelSpecular(
                        path = path,
                        dark = dark,
                        highlightScale = navigationMaterial.highlight / 100f,
                    )
                }
            }
        }
    }
    return this
        .materialSurfaceShadow(shape, softShadow, shadowScale)
        .clip(shape)
        .materialOptics(
            shape = shape,
            material = navigationMaterial,
            dark = dark,
            innerGlow = false,
            followLight = opticsFollowLight,
        )
        .then(drawBackdrop(
            backdrop = source,
            shape = shapeProvider,
            effects = effects,
            shadow = null,
            layerBlock = layerBlock,
            onDrawSurface = surface,
        ))
}

private fun GlassEffectScope.cornerRadiusPx(): Float = when (val outlineShape = shape) {
    is RoundedRectangularShape -> outlineShape.corners(size, layoutDirection, this).let {
        minOf(it.topLeft, it.topRight, it.bottomLeft, it.bottomRight)
    }
    is CornerBasedShape -> with(outlineShape) {
        minOf(topStart.toPx(size, this@cornerRadiusPx), topEnd.toPx(size, this@cornerRadiusPx),
            bottomStart.toPx(size, this@cornerRadiusPx), bottomEnd.toPx(size, this@cornerRadiusPx))
    }
    else -> (outlineShape.createOutline(size, layoutDirection, this) as? Outline.Rounded)?.roundRect?.let {
        minOf(it.topLeftCornerRadius.x, it.topRightCornerRadius.x, it.bottomLeftCornerRadius.x, it.bottomRightCornerRadius.x)
    } ?: 0f
}
