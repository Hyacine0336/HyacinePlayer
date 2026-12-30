// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import btm.m.auraplayer.data.Appearance
import btm.m.auraplayer.data.CutoutRingConfig
import btm.m.auraplayer.data.DesktopWidgetConfig
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsSearchTest {

    private fun entries() = buildSettingsSearchEntries(
        settings = Appearance(),
        widgetState = DesktopWidgetConfig(),
        cutoutRingState = CutoutRingConfig(),
    )

    @Test
    fun search_findsNewEntries() {
        val all = entries()
        assertTrue(filterSettingsSearchEntries(all, "SuperLyric").any { it.id == "super_lyric" })
        assertTrue(filterSettingsSearchEntries(all, "鸿蒙").any { it.id == "hyperos_presets" })
        assertTrue(filterSettingsSearchEntries(all, "HyperLight").any { it.id == "hyperlight_import" })
    }

    @Test
    fun search_doesNotContainRemovedOneUi() {
        val all = entries()
        assertTrue(filterSettingsSearchEntries(all, "One UI").isEmpty())
    }

    @Test
    fun search_findsLyriconWithoutHyperLyrics() {
        val all = entries()
        assertTrue(filterSettingsSearchEntries(all, "Lyricon").any {
            it.id == "lyricon_lyrics" && it.target == SettingsSearchTarget.Route("lyrics_settings")
        })
        assertTrue(filterSettingsSearchEntries(all, "HyperLyrics").isEmpty())
        assertTrue(filterSettingsSearchEntries(all, "HLEnhanced").isEmpty())
    }

    @Test
    fun search_excludesCleanedUpSettings() {
        val all = entries()
        assertTrue(filterSettingsSearchEntries(all, "挖孔光环").isEmpty())
        assertTrue(filterSettingsSearchEntries(all, "捐赠").isEmpty())
        assertTrue(filterSettingsSearchEntries(all, "艺术家与专辑").isEmpty())
        assertTrue(filterSettingsSearchEntries(all, "空间封面").isEmpty())
    }
}
