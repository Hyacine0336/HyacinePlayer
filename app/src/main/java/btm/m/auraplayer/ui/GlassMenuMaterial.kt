// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.effects.*
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.Shadow
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** One material implementation for flat and cascading dropdown surfaces. */
@Composable
internal fun Modifier.glassMenuSurface(backdrop: Backdrop?, shape: Shape): Modifier {
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        val container = if (scheme.dark) scheme.surfaceContainerHigh else scheme.surfaceContainerLow
        return shadow(12.dp, shape, clip = false)
            .background(container, shape)
            .border(BorderStroke(0.5.dp, scheme.outlineVariant.copy(alpha = if (scheme.dark) .28f else .18f)), shape)
    }
    aliveAwareGlassSurface(backdrop, shape, MiuixTheme.colorScheme.surfaceContainer, this)?.let { return it }
    val surface = MiuixTheme.colorScheme.surfaceContainer
    val light = surface.luminance() > .5f
    val menuShadow = Shadow.Default.copy(
        radius = 10.dp,
        color = if (light) Color.Gray else Color.Black,
        alpha = if (light) .14f else .22f,
    )
    if (usesSolidGlass()) {
        return materialSurfaceShadow(shape, menuShadow)
            .clip(shape)
            .background(surface, shape)
    }
    if (usesHyperGlass()) {
        val visuals = GlassPopupDefaults.visuals()
        return materialSurfaceShadow(shape, menuShadow)
            .clip(shape)
            .hyperGlassSurface(
                backdrop, shape, material = GlassPopupDefaults.material(), stroke = visuals.stroke,
                shadow = null, fill = visuals.containerColor,
            )
    }
    if (usesSoftGlass()) return softGlassSurface(backdrop, shape, thick = true)
    val tint = (if (light) Color(0xFFF6F6F9) else surface).copy(alpha = if (light) .88f else .85f)
    val blurRadius = 16.dp
    val lensHeight = 14.dp
    val lensAmount = 32.dp
    val chromatic = true
    val highlightAlpha = .85f
    val advancedMaterial = LocalAdvancedMaterialEnabled.current && top.yukonga.miuix.kmp.material.isRuntimeShaderSupported()
    if (!advancedMaterial) {
        val solidTint = tint.copy(alpha = 1f)
        return shadow(10.dp, shape, clip = false, ambientColor = Color.Black.copy(alpha = if (light) .16f else .35f), spotColor = Color.Black.copy(alpha = if (light) .16f else .35f))
            .clip(shape)
            .background(solidTint, shape)
    }
    val overlay = if (usesMochiGlass()) tint.copy(alpha = tint.alpha * .35f) else tint
    return if (backdrop == null) {
        materialSurfaceShadow(shape, menuShadow)
            .clip(shape)
            .background(tint, shape)
    } else {
        materialSurfaceShadow(shape, menuShadow)
            .clip(shape)
            .drawLiquidGlassBackdrop(
                backdrop = backdrop, shape = { shape },
                effects = {
                    vibrancy()
                    blur(blurRadius.toPx())
                    lens(lensHeight.toPx(), lensAmount.toPx(), chromaticAberration = chromatic)
                },
                highlight = { Highlight.Default.copy(alpha = highlightAlpha) },
                shadow = null,
                innerShadow = null, onDrawSurface = { drawRect(overlay) }, thick = true,
            )
            .hyacineGlassRimAndDepth(shape, !light)
    }
}
