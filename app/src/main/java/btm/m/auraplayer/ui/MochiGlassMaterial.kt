// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur

@Composable
internal fun NavigationBlurredBackdrop(
    backdrop: Backdrop,
    blurPercent: Int,
    width: Dp,
    height: Dp,
    modifier: Modifier,
): Backdrop {
    if (blurPercent <= 0) return backdrop
    val blurredPage = rememberLayerBackdrop()
    val samplePadding = height + 8.dp
    Box(
        modifier.size(width, height)
            .wrapContentSize(unbounded = true)
            .requiredSize(width + samplePadding * 2, height + samplePadding * 2)
            .alpha(0f)
            .layerBackdrop(blurredPage)
            .textureBlur(
                backdrop = rememberMiuixBackdropSource(backdrop),
                shape = RectangleShape,
                blurRadius = 4.2f * blurPercent / 100f,
                noiseCoefficient = 0f,
            ),
    )
    return blurredPage
}

@Composable
internal fun Modifier.drawLiquidGlassBackdrop(
    backdrop: Backdrop,
    shape: () -> Shape,
    effects: BackdropEffectScope.() -> Unit,
    highlight: (() -> Highlight?)? = { Highlight.Default },
    shadow: (() -> Shadow?)? = { Shadow.Default },
    innerShadow: (() -> InnerShadow?)? = null,
    layerBlock: (GraphicsLayerScope.() -> Unit)? = null,
    exportedBackdrop: LayerBackdrop? = null,
    @Suppress("UNUSED_PARAMETER") exportedMochiLayer: GraphicsLayer? = null,
    onDrawSurface: (DrawScope.() -> Unit)? = null,
    @Suppress("UNUSED_PARAMETER") foregroundBackdrop: Backdrop? = null,
    @Suppress("UNUSED_PARAMETER") useMochi: Boolean = false,
    thick: Boolean = false,
    glassAlpha: Float = 1f,
    followAppGlassMaterial: Boolean = true,
): Modifier {
    if (followAppGlassMaterial && usesSoftGlass()) {
        return softGlassSurface(
            backdrop, shape(), thick = thick, alpha = glassAlpha, highlight = highlight != null,
            shadow = shadow, layerBlock = layerBlock, onDrawSurface = onDrawSurface,
        )
    }
    val resolvedShadow = shadow?.invoke()
    val base = if (layerBlock == null) {
        (if (resolvedShadow != null) materialSurfaceShadow(shape(), resolvedShadow) else this).clip(shape())
    } else {
        if (resolvedShadow != null) materialSurfaceShadow(shape(), resolvedShadow) else this
    }
    val clippedLayerBlock: (GraphicsLayerScope.() -> Unit)? = if (layerBlock != null) {
        {
            layerBlock()
            this.shape = shape()
            this.clip = true
        }
    } else null
    return base.drawBackdrop(
        backdrop = backdrop, shape = shape, effects = effects, highlight = highlight,
        shadow = null,
        innerShadow = innerShadow, layerBlock = clippedLayerBlock, exportedBackdrop = exportedBackdrop,
        onDrawSurface = onDrawSurface,
    )
}

@Composable
internal fun rememberKyantBackdropFromMiuix(backdrop: MiuixBackdrop): Backdrop = remember(backdrop) {
    object : Backdrop {
        override val isCoordinatesDependent: Boolean get() = backdrop.isCoordinatesDependent

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?,
        ) {
            with(backdrop) { drawBackdrop(density, coordinates, layerBlock, downscaleFactor = 1f) }
        }
    }
}
