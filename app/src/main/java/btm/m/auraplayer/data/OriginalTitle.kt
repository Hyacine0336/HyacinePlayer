package btm.m.auraplayer.data

/**
 * 去除音源在本地化字段里拼在歌名末尾的中文译名，例如
 * "Shape of You (你的形状)" -> "Shape of You"，
 * "最後の花弁 (The meaning of love) (最后的花瓣)" -> "最後の花弁 (The meaning of love)"。
 *
 * 只处理「非中文原名 + 末尾整段中文括号」的情况；中文歌名后的 (Live)、（粤语版）等版本说明保持不动。
 */
internal fun stripTranslatedTitleSuffix(title: String): String {
    val raw = title.trim()
    if (raw.length < 4) return title
    val close = raw.last()
    val open = when (close) {
        ')' -> '('
        '）' -> '（'
        else -> return title
    }
    val at = raw.lastIndexOf(open)
    if (at <= 0) return title
    val base = raw.substring(0, at).trim()
    val alias = raw.substring(at + 1, raw.length - 1).trim()
    if (base.isEmpty() || alias.isEmpty() || alias.indexOf(close) >= 0) return title
    if (!allHan(alias) || allHan(base)) return title
    return base
}

private fun allHan(text: String): Boolean {
    var any = false
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        i += Character.charCount(cp)
        if (Character.isLetter(cp)) {
            if (Character.UnicodeScript.of(cp) != Character.UnicodeScript.HAN) return false
            any = true
        }
    }
    return any
}

/** 酷我任意接口行（搜索、歌单、榜单、我的歌单）的原始歌名：ORINAME 优先于本地化 SONGNAME/NAME。 */
internal fun pickKuwoTitle(row: org.json.JSONObject): String {
    val raw = KUWO_TITLE_KEYS.firstNotNullOfOrNull { key ->
        row.optString(key).takeIf { it.isNotBlank() && it != "null" }
    }.orEmpty()
    return stripTranslatedTitleSuffix(raw)
}

private val KUWO_TITLE_KEYS = listOf(
    "ORINAME", "oriName", "originalName", "original_name", "name_original", "originalSongName",
    "NAME", "name", "SONGNAME", "songname", "title",
)
