package btm.m.auraplayer.ui.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HyperLightPresetImporterTest {
    @Test
    fun threeHyperOsPresetsAreDistinctAndNormalized() {
        val def = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.DEFAULT)
        val alive = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.ALIVE)
        val harmony = NavigationMaterialSettings.presetRecipe(HyperOsMaterialPreset.HARMONY_OS)

        assertEquals(def, def.normalized())
        assertEquals(alive, alive.normalized())
        assertEquals(harmony, harmony.normalized())

        assertFalse(def.dispersion == true)
        assertTrue(harmony.dispersion == true)
        assertTrue(harmony.opacity < def.opacity)
        assertTrue(harmony.highlight > def.highlight)
        assertTrue(alive.followLight > def.followLight)
    }

    @Test
    fun parsesFlatHyperLightJsonAndMapsParameters() {
        val raw = """
            {
              "soft_glass_global_blur_radius": 150,
              "soft_glass_global_refraction": 5,
              "soft_glass_global_edge_thickness": 4,
              "soft_glass_global_directional_light": 5,
              "soft_glass_global_inner_bottom": 2,
              "soft_glass_global_darker": 3,
              "liquid_glass_enabled": true
            }
        """.trimIndent()

        val result = HyperLightPresetImporter.parse(raw)
        assertTrue(result is HyperLightImportResult.Success)
        val summary = (result as HyperLightImportResult.Success).summary
        assertEquals(7, summary.matchedKeyCount)
        assertEquals(0, summary.ignoredKeyCount)
        assertTrue(summary.material.blur > 140)
        assertTrue(summary.material.refraction > 60)
        assertTrue(summary.material.thickness > 100)
        assertTrue(summary.material.highlight > 120)
        assertTrue(summary.material.innerGlow > 100)
        assertTrue(summary.material.shadow > 100)
        assertEquals(true, summary.material.dispersion)
    }

    @Test
    fun parsesWrappedRawParamsJsonAndIgnoresUnknownKeys() {
        val raw = """
            {
              "preset_name": "测试气态玻璃",
              "raw_params": {
                "soft_glass_global_blur_radius": 120,
                "soft_glass_global_alpha": 0,
                "unknown_field": 123
              }
            }
        """.trimIndent()

        val result = HyperLightPresetImporter.parse(raw)
        assertTrue(result is HyperLightImportResult.Success)
        val summary = (result as HyperLightImportResult.Success).summary
        assertEquals("测试气态玻璃", summary.presetName)
        assertEquals(2, summary.matchedKeyCount)
        assertEquals(1, summary.ignoredKeyCount)
    }

    @Test
    fun clampsOutOfRangeValuesAndRespectsUnshade() {
        val raw = """
            {
              "soft_glass_global_blur_radius": 999,
              "soft_glass_global_alpha": 500,
              "soft_glass_global_refraction": 50,
              "soft_glass_global_directional_light": 50,
              "soft_glass_global_darker": 50,
              "soft_glass_global_unshade": 1.0
            }
        """.trimIndent()

        val result = HyperLightPresetImporter.parse(raw)
        assertTrue(result is HyperLightImportResult.Success)
        val m = (result as HyperLightImportResult.Success).summary.material
        assertTrue(m.blur in 0..MAX_NAVIGATION_MATERIAL_BLUR)
        assertTrue(m.opacity in 0..MAX_NAVIGATION_MATERIAL_OPACITY)
        assertEquals(0, m.refraction)
        assertEquals(0, m.highlight)
        assertEquals(0, m.shadow)
        assertEquals(0, m.innerGlow)
    }

    @Test
    fun rejectsBlankMalformedOversizedOrUnrelatedJson() {
        assertTrue(HyperLightPresetImporter.parse("   ") is HyperLightImportResult.Failure)
        assertTrue(HyperLightPresetImporter.parse("{bad json") is HyperLightImportResult.Failure)
        assertTrue(HyperLightPresetImporter.parse("""{"foo":"bar"}""") is HyperLightImportResult.Failure)
        val huge = "{" + "\"a\":1,".repeat(12000) + "\"b\":2}"
        assertTrue(HyperLightPresetImporter.parse(huge) is HyperLightImportResult.Failure)
    }

    @Test
    fun parsesBomNestedConfigCamelCaseAndWrappedValues() {
        val raw = "\uFEFF" + """
            {
              "name": "Nested Demo",
              "config": {
                "params": {
                  "blurRadius": { "value": 120 },
                  "overallAlpha": { "val": 2.0 },
                  "refraction": 3
                }
              }
            }
        """.trimIndent()
        val result = HyperLightPresetImporter.parse(raw)
        assertTrue(result is HyperLightImportResult.Success)
        val summary = (result as HyperLightImportResult.Success).summary
        assertEquals("Nested Demo", summary.presetName)
        assertEquals(3, summary.matchedKeyCount)
        assertTrue(summary.material.blur > 100)
        assertTrue(summary.material.opacity > 100)
        assertTrue(summary.material.refraction > 60)
    }
}
