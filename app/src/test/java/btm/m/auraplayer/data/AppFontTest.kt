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
    fun selectMiSansZipEntriesPrefersVariableFontAndSkipsUnsafeOrMetadataEntries() {
        val withVf = selectMiSansZipEntries(
            listOf(
                "__MACOSX/MiSans/._MiSansVF.ttf",
                "MiSans/ttf/MiSans-Regular.ttf",
                "MiSans/ttf/MiSans-Medium.ttf",
                "MiSans/vf/MiSansVF.ttf",
            ),
        )
        assertTrue(withVf.isUsable)
        assertEquals("MiSans/vf/MiSansVF.ttf", withVf.variableEntry)
        assertNull(withVf.regularEntry)

        val staticOnly = selectMiSansZipEntries(
            listOf(
                "../evil/MiSansVF.ttf",
                "/abs/MiSansVF.ttf",
                "MiSans/._MiSans-Regular.ttf",
                "MiSans/ttf/MiSans-Regular.ttf",
                "MiSans/ttf/MiSans-Medium.ttf",
            ),
        )
        assertTrue(staticOnly.isUsable)
        assertNull(staticOnly.variableEntry)
        assertEquals("MiSans/ttf/MiSans-Regular.ttf", staticOnly.regularEntry)
        assertEquals("MiSans/ttf/MiSans-Medium.ttf", staticOnly.mediumEntry)

        val empty = selectMiSansZipEntries(
            listOf("MiSans/README.txt", "../../MiSansVF.ttf", "C:\\Windows\\MiSansVF.ttf"),
        )
        assertFalse(empty.isUsable)
    }
}
