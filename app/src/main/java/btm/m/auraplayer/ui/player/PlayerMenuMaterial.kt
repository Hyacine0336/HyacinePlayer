package btm.m.auraplayer.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import btm.m.auraplayer.ui.AppUiStyle
import btm.m.auraplayer.ui.LocalAppUiStyle
import btm.m.auraplayer.ui.aliveAwareGlassSurface
import btm.m.auraplayer.ui.hyacineGlassRimAndDepth
import btm.m.auraplayer.ui.miuixHyperGlassSurface
import btm.m.auraplayer.ui.rememberActiveExpressiveScheme
import btm.m.auraplayer.ui.rememberKyantBackdropFromMiuix
import btm.m.auraplayer.ui.softGlassSurface
import btm.m.auraplayer.ui.usesHyperGlass
import btm.m.auraplayer.ui.usesSoftGlass
import top.yukonga.miuix.kmp.blur.*
import top.yukonga.miuix.kmp.material.EdgeStrokes
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.drawEdgeStroke

/** All player menu surfaces share the same native MIUIX blur, Monet mixing and soft edge light. */
@Composable
internal fun Modifier.playerMenuMaterial(backdrop: Backdrop, tint: Color, radius: androidx.compose.ui.unit.Dp = 26.dp): Modifier {
    val shape = RoundedCornerShape(radius)
    if (LocalAppUiStyle.current == AppUiStyle.MATERIAL) {
        val scheme = rememberActiveExpressiveScheme()
        return background(scheme.surfaceContainerHigh, shape)
            .border(0.75.dp, scheme.outlineVariant.copy(alpha = 0.35f), shape)
    }
    val isLight = tint.luminance() >= 0.5f
    if (!btm.m.auraplayer.ui.LocalAdvancedMaterialEnabled.current) {
        val fallbackBase = if (isLight) Color(0xFFF3F3F7) else Color(0xFF222226)
        val solidColor = if (tint.alpha >= .99f) tint else lerp(fallbackBase, tint.copy(alpha = 1f), tint.alpha)
        return background(solidColor, shape)
    }
    Modifier.aliveAwareGlassSurface(
        rememberKyantBackdropFromMiuix(backdrop), shape, tint.copy(alpha = 1f),
    )?.let { return it }
    if (usesHyperGlass()) {
        return miuixHyperGlassSurface(backdrop, shape, fill = tint.copy(alpha = 1f))
    }
    if (usesSoftGlass()) {
        return softGlassSurface(rememberKyantBackdropFromMiuix(backdrop), shape, fill = tint, thick = true, dark = !isLight)
    }
    val colors = BlurDefaults.blurColors(listOf(BlendColorEntry(tint.copy(alpha = if (isLight) .86f else .82f))), saturation = 1.20f)
    return clip(shape).drawBackdrop(
        backdrop,
        shape = { shape },
        effects = {
            blur(18.dp.toPx())
            blendColors(colors)
            noiseDither(.004f)
        },
        onDrawFront = {
            if (isLight) drawEdgeStroke(shape, EdgeStrokes.Default, alpha = .72f)
            else drawEdgeStroke(shape, GlassEdgeStrokes.MiddleDark, alpha = .45f)
        },
    ).hyacineGlassRimAndDepth(shape, !isLight)
}
