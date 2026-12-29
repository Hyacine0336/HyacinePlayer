package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Test

class UiScalePresetTest {
    @Test
    fun defaultUiScaleIs105Percent() {
        assertEquals(105, DEFAULT_UI_SCALE_PERCENT)
        assertEquals(1.05f, Appearance().uiScale, 0.0001f)
    }

    @Test
    fun fromPreferenceSupportsLegacyNewAndFallbackValues() {
        assertEquals(UiScalePreset.PERCENT_105, UiScalePreset.fromPreference(null))
        assertEquals(UiScalePreset.PERCENT_100, UiScalePreset.fromPreference("PERCENT_100"))
        assertEquals(UiScalePreset.PERCENT_150, UiScalePreset.fromPreference("PERCENT_150"))
        assertEquals(UiScalePreset.PERCENT_105, UiScalePreset.fromPreference("UNKNOWN"))
    }
}
