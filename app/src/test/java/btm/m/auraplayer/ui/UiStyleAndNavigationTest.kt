package btm.m.auraplayer.ui

import btm.m.auraplayer.data.Appearance
import btm.m.auraplayer.data.AppGlassMaterial
import btm.m.auraplayer.data.AuraSettings
import btm.m.auraplayer.data.BottomNavigationTab
import btm.m.auraplayer.data.UiScalePreset
import btm.m.auraplayer.ui.navigation.HyperOsMaterialPreset
import btm.m.auraplayer.ui.navigation.NavigationMaterialSettings
import btm.m.auraplayer.ui.navigation.NavigationStyle
import btm.m.auraplayer.ui.MonetTones
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UiStyleAndNavigationTest {
    @Test
    fun appearanceDefaultsToHyperUiStyle() {
        assertEquals("hyper", Appearance().uiStyle)
    }

    @Test
    fun interfaceScaleUsesSavedPresetOrCustomHundredths() {
        val appearance = Appearance(customUiScalePercentHundredths = 12_345)
        assertEquals(UiScalePreset.PERCENT_105, UiScalePreset.fromPreference(null))
        assertEquals(UiScalePreset.PERCENT_105, UiScalePreset.fromPreference("unknown"))
        assertEquals(1.05f, appearance.uiScale, 0.0001f)

        val preset = UiScalePreset.fromPreference(UiScalePreset.PERCENT_75.name)
        assertEquals(0.75f, appearance.copy(uiScalePreset = preset).uiScale, 0f)

        val custom = UiScalePreset.fromPreference(UiScalePreset.CUSTOM.name)
        assertEquals(1.2345f, appearance.copy(uiScalePreset = custom).uiScale, 0.000001f)
        assertEquals(1.05f, Appearance(uiScalePreset = custom).uiScale, 0.0001f)
    }

    @Test
    fun uiStyleNormalizationAcceptsHyperMaterialAndOne() {
        assertEquals("hyper", AuraSettings.normalizeUiStyle("hyper"))
        assertEquals("material", AuraSettings.normalizeUiStyle("material"))
        assertEquals("hyper", AuraSettings.normalizeUiStyle("one"))
        assertEquals("hyper", AuraSettings.normalizeUiStyle("unknown"))
        assertEquals("hyper", AuraSettings.normalizeUiStyle(null))
    }

    @Test
    fun navigationStyleParsesCurrentThreeAndLegacyFallback() {
        assertEquals(NavigationStyle.LIQUID_GLASS, NavigationStyle.fromPreference("liquid_glass"))
        assertEquals(NavigationStyle.HYPER_OS, NavigationStyle.fromPreference("hyper_os"))
        assertEquals(NavigationStyle.SMOOTH, NavigationStyle.fromPreference("smooth"))
        // 旧版 Material / One UI 导航样式已合并回 Alive 材质，旧配置按默认值迁移。
        assertEquals(NavigationStyle.HYPER_OS, NavigationStyle.fromPreference("material"))
        assertEquals(NavigationStyle.HYPER_OS, NavigationStyle.fromPreference("one"))
        assertEquals(NavigationStyle.HYPER_OS, NavigationStyle.fromPreference(null))
        assertEquals(
            listOf(NavigationStyle.HYPER_OS, NavigationStyle.LIQUID_GLASS, NavigationStyle.SMOOTH),
            NavigationStyle.selectable,
        )
    }

    @Test
    fun liquidNavigationAloneFollowsTheGlobalLiquidGlassVersion() {
        assertEquals(listOf(NavigationStyle.LIQUID_GLASS), NavigationStyle.entries.filter { it.followsLiquidGlassVersion })
    }

    @Test
    fun glassMaterialIsDerivedFromNavigationStyle() {
        assertEquals("soft_glass", AppGlassMaterial.SOFT_GLASS.preferenceValue)
        assertEquals(AppGlassMaterial.GLASS, AppGlassMaterial.forNavigation("liquid_glass"))
        assertEquals(AppGlassMaterial.SOFT_GLASS, AppGlassMaterial.forNavigation("hyper_os"))
        assertEquals(AppGlassMaterial.SOLID, AppGlassMaterial.forNavigation("smooth"))
        assertEquals(AppGlassMaterial.SOFT_GLASS, AppGlassMaterial.forNavigation("soft_glass"))
        assertEquals(AppGlassMaterial.SOFT_GLASS, AppGlassMaterial.forNavigation(null))

        val legacy = NavigationStyle.fromPreference("soft_glass")
        assertEquals(NavigationStyle.HYPER_OS, legacy)
        assertEquals(NavigationStyle.HYPER_OS, legacy.layoutStyle)
        assertEquals(NavigationStyle.HYPER_OS, NavigationStyle.fromPreference(null))
    }

    @Test
    fun bottomNavigationUsesFixedThreeTabsInOrder() {
        val defaults = Appearance()
        assertEquals(
            listOf(BottomNavigationTab.ONLINE, BottomNavigationTab.LOCAL, BottomNavigationTab.MY),
            defaults.visibleBottomNavigationTabs(),
        )
        assertEquals(
            listOf(BottomNavigationTab.ONLINE, BottomNavigationTab.LOCAL, BottomNavigationTab.MY),
            defaults.copy(cloudDisabled = true).visibleBottomNavigationTabs(),
        )
    }

    @Test
    fun oneUiMonetTonesPreserveLightDarkSurfaceContrastAndStepRules() {
        val seed = 0xFF0381FE.toInt()
        val light = MonetTones.fromSeed(seed, dark = false)
        val dark = MonetTones.fromSeed(seed, dark = true)

        assertEquals(seed, light.accent)
        assertEquals(seed, dark.accent)
        assertTrue(MonetTones.luma(light.background) > 0.85)
        assertTrue(MonetTones.luma(light.card) > MonetTones.luma(light.background))
        assertTrue(MonetTones.luma(light.text) < 0.1)

        assertTrue(MonetTones.luma(dark.background) < 0.05)
        assertTrue(MonetTones.luma(dark.card) > MonetTones.luma(dark.background))
        assertTrue(MonetTones.luma(dark.text) > 0.85)
    }

    @Test
    fun disableAdvancedMaterialDefaultsToFalse() {
        val defaults = Appearance()
        assertFalse(defaults.disableAdvancedMaterial)
        assertTrue(defaults.copy(disableAdvancedMaterial = true).disableAdvancedMaterial)
    }

    @Test
    fun bottomChromeFollowsNavigationStyleRegardlessOfUiStyle() {
        assertEquals(AppUiStyle.HYPER, resolveBottomBarChromeUiStyle("hyper_os_floating"))
        assertEquals(AppUiStyle.HYPER, resolveBottomBarChromeUiStyle("harmony_os_floating"))
        assertEquals(AppUiStyle.HYPER, resolveBottomBarChromeUiStyle("liquid_glass"))
        assertEquals(AppUiStyle.MATERIAL, resolveBottomBarChromeUiStyle("material"))
        assertEquals(AppUiStyle.HYPER, resolveBottomBarChromeUiStyle("one"))
    }

    @Test
    fun materialTabCentersIconWhenUnselectedAndAlignsVerticallyWhenSelected() {
        assertEquals(11f * 1.08f, MATERIAL_NAV_SELECTED_LABEL_SP, 0.0001f)

        val unselected = computeMaterialTabPlacement(
            slotWidth = 120,
            slotHeight = 60,
            iconWidth = 24,
            iconHeight = 24,
            labelWidth = 36,
            labelHeight = 14,
            gapPx = 4,
            slideOffsetPx = 8f,
            spatialReveal = 0f,
        )
        assertEquals((120 - 24) / 2, unselected.iconX)
        assertEquals((60 - 24) / 2, unselected.iconY)

        val selected = computeMaterialTabPlacement(
            slotWidth = 120,
            slotHeight = 60,
            iconWidth = 24,
            iconHeight = 24,
            labelWidth = 36,
            labelHeight = 14,
            gapPx = 4,
            slideOffsetPx = 8f,
            spatialReveal = 1f,
        )
        assertEquals((120 - (24 + 4 + 36)) / 2, selected.iconX)
        assertEquals(selected.iconX + 24 + 4, selected.labelX)
        assertEquals(60 / 2f, selected.iconY + 24 / 2f, 0.5f)
        assertEquals(60 / 2f, selected.labelY + 14 / 2f, 0.5f)
    }

    @Test
    fun solidTopBarHeightFactorIs12PercentShorterThanProgressiveFactor() {
        assertEquals(PROGRESSIVE_TOP_BAR_HEIGHT_FACTOR * 0.88f, SOLID_TOP_BAR_HEIGHT_FACTOR, 0.0001f)
    }

    @Test
    fun hyperOsMaterialPresetsMatchAliveAndHarmonyOsTargets() {
        assertEquals(
            listOf(HyperOsMaterialPreset.DEFAULT, HyperOsMaterialPreset.ALIVE, HyperOsMaterialPreset.HARMONY_OS),
            HyperOsMaterialPreset.entries,
        )
        val alive = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.ALIVE)
        assertTrue(alive.innerGlow > 100)
        assertTrue(alive.followLight > 120)
        assertTrue(alive.refraction > 100)

        val harmony = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.HARMONY_OS)
        assertTrue(harmony.blur >= 160)
        assertEquals(false, harmony.dispersion)
        assertTrue(harmony.innerGlow < 80)
        assertTrue(harmony.followLight >= 140)
        assertTrue(harmony.shadow < 100)
    }
}
