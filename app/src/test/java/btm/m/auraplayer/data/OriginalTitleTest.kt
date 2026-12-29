package btm.m.auraplayer.data

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class OriginalTitleTest {
    @Test fun stripsChineseTranslationSuffixFromForeignTitles() {
        assertEquals("Shape of You", stripTranslatedTitleSuffix("Shape of You (你的形状)"))
        assertEquals("往け", stripTranslatedTitleSuffix("往け (往前)"))
        assertEquals(
            "最後の花弁 (The meaning of love)",
            stripTranslatedTitleSuffix("最後の花弁 (The meaning of love) (最后的花瓣)"),
        )
    }

    @Test fun keepsEditionLabelsAndChineseTitles() {
        assertEquals("晴天 (Live)", stripTranslatedTitleSuffix("晴天 (Live)"))
        assertEquals("晴天（粤语版）", stripTranslatedTitleSuffix("晴天（粤语版）"))
        assertEquals("Shape of You", stripTranslatedTitleSuffix("Shape of You"))
    }

    @Test fun kuwoTitlePrefersOriginalNameOverLocalizedSongName() {
        val row = JSONObject()
            .put("SONGNAME", "Shape of You (你的形状)")
            .put("NAME", "Shape of You (你的形状)")
            .put("ORINAME", "Shape of You")
        assertEquals("Shape of You", pickKuwoTitle(row))
        assertEquals("Shape of You", pickKuwoTitle(JSONObject().put("SONGNAME", "Shape of You (你的形状)")))
    }
}
