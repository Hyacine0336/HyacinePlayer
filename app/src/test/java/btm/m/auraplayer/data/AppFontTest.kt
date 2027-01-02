package btm.m.auraplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class AppFontTest {
    @Test
    fun fromPreferenceResolvesKnownAndFallbackValues() {
        assertEquals(AppFont.SYSTEM, AppFont.fromPreference(null))
        assertEquals(AppFont.SYSTEM, AppFont.fromPreference(""))
        assertEquals(AppFont.SYSTEM, AppFont.fromPreference("unknown_font"))
        assertEquals(AppFont.MISANS, AppFont.fromPreference("misans"))
        assertEquals(AppFont.HARMONY_SANS, AppFont.fromPreference("harmony_sans"))
        assertEquals(AppFont.NOTO_SANS_CN, AppFont.fromPreference("noto_sans_cn"))
        assertEquals(AppFont.MISANS, AppFont.fromPreference("MISANS"))
    }

    @Test
    fun validateFontHeaderAcceptsSupportedSfntAndRejectsInvalidBytes() {
        assertTrue(validateFontHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00)))
        assertTrue(validateFontHeader("OTTO".toByteArray(Charsets.US_ASCII)))
        assertTrue(validateFontHeader("ttcf".toByteArray(Charsets.US_ASCII)))
        assertTrue(validateFontHeader("true".toByteArray(Charsets.US_ASCII)))
        assertTrue(validateFontHeader(byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x0A)))

        assertFalse(validateFontHeader(byteArrayOf()))
        assertFalse(validateFontHeader(byteArrayOf(0x00, 0x01, 0x00)))
        assertFalse(validateFontHeader("<!DO".toByteArray(Charsets.US_ASCII)))
        assertFalse(validateFontHeader("PK\u0003\u0004".toByteArray(Charsets.ISO_8859_1)))
    }

    @Test
    fun isValidFontFileChecksSizeAndMagicBytes() {
        val dir = Files.createTempDirectory("app-font-test").toFile()
        try {
            val missing = dir.resolve("missing.ttf")
            assertFalse(isValidFontFile(missing))

            val tooSmall = dir.resolve("small.ttf")
            tooSmall.writeBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00) + ByteArray(128))
            assertFalse(isValidFontFile(tooSmall))

            val badHeader = dir.resolve("html.ttf")
            badHeader.writeBytes("<html>".toByteArray() + ByteArray(MIN_FONT_FILE_BYTES.toInt()))
            assertFalse(isValidFontFile(badHeader))

            val validTtf = dir.resolve("valid.ttf")
            validTtf.writeBytes(byteArrayOf(0x00, 0x01, 0x00, 0x00) + ByteArray(MIN_FONT_FILE_BYTES.toInt()))
            assertTrue(isValidFontFile(validTtf))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun bundledFontAssetPathsAndHarmonyWeightsAreValid() {
        assertNull(bundledFontAssetPath(AppFont.SYSTEM))
        assertEquals("fonts/MiSansVF.ttf", bundledFontAssetPath(AppFont.MISANS))
        assertEquals("fonts/NotoSansSC-VF.ttf", bundledFontAssetPath(AppFont.NOTO_SANS_CN))
        assertEquals("fonts/HarmonyOS_Sans_SC_Thin.ttf", harmonyWeightAssetPath(100))
        assertEquals("fonts/HarmonyOS_Sans_SC_Light.ttf", harmonyWeightAssetPath(300))
        assertEquals("fonts/HarmonyOS_Sans_SC_Regular.ttf", harmonyWeightAssetPath(400))
        assertEquals("fonts/HarmonyOS_Sans_SC_Medium.ttf", harmonyWeightAssetPath(500))
        assertEquals("fonts/HarmonyOS_Sans_SC_Bold.ttf", harmonyWeightAssetPath(700))
        assertEquals("fonts/HarmonyOS_Sans_SC_Black.ttf", harmonyWeightAssetPath(850))

        val assetsDir = java.io.File("src/main/assets")
        val requiredPaths = listOf(
            "fonts/MiSansVF.ttf",
            "fonts/NotoSansSC-VF.ttf",
            "fonts/HarmonyOS_Sans_SC_Thin.ttf",
            "fonts/HarmonyOS_Sans_SC_Light.ttf",
            "fonts/HarmonyOS_Sans_SC_Regular.ttf",
            "fonts/HarmonyOS_Sans_SC_Medium.ttf",
            "fonts/HarmonyOS_Sans_SC_Bold.ttf",
            "fonts/HarmonyOS_Sans_SC_Black.ttf",
        )
        requiredPaths.forEach { rel ->
            assertTrue("Missing bundled font: $rel", isValidFontFile(assetsDir.resolve(rel)))
        }
    }

    @Test
    fun adjustedFontWeightShiftsAndClampsWithinValidRange() {
        assertEquals(400, adjustedFontWeight(400, 0))
        assertEquals(300, adjustedFontWeight(400, -100))
        assertEquals(600, adjustedFontWeight(400, 200))
        assertEquals(100, adjustedFontWeight(100, -100))
        assertEquals(100, adjustedFontWeight(150, -100))
        assertEquals(900, adjustedFontWeight(800, 200))
        assertEquals(900, adjustedFontWeight(900, 150))
    }

    @Test
    fun mapMiSansWeightMapsCssScaleOntoMiSansAxisMonotonically() {
        assertEquals(150, mapMiSansWeight(100))
        assertEquals(200, mapMiSansWeight(200))
        assertEquals(250, mapMiSansWeight(300))
        assertEquals(330, mapMiSansWeight(400))
        assertEquals(380, mapMiSansWeight(500))
        assertEquals(450, mapMiSansWeight(600))
        assertEquals(520, mapMiSansWeight(700))
        assertEquals(630, mapMiSansWeight(800))
        assertEquals(700, mapMiSansWeight(900))
        val mapped = (100..900 step 50).map(::mapMiSansWeight)
        assertTrue(mapped.zipWithNext().all { (a, b) -> a < b })
    }

    @Test
    fun myShortcutActionNormalizeParseAndSerializeWorkAsExpected() {
        assertEquals(MyShortcutAction.DEFAULT_ORDER, MyShortcutAction.normalize(emptyList()))
        assertEquals(
            listOf(
                MyShortcutAction.LIKED_SONGS,
                MyShortcutAction.HISTORY,
                MyShortcutAction.CHARTS,
                MyShortcutAction.SETTINGS,
                MyShortcutAction.APPEARANCE,
            ),
            MyShortcutAction.normalize(
                listOf(
                    MyShortcutAction.LIKED_SONGS,
                    MyShortcutAction.LIKED_SONGS,
                    MyShortcutAction.HISTORY,
                    MyShortcutAction.CHARTS,
                    MyShortcutAction.DOWNLOADS,
                    MyShortcutAction.SETTINGS,
                    MyShortcutAction.APPEARANCE,
                ),
            ),
        )

        assertEquals(MyShortcutAction.DEFAULT_ORDER, MyShortcutAction.parsePref(null))
        assertEquals(MyShortcutAction.DEFAULT_ORDER, MyShortcutAction.parsePref("   "))
        assertEquals(MyShortcutAction.DEFAULT_ORDER, MyShortcutAction.parsePref("invalid,unknown"))
        assertEquals(
            listOf(MyShortcutAction.LIKED_SONGS, MyShortcutAction.SETTINGS),
            MyShortcutAction.parsePref(" liked_songs , invalid , settings , liked_songs "),
        )

        assertEquals(
            "liked_songs,settings",
            MyShortcutAction.serializePref(listOf(MyShortcutAction.LIKED_SONGS, MyShortcutAction.SETTINGS, MyShortcutAction.LIKED_SONGS)),
        )
        assertEquals(
            MyShortcutAction.DEFAULT_ORDER.joinToString(",") { it.key },
            MyShortcutAction.serializePref(emptyList()),
        )
    }
}
