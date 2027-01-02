// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchPagePaletteTest {
    private fun expressive(dark: Boolean) = AuraExpressiveScheme(
        dark = dark,
        surface = if (dark) Color(0xFF141218) else Color(0xFFFEF7FF),
        surfaceContainerLowest = if (dark) Color(0xFF0F0D13) else Color(0xFFFFFFFF),
        surfaceContainerLow = if (dark) Color(0xFF1D1B20) else Color(0xFFF7F2FA),
        surfaceContainer = if (dark) Color(0xFF211F26) else Color(0xFFF3EDF7),
        surfaceContainerHigh = if (dark) Color(0xFF2B2930) else Color(0xFFECE6F0),
        surfaceContainerHighest = if (dark) Color(0xFF36343B) else Color(0xFFE6E0E9),
        onSurface = if (dark) Color(0xFFE6E0E9) else Color(0xFF1D1B20),
        onSurfaceVariant = if (dark) Color(0xFFCAC4D0) else Color(0xFF49454F),
        primary = if (dark) Color(0xFFD0BCFF) else Color(0xFF6750A4),
        onPrimary = if (dark) Color(0xFF381E72) else Color(0xFFFFFFFF),
        primaryContainer = if (dark) Color(0xFF4F378B) else Color(0xFFEADDFF),
        onPrimaryContainer = if (dark) Color(0xFFEADDFF) else Color(0xFF21005D),
        secondary = if (dark) Color(0xFFCCC2DC) else Color(0xFF625B71),
        onSecondary = if (dark) Color(0xFF332D41) else Color(0xFFFFFFFF),
        secondaryContainer = if (dark) Color(0xFF4A4458) else Color(0xFFE8DEF8),
        onSecondaryContainer = if (dark) Color(0xFFE8DEF8) else Color(0xFF1D192B),
        tertiary = if (dark) Color(0xFFEFB8C8) else Color(0xFF7D5260),
        onTertiary = if (dark) Color(0xFF492532) else Color(0xFFFFFFFF),
        tertiaryContainer = if (dark) Color(0xFF633B48) else Color(0xFFFFD8E4),
        onTertiaryContainer = if (dark) Color(0xFFFFD8E4) else Color(0xFF31111D),
        error = Color(0xFFB3261E),
        onError = Color.White,
        errorContainer = Color(0xFFF9DEDC),
        onErrorContainer = Color(0xFF410E0B),
        outline = Color(0xFF79747E),
        outlineVariant = Color(0xFFCAC4D0),
    )

    @Test
    fun hyperOsLightSeparatesCardsAndIndicatorsFromCanvas() {
        val p = resolveSearchPagePalette(
            surface = Color(0xFFF7F7F7),
            surfaceContainer = Color(0xFFFFFFFF),
            surfaceContainerHigh = Color(0xFFECECEC),
            primary = Color(0xFF3482FF),
            primaryContainer = Color(0xFFD6E6FF),
            onSurface = Color(0xFF1A1A1A),
            outline = Color(0xFF999999),
            dark = false,
            dynamicColorEnabled = true,
            expressiveScheme = null,
        )
        assertNotEquals(p.pageBackground, p.cardSurface)
        assertTrue(p.cardSurface.luminance() > p.pageBackground.luminance())
        assertNotEquals(p.scopeTrack, p.scopeIndicator)
        assertNotEquals(p.categoryTrack, p.categoryIndicator)
        assertTrue(p.titleText.luminance() < p.cardSurface.luminance())
    }

    @Test
    fun hyperOsDarkSeparatesCardsAndUsesCrispWhiteSelectedText() {
        val dynamic = resolveSearchPagePalette(
            surface = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF1C1C20),
            surfaceContainerHigh = Color(0xFF28282E),
            primary = Color(0xFF6E92D8),
            primaryContainer = Color(0xFF283A5E),
            onSurface = Color(0xFFF2F2F4),
            outline = Color(0xFF55555E),
            dark = true,
            dynamicColorEnabled = true,
            expressiveScheme = null,
        )
        val staticDark = resolveSearchPagePalette(
            surface = Color(0xFF0E0E10),
            surfaceContainer = Color(0xFF1C1C20),
            surfaceContainerHigh = Color(0xFF28282E),
            primary = Color(0xFF6E92D8),
            primaryContainer = Color(0xFF283A5E),
            onSurface = Color(0xFFF2F2F4),
            outline = Color(0xFF55555E),
            dark = true,
            dynamicColorEnabled = false,
            expressiveScheme = null,
        )
        assertNotEquals(dynamic.pageBackground, dynamic.cardSurface)
        assertNotEquals(dynamic.scopeTrack, dynamic.scopeIndicator)
        assertNotEquals(dynamic.categoryTrack, dynamic.categoryIndicator)
        assertEquals(Color.White, dynamic.scopeSelectedText)
        assertEquals(Color.White, dynamic.categorySelectedText)
        assertNotEquals(dynamic.categoryIndicator, staticDark.categoryIndicator)
    }

    @Test
    fun materialExpressiveUsesSchemeTokensInLightAndDark() {
        listOf(false, true).forEach { isDark ->
            val scheme = expressive(isDark)
            val p = resolveSearchPagePalette(
                surface = scheme.surface,
                surfaceContainer = scheme.surfaceContainer,
                surfaceContainerHigh = scheme.surfaceContainerHigh,
                primary = scheme.primary,
                primaryContainer = scheme.primaryContainer,
                onSurface = scheme.onSurface,
                outline = scheme.outline,
                dark = isDark,
                dynamicColorEnabled = true,
                expressiveScheme = scheme,
            )
            assertEquals(scheme.surface, p.pageBackground)
            assertEquals(scheme.secondaryContainer, p.scopeIndicator)
            assertEquals(scheme.onSecondaryContainer, p.scopeSelectedText)
            assertEquals(scheme.secondaryContainer, p.categoryIndicator)
            assertEquals(scheme.surfaceContainerHigh, p.inputSurface)
        }
    }
}
