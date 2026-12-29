// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.materialkolor.dynamiccolor.ColorSpec
import com.materialkolor.hct.Hct
import com.materialkolor.scheme.SchemeExpressive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Material3ThemeMappingTest {

    private fun buildScheme(seed: Int, isDark: Boolean): AuraExpressiveScheme {
        val scheme = SchemeExpressive(Hct.fromInt(seed), isDark, 0.0, ColorSpec.SpecVersion.SPEC_2025)
        return AuraExpressiveScheme(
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

    @Test
    fun lightScheme_preservesMaterial3SurfaceContainerHierarchy() {
        val expressive = buildScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDark = false)
        val m3 = expressive.toMaterial3ColorScheme()
        val eps = 0.002f

        assertEquals(expressive.primary, m3.primary)
        assertEquals(expressive.secondaryContainer, m3.secondaryContainer)
        assertEquals(expressive.onSecondaryContainer, m3.onSecondaryContainer)
        assertEquals(expressive.surface, m3.surface)
        assertEquals(expressive.onSurface, m3.onSurface)
        assertEquals(expressive.outline, m3.outline)
        assertEquals(expressive.outlineVariant, m3.outlineVariant)

        // 浅色模式：Lowest 最亮，Highest 最暗
        assertTrue(m3.surfaceContainerLowest.luminance() + eps >= m3.surfaceContainerLow.luminance())
        assertTrue(m3.surfaceContainerLow.luminance() + eps >= m3.surfaceContainer.luminance())
        assertTrue(m3.surfaceContainer.luminance() + eps >= m3.surfaceContainerHigh.luminance())
        assertTrue(m3.surfaceContainerHigh.luminance() + eps >= m3.surfaceContainerHighest.luminance())
        assertTrue(m3.surfaceBright.luminance() >= m3.surfaceDim.luminance())
        assertTrue(m3.inverseSurface.luminance() < m3.surface.luminance())
        assertTrue(m3.inverseOnSurface.luminance() > m3.inverseSurface.luminance())
    }

    @Test
    fun darkScheme_preservesMaterial3SurfaceContainerHierarchy() {
        val expressive = buildScheme(DEFAULT_MATERIAL_EXPRESSIVE_SEED, isDark = true)
        val m3 = expressive.toMaterial3ColorScheme()
        val eps = 0.002f

        assertEquals(expressive.primary, m3.primary)
        assertEquals(expressive.secondaryContainer, m3.secondaryContainer)
        assertEquals(expressive.onSecondaryContainer, m3.onSecondaryContainer)
        assertEquals(expressive.surface, m3.surface)
        assertEquals(expressive.onSurface, m3.onSurface)

        // 深色模式：Lowest 最暗，Highest 最亮
        assertTrue(m3.surfaceContainerLowest.luminance() <= m3.surfaceContainerLow.luminance() + eps)
        assertTrue(m3.surfaceContainerLow.luminance() <= m3.surfaceContainer.luminance() + eps)
        assertTrue(m3.surfaceContainer.luminance() <= m3.surfaceContainerHigh.luminance() + eps)
        assertTrue(m3.surfaceContainerHigh.luminance() <= m3.surfaceContainerHighest.luminance() + eps)
        assertTrue(m3.surfaceBright.luminance() >= m3.surfaceDim.luminance())
        assertTrue(m3.inverseSurface.luminance() > m3.surface.luminance())
        assertTrue(m3.inverseOnSurface.luminance() < m3.inverseSurface.luminance())
    }
}
